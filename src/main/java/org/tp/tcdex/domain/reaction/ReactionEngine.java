package org.tp.tcdex.domain.reaction;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.PacketDistributor;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.reaction.ElementReaction;
import org.tp.tcdex.api.reaction.ReactionType;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.core.debug.TcdexDebug;
import org.tp.tcdex.domain.element.ElementEnvironmentRegistry;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.network.packet.WorldFloatingTextPacket;
import org.tp.tcdex.state.entity.ElementStatus;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 元素反应核心执行引擎。
 *
 * <p>严格执行：候选筛选 → 优先级排序 → 外部数值管线 → 模块条件/调整 → 冷却/门禁/催化剂原子预检 →
 * 附着消耗与主元素对冷却标记 → 模块执行 → 附加元素 → 成长/连携/痕迹/浮动字 → 连锁深度递归。</p>
 */
public final class ReactionEngine {

    private static final float DEFAULT_DIFFUSION_RADIUS = 3.0f;
    private static final float DEFAULT_DIFFUSION_COST = 1.0f;
    private static final int DEFAULT_DIFFUSION_COOLDOWN = 40;
    private static final int MAX_CHAIN_DEPTH = 8;

    private ReactionEngine() {
    }

    public static boolean isEnabled() {
        return ConfigSnapshot.get().elements().reactionsEnabled();
    }

    public static void tryTriggerReaction(LivingEntity target, @Nullable Element trigger, @Nullable LivingEntity source) {
        tryTriggerReaction(target, trigger, source, MAX_CHAIN_DEPTH);
    }

    public static boolean triggerReaction(LivingEntity target, ElementReaction reaction, @Nullable LivingEntity source) {
        if (!isEnabled() || target == null || reaction == null || target.level().isClientSide) {
            return false;
        }
        return executeReaction(target, reaction.auraElement(), reaction.triggerElement(),
                reaction, source, MAX_CHAIN_DEPTH);
    }

