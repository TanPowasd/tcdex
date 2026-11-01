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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import org.tp.tcdex.api.chain.ChainModePreference;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.debug.TcdexDebug;
import org.tp.tcdex.core.util.PlayerTargeting;
import org.tp.tcdex.domain.chain.BreakFinisherRegistry;
import org.tp.tcdex.domain.chain.ChainJsonLoader;
import org.tp.tcdex.domain.chain.ChainModeResolver;
import org.tp.tcdex.domain.chain.ChainService;
import org.tp.tcdex.domain.chain.SignatureChordRegistry;
import org.tp.tcdex.domain.light.EquipmentLightEvaluator;
import org.tp.tcdex.domain.light.WorldLightField;
import org.tp.tcdex.domain.progression.AffinityService;
import org.tp.tcdex.domain.progression.ElementMasteryNode;
import org.tp.tcdex.domain.progression.ElementMasteryTreeRegistry;
import org.tp.tcdex.domain.progression.ElementMasteryTreeService;
import org.tp.tcdex.domain.progression.PersonalAffinityResonance;
import org.tp.tcdex.state.entity.ElementStatus;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import org.tp.tcdex.state.world.CoopEnsembleSession;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * {@code /tcdex} 指令树注册与权限分层（查询/自身解锁 0 级可用，状态修改与调试 2 级 OP 限定）。
 */
public final class TcdexCommands {

    private static final int LEVEL_OP = 2;
    private static final float TARGET_REACH = 64.0f;

