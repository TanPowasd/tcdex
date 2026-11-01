package org.tp.tcdex.integration.tinkers.modifier.special;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import slimeknights.mantle.client.TooltipKey;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.modifiers.hook.interaction.GeneralInteractionModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.interaction.InteractionSource;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.tools.stats.ToolType;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * 万般皆允，百无禁忌 (all_permitted)：【虚】万物皆虚蓄力偷取 → 【允】万事皆允等比消耗真伤爆发 → 罪业赎罪循环。
 */
public class AllPermittedModifier extends TcdexBaseModifier {

    public static final ToolType[] CAN_BE_USE_ON_TYPES = {ToolType.MELEE};

    public static final float FORBIDDEN_MAX = 100.0f;
    public static final float FORBIDDEN_PER_HIT = 4.0f;
    public static final float FORBIDDEN_PER_KILL = 10.0f;

    public static final int STEAL_MAX_STACKS = 5;
    public static final int STEAL_DURATION = 100;
    public static final float STEAL_ARMOR_PERCENT = 0.02f;
    public static final float STEAL_ATTACK_PERCENT = 0.02f;

    public static final float TRANSFER_BASE = 0.0002f;
    public static final double TRANSFER_EXP = 0.75;
    public static final float MAX_TRANSFER_RATE = 0.0f;

    public static final int CONSUME_MAX_STEP = 4;
    public static final float STARVATION_PENALTY = 0.5f;

    public static final int COMBO_MAX = 10;
    public static final float COMBO_BONUS = 0.15f;

    public static final int SIN_DURATION = 100;
    public static final int SIN_DURATION_OVERLOAD = 200;
    public static final float SIN_PENALTY_NORMAL = 0.7f;
    public static final float SIN_PENALTY_OVERLOAD = 0.5f;
    public static final int ATONE_REQUIRED = 5;

    public static final float OVERLOAD_RADIUS = 4.0f;
    public static final float OVERLOAD_MULTIPLIER = 1.5f;

    public static final int SWITCH_COOLDOWN = 60;

    public static final ResourceLocation FORBIDDEN = TcdexConstants.id("ap_forbidden");
    public static final ResourceLocation MODE = TcdexConstants.id("ap_mode");
    private static final ResourceLocation SWITCH_CD = TcdexConstants.id("ap_switch_cd");
    private static final ResourceLocation STEAL_STACKS = TcdexConstants.id("ap_steal_stacks");
    private static final ResourceLocation STEAL_TIMER = TcdexConstants.id("ap_steal_timer");
    private static final ResourceLocation STEAL_TARGET_ARMOR = TcdexConstants.id("ap_steal_target_armor");
    private static final ResourceLocation STEAL_TARGET_ID = TcdexConstants.id("ap_steal_target_id");
    private static final ResourceLocation STEAL_QUALITY = TcdexConstants.id("ap_steal_quality");
    private static final ResourceLocation CONSUME_STEP = TcdexConstants.id("ap_consume_step");
    public static final ResourceLocation COMBO = TcdexConstants.id("ap_combo");
    private static final ResourceLocation COMBO_TARGET_ID = TcdexConstants.id("ap_combo_target_id");
    public static final ResourceLocation SIN_TIMER = TcdexConstants.id("ap_sin_timer");
    private static final ResourceLocation SIN_PENALTY = TcdexConstants.id("ap_sin_penalty");
    private static final ResourceLocation ATONE_COUNT = TcdexConstants.id("ap_atone_count");

    public static final String MODE_XU = "xu";
    public static final String MODE_YUN = "yun";

