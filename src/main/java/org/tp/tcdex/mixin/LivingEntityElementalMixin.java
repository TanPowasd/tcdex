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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.debug.TcdexDebug;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementBreakEffectRegistry;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.modifier.elemental.ElementStatus;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.network.MonsterAuraSyncPacket;
import org.tp.tcdex.network.MonsterCombatSyncPacket;
import org.tp.tcdex.network.MonsterShieldSyncPacket;
import org.tp.tcdex.network.PacketHandler;
import org.tp.tcdex.reaction.ReactionEffects;
import org.tp.tcdex.shield.PrismShieldConfig;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 元素状态 Mixin：为所有 LivingEntity 注入元素状态存储，并在实体 tick 中结算状态。
 *
 * <p>状态规则（命运2 关键词简化版）：
 * <ul>
 *   <li>烈日 SOLAR：层数叠加，满 100 触发 Ignite（AOE 爆炸 + 点燃），清层；持续灼烧 DoT</li>
 *   <li>冰影 STASIS：层数叠加，渐进减速；满 100 冻结，冻结中受击 Shatter 增伤</li>
 *   <li>月 MOON：持续暗影 DoT，可被光能攻击净化</li>
 *   <li>缚丝 STRAND：满 100 悬挂（定身不升空）</li>
 *   <li>虚空 / 电弧 / 棱镜：标记型，受击时由 ElementKeywordRegistry 结算</li>
 * </ul>
 * 状态为运行时数据（随实体消失），不写入存档。</p>
 *
 * <p><b>本轮修复要点</b>：
 * <ul>
 *   <li>DoT 现在真正乘元素抗性（旧实现算出 resistance 却丢弃，与文档承诺不符）；</li>
 *   <li>护盾 getter 不再有副作用——懒加载改为显式 {@link #tcdex$ensureShield()}
 *       且仅服务端执行（旧实现在客户端读取护盾也会 roll 出一份不同的随机护盾，直接desync）；</li>
 *   <li>附着广播改为脏标记 + 每 tick 至多一次批量发包（旧实现每次 addElementState
 *       都对每个元素各发一包，AOE 场景下网络流量成倍膨胀）；</li>
 *   <li>冻结不再每 tick 重复施加，改为进入冻结时一次性施加并记录窗口。</li>
 * </ul></p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityElementalMixin implements IElementalEntity {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** DoT 结算间隔（tick）：0.5 秒一跳 */
    @Unique
    private static final int TCDEX_DOT_INTERVAL = 10;
    /** 元素附着闪光节流间隔（tick） */
    @Unique
    private static final int TCDEX_FLASH_INTERVAL = 15;
    /** 冻结持续时间（tick） */
    @Unique
    private static final int TCDEX_FREEZE_TICKS = 60;
    /** 冻结递增衰减：每层冻结疲劳缩短的窗口 tick（原神模型——连续冻结越来越短） */
    @Unique
    private static final int TCDEX_FREEZE_FATIGUE_STEP = 12;
    /** 冻结疲劳下限（防归零后连控完全无效） */
    @Unique
    private static final int TCDEX_FREEZE_MIN_TICKS = 15;
    /** 脱冻后每累计该 tick 数回落一层冻结疲劳 */
    @Unique
    private static final int TCDEX_THAW_RECOVERY_TICKS = 200;
    /** 冻结用的减速强度（极高 amplifier = 完全定住） */
    @Unique
    private static final int TCDEX_FREEZE_AMPLIFIER = 250;
    /** 破绽窗口时长（tick） */
    @Unique
    private static final int TCDEX_BREAK_TICKS = 60;
    /** 失衡衰减间隔（tick）与每次衰减量 */
    @Unique
    private static final int TCDEX_IMBALANCE_DECAY_INTERVAL = 100;
    @Unique
    private static final float TCDEX_IMBALANCE_DECAY_AMOUNT = 5.0f;
    /** 元素适应上限与每秒衰减量 */
    @Unique
    private static final float TCDEX_ADAPTATION_CAP = 0.5f;
    @Unique
    private static final float TCDEX_ADAPTATION_DECAY = 0.01f;
    /** 护盾量占最大生命的比例 */
    @Unique
    private static final float TCDEX_SHIELD_HEALTH_PERCENT = 0.5f;
    /** Ignite 基础伤害与半径 */
    @Unique
    private static final float TCDEX_IGNITE_DAMAGE = 100.0f;
    @Unique
    private static final double TCDEX_IGNITE_RADIUS = 4.0;

    // ===== 元素崩解（原创机制）：3 种以上元素附着共存 → 混合爆发 =====
    /** 触发所需的最小附着元素种类数 */
    @Unique
    private static final int TCDEX_DISINTEGRATION_ELEMENT_COUNT = 3;
    /** 触发所需的最小总附着量（防止残留 0.01 附着凑数触发） */
    @Unique
    private static final float TCDEX_DISINTEGRATION_MIN_AURA = 2.0f;
    /** 每点附着量的伤害系数 */
    @Unique
    private static final float TCDEX_DISINTEGRATION_DAMAGE_PER_AURA = 4.0f;
    /** 混合爆发半径（格） */
    @Unique
    private static final float TCDEX_DISINTEGRATION_RADIUS = 3.0f;
    /** 冷却（tick，2 秒；防止持续攻击下每 tick 机关枪触发） */
    @Unique
    private static final long TCDEX_DISINTEGRATION_COOLDOWN = 40L;

    @Unique
    private final Map<Element, ElementStatus> tcdex$elementStates = new HashMap<>();

    /** 灼烧 DoT 计时器 */
    @Unique
    private int tcdex$scorchCounter;

    /** 月蚀 DoT 计时器 */
    @Unique
    private int tcdex$moonCounter;

    /** 冻结窗口剩余 tick（>0 = 冻结中，避免每 tick 重复施加效果） */
    @Unique
    private int tcdex$frozenTicks;

    /** 冻结递增衰减：已累积的疲劳档数（每次入冻 +1，脱冻缓慢回落） */
    @Unique
    private int tcdex$freezeFatigue;

    /** 冻结递增衰减：脱冻后的恢复计数 */
    @Unique
    private int tcdex$thawRecovery;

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

    /** 元素崩解：上次触发混合爆发的世界时间（gameTime；时间戳必须为 long，int 约 24.8 天后溢出） */
    @Unique
    private long tcdex$lastDisintegrationTime;

    /**
     * 破绽类型化：进入破绽时固化的来源元素（决定破绽性质——燃尽/脆裂/防御崩坏等；
     * 由 {@link org.tp.tcdex.event.ImbalanceEvents} 经双参 addImbalance 上报）。
     */
    @Unique
    private Element tcdex$breakSource;

    /** 元素附着变化闪光节流：元素 → 上次闪光 gameTime */
    @Unique
    private final Map<Element, Long> tcdex$lastElementFlash = new HashMap<>();

    /** 附着同步脏标记：本 tick 内附着有变化，tick 末统一发包 */
    @Unique
    private boolean tcdex$auraDirty;

    /** 战斗状态（失衡/破绽/适应）同步脏标记 */
    @Unique
    private boolean tcdex$combatDirty;

    /** 元素护盾：护盾元素（null = 无护盾） */
    @Unique
    private Element tcdex$shieldElement;

    /** 元素护盾：剩余护盾值 */
    @Unique
    private float tcdex$shieldAmount;

    /** 元素护盾：剩余护盾层数（元素使徒多层护盾） */
    @Unique
    private int tcdex$shieldLayers;

    /** 元素攻击元素：护盾分配时固化（与护盾同源），护盾被打破后保留 */
    @Unique
    private Element tcdex$attackElement;

    /** 元素护盾：是否已完成初始化（分配或确认无盾） */
    @Unique
    private boolean tcdex$shieldInit;

    /** 棱镜盾：最近一次受击 gameTime（脱战回复计时） */
    @Unique
    private long tcdex$lastShieldHitTime;

    /** 棱镜盾：回复计时器 */
    @Unique
    private int tcdex$shieldRegenCounter;

    // ===== 元素状态 =====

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
        if (type == null) {
            return;
        }
        ElementStatus status = tcdex$elementStates.computeIfAbsent(type, t -> new ElementStatus(0, 0));
        status.stacks = Math.min(ElementStatus.MAX_STACKS, status.stacks + Math.max(0.0f, stacks));
        status.duration = Math.max(status.duration, duration);
        // 元素反应附着量：每次施加元素时按元素基础附着量累加
        status.aura += Math.max(0.0f, type.getAuraPerHit());
        tcdex$elementFlash(type);
        tcdex$auraDirty = true;
    }

    @Override
    public void clearElementState(Element type) {
        if (tcdex$elementStates.remove(type) != null) {
            tcdex$broadcastAuraClear(type);
        }
    }

    @Override
    public Map<Element, ElementStatus> getAllElementStates() {
        return tcdex$elementStates;
    }

    // ===== 元素附着量 =====

    @Override
    public float getAura(Element type) {
        ElementStatus status = tcdex$elementStates.get(type);
        return status == null ? 0 : status.aura;
    }

    @Override
    public void addAuraAmount(Element type, float amount) {
        addAura(type, amount, 0);
    }

    @Override
    public void addAura(Element type, float amount, int duration) {
        if (type == null || amount <= 0) {
            return;
        }
        ElementStatus status = tcdex$elementStates.computeIfAbsent(type, t -> new ElementStatus(0, 0));
        status.aura += amount;
        // duration = 0 表示"只加附着不刷新状态"，但至少保留一个衰减窗口，避免附着挂在 duration=0 的状态上被立刻清除
        status.duration = Math.max(status.duration, duration > 0 ? duration : type.getStateDuration());
        tcdex$elementFlash(type);
        tcdex$auraDirty = true;
    }

    @Override
    public float consumeAura(Element type, float amount) {
        ElementStatus status = tcdex$elementStates.get(type);
        if (status == null || status.aura <= 0 || amount <= 0) {
            return 0;
        }
        float consumed = Math.min(status.aura, amount);
        status.aura -= consumed;
        // 附着量归零时保留 keyword stacks/duration，仅清除"附着"本身
        if (status.aura <= 0) {
            status.aura = 0.0f;
            tcdex$broadcastAuraClear(type);
        } else {
            tcdex$auraDirty = true;
        }
        return consumed;
    }

    @Override
    public long getReactionTime(Element type, Element other) {
        ElementStatus status = tcdex$elementStates.get(type);
        return status == null || other == null ? 0L : status.getReactionTime(other.getId());
    }

    @Override
    public void markReaction(Element type, Element other, long gameTime) {
        if (type == null || other == null) {
            return;
        }
        // 双向写入：无论后续以哪一侧为附着元素查询，都能命中同一冷却
        ElementStatus status = tcdex$elementStates.get(type);
        if (status != null) {
            status.markReaction(other.getId(), gameTime);
        }
        ElementStatus otherStatus = tcdex$elementStates.get(other);
        if (otherStatus != null) {
            otherStatus.markReaction(type.getId(), gameTime);
        }
    }

    @Override
    public long getLastReactionTime(Element type) {
        ElementStatus status = tcdex$elementStates.get(type);
        return status == null ? 0L : status.getLastReactionTime();
    }

    /** 元素附着变化时，在目标位置播发元素色粒子闪光（同元素节流） */
    @Unique
    private void tcdex$elementFlash(Element type) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (type == null || !(self.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        long now = serverLevel.getGameTime();
        Long last = tcdex$lastElementFlash.get(type);
        if (last != null && now - last < TCDEX_FLASH_INTERVAL) {
            return;
        }
        tcdex$lastElementFlash.put(type, now);
        serverLevel.sendParticles(type.getParticle(),
                self.getX(), self.getY() + 1.0, self.getZ(),
                10, 0.3, 0.3, 0.3, 0.01);
    }

    // ===== 破绽 / 失衡 =====

    @Override
    public float getImbalance() {
        return tcdex$imbalance;
    }

    @Override
    public void addImbalance(float amount) {
        tcdex$accumulateImbalance(amount, null);
    }

    @Override
    public void addImbalance(float amount, @Nullable Element source) {
        tcdex$accumulateImbalance(amount, source);
    }

    @Override
    @Nullable
    public Element getBreakSource() {
        return tcdex$breakSource;
    }

    @Unique
    private void tcdex$accumulateImbalance(float amount, @Nullable Element source) {
        if (amount <= 0 || tcdex$breakTicks > 0) {
            // 破绽窗口内不再累积失衡，也不改写破绽来源——否则窗口中途换源会导致
            // 破绽类型（燃尽/脆裂/防御崩坏）在一次窗口内跳变
            return;
        }
        if (source != null) {
            tcdex$breakSource = source;
        }
        tcdex$imbalance = Math.min(100.0f, tcdex$imbalance + amount);
        tcdex$imbalanceDecay = 0;
        if (tcdex$imbalance >= 100.0f) {
            tcdex$imbalance = 0.0f;
            tcdex$breakTicks = TCDEX_BREAK_TICKS;
            tcdex$onBreakEnter((LivingEntity) (Object) this);
        }
        tcdex$combatDirty = true;
    }

    @Override
    public void resetImbalance() {
        tcdex$imbalance = 0.0f;
        tcdex$imbalanceDecay = 0;
        tcdex$breakSource = null;
        tcdex$combatDirty = true;
    }

    @Override
    public int getBreakTicks() {
        return tcdex$breakTicks;
    }

    @Override
    public void setBreakTicks(int ticks) {
        tcdex$breakTicks = Math.max(0, ticks);
        if (tcdex$breakTicks == 0) {
            // 窗口被外部结束（终结技消耗）：同步清空来源与失衡，保持状态一致
            tcdex$breakSource = null;
            tcdex$imbalance = 0.0f;
            tcdex$imbalanceDecay = 0;
        }
        tcdex$combatDirty = true;
    }

    // ===== 元素适应 =====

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
        float next = Math.min(TCDEX_ADAPTATION_CAP, current + amount);
        if (next != current) {
            tcdex$elementAdaptations.put(type, next);
            tcdex$combatDirty = true;
        }
    }

    // ===== 元素护盾 =====

    @Override
    public Element getShieldElement() {
        tcdex$ensureShield();
        return tcdex$shieldElement;
    }

    @Override
    public float getShieldAmount() {
        tcdex$ensureShield();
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
        tcdex$ensureShield();
        if (tcdex$shieldAmount <= 0 || damage <= 0) {
            return Math.max(0.0f, damage);
        }
        float overflow = Math.max(0.0f, damage - tcdex$shieldAmount);
        tcdex$shieldAmount = Math.max(0.0f, tcdex$shieldAmount - damage);
        // 护盾完全耗尽：
        // - permanent（棱镜伤害打穿）：清除护盾元素 → 永久失效，不再回复
        // - 非永久：保留护盾元素 → 脱战回复可重新长满
        // 攻击元素不受影响（固化于分配时，独立于护盾状态）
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
        // 攻击元素保留（固化于分配时，不随护盾销毁而消失）
    }

    @Override
    public void setShield(Element element, float amount) {
        tcdex$shieldElement = element;
        // 攻击元素与护盾同源，分配时固化；动能护盾例外——动能盾怪物为纯动能攻击
        tcdex$attackElement = Elements.KINETIC.equals(element) ? null : element;
        tcdex$shieldAmount = Math.max(0.0f, amount);
        tcdex$shieldInit = true;
        tcdex$broadcastShield();
    }

    @Override
    public Element getAttackElement() {
        tcdex$ensureShield();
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

    /**
     * 护盾懒加载兜底：敌对生物加权随机护盾，其余无盾。
     *
     * <p>正常路径是生成时由 {@code ElementalStateEvents} 分配（setShield）；此处兜底覆盖
     * 「监听器注册前生成 / 被召唤 / 由其他 mod 直接放入世界」的实体。</p>
     *
     * <p><b>仅服务端执行</b>：客户端调用 roll 会得到与服务端不同的随机结果，
     * HUD 会显示一个服务端并不存在的护盾。</p>
     */
    @Unique
    private void tcdex$ensureShield() {
        if (tcdex$shieldInit) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide) {
            return; // 客户端等服务端同步包，不自行分配
        }
        tcdex$shieldInit = true;
        // 黑名单生物绝对无盾
        if (ElementManager.isShieldBlacklisted(self)) {
            return;
        }
        Element element = ElementManager.isMonster(self)
                ? ElementManager.rollShieldElement(self.getRandom())
                : null;
        if (element != null) {
            tcdex$shieldElement = element;
            tcdex$attackElement = Elements.KINETIC.equals(element) ? null : element;
            tcdex$shieldAmount = self.getMaxHealth() * TCDEX_SHIELD_HEALTH_PERCENT;
            tcdex$broadcastShield();
        }
    }

    // ===== 网络同步 =====

    /** 护盾变化广播给追踪该实体的玩家 */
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

    /**
     * 附着变化广播（每 tick 至多一次，由脏标记驱动）。
     *
     * <p>旧实现在每次 {@code addElementState}/{@code addAura}/{@code consumeAura} 里
     * 对<b>每个</b>有附着的元素各发一包；扩散/引爆一次可能触发数十次调用 × 数个元素，
     * 网络流量成倍膨胀。</p>
     */
    @Unique
    private void tcdex$flushAuraSync() {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!tcdex$auraDirty || self.level().isClientSide) {
            tcdex$auraDirty = false;
            return;
        }
        tcdex$auraDirty = false;
        for (Map.Entry<Element, ElementStatus> entry : tcdex$elementStates.entrySet()) {
            if (entry.getValue().aura > 0) {
                PacketHandler.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> self),
                        new MonsterAuraSyncPacket(self.getId(), entry.getKey().getId(), entry.getValue().aura));
            }
        }
    }

    /** 清除指定元素的附着显示 */
    @Unique
    private void tcdex$broadcastAuraClear(Element type) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide || type == null) {
            return;
        }
        PacketHandler.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> self),
                new MonsterAuraSyncPacket(self.getId(), type.getId(), 0.0f));
    }

    /** 失衡 / 破绽 / 元素适应变化广播（脏标记驱动，见 MonsterBreakHud） */
    @Unique
    private void tcdex$flushCombatSync() {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!tcdex$combatDirty || self.level().isClientSide) {
            tcdex$combatDirty = false;
            return;
        }
        tcdex$combatDirty = false;
        PacketHandler.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> self),
                new MonsterCombatSyncPacket(self.getId(), tcdex$imbalance, tcdex$breakTicks,
                        tcdex$breakSource != null ? tcdex$breakSource.getId() : "",
                        tcdex$elementAdaptations));
    }

    // ===== tick 结算 =====

    @Inject(method = "tick", at = @At("HEAD"))
    private void tcdex$elementTick(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        Level level = self.level();
        if (level.isClientSide) {
            return;
        }
        long now = level.getGameTime();

        tcdex$tickElementStates(self, level);
        tcdex$tickBreak(self, level, now);
        tcdex$tickAdaptation(now);
        tcdex$tickPrismShieldRegen(self, now);

        tcdex$flushAuraSync();
        tcdex$flushCombatSync();
    }

    /** 元素状态结算：时长衰减、附着衰减、各元素关键词效果 */
    @Unique
    private void tcdex$tickElementStates(LivingEntity self, Level level) {
        if (tcdex$elementStates.isEmpty()) {
            return;
        }
        boolean scorchTick = ++tcdex$scorchCounter >= TCDEX_DOT_INTERVAL;
        boolean moonTick = ++tcdex$moonCounter >= TCDEX_DOT_INTERVAL;
        if (scorchTick) {
            tcdex$scorchCounter = 0;
        }
        if (moonTick) {
            tcdex$moonCounter = 0;
        }
        if (tcdex$frozenTicks > 0) {
            tcdex$frozenTicks--;
            tcdex$thawRecovery = 0;
        } else if (tcdex$freezeFatigue > 0 && ++tcdex$thawRecovery >= TCDEX_THAW_RECOVERY_TICKS) {
            // 脱冻缓释：未处于冻结状态时每 10 秒回退一层疲劳，冻结窗口向基础值恢复
            tcdex$thawRecovery = 0;
            tcdex$freezeFatigue--;
        }

        Iterator<Map.Entry<Element, ElementStatus>> iterator = tcdex$elementStates.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Element, ElementStatus> entry = iterator.next();
            Element type = entry.getKey();
            ElementStatus status = entry.getValue();

            // 时长衰减
            if (--status.duration <= 0) {
                tcdex$broadcastAuraClear(type);
                iterator.remove();
                continue;
            }

            // 附着量衰减（元素反应资源）
            if (status.aura > 0) {
                status.aura = Math.max(0.0f, status.aura - ElementManager.getAuraDecayPerTick());
                if (status.aura <= 0) {
                    tcdex$broadcastAuraClear(type);
                }
            }

            // 烈日：满层 Ignite 引爆（清除状态）
            if (Elements.SOLAR.equals(type) && status.stacks >= ElementStatus.MAX_STACKS) {
                tcdex$ignite(self, type);
                iterator.remove();
                if (TcdexDebug.isElementalEnabled()) {
                    LOGGER.info("[元素调试] {} Ignite 引爆!", self.getDisplayName().getString());
                }
                continue;
            }

            // 烈日：灼烧 DoT（scorch 伤害源带 bypasses_invulnerability，稳定结算后释放无敌帧）
            if (scorchTick && Elements.SOLAR.equals(type)) {
                tcdex$applyDot(self, type, status, ModDamageSources.scorch(self));
            }

            // 月蚀：持续暗影 DoT（用 scorch 伤害源保证不被无敌帧吞，且不触发元素反应自环）
            if (moonTick && Elements.MOON.equals(type)) {
                tcdex$applyDot(self, type, status, ModDamageSources.scorch(self));
            }

            // 冰影：渐进减速；满层冻结
            if (Elements.STASIS.equals(type)) {
                tcdex$applyStasis(self, status);
            }

            // 缚丝：满层悬挂（定身不升空）
            if (Elements.STRAND.equals(type) && status.stacks >= ElementStatus.MAX_STACKS) {
                tcdex$applySuspend(self, level, type);
            }
        }

        // 元素崩解：循环结束后统计附着（迭代中修改集合必崩 CME），满 3 种附着触发混合爆发
        tcdex$tryElementalDisintegration(self, level);
    }

    /**
     * 元素崩解（原创机制，README 候选方向）：目标身上同时存在 ≥3 种元素附着时，
     * 附着层过载，一次性消耗全部附着并造成混合爆发伤害。
     *
     * <p><b>派生伤害源</b>：伤害经 {@link ReactionEffects#damageAround} 结算——
     * 内部使用 {@code ModDamageSources.derivedElement}（带元素身份但<b>不会</b>再次触发
     * 元素反应），否则爆发本身会立刻引发新的反应，形成无法预期的连锁消耗。</p>
     *
     * <p><b>只清附着</b>：关键词层数（Volatile/Jolt/Sever 等）保留——崩解是
     * 「附着层过载」而非元素状态耗竭；逐元素广播清除包保证客户端 HUD 不残留旧值。</p>
     *
     * <p><b>仅怪物</b>：玩家被围攻/环境附着凑满 3 种时不干扰自身的反应玩法。</p>
     */
    @Unique
    private void tcdex$tryElementalDisintegration(LivingEntity self, Level level) {
        if (self instanceof Player || level.isClientSide) {
            return;
        }
        long now = level.getGameTime();
        if (now - tcdex$lastDisintegrationTime < TCDEX_DISINTEGRATION_COOLDOWN) {
            return;
        }

        // 统计附着元素：种类数、总附着量、附着量最高的元素（混合爆发的伤害主色）
        Element dominant = null;
        float maxAura = 0.0f;
        float totalAura = 0.0f;
        int auraCount = 0;
        for (Map.Entry<Element, ElementStatus> entry : tcdex$elementStates.entrySet()) {
            ElementStatus status = entry.getValue();
            if (status.aura <= 0) {
                continue;
            }
            auraCount++;
            totalAura += status.aura;
            if (status.aura > maxAura) {
                maxAura = status.aura;
                dominant = entry.getKey();
            }
        }
        if (auraCount < TCDEX_DISINTEGRATION_ELEMENT_COUNT
                || totalAura < TCDEX_DISINTEGRATION_MIN_AURA) {
            return;
        }

        // 消耗全部附着并广播清除（客户端 HUD 需收到 0 值包才会移除旧显示）
        List<Element> consumed = new ArrayList<>(auraCount);
        for (Map.Entry<Element, ElementStatus> entry : tcdex$elementStates.entrySet()) {
            if (entry.getValue().aura > 0) {
                entry.getValue().aura = 0.0f;
                consumed.add(entry.getKey());
                tcdex$broadcastAuraClear(entry.getKey());
            }
        }
        tcdex$lastDisintegrationTime = now;

        // 混合爆发：Σ(附着量 × 系数) 的派生元素伤害，以附着量最高的元素为伤害身份
        // （dominant 恒非 null：触发条件已保证 auraCount ≥ 3）
        float damage = totalAura * TCDEX_DISINTEGRATION_DAMAGE_PER_AURA;
        ReactionEffects.damageAround(self, self, dominant, damage, TCDEX_DISINTEGRATION_RADIUS);

        // 演出：爆炸音效 + 每种被消耗元素的粒子喷发（服务端）
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.playSound(null, self.getX(), self.getY(), self.getZ(),
                    SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.9F, 1.2F);
            for (Element element : consumed) {
                serverLevel.sendParticles(element.getParticle(),
                        self.getX(), self.getY() + 0.8, self.getZ(),
                        14, 0.5, 0.5, 0.5, 0.1);
            }
        }
        if (TcdexDebug.isElementalEnabled()) {
            LOGGER.info("[元素调试] {} 元素崩解: {} 种附着, 总附着 {}, 伤害 {}",
                    self.getDisplayName().getString(), auraCount,
                    Math.round(totalAura), Math.round(damage));
        }
    }

    /**
     * DoT 一跳：伤害 = 层数 × 每层系数 × 单跳倍率 × <b>元素抗性</b>。
     *
     * <p>抗性乘算是文档承诺的行为（{@code Element#getDoTPerStack} javadoc），
     * 旧实现计算了 resistance 却从未用上——火焰生物照样被灼烧打满伤害。</p>
     */
    @Unique
    private void tcdex$applyDot(LivingEntity self, Element type, ElementStatus status, DamageSource source) {
        float perStack = type.getDoTPerStack();
        if (perStack <= 0 || status.stacks <= 0) {
            return;
        }
        float resistance = ElementManager.getResistance(self, type);
        float dot = status.stacks * perStack * TCDEX_DOT_INTERVAL * resistance;
        if (dot > 0.01f) {
            self.hurt(source, dot);
            self.invulnerableTime = 0; // 释放无敌帧，玩家攻击不受影响
        }
    }

    /** 冰影：≥50 缓慢 I / ≥75 缓慢 II；满 100 进入冻结窗口（一次性施加；连续冻结因疲劳逐次缩短，脱冻缓释） */
    @Unique
    private void tcdex$applyStasis(LivingEntity self, ElementStatus status) {
        if (status.stacks >= ElementStatus.MAX_STACKS) {
            if (tcdex$frozenTicks <= 0) {
                int freezeDuration = Math.max(TCDEX_FREEZE_MIN_TICKS,
                        TCDEX_FREEZE_TICKS - TCDEX_FREEZE_FATIGUE_STEP * tcdex$freezeFatigue);
                tcdex$freezeFatigue++;
                tcdex$frozenTicks = freezeDuration;
                self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        freezeDuration, TCDEX_FREEZE_AMPLIFIER, false, true));
                if (TcdexDebug.isElementalEnabled()) {
                    LOGGER.info("[元素调试] {} 冻结!", self.getDisplayName().getString());
                }
            }
        } else if (status.stacks >= 50) {
            self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40,
                    status.stacks >= 75 ? 1 : 0, false, true));
        }
    }

    /**
     * 缚丝悬挂（命运2 Suspend 语义）：锁位移 + 停止寻路 + 强减速，目标停留原高度，
     * 玩家近战/远程均可正常攻击。不清标记——直到状态到期自然解除（期间 Sever 持续生效）。
     */
    @Unique
    private void tcdex$applySuspend(LivingEntity self, Level level, Element type) {
        self.setDeltaMovement(0, 0, 0);
        self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, true));
        if (self instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        if (level instanceof ServerLevel serverLevel && level.getGameTime() % 20 == 0) {
            serverLevel.sendParticles(type.getParticle(),
                    self.getX(), self.getY() + 0.5, self.getZ(), 4, 0.3, 0.3, 0.3, 0.02);
        }
        if (TcdexDebug.isElementalEnabled()) {
            LOGGER.info("[元素调试] {} 悬挂!", self.getDisplayName().getString());
        }
    }

    /** 破绽窗口结算 / 失衡自然衰减 */
    @Unique
    private void tcdex$tickBreak(LivingEntity self, Level level, long now) {
        if (tcdex$breakTicks > 0) {
            tcdex$breakTicks--;
            self.setDeltaMovement(0, 0, 0);
            self.hurtMarked = true;
            if (self instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setTarget(null);
            }
            self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, true));
            self.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 10, 2, false, true));

            // 破绽类型化：窗口内每秒结算来源元素对应的效果
            if (tcdex$breakSource != null && now % 20 == 0) {
                ElementBreakEffectRegistry.onBreakTick(level, self, tcdex$breakSource);
            }

            if (tcdex$breakTicks <= 0) {
                tcdex$imbalance = 0;
                tcdex$breakSource = null;
                tcdex$combatDirty = true;
            }
        } else if (tcdex$imbalance > 0 && ++tcdex$imbalanceDecay >= TCDEX_IMBALANCE_DECAY_INTERVAL) {
            tcdex$imbalance = Math.max(0.0f, tcdex$imbalance - TCDEX_IMBALANCE_DECAY_AMOUNT);
            tcdex$imbalanceDecay = 0;
            tcdex$combatDirty = true;
        }
    }

    /** 元素适应每秒衰减 */
    @Unique
    private void tcdex$tickAdaptation(long now) {
        if (tcdex$elementAdaptations.isEmpty() || now % 20 != 0) {
            return;
        }
        Iterator<Map.Entry<Element, Float>> it = tcdex$elementAdaptations.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Element, Float> entry = it.next();
            float next = entry.getValue() - TCDEX_ADAPTATION_DECAY;
            if (next <= 0) {
                it.remove();
            } else {
                entry.setValue(next);
            }
        }
        tcdex$combatDirty = true;
    }

    /**
     * 棱镜盾脱战回复（Boss 棱镜盾专属，参数见 {@link PrismShieldConfig}）。
     *
     * <p>受击（markShieldHit）后脱战延迟未受伤 → 每回复周期回一定比例最大护盾值。
     * 棱镜伤害打穿会清除元素（永久失效）；非棱镜伤害打穿保留元素，可从 0 重新长满。</p>
     */
    @Unique
    private void tcdex$tickPrismShieldRegen(LivingEntity self, long now) {
        if (!Elements.PRISM.equals(tcdex$shieldElement)) {
            return;
        }
        float maxShield = self.getMaxHealth() * TCDEX_SHIELD_HEALTH_PERCENT;
        if (tcdex$shieldAmount >= maxShield
                || now - tcdex$lastShieldHitTime < PrismShieldConfig.getRegenDelayTicks()) {
            tcdex$shieldRegenCounter = 0;
            return;
        }
        if (++tcdex$shieldRegenCounter >= PrismShieldConfig.getRegenCycle()) {
            tcdex$shieldRegenCounter = 0;
            tcdex$shieldAmount = Math.min(maxShield,
                    tcdex$shieldAmount + maxShield * PrismShieldConfig.getRegenPercent());
            tcdex$broadcastShield();
        }
    }

    // ===== 破绽入场 =====

    /**
     * 进入破绽的入场效果：按来源元素触发一次性演出/伤害。
     * 窗口内持续效果见 {@link #tcdex$tickBreak}，受击增伤见 ImbalanceEvents。
     */
    @Unique
    private void tcdex$onBreakEnter(LivingEntity self) {
        Element src = tcdex$breakSource;
        if (src == null || self.level().isClientSide()) {
            return;
        }
        ElementBreakEffectRegistry.onBreakEnter(self.level(), self, src);
    }

    /**
     * Ignite：以实体为中心 AOE 爆炸（基础伤害 × 元素抗性），波及点燃。
     *
     * <p>结算后重置命中目标的无敌帧——Ignite 是一次性爆发，不应把周围目标的
     * 无敌帧借走一整秒，导致玩家随后的普攻被静默丢弃。</p>
     */
    @Unique
    private static void tcdex$ignite(LivingEntity self, Element type) {
        Level level = self.level();
        float damage = TCDEX_IGNITE_DAMAGE * ElementManager.getResistance(self, type);
        DamageSource source = self.damageSources().indirectMagic(self, null);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                self.getBoundingBox().inflate(TCDEX_IGNITE_RADIUS),
                e -> e != self && e.isAlive() && !(e instanceof Player))) {
            entity.hurt(source, damage);
            entity.invulnerableTime = 0;
            entity.setSecondsOnFire(3);
        }

        level.playSound(null, self.getX(), self.getY(), self.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.0F, 1.0F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                    self.getX(), self.getY() + 0.5, self.getZ(), 1, 0, 0, 0, 0);
        }
    }
}