    private TcdexCommands() {
    }

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("tcdex")
                .then(getLight())
                .then(elementInfo())
                .then(chain())
                .then(affinity())
                .then(mastery())
                .then(setLight())
                .then(setLookLight())
                .then(setElement())
                .then(debug()));
    }

    // ===== 查询（所有人可用） =====

    private static LiteralArgumentBuilder<CommandSourceStack> getLight() {
        return Commands.literal("getlight").executes(ctx -> {
            Player player = ctx.getSource().getPlayerOrException();
            ItemStack mainHand = player.getMainHandItem();
            player.sendSystemMessage(Component.literal(
                    "[光等查询] 主手物品光等: " + EquipmentLightEvaluator.getItemLightLevel(mainHand)));
            player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                    "护甲光等: %d | 武器光等: %d | 攻击光等: %d",
                    EquipmentLightEvaluator.getPlayerArmorLightLevel(player),
                    EquipmentLightEvaluator.getPlayerWeaponLightLevel(player),
                    EquipmentLightEvaluator.getPlayerAttackLightLevel(player))));

            LivingEntity target = PlayerTargeting.lookingAtLiving(player, TARGET_REACH);
            if (target != null) {
                player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                        "目标生物: %s | 光等: %d",
                        target.getDisplayName().getString(),
                        WorldLightField.getMonsterLightLevel(target))));
            }
            return 1;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> elementInfo() {
        return Commands.literal("element").executes(ctx -> {
            Player player = ctx.getSource().getPlayerOrException();
            LivingEntity target = PlayerTargeting.lookingAtLiving(player, TARGET_REACH);
            if (target == null) {
                ctx.getSource().sendFailure(Component.translatable("command.tcdex.setlooklight.no_target"));
                return 0;
            }
            EntityElementalComponent data = ElementalEntityAccess.of(target);
            Element shield = data.shieldElement();
            float shieldAmount = data.shieldAmount();
            if (shield != null && shieldAmount > 0.0f) {
                player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                        "[元素] %s | 护盾: %s (%.1f / %.1f)",
                        target.getDisplayName().getString(), shield.id(), shieldAmount,
                        target.getMaxHealth() * 0.5f)));
            } else {
                player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                        "[元素] %s | 无护盾", target.getDisplayName().getString())));
            }
            Map<Element, ElementStatus> states = data.statesView();
            if (states.isEmpty()) {
                player.sendSystemMessage(Component.literal("  元素状态: 无"));
            } else {
                player.sendSystemMessage(Component.literal("  元素状态:"));
                for (Map.Entry<Element, ElementStatus> entry : states.entrySet()) {
                    player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                            "    %s: 层数 %.0f | 附着 %.2f | 剩余 %d tick",
                            entry.getKey().id(), entry.getValue().stacks(),
                            entry.getValue().aura(), entry.getValue().duration())));
                }
            }
            return 1;
        });
    }

    // ===== 管理（OP 限定） =====

    private static LiteralArgumentBuilder<CommandSourceStack> setLight() {
        return Commands.literal("setlight").requires(op())
                .then(Commands.argument("value", IntegerArgumentType.integer(1, 10000))
                        .executes(ctx -> {
                            Player player = ctx.getSource().getPlayerOrException();
                            ItemStack stack = player.getMainHandItem();
                            if (!EquipmentLightEvaluator.isInitializedToolOrArmor(stack)) {
                                ctx.getSource().sendFailure(Component.translatable("command.tcdex.setlight.not_tool"));
                                return 0;
                            }
                            int value = IntegerArgumentType.getInteger(ctx, "value");
                            EquipmentLightEvaluator.setItemLightLevel(stack, value);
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
                            if (target instanceof Player) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setlooklight.not_living"));
                                return 0;
                            }
                            int value = IntegerArgumentType.getInteger(ctx, "value");
                            WorldLightField.setMonsterLightLevel(target, value);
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
                            Element element = parseElement(id);
                            if (element == null) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setelement.invalid", id));
                                return 0;
                            }
                            if (!element.chargeable() || element.isPseudo()) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setelement.excluded", id));
                                return 0;
                            }
                            ItemStack stack = player.getMainHandItem();
                            if (!ToolBridge.isActive() || !ToolBridge.get().isModifiableTool(stack)) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setlight.not_tool"));
                                return 0;
                            }
                            ToolBridge bridge = ToolBridge.get();
                            if (!bridge.hasModifier(stack, "elemental")) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("command.tcdex.setelement.no_modifier"));
                                return 0;
                            }
                            bridge.setWeaponElement(stack, element);
                            ctx.getSource().sendSuccess(() -> Component.translatable(
                                    "command.tcdex.setelement.success", element.id()), true);
                            return 1;
                        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> debug() {
        return Commands.literal("debug").requires(op())
                .then(toggle("light", TcdexDebug::setLightDebugOverride,
                        "command.tcdex.debug.enabled", "command.tcdex.debug.disabled"))
                .then(toggle("element", TcdexDebug::setElementalEnabled,
                        "command.tcdex.debug.element.enabled", "command.tcdex.debug.element.disabled"))
                .then(toggle("reaction", TcdexDebug::setReactionDebugEnabled,
                        "command.tcdex.debug.reaction.enabled", "command.tcdex.debug.reaction.disabled"))
                .then(Commands.literal("on").executes(ctx -> applyToggle(ctx,
                        TcdexDebug::setLightDebugOverride, true, "command.tcdex.debug.enabled")))
                .then(Commands.literal("off").executes(ctx -> applyToggle(ctx,
                        TcdexDebug::setLightDebugOverride, false, "command.tcdex.debug.disabled")));
    }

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

    @FunctionalInterface
    private interface BooleanSetter {
        void set(boolean value);
    }

    // ===== 连携交响子树（show / mode 所有人可用；push / trigger / clear / reload 仅 OP） =====

    private static LiteralArgumentBuilder<CommandSourceStack> chain() {
        return Commands.literal("chain")
                .then(Commands.literal("show").executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
                    if (profile == null) {
                        ctx.getSource().sendFailure(Component.literal("[连携] 玩家连携数据不存在"));
                        return 0;
                    }
                    long now = player.level().getGameTime();
                    CoopEnsembleSession coop = player.level() instanceof ServerLevel sl
                            ? ChainModeResolver.peekActiveSession(sl, player, profile, now)
                            : null;
                    List<ChainNote> notes = coop != null ? coop.notes() : profile.soloNotes();
                    float concerto = coop != null ? coop.teamConcerto() : profile.soloConcerto();
                    int cadenzaRemain = coop != null
                            ? coop.cadenzaRemainingTicks(now)
                            : profile.soloCadenzaRemainingTicks(now);

                    player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                            "[原命连携] 偏好: %s | 当前引擎: %s | 音符槽: %d/4 | 协奏值: %.0f%% | 华彩窗: %dt | 冷却: %dt",
                            profile.chainModePreference().id(),
                            coop != null ? ("多人战团合奏 ×" + coop.participantCount()) : "单人独奏",
                            notes.size(), concerto, cadenzaRemain, profile.chainCooldown())));
                    for (int i = 0; i < notes.size(); i++) {
                        ChainNote note = notes.get(i);
                        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                                "  槽 %d: %s [%s%s]%s",
                                i + 1,
                                note.element().id(),
                                note.source().name(),
                                note.contributorTag().isEmpty() ? "" : (" @" + note.contributorTag()),
                                note.isHighlighted() ? " ★" : "")));
                    }
                    ChordDescriptor preview = ChainService.peekCurrentChord(player);
                    if (preview != null) {
                        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                                "  和弦形态: %s (异色 D=%d, 总倍率 ×%.2f%s)",
                                preview.archetype().id(),
                                preview.distinctElements().size(),
                                preview.totalMultiplier(),
                                preview.alternatingDuet() ? ", 双色回旋加成" : "")));
                    }
                    if (profile.finaleTicks() > 0 && profile.finaleArchetype() != null) {
                        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                                "  连携余韵: %s | 领奏=%s 收尾=%s | 剩余 %dt",
                                profile.finaleArchetype().id(),
                                profile.finaleLeadElement() != null ? profile.finaleLeadElement().id() : "-",
                                profile.finaleCodaElement() != null ? profile.finaleCodaElement().id() : "-",
                                profile.finaleTicks())));
                    }
                    return 1;
                }))
                .then(Commands.literal("mode")
                        .then(Commands.argument("preference", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (ChainModePreference pref : ChainModePreference.values()) {
                                        builder.suggest(pref.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    Player player = ctx.getSource().getPlayerOrException();
                                    String raw = StringArgumentType.getString(ctx, "preference");
                                    String norm = raw.trim().toLowerCase(Locale.ROOT);
                                    if (!norm.equals("auto") && !norm.equals("solo") && !norm.equals("coop")
                                            && !norm.equals("solo_only") && !norm.equals("coop_only")) {
                                        ctx.getSource().sendFailure(
                                                Component.translatable("command.tcdex.chain.mode.invalid", raw));
                                        return 0;
                                    }
                                    ChainModePreference pref = ChainModePreference.fromId(norm);
                                    ChainService.setModePreference(player, pref);
                                    ctx.getSource().sendSuccess(() -> Component.translatable(
                                            "command.tcdex.chain.mode.set", pref.id()), false);
                                    return 1;
                                })))
                .then(Commands.literal("push").requires(op())
                        .then(Commands.argument("element", StringArgumentType.word())
                                .suggests(affinityElements())
                                .executes(ctx -> {
                                    Player player = ctx.getSource().getPlayerOrException();
                                    Element element = affinityElement(ctx, "element");
                                    if (element == null || element.isPseudo()) {
                                        ctx.getSource().sendFailure(Component.literal("[连携] 元素无效或不可作为音符"));
                                        return 0;
                                    }
                                    ChainService.forcePushNote(player, element);
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "[连携] 已推入音符: " + element.id()), true);
                                    return 1;
                                })))
                .then(Commands.literal("trigger").requires(op()).executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    LivingEntity target = PlayerTargeting.lookingAtLiving(player, 16.0f);
                    int aimedId = target != null ? target.getId() : -1;
                    if (ChainService.handleSmartAction(player, aimedId)) {
                        ctx.getSource().sendSuccess(() -> Component.literal("[连携] 智能连携动作触发成功"), true);
                        return 1;
                    }
                    ctx.getSource().sendFailure(Component.literal("[连携] 当前不满足奏鸣、支援或破绽终结条件，或正在冷却"));
                    return 0;
                }))
                .then(Commands.literal("clear").requires(op()).executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
                    if (profile != null) {
                        profile.clearAllChains();
                        if (player.level() instanceof ServerLevel sl) {
                            ChainService.syncPlayerChainState(player, profile, sl.getGameTime());
                        }
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("[连携] 谱面、冷却与余韵已清空"), true);
                    return 1;
                }))
                .then(Commands.literal("reload").requires(op()).executes(ctx -> {
                    SignatureChordRegistry.reloadDefaults();
                    BreakFinisherRegistry.reloadDefaults();
                    ChainJsonLoader.loadAll();
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "[连携] 已重载内置签名曲目、破绽终结技与 config/tcdex-chain JSON"), true);
                    return 1;
                }));
    }

    // ===== 元素亲和子树 =====

    private static LiteralArgumentBuilder<CommandSourceStack> affinity() {
        return Commands.literal("affinity")
                .then(Commands.literal("show").executes(ctx -> {
                    Player player = ctx.getSource().getPlayerOrException();
                    if (PlayerCombatCapability.getOrNull(player) == null) {
                        ctx.getSource().sendFailure(Component.literal("[亲和] 玩家亲和数据不存在"));
                        return 0;
                    }
                    Element primary = AffinityService.getPrimary(player);
                    List<Element> secondaries = AffinityService.getSecondaries(player);
                    player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                            "[亲和] 主: %s | 辅助: %s",
                            primary != null ? primary.id() : "无",
                            secondaries)));
                    List<String> resonanceNames = PersonalAffinityResonance.getActiveNames(player);
                    player.sendSystemMessage(Component.literal("[共鸣] " + (resonanceNames.isEmpty() ? "无"
                            : String.join("、", resonanceNames))));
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
                                    AffinityService.setPrimary(player, element);
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "[亲和] 主亲和已设为 " + element.id()), true);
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
                                            AffinityService.setSecondaries(player, List.of(e1, e2));
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.literal("[亲和] 辅助亲和已设置"), true);
                                            return 1;
                                        }))));
    }

    // ===== 元素精通树子树 =====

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
                                    float xp = ElementMasteryTreeService.getXp(player, element);
                                    Set<String> unlocked = ElementMasteryTreeService.getUnlockedNodes(player, element);
                                    List<ElementMasteryNode> tree = ElementMasteryTreeRegistry.getTree(element);
                                    player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                                            "[精通] %s | 可用经验: %.0f | 已解锁: %d/%d",
                                            element.id(), xp, unlocked.size(), tree.size())));
                                    for (ElementMasteryNode node : tree) {
                                        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                                                " %s [%s L%d] %s: %s (需 %.0f 经验)",
                                                unlocked.contains(node.id()) ? "✔" : "✘",
                                                node.branch(), node.tier(), node.name(),
                                                node.description(), node.xpCost())));
                                    }
                                    return 1;
                                })))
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
                                            if (!ElementMasteryTreeService.unlockNode(player, element, nodeId)) {
                                                ctx.getSource().sendFailure(Component.literal(
                                                        "[精通] 无法解锁（经验不足、已解锁或节点不存在）"));
                                                return 0;
                                            }
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.literal("[精通] 已解锁 " + nodeId), true);
                                            return 1;
                                        }))))
                .then(Commands.literal("addxp").requires(op())
                        .then(Commands.argument("element", StringArgumentType.word())
                                .suggests(affinityElements())
                                .then(Commands.argument("amount", FloatArgumentType.floatArg(0.0f))
                                        .executes(ctx -> {
                                            Player player = ctx.getSource().getPlayerOrException();
                                            Element element = affinityElement(ctx, "element");
                                            if (element == null) {
                                                ctx.getSource().sendFailure(Component.literal("[精通] 元素无效"));
                                                return 0;
                                            }
                                            float amount = FloatArgumentType.getFloat(ctx, "amount");
                                            ElementMasteryTreeService.addXp(player, element, amount);
                                            ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                                                    Locale.ROOT, "[精通] %s +%.0f 经验",
                                                    element.id(), amount)), true);
                                            return 1;
                                        }))));
    }

    // ===== 工具方法 =====

    private static Predicate<CommandSourceStack> op() {
        return source -> source.hasPermission(LEVEL_OP);
    }

    @Nullable
    private static Element parseElement(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return ElementRegistry.getElement(raw.trim().toLowerCase(Locale.ROOT));
    }

    @Nullable
    private static Element affinityElement(CommandContext<CommandSourceStack> ctx, String argument) {
        Element element = parseElement(StringArgumentType.getString(ctx, argument));
        return element == null || Elements.KINETIC.equals(element) ? null : element;
    }

    private static SuggestionProvider<CommandSourceStack> chargeableElements() {
        return (ctx, builder) -> {
            for (Element type : ElementRegistry.allElements()) {
                if (type.chargeable() && !type.isPseudo()) {
                    builder.suggest(type.id());
                }
            }
            return builder.buildFuture();
        };
    }

    private static SuggestionProvider<CommandSourceStack> affinityElements() {
        return (ctx, builder) -> {
            for (Element type : ElementRegistry.allElements()) {
                if (!Elements.KINETIC.equals(type)) {
                    builder.suggest(type.id());
                }
            }
            return builder.buildFuture();
        };
    }

    private static SuggestionProvider<CommandSourceStack> masteryNodes() {
        return (ctx, builder) -> {
            Element element = parseElement(StringArgumentType.getString(ctx, "element"));
            if (element != null) {
                Set<String> unlocked = Set.of();
                try {
                    unlocked = ElementMasteryTreeService.getUnlockedNodes(
                            ctx.getSource().getPlayerOrException(), element);
                } catch (CommandSyntaxException ignored) {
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
