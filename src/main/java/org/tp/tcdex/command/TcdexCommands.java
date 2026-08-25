package org.tp.tcdex.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.affinity.AffinityResonanceManager;
import org.tp.tcdex.affinity.IElementAffinity;
import org.tp.tcdex.affinity.PlayerAffinityCapability;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.chain.ChainEntry;
import org.tp.tcdex.chain.ChainManager;
import org.tp.tcdex.chain.IPlayerChainData;
import org.tp.tcdex.chain.PlayerChainCapability;
import org.tp.tcdex.debug.TcdexDebug;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.ElementRegistry;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.light.LightLevelManager;
import org.tp.tcdex.mastery.ElementMasteryManager;
import org.tp.tcdex.mastery.ElementMasteryNode;
import org.tp.tcdex.mastery.ElementMasteryTreeRegistry;
import org.tp.tcdex.modifier.elemental.ElementStatus;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.util.PlayerTargeting;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /tcdex} 指令树。
 *
 * <p><b>权限分层</b>（旧实现整棵树无任何 {@code requires}，任何玩家都能
 * {@code /tcdex setlooklight 10000} 把怪物设成不可击杀、{@code /tcdex mastery addxp}
 * 白拿经验、{@code /tcdex chain overflow 30} 直接升格引爆——这是作弊/破坏向量）：
 * <ul>
 *   <li><b>所有人</b>：{@code getlight}、{@code element}、{@code chain show}、
 *       {@code affinity show}、{@code mastery show}、{@code mastery unlock}
 *       —— 只读或消耗自身已获得资源；</li>
 *   <li><b>OP（权限等级 2）</b>：{@code setlight}、{@code setlooklight}、{@code setelement}、
 *       {@code debug}、{@code chain detonate|finisher|clear|age|overflow}、
 *       {@code mastery addxp}、{@code affinity primary|secondary} —— 会改写世界/角色状态。</li>
 * </ul></p>
 *
 * <p>本类从 {@code LightLevelEvents}（原 655 行，混杂命令 / 光等事件 / 灌注 / 客户端 HUD）
 * 中拆出，光等事件类回归单一职责。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TcdexCommands {

    /** OP 权限等级（与原版 gamemode 等指令一致） */
    private static final int LEVEL_OP = 2;
    /** 准星实体检测距离（格） */
    private static final float TARGET_REACH = 64.0f;

    private TcdexCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("tcdex")
                // ===== 查询类（所有人） =====
                .then(getLight())
                .then(elementInfo())
                // ===== 子树（内部再分权限） =====
                .then(chain())
                .then(affinity())
                .then(mastery())
                // ===== 管理类（OP） =====
                .then(setLight())
                .then(setLookLight())
                .then(setElement())
                .then(debug()));
    }

    // ===== 查询 =====

    /** {@code /tcdex getlight}：查看自身光等与准星目标光等 */
    private static LiteralArgumentBuilder<CommandSourceStack> getLight() {
        return Commands.literal("getlight").executes(ctx -> {
            Player player = ctx.getSource().getPlayerOrException();
            ItemStack mainHand = player.getMainHandItem();
            player.sendSystemMessage(Component.literal(
                    "[光等查询] 主手物品光等: " + LightLevelManager.getLightLevel(mainHand)));
            player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                    "护甲光等: %d | 武器光等: %d | 攻击光等: %d",
                    LightLevelManager.getPlayerArmorLightLevel(player),
                    LightLevelManager.getPlayerWeaponLightLevel(player),
                    LightLevelManager.getPlayerAttackLightLevel(player))));

            LivingEntity target = PlayerTargeting.lookingAtLiving(player, TARGET_REACH);
            if (target != null) {
                player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                        "目标生物: %s | 光等: %d",
                        target.getDisplayName().getString(),
                        LightLevelManager.getMonsterLightLevel(target))));
            }
            return 1;
        });
    }

    /** {@code /tcdex element}：查看准星目标的护盾与元素状态 */
    private static LiteralArgumentBuilder<CommandSourceStack> elementInfo() {
        return Commands.literal("element").executes(ctx -> {
            Player player = ctx.getSource().getPlayerOrException();
            LivingEntity target = PlayerTargeting.lookingAtLiving(player, TARGET_REACH);
            if (target == null) {
                ctx.getSource().sendFailure(Component.translatable("command.tcdex.setlooklight.no_target"));
                return 0;
            }
            IElementalEntity data = IElementalEntity.of(target);
            Element shield = data.getShieldElement();
            float shieldAmount = data.getShieldAmount();
            if (shield != null && shieldAmount > 0) {
                player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                        "[元素] %s | 护盾: %s (%.1f / %.1f)",
                        target.getDisplayName().getString(), shield.getId(), shieldAmount,
                        target.getMaxHealth() * 0.5f)));
            } else {
                player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                        "[元素] %s | 无护盾", target.getDisplayName().getString())));
            }
            Map<Element, ElementStatus> states = data.getAllElementStates();
            if (states.isEmpty()) {
                player.sendSystemMessage(Component.literal("  元素状态: 无"));
            } else {
                player.sendSystemMessage(Component.literal("  元素状态:"));
                for (Map.Entry<Element, ElementStatus> entry : states.entrySet()) {
                    player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                            "    %s: 层数 %.0f | 附着 %.2f | 剩余 %d tick",
                            entry.getKey().getId(), entry.getValue().stacks,
                            entry.getValue().aura, entry.getValue().duration)));
                }
            }
            return 1;
        });
    }

    // ===== 管理：光等 / 元素 / 调试 =====

    private static LiteralArgumentBuilder<CommandSourceStack> setLight() {
        return Commands.literal("setlight").requires(op())
                .then(Commands.argument("value", IntegerArgumentType.integer(1, 10000))
                        .executes(ctx -> {
                            Player player = ctx.getSource().getPlayerOrException();
                            ItemStack stack = player.getMainHandItem();
                            if (!LightLevelManager.isTinkersToolOrArmor(stack)) {
                                ctx.getSource().sendFailure(Component.translatable("command.tcdex.setlight.not_tool"));
                                return 0;
                            }
                            int value = IntegerArgumentType.getInteger(ctx, "value");
                            LightLevelManager.setLightLevel(stack, value);
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable("command.tcdex.setlight.success", value), true);
                            return 1;
                        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> setLookLight() {
        return Commands.literal("setlooklight").requires(op())
                .then(Commands.argument("value", IntegerArgumentType.integer(1, 10000))
                        .executes(ctx -> {
                            Player player = ctx.getSource().getPlayerOrException();
                            LivingEntity target = PlayerTargeting.lookingAtLiving(player, TARGET_REACH);
                            if (target == null) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setlooklight.no_target"));
                                return 0;
                            }
                            int value = IntegerArgumentType.getInteger(ctx, "value");
                            LightLevelManager.setMonsterLightLevel(target, value);
                            ctx.getSource().sendSuccess(() -> Component.translatable(
                                    "command.tcdex.setlooklight.success", target.getDisplayName(), value), true);
                            return 1;
                        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> setElement() {
        return Commands.literal("setelement").requires(op())
                .then(Commands.argument("element", StringArgumentType.word())
                        .suggests(chargeableElements())
                        .executes(ctx -> {
                            Player player = ctx.getSource().getPlayerOrException();
                            String id = StringArgumentType.getString(ctx, "element");
                            Element element = ElementManager.parseElement(id);
                            if (element == null) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setelement.invalid", id));
                                return 0;
                            }
                            if (!ElementManager.canBeCharged(element)) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setelement.excluded", id));
                                return 0;
                            }
                            ItemStack stack = player.getMainHandItem();
                            if (!TcdexTools.isAvailable() || !TcdexTools.bridge().isTinkersTool(stack)) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setlight.not_tool"));
                                return 0;
                            }
                            var bridge = TcdexTools.bridge();
                            if (!bridge.hasModifier(stack, "elemental")) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setelement.no_modifier"));
                                return 0;
                            }
                            bridge.setWeaponElement(stack, element);
                            ctx.getSource().sendSuccess(() -> Component.translatable(
                                    "command.tcdex.setelement.success", element.getId()), true);
                            return 1;
                        }));
    }

    /** {@code /tcdex debug <light|element|reaction> <on|off>} */
    private static LiteralArgumentBuilder<CommandSourceStack> debug() {
        return Commands.literal("debug").requires(op())
                .then(toggle("light", LightLevelManager::setDebugEnabled,
                        "command.tcdex.debug.enabled", "command.tcdex.debug.disabled"))
                .then(toggle("element", TcdexDebug::setElementalEnabled,
                        "command.tcdex.debug.element.enabled", "command.tcdex.debug.element.disabled"))
                .then(toggle("reaction", TcdexDebug::setReactionDebugEnabled,
                        "command.tcdex.debug.reaction.enabled", "command.tcdex.debug.reaction.disabled"))
                // 兼容旧写法 /tcdex debug on|off（等价于 light）
                .then(Commands.literal("on").executes(ctx -> applyToggle(ctx,
                        LightLevelManager::setDebugEnabled, true, "command.tcdex.debug.enabled")))
                .then(Commands.literal("off").executes(ctx -> applyToggle(ctx,
                        LightLevelManager::setDebugEnabled, false, "command.tcdex.debug.disabled")));
    }

    /** 构造 {@code <name> on|off} 子树 */
    private static LiteralArgumentBuilder<CommandSourceStack> toggle(String name, BooleanSetter setter,
                                                                    String onKey, String offKey) {
        return Commands.literal(name)
                .then(Commands.literal("on").executes(ctx -> applyToggle(ctx, setter, true, onKey)))
                .then(Commands.literal("off").executes(ctx -> applyToggle(ctx, setter, false, offKey)));
    }

    private static int applyToggle(CommandContext<CommandSourceStack> ctx, BooleanSetter setter,
                                   boolean value, String messageKey) {
        setter.set(value);
        ctx.getSource().sendSuccess(() -> Component.translatable(messageKey), true);
        return 1;
    }

    /** 开关设置函数 */
    @FunctionalInterface
    private interface BooleanSetter {
        void set(boolean value);
    }

    // ===== 连携 =====

    private static LiteralArgumentBuilder<CommandSourceStack> chain() {
        return Commands.literal("chain")
                // 查看：所有人
                .then(Commands.literal("show").executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    IPlayerChainData data = chainData(player);
                    if (data == null) {
                        ctx.getSource().sendFailure(Component.literal("[连携] 玩家连携数据不存在"));
                        return 0;
                    }
                    long now = player.level().getGameTime();
                    player.sendSystemMessage(Component.literal("[连携] 主链:"));
                    for (ChainEntry entry : data.getMainChain()) {
                        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                                "  %s | 贡献 %.1f | 剩余 %d tick",
                                entry.element().getId(), entry.contribution(),
                                Math.max(0, ChainManager.CHAIN_LIFETIME_TICKS - (now - entry.lastUsedTime())))));
                    }
                    var momentum = ChainManager.getMomentum(data, now);
                    player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                            "元素数: %d | 档位: %d | 阶段: %s ×%.2f | 溢出: %.1f%s | 冷却: %d | 增益: %d",
                            data.getDistinctElementCount(),
                            ChainManager.chainTier(data.getDistinctElementCount()),
                            momentum.phase(), momentum.multiplier(),
                            data.getGroupOverflow(),
                            data.getGroupOverflow() >= ChainManager.OVERFLOW_FULL_THRESHOLD ? "（满槽·升格就绪）" : "",
                            data.getDetonateCooldown(), data.getChainBuffTicks())));
                    return 1;
                }))
                // 主动触发/调试：OP
                .then(Commands.literal("detonate").requires(op()).executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    if (ChainManager.tryDetonate(player)) {
                        ctx.getSource().sendSuccess(() -> Component.literal("[连携] 引爆成功"), true);
                        return 1;
                    }
                    ctx.getSource().sendFailure(Component.literal("[连携] 当前没有可引爆的连携链，或正在冷却"));
                    return 0;
                }))
                .then(Commands.literal("finisher").requires(op()).executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    LivingEntity target = PlayerTargeting.lookingAtLiving(player, TARGET_REACH);
                    if (target == null) {
                        ctx.getSource().sendFailure(Component.literal("[连携] 准星前方没有可终结的目标"));
                        return 0;
                    }
                    if (ChainManager.tryFinisher(player, target)) {
                        ctx.getSource().sendSuccess(() -> Component.literal("[连携] 命定终结技发动成功"), true);
                        return 1;
                    }
                    ctx.getSource().sendFailure(Component.literal("[连携] 终结失败：目标未破绽、无连携链或正在冷却"));
                    return 0;
                }))
                .then(Commands.literal("clear").requires(op()).executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    IPlayerChainData data = chainData(player);
                    if (data != null) {
                        data.clearAll();
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("[连携] 已清空"), true);
                    return 1;
                }))
                .then(Commands.literal("age").requires(op())
                        .then(Commands.argument("ticks",
                                        IntegerArgumentType.integer(0, ChainManager.CHAIN_LIFETIME_TICKS))
                                .executes(ctx -> {
                                    Player player = ctx.getSource().getPlayerOrException();
                                    IPlayerChainData data = chainData(player);
                                    if (data == null || data.getMainChain().isEmpty()) {
                                        ctx.getSource().sendFailure(Component.literal("[连携] 主链为空"));
                                        return 0;
                                    }
                                    long back = IntegerArgumentType.getInteger(ctx, "ticks");
                                    long now = player.level().getGameTime();
                                    for (ChainEntry entry : List.copyOf(data.getMainChain())) {
                                        data.addElement(entry.element(), now - back, 0.0f);
                                    }
                                    var momentum = ChainManager.getMomentum(data, now);
                                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                                            "[连携] 链龄快进 %d tick | 阶段: %s | 时机倍率: ×%.2f",
                                            back, momentum.phase(), momentum.multiplier())), true);
                                    return 1;
                                })))
                .then(Commands.literal("overflow").requires(op())
                        .then(Commands.argument("value", IntegerArgumentType.integer(0,
                                        (int) ChainManager.GROUP_OVERFLOW_CAP))
                                .executes(ctx -> {
                                    Player player = ctx.getSource().getPlayerOrException();
                                    IPlayerChainData data = chainData(player);
                                    if (data == null) {
                                        ctx.getSource().sendFailure(Component.literal("[连携] 玩家连携数据不存在"));
                                        return 0;
                                    }
                                    int value = IntegerArgumentType.getInteger(ctx, "value");
                                    data.setGroupOverflow(value);
                                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                                            "[连携] 群体溢出设为 %.1f%s", (float) value,
                                            value >= ChainManager.OVERFLOW_FULL_THRESHOLD
                                                    ? "（满槽·升格就绪）" : "")), true);
                                    return 1;
                                })));
    }

    // ===== 元素亲和 =====

    private static LiteralArgumentBuilder<CommandSourceStack> affinity() {
        return Commands.literal("affinity")
                .then(Commands.literal("show").executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    IElementAffinity affinity = PlayerAffinityCapability.get(player).orElse(null);
                    if (affinity == null) {
                        ctx.getSource().sendFailure(Component.literal("[亲和] 玩家亲和数据不存在"));
                        return 0;
                    }
                    player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                            "[亲和] 主: %s | 辅助: %s",
                            affinity.getPrimary() != null ? affinity.getPrimary().getId() : "无",
                            affinity.getSecondary())));
                    var resonances = AffinityResonanceManager.getActive(player);
                    player.sendSystemMessage(Component.literal("[共鸣] " + (resonances.isEmpty() ? "无"
                            : String.join("、", resonances.stream()
                            .map(AffinityResonanceManager.ActiveResonance::name).toList()))));
                    return 1;
                }))
                .then(Commands.literal("primary").requires(op())
                        .then(Commands.argument("element", StringArgumentType.word())
                                .suggests(affinityElements())
                                .executes(ctx -> {
                                    Player player = ctx.getSource().getPlayerOrException();
                                    Element element = affinityElement(ctx, "element");
                                    if (element == null) {
                                        ctx.getSource().sendFailure(Component.literal("[亲和] 元素无效"));
                                        return 0;
                                    }
                                    PlayerAffinityCapability.get(player).ifPresent(a -> a.setPrimary(element));
                                    AffinityResonanceManager.playActivationEffect(player);
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "[亲和] 主亲和已设为 " + element.getId()), true);
                                    return 1;
                                })))
                .then(Commands.literal("secondary").requires(op())
                        .then(Commands.argument("element1", StringArgumentType.word())
                                .suggests(affinityElements())
                                .then(Commands.argument("element2", StringArgumentType.word())
                                        .suggests(affinityElements())
                                        .executes(ctx -> {
                                            Player player = ctx.getSource().getPlayerOrException();
                                            Element e1 = affinityElement(ctx, "element1");
                                            Element e2 = affinityElement(ctx, "element2");
                                            if (e1 == null || e2 == null) {
                                                ctx.getSource().sendFailure(Component.literal("[亲和] 元素无效"));
                                                return 0;
                                            }
                                            List<Element> secondary = List.of(e1, e2);
                                            PlayerAffinityCapability.get(player)
                                                    .ifPresent(a -> a.setSecondary(secondary));
                                            AffinityResonanceManager.playActivationEffect(player);
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.literal("[亲和] 辅助亲和已设置"), true);
                                            return 1;
                                        }))));
    }

    // ===== 元素精通树 =====

    private static LiteralArgumentBuilder<CommandSourceStack> mastery() {
        return Commands.literal("mastery")
                .then(Commands.literal("show")
                        .then(Commands.argument("element", StringArgumentType.word())
                                .suggests(affinityElements())
                                .executes(ctx -> {
                                    Player player = ctx.getSource().getPlayerOrException();
                                    Element element = affinityElement(ctx, "element");
                                    if (element == null) {
                                        ctx.getSource().sendFailure(Component.literal("[精通] 元素无效"));
                                        return 0;
                                    }
                                    float xp = ElementMasteryManager.getXp(player, element);
                                    List<String> unlocked = ElementMasteryManager.getUnlocked(player, element);
                                    List<ElementMasteryNode> tree = ElementMasteryTreeRegistry.getTree(element);
                                    player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                                            "[精通] %s | 可用经验: %.0f | 已解锁: %d/%d",
                                            element.getId(), xp, unlocked.size(), tree.size())));
                                    for (ElementMasteryNode node : tree) {
                                        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                                                " %s [%s L%d] %s: %s (需 %.0f 经验)",
                                                unlocked.contains(node.id()) ? "✔" : "✘",
                                                node.branch(), node.tier(), node.name(),
                                                node.description(), node.xpCost())));
                                    }
                                    return 1;
                                })))
                // 解锁：消耗自身经验，所有人可用
                .then(Commands.literal("unlock")
                        .then(Commands.argument("element", StringArgumentType.word())
                                .suggests(affinityElements())
                                .then(Commands.argument("node", StringArgumentType.word())
                                        .suggests(masteryNodes())
                                        .executes(ctx -> {
                                            Player player = ctx.getSource().getPlayerOrException();
                                            Element element = affinityElement(ctx, "element");
                                            String nodeId = StringArgumentType.getString(ctx, "node");
                                            if (element == null) {
                                                ctx.getSource().sendFailure(Component.literal("[精通] 元素无效"));
                                                return 0;
                                            }
                                            if (!ElementMasteryManager.unlockNode(player, element, nodeId)) {
                                                ctx.getSource().sendFailure(Component.literal(
                                                        "[精通] 无法解锁（经验不足、已解锁或节点不存在）"));
                                                return 0;
                                            }
                                            ElementMasteryManager.playUnlockEffect(player, element);
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.literal("[精通] 已解锁 " + nodeId), true);
                                            return 1;
                                        }))))
                // 加经验：作弊向，OP 限定
                .then(Commands.literal("addxp").requires(op())
                        .then(Commands.argument("element", StringArgumentType.word())
                                .suggests(affinityElements())
                                .then(Commands.argument("amount", FloatArgumentType.floatArg(0))
                                        .executes(ctx -> {
                                            Player player = ctx.getSource().getPlayerOrException();
                                            Element element = affinityElement(ctx, "element");
                                            if (element == null) {
                                                ctx.getSource().sendFailure(Component.literal("[精通] 元素无效"));
                                                return 0;
                                            }
                                            float amount = FloatArgumentType.getFloat(ctx, "amount");
                                            ElementMasteryManager.addXp(player, element, amount);
                                            ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                                                    Locale.ROOT, "[精通] %s +%.0f 经验",
                                                    element.getId(), amount)), true);
                                            return 1;
                                        }))));
    }

    // ===== 工具 =====

    /** OP 权限判定 */
    private static java.util.function.Predicate<CommandSourceStack> op() {
        return source -> source.hasPermission(LEVEL_OP);
    }

    @Nullable
    private static IPlayerChainData chainData(Player player) {
        return PlayerChainCapability.get(player).orElse(null);
    }

    /** 解析参数中的元素，排除动能伪元素 */
    @Nullable
    private static Element affinityElement(CommandContext<CommandSourceStack> ctx, String argument) {
        Element element = ElementManager.parseElement(StringArgumentType.getString(ctx, argument));
        return element == null || Elements.KINETIC.equals(element) ? null : element;
    }

    /** 建议：可通过元素充能获得的元素 */
    private static SuggestionProvider<CommandSourceStack> chargeableElements() {
        return (ctx, builder) -> {
            for (Element type : ElementRegistry.allElements()) {
                if (ElementManager.canBeCharged(type)) {
                    builder.suggest(type.getId());
                }
            }
            return builder.buildFuture();
        };
    }

    /** 建议：可作为亲和/精通对象的元素（排除动能） */
    private static SuggestionProvider<CommandSourceStack> affinityElements() {
        return (ctx, builder) -> {
            for (Element type : ElementRegistry.allElements()) {
                if (!Elements.KINETIC.equals(type)) {
                    builder.suggest(type.getId());
                }
            }
            return builder.buildFuture();
        };
    }

    /** 建议：当前 element 参数对应精通树中尚未解锁的节点 id */
    private static SuggestionProvider<CommandSourceStack> masteryNodes() {
        return (ctx, builder) -> {
            Element element = ElementManager.parseElement(StringArgumentType.getString(ctx, "element"));
            if (element != null) {
                List<String> unlocked = List.of();
                try {
                    unlocked = ElementMasteryManager.getUnlocked(ctx.getSource().getPlayerOrException(), element);
                } catch (CommandSyntaxException ignored) {
                    // 非玩家来源：给出全部节点
                }
                for (ElementMasteryNode node : ElementMasteryTreeRegistry.getTree(element)) {
                    if (!unlocked.contains(node.id())) {
                        builder.suggest(node.id());
                    }
                }
            }
            return builder.buildFuture();
        };
    }
}