    private static final UUID TARGET_ARMOR_UUID = UUID.fromString("1f6a3c9d-4b7e-4a52-8c1f-3e9d2b6a5c10");
    private static final UUID SELF_ARMOR_UUID = UUID.fromString("2f6a3c9d-4b7e-4a52-8c1f-3e9d2b6a5c11");
    private static final UUID SELF_DAMAGE_UUID = UUID.fromString("3f6a3c9d-4b7e-4a52-8c1f-3e9d2b6a5c12");

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "all_permitted"), new AllPermittedModifier());
    }

    @Override
    public int getPriority() {
        return 500;
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected float modifierMeleeDamage(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                        float baseDamage, float damage) {
        if (!canModified(tool)) {
            return damage;
        }
        if (tool.getPersistentData().getInt(SIN_TIMER) > 0) {
            damage *= getSinPenalty(tool);
        }
        if (isYun(tool)) {
            int consume = currentConsume(tool);
            if (tool.getPersistentData().getFloat(FORBIDDEN) < consume) {
                damage *= STARVATION_PENALTY;
            }
        }
        return damage;
    }

    @Override
    protected float modifierBeforeMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                           float damage, float baseKnockback, float knockback) {
        LivingEntity target = context.getLivingTarget();
        if (isYun(tool) && target != null) {
            target.invulnerableTime = 0;
        }
        return knockback;
    }

    @Override
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                         float damageDealt) {
        if (!canModified(tool)) {
            return;
        }
        LivingEntity target = context.getLivingTarget();
        LivingEntity attacker = context.getAttacker();
        if (target == null || target.isDeadOrDying()) {
            return;
        }

        if (isXu(tool)) {
            steal(tool, target);
            addForbidden(tool, FORBIDDEN_PER_HIT);
            if (attacker != null) {
                atone(tool, attacker);
                checkOverload(tool, attacker);
            }
        } else if (isYun(tool)) {
            boolean sameTarget = tool.getPersistentData().getInt(COMBO_TARGET_ID) == target.getId();
            int combo;
            if (sameTarget) {
                combo = Math.min(COMBO_MAX, tool.getPersistentData().getInt(COMBO) + 1);
            } else {
                combo = 1;
                tool.getPersistentData().putInt(CONSUME_STEP, 0);
            }
            tool.getPersistentData().putInt(COMBO, combo);
            tool.getPersistentData().putInt(COMBO_TARGET_ID, target.getId());

            int consume = currentConsume(tool);
            tool.getPersistentData().putInt(CONSUME_STEP,
                    Math.min(CONSUME_MAX_STEP, tool.getPersistentData().getInt(CONSUME_STEP) + 1));

            float forbidden = tool.getPersistentData().getFloat(FORBIDDEN);
            float realConsume = Math.min(forbidden, consume);
            addForbidden(tool, -realConsume);

            float rate = transferRate(tool);
            float trueDamage = realConsume * rate * (1.0f + combo * COMBO_BONUS);
            if (trueDamage > 0.0f && attacker != null) {
                DamageHelper.hurtAndResetIFrames(target, TcdexDamageSources.pure(attacker), trueDamage);
            }

            if (forbidden <= consume && attacker != null) {
                forceToXu(tool, attacker);
            }
        }
    }

    @Override
    protected void modifierOnKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                              LivingEntity attacker, LivingEntity target, int level) {
        if (!canModified(tool) || event.getSource().getEntity() != attacker) {
            return;
        }
        AttributeInstance targetArmor = target.getAttribute(Attributes.ARMOR);
        boolean wasStolen = targetArmor != null && targetArmor.getModifier(TARGET_ARMOR_UUID) != null;
        if (wasStolen) {
            addForbidden(tool, tool.getPersistentData().getFloat(FORBIDDEN));
        } else {
            addForbidden(tool, FORBIDDEN_PER_KILL);
        }
        checkOverload(tool, attacker);
    }

    @Override
    protected void modifierAddAttributes(IToolStackView tool, ModifierEntry modifier, EquipmentSlot slot,
                                         BiConsumer<Attribute, AttributeModifier> consumer) {
        int stacks = tool.getPersistentData().getInt(STEAL_STACKS);
        if (stacks > 0 && isXu(tool)) {
            float stolenArmor = tool.getPersistentData().getFloat(STEAL_TARGET_ARMOR) * STEAL_ARMOR_PERCENT * stacks;
            consumer.accept(Attributes.ARMOR, new AttributeModifier(
                    SELF_ARMOR_UUID, "all_permitted.steal_armor", stolenArmor, AttributeModifier.Operation.ADDITION));
            consumer.accept(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                    SELF_DAMAGE_UUID, "all_permitted.steal_damage", STEAL_ATTACK_PERCENT * stacks,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    @Override
    protected void modifierOnInventoryTick(IToolStackView tool, ModifierEntry modifier, Level world,
                                           LivingEntity holder, int itemSlot, boolean isSelected,
                                           boolean isCorrectSlot, ItemStack stack) {
        if (!canModified(tool)) {
            return;
        }

        int timer = tool.getPersistentData().getInt(STEAL_TIMER);
        if (timer > 0) {
            timer--;
            tool.getPersistentData().putInt(STEAL_TIMER, timer);
            if (timer <= 0) {
                tool.getPersistentData().putInt(STEAL_STACKS, 0);
                Entity target = world.getEntity(tool.getPersistentData().getInt(STEAL_TARGET_ID));
                if (target instanceof LivingEntity living) {
                    AttributeInstance targetArmor = living.getAttribute(Attributes.ARMOR);
                    if (targetArmor != null) {
                        targetArmor.removeModifier(TARGET_ARMOR_UUID);
                    }
                }
            }
        }

        int sin = tool.getPersistentData().getInt(SIN_TIMER);
        if (sin > 0) {
            sin--;
            tool.getPersistentData().putInt(SIN_TIMER, sin);
            if (sin <= 0) {
                tool.getPersistentData().putInt(ATONE_COUNT, 0);
                tool.getPersistentData().putFloat(SIN_PENALTY, 1.0f);
            }
        }

        if (world.isClientSide) {
            return;
        }

        int cd = tool.getPersistentData().getInt(SWITCH_CD);
        if (cd > 0) {
            tool.getPersistentData().putInt(SWITCH_CD, cd - 1);
        }
    }

    @Override
    protected InteractionResult modifierOnToolUse(IToolStackView tool, ModifierEntry modifier, Player player,
                                                  InteractionHand hand, InteractionSource source) {
        if (source == InteractionSource.RIGHT_CLICK && !tool.isBroken()) {
            if (tool.getPersistentData().getInt(SIN_TIMER) > 0) {
                return InteractionResult.PASS;
            }
            if (tool.getPersistentData().getInt(SWITCH_CD) > 0) {
                return InteractionResult.PASS;
            }
            GeneralInteractionModifierHook.startUsing(tool, modifier.getId(), player, hand);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void modifierOnFinishUsing(IToolStackView tool, ModifierEntry modifier, LivingEntity entity) {
        if (!canModified(tool)) {
            return;
        }
        if (!tool.isBroken() && entity instanceof Player player) {
            switchMode(tool, player);
        }
    }

    @Override
    protected UseAnim modifierGetUseAction(IToolStackView tool, ModifierEntry modifier) {
        return UseAnim.BLOCK;
    }

    @Override
    protected int modifierGetUseDuration(IToolStackView tool, ModifierEntry modifier) {
        return 1;
    }

    @Override
    protected void modifierAddTooltip(IToolStackView tool, ModifierEntry modifier, @Nullable Player player,
                                      List<Component> tooltip, TooltipKey tooltipKey, TooltipFlag tooltipFlag) {
        if (!canModified(tool)) {
            return;
        }
        tooltip.add(Component.literal(isYun(tool) ? "形态: §c[允] 万事皆允§r" : "形态: §d[虚] 万物皆虚§r"));
        tooltip.add(Component.literal("禁忌: §e" + (int) tool.getPersistentData().getFloat(FORBIDDEN) + "§r / 100"));

        if (isYun(tool)) {
            tooltip.add(Component.literal("本击消耗: §6" + currentConsume(tool)
                    + "§r | 连击: §6" + tool.getPersistentData().getInt(COMBO) + "§r / " + COMBO_MAX));
            tooltip.add(Component.literal("转化率: §a"
                    + String.format(Locale.ROOT, "%.2f", transferRate(tool) * 100) + "%§r / 点禁忌"));
        }

        int sin = tool.getPersistentData().getInt(SIN_TIMER);
        if (sin > 0) {
            tooltip.add(Component.literal("罪业: §c" + ((sin + 19) / 20) + " 秒§r (赎罪 "
                    + tool.getPersistentData().getInt(ATONE_COUNT) + "/" + ATONE_REQUIRED + ")"));
        }

        int cd = tool.getPersistentData().getInt(SWITCH_CD);
        if (cd > 0) {
            tooltip.add(Component.literal("切换冷却: §7" + ((cd + 19) / 20) + " 秒§r"));
        }
    }

    private static void steal(IToolStackView tool, LivingEntity target) {
        int stacks = Math.min(STEAL_MAX_STACKS, tool.getPersistentData().getInt(STEAL_STACKS) + 1);
        tool.getPersistentData().putInt(STEAL_STACKS, stacks);
        tool.getPersistentData().putInt(STEAL_TIMER, STEAL_DURATION);

        float armor = target.getArmorValue();
        float quality = armor + (float) target.getAttributeValue(Attributes.ATTACK_DAMAGE);
        tool.getPersistentData().putFloat(STEAL_TARGET_ARMOR, armor);
        tool.getPersistentData().putFloat(STEAL_QUALITY, quality);
        tool.getPersistentData().putInt(STEAL_TARGET_ID, target.getId());

        AttributeInstance targetArmor = target.getAttribute(Attributes.ARMOR);
        if (targetArmor != null) {
            targetArmor.removeModifier(TARGET_ARMOR_UUID);
            targetArmor.addTransientModifier(new AttributeModifier(
                    TARGET_ARMOR_UUID, "stolen_by_all_permitted",
                    -armor * STEAL_ARMOR_PERCENT * stacks, AttributeModifier.Operation.ADDITION));
        }
    }

    private static float transferRate(IToolStackView tool) {
        float quality = tool.getPersistentData().getFloat(STEAL_QUALITY);
        if (quality <= 0.0f) {
            return 0.0f;
        }
        float rate = TRANSFER_BASE * (float) Math.pow(quality, TRANSFER_EXP);
        if (MAX_TRANSFER_RATE > 0.0f && rate > MAX_TRANSFER_RATE) {
            return MAX_TRANSFER_RATE;
        }
        return rate;
    }

    private static int currentConsume(IToolStackView tool) {
        int step = Math.min(tool.getPersistentData().getInt(CONSUME_STEP), CONSUME_MAX_STEP);
        return 1 << step;
    }

    private static void addForbidden(IToolStackView tool, float amount) {
        float value = Math.max(0.0f, Math.min(FORBIDDEN_MAX, tool.getPersistentData().getFloat(FORBIDDEN) + amount));
        tool.getPersistentData().putFloat(FORBIDDEN, value);
    }

    private static void checkOverload(IToolStackView tool, LivingEntity attacker) {
        if (tool.getPersistentData().getFloat(FORBIDDEN) < FORBIDDEN_MAX) {
            return;
        }

        float rate = transferRate(tool);
        float damage = FORBIDDEN_MAX * rate * OVERLOAD_MULTIPLIER;
        DamageSource source = TcdexDamageSources.pure(attacker);
        for (LivingEntity entity : attacker.level().getEntitiesOfClass(
                LivingEntity.class,
                attacker.getBoundingBox().inflate(OVERLOAD_RADIUS),
                e -> e != attacker)) {
            DamageHelper.hurtAndResetIFrames(entity, source, damage);
        }

        tool.getPersistentData().putFloat(FORBIDDEN, 0.0f);
        tool.getPersistentData().putInt(SIN_TIMER, SIN_DURATION_OVERLOAD);
        tool.getPersistentData().putFloat(SIN_PENALTY, SIN_PENALTY_OVERLOAD);

        Level level = attacker.level();
        level.playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(),
                SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.PLAYERS, 1.0F, 1.0F);
        level.addParticle(ParticleTypes.EXPLOSION_EMITTER,
                attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 0, 0, 0);
    }

    private static void atone(IToolStackView tool, LivingEntity attacker) {
        if (tool.getPersistentData().getInt(SIN_TIMER) <= 0) {
            return;
        }
        int count = tool.getPersistentData().getInt(ATONE_COUNT) + 1;
        if (count >= ATONE_REQUIRED) {
            tool.getPersistentData().putInt(SIN_TIMER, 0);
            tool.getPersistentData().putInt(ATONE_COUNT, 0);
            tool.getPersistentData().putFloat(SIN_PENALTY, 1.0f);
            attacker.level().playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.4F);
        } else {
            tool.getPersistentData().putInt(ATONE_COUNT, count);
        }
    }

    private static void forceToXu(IToolStackView tool, LivingEntity attacker) {
        tool.getPersistentData().putString(MODE, MODE_XU);
        tool.getPersistentData().putInt(SIN_TIMER, SIN_DURATION);
        tool.getPersistentData().putFloat(SIN_PENALTY, SIN_PENALTY_NORMAL);
        tool.getPersistentData().putInt(CONSUME_STEP, 0);
        tool.getPersistentData().putInt(COMBO, 0);
        attacker.level().playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 0.9F);
    }

    private static void switchMode(IToolStackView tool, LivingEntity user) {
        boolean toYun = isXu(tool);
        tool.getPersistentData().putString(MODE, toYun ? MODE_YUN : MODE_XU);
        tool.getPersistentData().putInt(SWITCH_CD, SWITCH_COOLDOWN);
        tool.getPersistentData().putInt(CONSUME_STEP, 0);
        tool.getPersistentData().putInt(COMBO, 0);
        tool.getPersistentData().putInt(COMBO_TARGET_ID, 0);

        Level level = user.level();
        if (toYun) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(),
                    SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6F, 1.2F);
            for (int i = 0; i < 8; i++) {
                level.addParticle(ParticleTypes.GLOW,
                        user.getX() + level.random.nextDouble() * 1.5 - 0.75,
                        user.getY() + 1 + level.random.nextDouble() * 1.2,
                        user.getZ() + level.random.nextDouble() * 1.5 - 0.75, 0, 0.2, 0);
            }
        } else {
            level.playSound(null, user.getX(), user.getY(), user.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 0.8F);
            for (int i = 0; i < 8; i++) {
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        user.getX() + level.random.nextDouble() * 1.5 - 0.75,
                        user.getY() + 1 + level.random.nextDouble() * 1.2,
                        user.getZ() + level.random.nextDouble() * 1.5 - 0.75, 0, 0.2, 0);
            }
        }
    }

    private static boolean isXu(IToolStackView tool) {
        return getMode(tool).equals(MODE_XU);
    }

    private static boolean isYun(IToolStackView tool) {
        return getMode(tool).equals(MODE_YUN);
    }

    public static String getMode(IToolStackView tool) {
        String mode = tool.getPersistentData().getString(MODE);
        return mode.isEmpty() ? MODE_XU : mode;
    }

    private static float getSinPenalty(IToolStackView tool) {
        float penalty = tool.getPersistentData().getFloat(SIN_PENALTY);
        return penalty <= 0.0f ? 1.0f : penalty;
    }

    private static boolean canModified(IToolStackView tool) {
        return ToolType.from(tool.getItem(), CAN_BE_USE_ON_TYPES) != null;
    }
}
