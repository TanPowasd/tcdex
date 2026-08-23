package org.tp.tcdex.mixin;

import com.mojang.logging.LogUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.debug.TcdexDebug;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.modifier.elemental.ElementStatus;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.network.MonsterAuraSyncPacket;
import org.tp.tcdex.network.MonsterCombatSyncPacket;
import org.tp.tcdex.network.MonsterShieldSyncPacket;
import org.tp.tcdex.network.PacketHandler;
import org.tp.tcdex.shield.PrismShieldConfig;
import net.minecraftforge.network.PacketDistributor;

import java.util.Iterator;
import java.util.Map;
import java.util.HashMap;
import org.tp.tcdex.element.Elements;

/**
 * 元素状态 Mixin：为所有 LivingEntity 注入元素状态存储，并在实体 tick 中结算状态。
 *
 * <p>状态规则（命运2 关键词简化版）：
 * <ul>
 *   <li>烈日 SOLAR：层数叠加，满 100 触发 Ignite（AOE 爆炸 + 点燃），清层</li>
 *   <li>冰影 STASIS：层数叠加，满 100 冻结（强减速 3 秒）；冻结中受击 Shatter +50%（见 ElementalStateEvents）</li>
 *   <li>虚空 VOID：标记，受击时 Volatile 爆炸（见 ElementalStateEvents）</li>
 *   <li>电弧 ARC：标记，受击时 Jolt 连锁闪电（见 ElementalStateEvents）</li>
 *   <li>缚丝 STRAND：标记，攻击者带此标记时伤害 -40%（见 ElementalStateEvents）</li>
 * </ul>
 * 状态为运行时数据（随实体消失），不写入存档。</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityElementalMixin implements IElementalEntity {

    private static final Logger LOGGER = LogUtils.getLogger();

    @Unique
    private final Map<Element, ElementStatus> tcdex$elementStates = new HashMap<>();

    /** 灼烧 DoT 计时器：每 10 tick 结算一跳（0.5 秒） */
    @Unique
    private int tcdex$scorchCounter;

    /** 月蚀 DoT 计时器：每 10 tick 结算一跳（0.5 秒） */
    @Unique
    private int tcdex$moonCounter;

    /** 破绽/失衡：当前失衡值（0~100） */
    @Unique
    private float tcdex$imbalance;

    /** 破绽/失衡：剩余破绽 tick */
    @Unique
    private int tcdex$breakTicks;

    /** 破绽/失衡：失衡衰减计时 */
    @Unique
    private int tcdex$imbalanceDecay;

    /** 元素适应：元素 → 适应值（0~0.5） */
    @Unique
    private final Map<Element, Float> tcdex$elementAdaptations = new HashMap<>();

    /**
     * 破绽类型化：进入破绽时固化的来源元素（决定破绽性质——燃尽/脆裂/防御崩坏等；
     * 由 {@link org.tp.tcdex.event.ImbalanceEvents} 经双参 addImbalance 上报）。
     * 动能破绽为 {@link Element#KINETIC}；单参数失衡积累不改变该值。
     */
    @Unique
    private Element tcdex$breakSource;

    /** 元素附着变化闪光节流：元素 → 上次闪光 gameTime */
    @Unique
    private final Map<Element, Long> tcdex$lastElementFlash = new HashMap<>();

    /** 元素护盾：护盾元素（null = 无护盾） */
    @Unique
    private Element tcdex$shieldElement;

    /** 元素护盾：剩余护盾值 */
    @Unique
    private float tcdex$shieldAmount;

    /** 元素护盾：剩余护盾层数（元素使徒多层护盾） */
    @Unique
    private int tcdex$shieldLayers;

    /** 元素攻击元素：护盾分配时固化（与护盾同源），护盾被打破后保留（元素攻击不随护盾消失） */
    @Unique
    private Element tcdex$attackElement;

    /** 元素护盾：是否已从护盾表初始化 */
    @Unique
    private boolean tcdex$shieldInit;

    /** 棱镜盾：最近一次受击 gameTime（脱战回复计时） */
    @Unique
    private long tcdex$lastShieldHitTime;

    /** 棱镜盾：回复计时器（每回复周期一跳） */
    @Unique
    private int tcdex$shieldRegenCounter;

    // ===== IElementalEntity 实现 =====

    @Override
    public float getElementStacks(Element type) {
        ElementStatus status = tcdex$elementStates.get(type);
        return status == null ? 0 : status.stacks;
    }

    @Override
    public int getElementDuration(Element type) {
        ElementStatus status = tcdex$elementStates.get(type);
        return status == null ? 0 : status.duration;
    }

    @Override
    public void addElementState(Element type, float stacks, int duration) {
        ElementStatus status = tcdex$elementStates.computeIfAbsent(type, t -> new ElementStatus(0, 0));
        status.stacks = Math.min(ElementStatus.MAX_STACKS, status.stacks + stacks);
        status.duration = Math.max(status.duration, duration);
        // 元素反应附着量：每次施加元素时按元素基础附着量累加
        status.aura += Math.max(0.0f, type.getAuraPerHit());
        tcdex$elementFlash(type);
        tcdex$broadcastAura();
    }

    /** 元素附着变化时，在目标位置播发元素色粒子闪光（同元素 15 tick 节流） */
    @Unique
    private void tcdex$elementFlash(Element type) {
        if (type == null || ((LivingEntity) (Object) this).level().isClientSide) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        long now = self.level().getGameTime();
        Long last = tcdex$lastElementFlash.get(type);
        if (last != null && now - last < 15) {
            return;
        }
        tcdex$lastElementFlash.put(type, now);
        if (self.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(type.getParticle(),
                    self.getX(), self.getY() + 1.0, self.getZ(),
                    10, 0.3, 0.3, 0.3, 0.01);
        }
    }

    @Override
    public void clearElementState(Element type) {
        tcdex$broadcastAuraClear(type);
        tcdex$elementStates.remove(type);
    }

    @Override
    public Map<Element, ElementStatus> getAllElementStates() {
        return tcdex$elementStates;
    }

    // ===== 元素附着量实现（用于 TCDEX 元素反应） =====

    @Override
    public float getAura(Element type) {
        ElementStatus status = tcdex$elementStates.get(type);
        return status == null ? 0 : status.aura;
    }

    @Override
    public void addAuraAmount(Element type, float amount) {
        if (amount <= 0) {
            return;
        }
        ElementStatus status = tcdex$elementStates.computeIfAbsent(type, t -> new ElementStatus(0, 0));
        status.aura += amount;
        tcdex$elementFlash(type);
        tcdex$broadcastAura();
    }

    @Override
    public void addAura(Element type, float amount, int duration) {
        if (amount <= 0) {
            return;
        }
        ElementStatus status = tcdex$elementStates.computeIfAbsent(type, t -> new ElementStatus(0, 0));
        status.aura += amount;
        status.duration = Math.max(status.duration, duration);
        tcdex$elementFlash(type);
        tcdex$broadcastAura();
    }

    @Override
    public float consumeAura(Element type, float amount) {
        ElementStatus status = tcdex$elementStates.get(type);
        if (status == null || status.aura <= 0 || amount <= 0) {
            return 0;
        }
        float consumed = Math.min(status.aura, amount);
        status.aura -= consumed;
        if (status.aura <= 0) {
            tcdex$broadcastAuraClear(type);
        } else {
            tcdex$broadcastAura();
        }
        // 附着量归零时保留 keyword stacks/duration，仅清除“附着”本身
        return consumed;
    }

    @Override
    public long getLastReactionTime(Element type) {
        ElementStatus status = tcdex$elementStates.get(type);
        return status == null ? 0 : status.lastReactionTime;
    }

    @Override
    public void markReaction(Element type, long gameTime) {
        ElementStatus status = tcdex$elementStates.get(type);
        if (status != null) {
            status.lastReactionTime = gameTime;
        }
    }

    // ===== 破绽/失衡实现 =====

    @Override
    public float getImbalance() {
        return tcdex$imbalance;
    }

    @Override
    public void addImbalance(float amount) {
        tcdex$accumulateImbalance(amount, null);
    }

    @Override
    public void addImbalance(float amount, @javax.annotation.Nullable Element source) {
        tcdex$accumulateImbalance(amount, source);
    }

    @Override
    @javax.annotation.Nullable
    public Element getBreakSource() {
        return tcdex$breakSource;
    }

    @Unique
    private void tcdex$accumulateImbalance(float amount, @javax.annotation.Nullable Element source) {
        if (amount <= 0) {
            return;
        }
        if (source != null) {
            tcdex$breakSource = source; // 固化破绽类型来源（最后一击元素优先）
        }
        tcdex$imbalance = Math.min(100.0f, tcdex$imbalance + amount);
        tcdex$imbalanceDecay = 0;
        if (tcdex$imbalance >= 100.0f) {
            tcdex$imbalance = 0.0f;
            tcdex$breakTicks = 60;
            tcdex$onBreakEnter((LivingEntity) (Object) this);
        }
        tcdex$broadcastCombat();
    }

    @Override
    public void resetImbalance() {
        tcdex$imbalance = 0.0f;
        tcdex$imbalanceDecay = 0;
        tcdex$breakSource = null;
        tcdex$broadcastCombat();
    }

    @Override
    public int getBreakTicks() {
        return tcdex$breakTicks;
    }

    @Override
    public void setBreakTicks(int ticks) {
        tcdex$breakTicks = Math.max(0, ticks);
        tcdex$broadcastCombat();
    }

    // ===== 元素适应实现 =====

    @Override
    public float getElementAdaptation(Element type) {
        return tcdex$elementAdaptations.getOrDefault(type, 0.0f);
    }

    @Override
    public void addElementAdaptation(Element type, float amount) {
        if (amount <= 0 || type == null) {
            return;
        }
        float current = tcdex$elementAdaptations.getOrDefault(type, 0.0f);
        tcdex$elementAdaptations.put(type, Math.min(0.5f, current + amount));
    }

    // ===== 元素护盾实现（懒加载：首次访问时查 ElementManager 护盾表） =====

    @Override
    public Element getShieldElement() {
        tcdex$initShield();
        return tcdex$shieldElement;
    }

    @Override
    public float getShieldAmount() {
        tcdex$initShield();
        return tcdex$shieldAmount;
    }

    @Override
    public int getShieldLayers() {
        return tcdex$shieldLayers;
    }

    @Override
    public void setShieldLayers(int layers) {
        tcdex$shieldLayers = Math.max(0, layers);
    }

    @Override
    public float consumeShield(float damage) {
        return consumeShield(damage, true);
    }

    @Override
    public float consumeShield(float damage, boolean permanent) {
        tcdex$initShield();
        float overflow = Math.max(0.0f, damage - tcdex$shieldAmount);
        tcdex$shieldAmount = Math.max(0.0f, tcdex$shieldAmount - damage);
        // 护盾完全耗尽（完全破坏）：
        // - permanent（棱镜伤害打穿）：清除护盾元素 → 永久失效，不再回复
        // - 非永久（非棱镜伤害打穿）：保留护盾元素 → 脱战回复可重新长满
        // 元素攻击不受影响（攻击元素固化于分配时，独立于护盾状态）
        if (tcdex$shieldAmount <= 0 && tcdex$shieldElement != null && permanent) {
            tcdex$shieldElement = null;
        }
        tcdex$broadcastShield();
        return overflow;
    }

    @Override
    public void destroyShield() {
        tcdex$shieldElement = null;
        tcdex$shieldAmount = 0.0f;
        tcdex$shieldInit = true;
        tcdex$broadcastShield();
        // 注意：攻击元素保留（固化于分配时，不随护盾销毁而消失）
    }

    @Override
    public void setShield(Element element, float amount) {
        tcdex$shieldElement = element;
        // 攻击元素与护盾同源，分配时固化；动能护盾例外——动能不是攻击元素，
        // 动能盾怪物为纯动能攻击（不施加任何元素状态）
        tcdex$attackElement = Elements.KINETIC.equals(element) ? null : element;
        tcdex$shieldAmount = Math.max(0.0f, amount);
        tcdex$shieldInit = true;
        tcdex$broadcastShield();
    }

    @Override
    public Element getAttackElement() {
        tcdex$initShield(); // 保证攻击元素已随护盾初始化（与护盾同源分配）
        return tcdex$attackElement;
    }

    @Override
    public void markShieldHit(long gameTime) {
        tcdex$lastShieldHitTime = gameTime;
    }

    @Override
    public long getShieldLastHurtTime() {
        return tcdex$lastShieldHitTime;
    }

    /** 护盾变化广播给追踪该实体的玩家（客户端 HUD 缓存显示） */
    @Unique
    private void tcdex$broadcastShield() {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide) {
            return;
        }
        PacketHandler.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> self),
                new MonsterShieldSyncPacket(self.getId(),
                        tcdex$shieldElement != null ? tcdex$shieldElement.getId() : "",
                        tcdex$shieldAmount));
    }

    /** 元素附着变化广播给追踪该实体的玩家（客户端元素附着 HUD） */
    @Unique
    private void tcdex$broadcastAura() {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide) {
            return;
        }
        for (Map.Entry<Element, ElementStatus> entry : tcdex$elementStates.entrySet()) {
            if (entry.getValue().aura > 0) {
                PacketHandler.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> self),
                        new MonsterAuraSyncPacket(self.getId(),
                                entry.getKey().getId(),
                                entry.getValue().aura));
            }
        }
    }

    /** 清除指定元素的附着显示 */
    @Unique
    private void tcdex$broadcastAuraClear(Element type) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide) {
            return;
        }
        PacketHandler.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> self),
                new MonsterAuraSyncPacket(self.getId(), type.getId(), 0.0f));
    }

    /**
     * 失衡 / 破绽 / 元素适应变化广播给追踪该实体的玩家
     * （客户端破绽量表与名字标记，见 MonsterBreakHud）。
     */
    @Unique
    private void tcdex$broadcastCombat() {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide) {
            return;
        }
        PacketHandler.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> self),
                new MonsterCombatSyncPacket(self.getId(), tcdex$imbalance, tcdex$breakTicks,
                        tcdex$breakSource != null ? tcdex$breakSource.getId() : "",
                        tcdex$elementAdaptations));
    }

    // ===== 破绽类型化（原命原创机制） =====

    /**
     * 进入破绽的入场效果：按来源元素触发一次性演出/伤害。
     * 窗口内持续效果见 {@link #tcdex$applyBreakRider}，受击增伤见 ImbalanceEvents。
     */
    @Unique
    private void tcdex$onBreakEnter(LivingEntity self) {
        Element src = tcdex$breakSource;
        if (src == null || self.level().isClientSide()) {
            return;
        }
        org.tp.tcdex.element.ElementBreakEffectRegistry.onBreakEnter(self.level(), self, src);
    }

    /**
     * 破绽窗口内每秒结算的类型效果：
     * 动能=防御崩坏（纯粹伤害无视护甲）、缚丝=撕裂流血、月=暗影侵蚀、
     * 水=持续挂水（可在破绽中继续触发反应）、烈日=刷新燃烧、电能=电击最近敌人、罡流=持续牵引。
     */
    @Unique
    private void tcdex$applyBreakRider(LivingEntity self, Element src) {
        org.tp.tcdex.element.ElementBreakEffectRegistry.onBreakTick(self.level(), self, src);
    }

    /**
     * 懒加载兜底：敌对生物加权随机护盾，其余无盾。
     * 正常情况下生成时已由 ElementalStateEvents 分配（setShield），此处仅兜底。
     */
    @Unique
    private void tcdex$initShield() {
        if (tcdex$shieldInit) {
            return;
        }
        tcdex$shieldInit = true;
        LivingEntity self = (LivingEntity) (Object) this;
        // 黑名单生物绝对无盾（含懒加载路径：防止被攻击/查询时兜底分配护盾）
        if (ElementManager.isShieldBlacklisted(self)) {
            return;
        }
        Element element = ElementManager.isMonster(self)
                ? ElementManager.rollShieldElement(self.getRandom())
                : null;
        if (element != null) {
            tcdex$shieldElement = element;
            // 动能护盾例外：攻击元素保持 null（见 setShield 注释）
            tcdex$attackElement = Elements.KINETIC.equals(element) ? null : element; // 攻击元素同源固化
            // 护盾量 = 最大生命 × 50%（命运2 固定比例护盾）
            tcdex$shieldAmount = self.getMaxHealth() * 0.5f;
            tcdex$broadcastShield();
        }
    }

    // ===== tick 结算 =====

    @Inject(method = "tick", at = @At("HEAD"))
    private void tcdex$elementTick(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        Level level = self.level();
        if (level.isClientSide) {
            return;
        }

        Iterator<Map.Entry<Element, ElementStatus>> iterator = tcdex$elementStates.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Element, ElementStatus> entry = iterator.next();
            Element type = entry.getKey();
            ElementStatus status = entry.getValue();

            // 计时衰减
            status.duration--;
            if (status.duration <= 0) {
                tcdex$broadcastAuraClear(type);
                iterator.remove();
                continue;
            }

            // 元素附着量衰减（用于元素反应）
            if (status.aura > 0) {
                float oldAura = status.aura;
                status.aura = Math.max(0.0f, status.aura - ElementManager.getAuraDecayPerTick());
                if (oldAura > 0 && status.aura <= 0) {
                    tcdex$broadcastAuraClear(type);
                }
            }

            // 烈日：满 100 层 → Ignite 引爆
            if (Elements.SOLAR.equals(type) && status.stacks >= ElementStatus.MAX_STACKS) {
                tcdex$ignite(self, type);
                iterator.remove();
                if (TcdexDebug.isElementalEnabled()) {
                    LOGGER.info("[元素调试] {} Ignite 引爆!", self.getDisplayName().getString());
                }
                continue;
            }

            // 烈日：灼烧 DoT（每 10 tick 一跳 = 0.5s；每跳伤害 = 层数 × 系数 × 10，保持 DPS）
            // 用 scorch 伤害源（bypasses_invulnerability tag）：无视无敌帧稳定结算，
            // 结算后释放无敌帧，避免吞掉玩家的攻击
            if (Elements.SOLAR.equals(type) && type.getDoTPerStack() > 0) {
                tcdex$scorchCounter++;
                if (tcdex$scorchCounter >= 10) {
                    tcdex$scorchCounter = 0;
                    float resistance = ElementManager.getResistance(self, type);
                    float dot = status.stacks * type.getDoTPerStack() * 10f;
                    if (dot > 0.01f) {
                        self.hurt(org.tp.tcdex.damage.ModDamageSources.scorch(self), dot);
                        self.invulnerableTime = 0; // 释放无敌帧，玩家攻击不受影响
                    }
                }
            }

            // 月蚀：持续暗影伤害（魔法伤害，避免自我元素反应循环）
            if (Elements.MOON.equals(type) && type.getDoTPerStack() > 0) {
                tcdex$moonCounter++;
                if (tcdex$moonCounter >= 10) {
                    tcdex$moonCounter = 0;
                    float resistance = ElementManager.getResistance(self, type);
                    float dot = status.stacks * type.getDoTPerStack() * 10f;
                    if (dot > 0.01f) {
                        self.hurt(self.damageSources().magic(), dot);
                        self.invulnerableTime = 0;
                    }
                }
            }

            // 冰影：渐进减速（≥50 缓慢 I / ≥75 缓慢 II），满 100 → 冻结（强减速 3 秒）
            if (Elements.STASIS.equals(type)) {
                if (status.stacks >= ElementStatus.MAX_STACKS) {
                    MobEffectInstance current = self.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    if (current == null || current.getAmplifier() != 250) {
                        self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 250, false, true));
                        if (TcdexDebug.isElementalEnabled()) {
                            LOGGER.info("[元素调试] {} 冻结!", self.getDisplayName().getString());
                        }
                    }
                } else if (status.stacks >= 50) {
                    self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, status.stacks >= 75 ? 1 : 0, false, true));
                }
            }

            // 缚丝：满 100 层 → 悬挂（Suspend）
            // 定身不升空：锁位移 + 停止寻路 + 强减速，目标停留在原高度，
            // 玩家近战/远程均可正常攻击（命运2 Suspend 语义）。
            // 不清标记——直到状态 duration 到期自然解除（期间 Sever 持续生效）
            if (Elements.STRAND.equals(type) && status.stacks >= ElementStatus.MAX_STACKS) {
                self.setDeltaMovement(0, 0, 0);
                self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, true));
                if (self instanceof net.minecraft.world.entity.Mob mob) {
                    mob.getNavigation().stop();
                }
                if (level instanceof ServerLevel serverLevel && level.getGameTime() % 20 == 0) {
                    serverLevel.sendParticles(type.getParticle(), self.getX(), self.getY() + 0.5, self.getZ(), 4, 0.3, 0.3, 0.3, 0.02);
                }
                if (TcdexDebug.isElementalEnabled()) {
                    LOGGER.info("[元素调试] {} 悬挂!", self.getDisplayName().getString());
                }
            }
        }

        // ===== 破绽/失衡（原创战斗机制） =====
        if (tcdex$breakTicks > 0) {
            tcdex$breakTicks--;
            self.setDeltaMovement(0, 0, 0);
            self.hurtMarked = true;
            if (self instanceof net.minecraft.world.entity.Mob mob) {
                mob.getNavigation().stop();
                mob.setTarget(null);
            }
            self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, true));
            self.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 10, 2, false, true));

            // 破绽类型化（原命原创机制）：窗口内每秒结算来源元素对应的效果
            if (tcdex$breakSource != null && level.getGameTime() % 20 == 0) {
                tcdex$applyBreakRider(self, tcdex$breakSource);
            }

            if (tcdex$breakTicks <= 0) {
                tcdex$imbalance = 0;
                tcdex$breakSource = null;
                tcdex$broadcastCombat();
            }
        } else if (tcdex$imbalance > 0) {
            tcdex$imbalanceDecay++;
            if (tcdex$imbalanceDecay >= 100) {
                tcdex$imbalance = Math.max(0.0f, tcdex$imbalance - 5.0f);
                tcdex$imbalanceDecay = 0;
                tcdex$broadcastCombat();
            }
        }

        // ===== 元素适应衰减 =====
        if (!tcdex$elementAdaptations.isEmpty() && level.getGameTime() % 20 == 0) {
            Iterator<Map.Entry<Element, Float>> it = tcdex$elementAdaptations.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Element, Float> entry = it.next();
                float next = entry.getValue() - 0.01f;
                if (next <= 0) {
                    it.remove();
                } else {
                    entry.setValue(next);
                }
            }
        }

        // ===== 棱镜盾：脱战回复（参数配置化，见 PrismShieldConfig） =====
        // 受击（markShieldHit）后脱战延迟未受伤 → 每回复周期回 10% 最大护盾值（Boss 棱镜盾专属）。
        // 棱镜伤害打穿（permanent）会清除元素 → 永久不再回复；
        // 非棱镜伤害打穿会保留元素 → 护盾从 0 开始重新回复（长满）。
        if (Elements.PRISM.equals(tcdex$shieldElement)) {
            float maxShield = self.getMaxHealth() * 0.5f;
            if (tcdex$shieldAmount < maxShield
                    && level.getGameTime() - tcdex$lastShieldHitTime >= PrismShieldConfig.getRegenDelayTicks()) {
                tcdex$shieldRegenCounter++;
                if (tcdex$shieldRegenCounter >= PrismShieldConfig.getRegenCycle()) {
                    tcdex$shieldRegenCounter = 0;
                    tcdex$shieldAmount = Math.min(maxShield, tcdex$shieldAmount + maxShield * PrismShieldConfig.getRegenPercent());
                    tcdex$broadcastShield();
                }
            } else {
                tcdex$shieldRegenCounter = 0;
            }
        }
    }

    /** Ignite：以实体为中心 AOE 爆炸（基础 100 × 元素抗性），波及点燃。 */
    @Unique
    private static void tcdex$ignite(LivingEntity self, Element type) {
        Level level = self.level();
        float resistance = ElementManager.getResistance(self, type);
        float damage = 100.0f * resistance;

        DamageSource source = self.damageSources().indirectMagic(self, null);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, self.getBoundingBox().inflate(4.0), e -> e != self && e.isAlive() && !(e instanceof net.minecraft.world.entity.player.Player))) {
            entity.hurt(source, damage);
            entity.setSecondsOnFire(3);
        }

        // 演出：爆炸音效 + 粒子
        level.playSound(null, self.getX(), self.getY(), self.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.0F, 1.0F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, self.getX(), self.getY() + 0.5, self.getZ(), 1, 0, 0, 0, 0);
        }
    }
}
