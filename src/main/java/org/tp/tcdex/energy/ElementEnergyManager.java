package org.tp.tcdex.energy;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.tp.tcdex.affinity.AffinityResonanceManager;
import org.tp.tcdex.artifact.ArtifactManager;
import org.tp.tcdex.chain.ElementActionType;
import org.tp.tcdex.chain.ElementCombatEvents;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementBurstRegistry;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.mastery.ElementMasteryManager;
import org.tp.tcdex.reaction.ReactionEffects;
import org.tp.tcdex.shield.ElementEmpowerment;
import org.tp.tcdex.transcendence.TranscendenceManager;
import org.tp.tcdex.weapon.PlayerAttackElement;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 元素能量 / 元素充能效率管理器（原神式大招资源）。
 *
 * <p>玩家拥有单一通用能量条（0~100），通过攻击、击杀、受到元素伤害获得能量；
 * 元素充能效率决定实际获取倍率。能量满后可手动释放元素爆发（默认按键 X）。</p>
 *
 * <p><b>爆发冷却</b>：{@link #BURST_COOLDOWN_TICKS} 为服务端权威冷却——
 * 旧实现只检查「能量是否满」，而能量球可无限拾取，理论上能连续放爆发。</p>
 */
public final class ElementEnergyManager {

    public static final String ENERGY_TAG = "tcdex_element_energy";
    public static final String RECHARGE_TAG = "tcdex_element_recharge";
    public static final String LAST_ELEMENT_TAG = "tcdex_last_element";
    /** 上次释放爆发的 gameTime */
    public static final String LAST_BURST_TAG = "tcdex_last_burst";

    public static final float MAX_ENERGY = 100.0f;
    public static final float HIT_GAIN = 2.0f;
    public static final float KILL_GAIN = 8.0f;
    public static final float HURT_GAIN = 1.0f;
    /** 爆发灌注时长（tick） */
    public static final int BURST_DURATION = 100;
    /** 爆发最小间隔（tick，2 秒） */
    public static final int BURST_COOLDOWN_TICKS = 40;

    /** 棱镜融合爆发：半径 / 伤害 / 控制时长 */
    private static final float PRISMATIC_RADIUS = 8.0f;
    private static final float PRISMATIC_DAMAGE = 20.0f;
    private static final int PRISMATIC_CONTROL_TICKS = 100;

    private ElementEnergyManager() {
    }

    // ===== 能量读写 =====

    public static float getEnergy(Player player) {
        return player.getPersistentData().getFloat(ENERGY_TAG);
    }

    public static void setEnergy(Player player, float value) {
        player.getPersistentData().putFloat(ENERGY_TAG, Math.max(0.0f, Math.min(MAX_ENERGY, value)));
    }

    public static void addEnergy(Player player, float amount) {
        if (Float.isNaN(amount) || amount == 0) {
            return;
        }
        setEnergy(player, getEnergy(player) + amount);
    }

    // ===== 充能效率 =====

    /** 基础充能效率（持久数据部分，默认 1.0 = 100%） */
    public static float getBaseRechargeEfficiency(Player player) {
        var data = player.getPersistentData();
        return data.contains(RECHARGE_TAG) ? data.getFloat(RECHARGE_TAG) : 1.0f;
    }

    /** 总充能效率 = 基础 + 圣遗物加成 */
    public static float getRechargeEfficiency(Player player) {
        return getBaseRechargeEfficiency(player) + ArtifactManager.getTotalRechargeEfficiency(player);
    }

    public static void setRechargeEfficiency(Player player, float value) {
        player.getPersistentData().putFloat(RECHARGE_TAG, Math.max(0.1f, value));
    }

    /**
     * 增加基础充能效率。
     *
     * <p>基于<b>基础值</b>累加——旧实现读的是含圣遗物加成的总值再写回基础值，
     * 于是每次调用都把当前圣遗物加成永久烙进基础值，卸下圣遗物后效率虚高。</p>
     */
    public static void addRechargeEfficiency(Player player, float amount) {
        setRechargeEfficiency(player, getBaseRechargeEfficiency(player) + amount);
    }

    // ===== 能量获取 =====

    public static void onPlayerAttack(Player player, @Nullable Element element) {
        gain(player, element, HIT_GAIN, 3.0f);
    }

    public static void onPlayerKill(Player player, @Nullable Element element) {
        gain(player, element, KILL_GAIN, 10.0f);
    }

    public static void onPlayerDamagedByElement(Player player, @Nullable Element element) {
        gain(player, element, HURT_GAIN, 1.0f);
    }

    /** 统一充能：记录最后元素 → 按效率/共鸣/精通加成充能 → 给该元素加经验 */
    private static void gain(Player player, @Nullable Element element, float baseGain, float xp) {
        if (element != null) {
            player.getPersistentData().putString(LAST_ELEMENT_TAG, element.getId());
        }
        addEnergy(player, baseGain * getRechargeEfficiency(player)
                * AffinityResonanceManager.getEnergyGainMultiplier(player)
                * ElementMasteryManager.getEnergyGainMultiplier(player, element));
        ElementMasteryManager.addXp(player, element, xp);
    }

    // ===== 当前爆发元素 =====

    /**
     * 获取玩家当前手持武器对应的元素；无法判定时返回最后使用的元素。
     *
     * <p>判定链与伤害系统共用 {@link PlayerAttackElement}。</p>
     */
    @Nullable
    public static Element getCurrentElement(Player player) {
        return PlayerAttackElement.current(player, player.getPersistentData().getString(LAST_ELEMENT_TAG));
    }

    // ===== 爆发 =====

    /** 爆发是否在冷却中 */
    public static boolean isBurstOnCooldown(Player player, long now) {
        return now - player.getPersistentData().getLong(LAST_BURST_TAG) < BURST_COOLDOWN_TICKS;
    }

    /**
     * 尝试释放元素爆发；若超越双槽也满则升格为棱镜融合爆发。
     *
     * @return 是否成功释放
     */
    public static boolean tryActivateBurst(Player player, long now) {
        if (player.level().isClientSide) {
            return false;
        }
        if (getEnergy(player) < MAX_ENERGY || isBurstOnCooldown(player, now)) {
            return false;
        }
        Element element = getCurrentElement(player);
        if (element == null) {
            return false;
        }
        player.getPersistentData().putLong(LAST_BURST_TAG, now);

        // 超越 + 元素能量双满：棱镜融合爆发
        if (TranscendenceManager.isReady(player)) {
            TranscendenceManager.tryActivate(player, now);
            setEnergy(player, 0.0f);
            ElementCombatEvents.report(player, Elements.PRISM, ElementActionType.BURST);
            applyPrismaticBurst(player);
            return true;
        }
        setEnergy(player, 0.0f);
        ElementCombatEvents.report(player, element, ElementActionType.BURST);
        applyBurst(player, element);
        return true;
    }

    /** 棱镜融合爆发：全元素 AOE + 强控制 */
    private static void applyPrismaticBurst(Player player) {
        Level level = player.level();
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(PRISMATIC_RADIUS),
                e -> e != player && e.isAlive() && !(e instanceof Player));
        for (LivingEntity target : targets) {
            // 派生棱镜伤害：吃棱镜抗性但不再引发新的元素反应链
            ReactionEffects.damage(target, player, Elements.PRISM, PRISMATIC_DAMAGE);
            target.setSecondsOnFire(3);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PRISMATIC_CONTROL_TICKS, 4, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, PRISMATIC_CONTROL_TICKS, 2, false, true));
        }
        playBurst(player, ParticleTypes.FIREWORK, SoundEvents.DRAGON_FIREBALL_EXPLODE, 60);
        applyBurstEmpowerment(player, Elements.PRISM);
    }

    /** 应用元素爆发效果（通过 ElementBurstRegistry 分派，附属可覆盖/新增） */
    private static void applyBurst(Player player, Element element) {
        ElementBurstRegistry.execute(player.level(), player, element);
        ElementMasteryManager.addXp(player, element, 15.0f);
        applyBurstEmpowerment(player, element);
    }

    /**
     * 元素爆发灌注：释放爆发后按元素给玩家附加短时增益，形成「能量 → 爆发 → 强化」闭环。
     *
     * <p>元素 → 效果映射统一由 {@link ElementEmpowerment} 提供，与破盾者赋能共用一张表
     * （旧实现两处各写一段 40 行逐元素 if/else，调整必漏改一处）。</p>
     */
    private static void applyBurstEmpowerment(Player player, Element element) {
        int duration = Math.round(BURST_DURATION
                * ElementMasteryManager.getBurstDurationMultiplier(player, element));
        ElementEmpowerment.applyBurst(player, element, duration);
    }

    private static void playBurst(Player player, ParticleOptions particle, SoundEvent sound, int count) {
        Level level = player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(particle, player.getX(), player.getY() + 1.0, player.getZ(),
                    count, 0.5, 0.5, 0.5, 0.1);
        }
    }
}
