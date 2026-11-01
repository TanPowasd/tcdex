package org.tp.tcdex.integration.tinkers.modifier.hook;

import org.tp.tcdex.core.TcdexConstants;
import slimeknights.tconstruct.library.modifiers.ModifierHooks;
import slimeknights.tconstruct.library.module.ModuleHook;

/**
 * TCDEX 全部 10 个自定义 Tinkers {@link ModuleHook} 注册中心（保留与原版 100% 相同的 ResourceLocation ID）。
 */
public final class TcdexHooks {

    public static final ModuleHook<KillingHook> KILLING_HOOK = ModifierHooks.register(
            TcdexConstants.id("killing_hook"),
            KillingHook.class,
            KillingHook.AllMerger::new,
            new KillingHook() {}
    );

    public static final ModuleHook<ElementalAttackModifierHook> ELEMENTAL_ATTACK = ModifierHooks.register(
            TcdexConstants.id("elemental_attack"),
            ElementalAttackModifierHook.class,
            ElementalAttackModifierHook.AllMerger::new,
            new ElementalAttackModifierHook() {}
    );

    public static final ModuleHook<KineticAttackModifierHook> KINETIC_ATTACK = ModifierHooks.register(
            TcdexConstants.id("kinetic_attack"),
            KineticAttackModifierHook.class,
            KineticAttackModifierHook.AllMerger::new,
            new KineticAttackModifierHook() {}
    );

    public static final ModuleHook<ShieldBreakHook> SHIELD_BREAK = ModifierHooks.register(
            TcdexConstants.id("shield_break"),
            ShieldBreakHook.class,
            ShieldBreakHook.AllMerger::new,
            new ShieldBreakHook() {}
    );

    public static final ModuleHook<PlayerShieldHook> PLAYER_SHIELD = ModifierHooks.register(
            TcdexConstants.id("player_shield"),
            PlayerShieldHook.class,
            PlayerShieldHook.AllMerger::new,
            new PlayerShieldHook() {}
    );

    public static final ModuleHook<PlayerShieldBreakHook> PLAYER_SHIELD_BREAK = ModifierHooks.register(
            TcdexConstants.id("player_shield_break"),
            PlayerShieldBreakHook.class,
            PlayerShieldBreakHook.AllMerger::new,
            new PlayerShieldBreakHook() {}
    );

    public static final ModuleHook<ElementalStateApplyHook> ELEMENTAL_STATE_APPLY = ModifierHooks.register(
            TcdexConstants.id("elemental_state_apply"),
            ElementalStateApplyHook.class,
            ElementalStateApplyHook.AllMerger::new,
            new ElementalStateApplyHook() {}
    );

    public static final ModuleHook<ElementalKeywordHook> ELEMENTAL_KEYWORD = ModifierHooks.register(
            TcdexConstants.id("elemental_keyword"),
            ElementalKeywordHook.class,
            ElementalKeywordHook.AllMerger::new,
            new ElementalKeywordHook() {}
    );

    public static final ModuleHook<ReactionModifierHook> REACTION = ModifierHooks.register(
            TcdexConstants.id("reaction"),
            ReactionModifierHook.class,
            ReactionModifierHook.AllMerger::new,
            new ReactionModifierHook() {}
    );

    public static final ModuleHook<ChainModifierHook> CHAIN = ModifierHooks.register(
            TcdexConstants.id("chain"),
            ChainModifierHook.class,
            ChainModifierHook.AllMerger::new,
            new ChainModifierHook() {}
    );

    private TcdexHooks() {
    }

    /** 触发类静态初始化，完成全部 10 个自定义 Hook 注册 */
    public static void init() {
    }
}