    private static void tryTriggerReaction(LivingEntity target, @Nullable Element trigger,
                                           @Nullable LivingEntity source, int remainingDepth) {
        if (!isEnabled() || target == null || trigger == null || remainingDepth <= 0 || target.level().isClientSide) {
            return;
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(target);
        List<Candidate> candidates = collectCandidates(comp, trigger);
        if (candidates.isEmpty()) {
            return;
        }
        candidates.sort((a, b) -> {
            int byPrio = Integer.compare(b.reaction().priority(), a.reaction().priority());
            return byPrio != 0 ? byPrio : Float.compare(comp.getAura(b.aura()), comp.getAura(a.aura()));
        });
        for (Candidate candidate : candidates) {
            if (executeReaction(target, candidate.aura(), trigger, candidate.reaction(), source, remainingDepth)) {
                return;
            }
        }
    }

    private static List<Candidate> collectCandidates(EntityElementalComponent comp, Element trigger) {
        List<Candidate> candidates = new ArrayList<>();
        boolean mistflow = Elements.MISTFLOW.equals(trigger);
        for (Map.Entry<Element, ElementStatus> entry : comp.statesView().entrySet()) {
            Element aura = entry.getKey();
            if (aura == null || aura.equals(trigger) || entry.getValue().aura() <= 0.0f) {
                continue;
            }
            List<ElementReaction> reactions = ReactionRegistry.findAll(aura, trigger);
            if (reactions.isEmpty() && mistflow) {
                reactions = List.of(ElementReaction.builder(aura, Elements.MISTFLOW, ReactionType.DIFFUSION)
                        .auraCost(DEFAULT_DIFFUSION_COST)
                        .cooldown(DEFAULT_DIFFUSION_COOLDOWN)
                        .duration(0)
                        .radius(DEFAULT_DIFFUSION_RADIUS)
                        .intensity(0.0f)
                        .build());
            }
            for (ElementReaction r : reactions) {
                if (r != null) {
                    candidates.add(new Candidate(aura, r));
                }
            }
        }
        return candidates;
    }

    private record Candidate(Element aura, ElementReaction reaction) {}

    private static boolean executeReaction(LivingEntity target, Element aura, Element trigger,
                                           ElementReaction reaction, @Nullable LivingEntity source,
                                           int remainingDepth) {
        if (aura == null || trigger == null || aura.equals(trigger) || remainingDepth <= 0) {
            return false;
        }
        Level level = target.level();
        EntityElementalComponent comp = ElementalEntityAccess.of(target);
        long now = level.getGameTime();

        ElementStatus auraStatus = comp.getStatus(aura);
        if (auraStatus == null || auraStatus.aura() <= 0.0f) {
            return false;
        }

        // 1. 外部数值管线
        ElementReaction effective = ReactionScalarPipeline.applyExternal(source, reaction);
        if (effective == null) {
            return false;
        }

        // 2. 触发条件
        if (auraStatus.aura() < effective.minAura()) {
            return false;
        }
        if (effective.requirePlayerSource() && !(source instanceof Player)) {
            return false;
        }

        // 3. 模块条件与数值调整
        ReactionContext context = new ReactionContext(level, target, source, aura, trigger, effective.catalystElements(), effective);
        ReactionModule module = ReactionModuleRegistry.getOrCreate(effective);
        if (module != null) {
            if (!module.canTrigger(context)) {
                return false;
            }
            effective = ReactionScalarPipeline.applyModule(module, context);
            if (effective == null) {
                return false;
            }
            context = context.withReaction(effective);
        }

        // 4. 元素对独立冷却（显式排除 NEVER_REACTED，防止 now - Long.MIN_VALUE 有符号溢出为负数）
        long lastReaction = comp.getReactionTime(aura, trigger);
        if (lastReaction != ElementStatus.NEVER_REACTED && now - lastReaction < effective.cooldownTicks()) {
            return false;
        }

        // 5. 玩家反应开关校验（消耗前）
        if (source instanceof Player player) {
            PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
            if (profile != null && !profile.isReactionEnabled(effective.reactionId())) {
                return false;
            }
        }

        // 6. 催化剂原子预检（全部充足才扣除）
        List<Element> catalysts = effective.catalystElements();
        float catalystCost = effective.effectiveCatalystCost();
        for (Element catalyst : catalysts) {
            ElementStatus catStatus = comp.getStatus(catalyst);
            if (catStatus == null || catStatus.aura() < catalystCost) {
                return false;
            }
        }
        if (auraStatus.aura() < effective.auraCost()) {
            return false;
        }

        float triggerCost = effective.consumeTrigger() ? Math.max(0.1f, effective.auraCost() * 0.5f) : 0.0f;

        // 7. 统一扣除催化剂与主附着，仅对主反应对标记冷却
        for (Element catalyst : catalysts) {
            comp.consumeAura(catalyst, catalystCost);
        }
        float consumed = comp.consumeAura(aura, effective.auraCost());
        if (consumed <= 0.0f) {
            return false;
        }
        comp.markReaction(aura, trigger, now);
        if (effective.consumeTrigger()) {
            comp.consumeAura(trigger, triggerCost);
        }

        // 8. 执行模块效果
        if (module != null) {
            module.onTrigger(context);
        }

        // 9. 反应后附加元素
        Element applied = effective.applyElement();
        if (applied != null) {
            comp.addElementState(applied, effective.applyStacks(), effective.applyDuration());
        }

        // 10. 成长、连携、痕迹、浮动字与词条 Hook
        if (source instanceof Player player) {
            ReactionPlayerBridge.get().onReactionCompleted(player, target, effective);
            if (ToolBridge.isActive()) {
                ToolBridge bridge = ToolBridge.get();
                for (ItemStack tool : bridge.heldUsableTools(player)) {
                    bridge.onReactionTriggered(tool, target, effective, source, effective.intensity());
                }
            }
        }
        sendReactionSymbol(target, effective.triggerElement());
        if (level instanceof ServerLevel serverLevel) {
            ElementEnvironmentRegistry.spawnTrace(serverLevel, target.blockPosition(),
                    effective.triggerElement(), ElementEnvironmentRegistry.DEFAULT_TRACE_DURATION);
        }
        debugReactionTriggered(source, target, effective);

        // 11. 连锁深度递归
        if (effective.chainDepth() > 0 && applied != null) {
            int nextDepth = Math.min(effective.chainDepth(), remainingDepth - 1);
            tryTriggerReaction(target, applied, source, nextDepth);
        }
        return true;
    }

    private static void sendReactionSymbol(LivingEntity target, Element element) {
        if (target.level().isClientSide || element == null) {
            return;
        }
        Component symbol = Component.translatable("modifier.tcdex.elemental.element." + element.id())
                .withStyle(style -> style.withColor(TextColor.fromRgb(element.color())));
        TcdexNetwork.sendToNear(
                new PacketDistributor.TargetPoint(target.getX(), target.getY() + 1.3, target.getZ(), 64.0, target.level().dimension()),
                new WorldFloatingTextPacket(target.level().dimension(), target.getX(), target.getY() + 1.3, target.getZ(), symbol)
        );
    }

    private static void debugReactionTriggered(@Nullable LivingEntity source, LivingEntity target, ElementReaction reaction) {
        if (!TcdexDebug.isReactionDebugEnabled()) {
            return;
        }
        StringBuilder path = new StringBuilder(reaction.auraElement().id());
        for (Element catalyst : reaction.catalystElements()) {
            path.append('+').append(catalyst.id());
        }
        path.append('+').append(reaction.triggerElement().id());
        String msg = String.format(Locale.ROOT, "[TCDEX反应] %s -> %s | 目标: %s",
                path, reaction.type().name(), target.getDisplayName().getString());
        if (source instanceof Player player) {
            player.sendSystemMessage(Component.literal(msg));
        } else if (target instanceof Player player) {
            player.sendSystemMessage(Component.literal(msg));
        }
    }
}
