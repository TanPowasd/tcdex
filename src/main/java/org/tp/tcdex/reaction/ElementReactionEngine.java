package org.tp.tcdex.reaction;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.PacketDistributor;
import org.tp.tcdex.affinity.AffinityResonanceManager;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.chain.ElementActionType;
import org.tp.tcdex.chain.ElementCombatEvents;
import org.tp.tcdex.debug.TcdexDebug;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementTraceManager;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.mastery.ElementMasteryManager;
import org.tp.tcdex.mastery.ElementalMasteryManager;
import org.tp.tcdex.modifier.elemental.ElementStatus;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.network.PacketHandler;
import org.tp.tcdex.network.WorldFloatingTextPacket;
import org.tp.tcdex.player.reaction.PlayerReactionModifiersCapability;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 元素反应核心引擎。
 *
 * <p>职责：候选筛选 → 优先级排序 → 数值管线 → 条件校验 → 资源消耗 → 模块执行 → Hook 回调。
 * Forge 事件入口见 {@link ElementReactionEvents}，外部 mod 可直接调用
 * {@link #tryTriggerReaction} / {@link #triggerReaction}。</p>
 *
 * <p><b>本轮修复要点</b>：
 * <ul>
 *   <li>反应冷却按<b>元素对</b>计（旧实现共享附着元素的单一时间戳，
 *       导致「冰影+烈日融化」把「冰影+电能聚导体」一起锁住，各反应自身的
 *       cooldown 配置基本失效）；</li>
 *   <li>{@code chainDepth} 真正作为<b>剩余连锁次数</b>逐级递减（旧实现只当布尔用，
 *       任何 chainDepth&gt;0 的反应都会一路链到全局上限 8）；</li>
 *   <li>催化剂消耗<b>先校验后扣除</b>（旧实现边扣边校验，中途失败会白吃催化剂附着）；</li>
 *   <li>数值管线抽成 {@link ReactionScalar}，取代两份各 60 行的
 *       {@code new ElementReaction(...)} 重建副本。</li>
 * </ul></p>
 */
public final class ElementReactionEngine {

    /** 岚流通用扩散半径 */
    private static final float DEFAULT_DIFFUSION_RADIUS = 3.0f;
    /** 岚流通用扩散附着消耗 */
    private static final float DEFAULT_DIFFUSION_COST = 1.0f;
    /** 岚流通用扩散冷却 */
    private static final int DEFAULT_DIFFUSION_COOLDOWN = 40;

    /** 反应链硬上限（防止自定义反应互相连锁失控） */
    private static final int MAX_CHAIN_DEPTH = 8;

    /** 元素反应总开关（配置 elementReactionsEnabled）——配置线程写、游戏线程读 */
    private static volatile boolean enabled = true;

    private ElementReactionEngine() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    // ===== 对外入口 =====

    /**
     * 尝试触发一次元素反应。
     *
     * @param target  反应目标（身上已有元素附着）
     * @param trigger 本次触发元素
     * @param source  攻击者/施法者，可为 null
     */
    public static void tryTriggerReaction(LivingEntity target, Element trigger, @Nullable LivingEntity source) {
        tryTriggerReaction(target, trigger, source, MAX_CHAIN_DEPTH);
    }

    /**
     * 使用指定反应直接尝试触发（供 API 手动触发）。
     *
     * @return 是否成功触发
     */
    public static boolean triggerReaction(LivingEntity target, ElementReaction reaction, @Nullable LivingEntity source) {
        if (!enabled || reaction == null || target.level().isClientSide) {
            return false;
        }
        return executeReaction(target, reaction.getAuraElement(), reaction.getTriggerElement(),
                reaction, source, MAX_CHAIN_DEPTH);
    }

    // ===== 候选筛选 =====

    /**
     * 尝试触发反应，带剩余链深度。
     *
     * @param remainingDepth 允许的剩余连锁次数；&le;0 时不再触发
     */
    private static void tryTriggerReaction(LivingEntity target, Element trigger,
                                          @Nullable LivingEntity source, int remainingDepth) {
        if (!enabled || trigger == null || remainingDepth <= 0 || target.level().isClientSide) {
            return;
        }
        IElementalEntity data = IElementalEntity.of(target);
        List<ReactionCandidate> candidates = collectCandidates(data, trigger);
        if (candidates.isEmpty()) {
            return;
        }
        // 优先级从高到低；同优先级时优先消耗附着量更高的元素
        candidates.sort((a, b) -> {
            int byPriority = Integer.compare(b.reaction().getPriority(), a.reaction().getPriority());
            return byPriority != 0 ? byPriority : Float.compare(data.getAura(b.aura()), data.getAura(a.aura()));
        });
        for (ReactionCandidate candidate : candidates) {
            if (executeReaction(target, candidate.aura(), trigger, candidate.reaction(), source, remainingDepth)) {
                return; // 一次触发只结算一条反应
            }
        }
    }

    /** 收集目标身上所有可与 trigger 反应的候选（岚流走通用扩散兜底） */
    private static List<ReactionCandidate> collectCandidates(IElementalEntity data, Element trigger) {
        List<ReactionCandidate> candidates = new ArrayList<>();
        boolean mistflow = Elements.MISTFLOW.equals(trigger);
        for (Map.Entry<Element, ElementStatus> entry : data.getAllElementStates().entrySet()) {
            Element aura = entry.getKey();
            if (aura == null || aura.equals(trigger) || entry.getValue().aura <= 0) {
                continue;
            }
            // 同键多候选（三元 + 二元回落）全部加入，由 executeReaction 的
            // 催化剂校验决定哪条真正触发——催化剂不足时三元失败，自然回落到二元。
            List<ElementReaction> reactions = ElementReactionRegistry.findAll(aura, trigger);
            if (reactions.isEmpty() && mistflow) {
                // 岚流扩散兜底：任何未显式定义扩散反应的元素也能被岚流扩散出去
                reactions = List.of(new ElementReaction(
                        aura, Elements.MISTFLOW, null, ReactionType.DIFFUSION,
                        DEFAULT_DIFFUSION_COST, DEFAULT_DIFFUSION_COOLDOWN, 0,
                        DEFAULT_DIFFUSION_RADIUS, 0.0f, 0.0f, null, 0, 0));
            }
            for (ElementReaction reaction : reactions) {
                if (reaction != null) {
                    candidates.add(new ReactionCandidate(aura, reaction));
                }
            }
        }
        return candidates;
    }

    private record ReactionCandidate(Element aura, ElementReaction reaction) {
    }

    // ===== 执行管线 =====

    /**
     * 统一的反应执行管线。
     *
     * <p>顺序（每一步的先后都有原因，改动前请确认）：
     * <ol>
     *   <li>基础校验（元素合法、目标有附着）；</li>
     *   <li>数值管线（词条 / 催化 / 精通 / 共鸣）→ effective；</li>
     *   <li>模块条件与模块级数值调整；</li>
     *   <li>冷却、最小附着、来源限制、玩家词条——<b>全部在消耗资源之前</b>；</li>
     *   <li>催化剂「先全量校验、再统一扣除」，保证失败不吃资源；</li>
     *   <li>消耗附着 → 记录冷却 → 执行模块 → 附加元素 → 经验/演出 → Hook；</li>
     *   <li>按剩余深度递归连锁。</li>
     * </ol></p>
     */
    private static boolean executeReaction(LivingEntity target, Element aura, Element trigger,
                                          ElementReaction reaction, @Nullable LivingEntity source,
                                          int remainingDepth) {
        if (aura == null || trigger == null || aura.equals(trigger) || remainingDepth <= 0) {
            return false;
        }
        Level level = target.level();
        IElementalEntity data = IElementalEntity.of(target);
        long now = level.getGameTime();

        ElementStatus auraStatus = data.getAllElementStates().get(aura);
        if (auraStatus == null || auraStatus.aura <= 0) {
            return false;
        }

        // ① 外部数值管线（匠魂词条 / 武器催化 / 元素精通 / 元素共鸣）
        ElementReaction effective = ReactionScalar.external(source, reaction).apply(reaction);
        // NaN 守卫：第三方词条回调可能返回 NaN，Math.max 对 NaN 不兜底——
        // NaN auraCost 会绕过附着校验并把目标附着量污染成 NaN（审计 #32）。
        if (!Float.isFinite(effective.getAuraCost())
                || !Float.isFinite(effective.getDamage())
                || !Float.isFinite(effective.getRadius())
                || !Float.isFinite(effective.getIntensity())) {
            return false;
        }

        // ② 增强触发条件
        if (auraStatus.aura < effective.getMinAura()) {
            return false;
        }
        if (effective.isRequirePlayerSource() && !(source instanceof Player)) {
            return false;
        }

        // ③ 模块条件与模块级数值调整
        ReactionContext context = newContext(level, target, source, aura, trigger, effective);
        ElementReactionModule module = ReactionModuleRegistry.getOrCreate(effective);
        if (module != null) {
            if (!module.canTrigger(context)) {
                return false;
            }
            effective = ReactionScalar.module(module, context).apply(effective);
            context = newContext(level, target, source, aura, trigger, effective);
        }

        // ④ 冷却：按元素对独立计时
        if (now - data.getReactionTime(aura, trigger) < effective.getCooldownTicks()) {
            return false;
        }

        // ⑤ 玩家反应词条门禁（必须在消耗前）
        if (source instanceof Player player) {
            final ElementReaction check = effective;
            boolean allowed = PlayerReactionModifiersCapability.get(player)
                    .map(cap -> cap.hasModifier(ReactionModifierIds.forReaction(check)))
                    .orElse(true);
            if (!allowed) {
                return false;
            }
        }

        // ⑥ 催化剂：先全量校验，确认都够再统一扣除（失败不吃资源）
        List<Element> catalysts = effective.getCatalystElements();
        float catalystCost = effective.getCatalystCost() > 0
                ? effective.getCatalystCost()
                : Math.max(0.1f, effective.getAuraCost() * 0.5f);
        for (Element catalyst : catalysts) {
            ElementStatus catalystStatus = data.getAllElementStates().get(catalyst);
            if (catalystStatus == null || catalystStatus.aura < catalystCost) {
                return false;
            }
        }

        // ⑥b 触发元素消耗（consumeTrigger）同样先校验：目标身上若没有 trigger 附着
        // （或不足），旧实现静默只扣现有量甚至扣 0，反应照样按「双向对消已完成」
        // 结算（审计 #23）。先校验、失败即不触发，保证「消耗触发元素」是真实约束。
        float triggerCost = effective.isConsumeTrigger()
                ? Math.max(0.1f, effective.getAuraCost() * 0.5f)
                : 0.0f;
        if (triggerCost > 0) {
            ElementStatus triggerStatus = data.getAllElementStates().get(trigger);
            if (triggerStatus == null || triggerStatus.aura < triggerCost) {
                return false;
            }
        }

        // ⑦ 主附着消耗
        if (auraStatus.aura < effective.getAuraCost()) {
            return false;
        }
        // 催化剂只消耗附着，不标记冷却——markReaction 是双向写入，若在此对
        // (catalyst, trigger) 标记会污染无关元素对的冷却（如月结晶锁住虚空结晶）。
        // 冷却只记录主反应对 (aura, trigger)。
        for (Element catalyst : catalysts) {
            data.consumeAura(catalyst, catalystCost);
        }
        float consumed = data.consumeAura(aura, effective.getAuraCost());
        if (consumed <= 0) {
            return false;
        }
        data.markReaction(aura, trigger, now);

        // 部分反应要求同时消耗触发元素附着（如双向对消）
        if (effective.isConsumeTrigger()) {
            data.consumeAura(trigger, triggerCost);
        }

        // ⑧ 模块效果
        if (module != null) {
            module.onTrigger(context);
        }

        // ⑨ 附加元素（如融化后挂水）
        Element applied = effective.getApplyElement();
        if (applied != null) {
            data.addElementState(applied, effective.getApplyStacks(), effective.getApplyDuration());
        }

        // ⑩ 经验、连携上报、演出
        if (source instanceof Player player) {
            ElementCombatEvents.report(player, effective.getTriggerElement(), ElementActionType.REACTION, target);
            ElementMasteryManager.addXp(player, aura, 4.0f);
            ElementMasteryManager.addXp(player, trigger, 4.0f);
            for (Element catalyst : catalysts) {
                ElementMasteryManager.addXp(player, catalyst, 2.0f);
            }
        }
        sendReactionSymbol(target, effective.getTriggerElement());
        if (level instanceof ServerLevel serverLevel) {
            ElementTraceManager.spawn(serverLevel, target.blockPosition(),
                    effective.getTriggerElement(), ElementTraceManager.DEFAULT_DURATION);
        }

        dispatchReactionTriggered(source, target, effective);
        debugReactionTriggered(source, target, effective);

        // ⑪ 反应链：按本条反应声明的连锁次数递减，同时受全局剩余深度约束
        if (effective.getChainDepth() > 0 && applied != null) {
            int nextDepth = Math.min(effective.getChainDepth(), remainingDepth - 1);
            tryTriggerReaction(target, applied, source, nextDepth);
        }
        return true;
    }

    private static ReactionContext newContext(Level level, LivingEntity target, @Nullable LivingEntity source,
                                              Element aura, Element trigger, ElementReaction reaction) {
        return new ReactionContext(level, target, source, aura, trigger, reaction.getCatalystElement(), reaction);
    }

    // ===== 数值管线 =====

    /**
     * 反应数值缩放结果：直接持有六个维度的<b>最终绝对值</b>。
     *
     * <p>取代此前两份各 20 参数、手写 {@code new ElementReaction(...)} 的重建副本
     * （{@code adjustReaction} 与 {@code applyModuleModifiers}）——两者只在
     * 数值来源上不同，重建逻辑完全一样却各写一遍，任何字段新增都必须同步改两处。</p>
     */
    private record ReactionScalar(float damage, int duration, float radius,
                                  float intensity, float auraCost, int cooldown) {

        /** 外部数值管线：匠魂 REACTION Hook → 武器催化 → 元素精通 → 元素共鸣/精通树 */
        static ReactionScalar external(@Nullable LivingEntity source, ElementReaction base) {
            if (!(source instanceof Player player)) {
                return of(base);
            }
            float damage = base.getDamage();
            float duration = base.getDuration();
            float radius = base.getRadius();
            float intensity = base.getIntensity();
            float auraCost = base.getAuraCost();
            int cooldown = base.getCooldownTicks();

            // 匠魂词条 + 武器催化（逐工具链式修改）
            if (TcdexTools.isAvailable()) {
                var bridge = TcdexTools.bridge();
                for (var stack : TcdexTools.heldUsable(player)) {
                    auraCost = bridge.modifyReactionAuraCost(stack, base, auraCost);
                    duration = bridge.modifyReactionDuration(stack, base, duration);
                    radius = bridge.modifyReactionRadius(stack, base, radius);
                    intensity = bridge.modifyReactionIntensity(stack, base, intensity);
                    damage = bridge.modifyReactionDamage(stack, base, damage);
                    cooldown = bridge.modifyReactionCooldown(stack, base, cooldown);

                    int catalystLevel = bridge.getCatalystLevel(stack);
                    if (catalystLevel > 0) {
                        duration *= 1.0f + catalystLevel * 0.05f;
                        radius += catalystLevel * 0.5f;
                        damage *= 1.0f + catalystLevel * 0.10f;
                        cooldown -= catalystLevel * 2;
                    }
                }
            }

            // 元素精通（全局属性：精通值 → 伤害/持续/范围/冷却/附着消耗）
            auraCost *= ElementalMasteryManager.getAuraCostMultiplier(player);
            duration *= ElementalMasteryManager.getDurationMultiplier(player);
            radius += ElementalMasteryManager.getRadiusBonus(player);
            // 伤害倍率只作用于伤害型模块：VITALITY 把 damage 字段当治疗量，
            // 若也乘伤害倍率会导致元素精通「伤害加成」放大治疗（审计 #37 语义混用）。
            if (isDamageScaled(base.getType())) {
                damage *= ElementalMasteryManager.getDamageMultiplier(player);
            }
            cooldown = Math.round(cooldown * ElementalMasteryManager.getCooldownMultiplier(player));

            // 元素共鸣 + 元素精通树
            if (isDamageScaled(base.getType())) {
                damage *= AffinityResonanceManager.getReactionDamageMultiplier(player)
                        * ElementMasteryManager.getReactionDamageMultiplier(player,
                                base.getAuraElement(), base.getTriggerElement());
            }
            duration *= AffinityResonanceManager.getStatusDurationMultiplier(player)
                    * ElementMasteryManager.getStatusDurationMultiplier(player, base.getAuraElement())
                    * ElementMasteryManager.getStatusDurationMultiplier(player, base.getTriggerElement());

            return new ReactionScalar(damage, Math.round(duration), radius, intensity, auraCost, cooldown);
        }

        /** 伤害字段按「伤害」语义缩放的反应类型（VITALITY 的 damage = 治疗量，不缩放） */
        private static boolean isDamageScaled(ReactionType type) {
            return type == ReactionType.DAMAGE || type == ReactionType.LEECH || type == ReactionType.NOVA;
        }

        /** 模块自带的数值调整 */
        static ReactionScalar module(ElementReactionModule module, ReactionContext context) {
            ElementReaction base = context.getReaction();
            return new ReactionScalar(
                    module.modifyDamage(context, base.getDamage()),
                    module.modifyDuration(context, base.getDuration()),
                    module.modifyRadius(context, base.getRadius()),
                    module.modifyIntensity(context, base.getIntensity()),
                    module.modifyAuraCost(context, base.getAuraCost()),
                    module.modifyCooldown(context, base.getCooldownTicks()));
        }

        private static ReactionScalar of(ElementReaction base) {
            return new ReactionScalar(base.getDamage(), base.getDuration(), base.getRadius(),
                    base.getIntensity(), base.getAuraCost(), base.getCooldownTicks());
        }

        /** 生成调整后的反应定义（结构性字段原样保留，仅替换六个数值维度） */
        ElementReaction apply(ElementReaction base) {
            return new ElementReaction(
                    base.getAuraElement(), base.getTriggerElement(), base.getCatalystElements(), base.getType(),
                    Math.max(0.01f, auraCost),
                    Math.max(0, cooldown),
                    Math.max(0, duration),
                    Math.max(0.0f, radius),
                    intensity,
                    Math.max(0.0f, damage),
                    base.getApplyElement(), base.getApplyStacks(), base.getApplyDuration(),
                    base.getPriority(), base.getMinAura(), base.isConsumeTrigger(), base.isRequirePlayerSource(),
                    base.getCatalystCost(), base.getChainDepth(), base.isOneWay());
        }
    }

    // ===== Hook / 演出 / 调试 =====

    /** 反应触发后回调攻击者工具上的 REACTION hook */
    private static void dispatchReactionTriggered(@Nullable LivingEntity source, LivingEntity target,
                                                  ElementReaction reaction) {
        if (!(source instanceof Player player)) {
            return;
        }
        TcdexTools.dispatchHeld(player, (bridge, tool) ->
                bridge.onReactionTriggered(tool, target, reaction, source, reaction.getIntensity()));
    }

    /** 元素反应触发时，在目标头顶弹出元素符号 */
    private static void sendReactionSymbol(LivingEntity target, Element element) {
        if (target.level().isClientSide || element == null) {
            return;
        }
        // 把 translatable 组件本身发给客户端，让客户端按自己的语言解析——
        // 旧实现服务端 getString() 定死字形（专用服务器恒 en_us），中文客户端
        // 连服务器时反应符号显示英文首字母（审计 #21）。
        Component symbol = Component.translatable("modifier.tcdex.elemental.element." + element.getId())
                .withStyle(style -> style.withColor(TextColor.fromRgb(element.getColor())));
        PacketHandler.CHANNEL.send(PacketDistributor.NEAR.with(() ->
                        new PacketDistributor.TargetPoint(
                                target.getX(), target.getY() + 1.3, target.getZ(),
                                64 * 64, target.level().dimension())),
                new WorldFloatingTextPacket(target.level().dimension(),
                        target.getX(), target.getY() + 1.3, target.getZ(), symbol));
    }

    /** 反应触发时向相关玩家输出调试信息 */
    private static void debugReactionTriggered(@Nullable LivingEntity source, LivingEntity target,
                                                ElementReaction reaction) {
        if (!TcdexDebug.isReactionDebugEnabled()) {
            return;
        }
        StringBuilder path = new StringBuilder(reaction.getAuraElement().getId());
        for (Element catalyst : reaction.getCatalystElements()) {
            path.append('+').append(catalyst.getId());
        }
        path.append('+').append(reaction.getTriggerElement().getId());
        String message = String.format(Locale.ROOT, "[TCDEX反应] %s -> %s | 目标: %s",
                path, reaction.getType().name(), target.getDisplayName().getString());
        if (source instanceof Player player) {
            player.sendSystemMessage(Component.literal(message));
        } else if (target instanceof Player player) {
            player.sendSystemMessage(Component.literal(message));
        }
    }
}
