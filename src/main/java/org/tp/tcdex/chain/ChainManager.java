package org.tp.tcdex.chain;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.tp.tcdex.affinity.AffinityResonanceManager;
import org.tp.tcdex.api.ChainTriggerTime;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.echo.ElementalEchoManager;
import org.tp.tcdex.energy.ElementEnergyManager;
import org.tp.tcdex.transcendence.TranscendenceManager;
import org.tp.tcdex.element.ElementTraceManager;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.mastery.ElementMasteryManager;
import org.tp.tcdex.light.LightLevelManager;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.network.ChainFeedbackPacket;
import org.tp.tcdex.network.ChainStateSyncPacket;
import org.tp.tcdex.network.PacketHandler;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 连携链核心管理器。
 *
 * <p>负责把元素行为折算成连携贡献、更新主链/焦点链、扫描附近群体连携，
 * 并处理连携引爆、元素风暴、原命崩解、增益和衰减。</p>
 */
public final class ChainManager {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 连携链持续时间（tick），15 秒 */
    public static final int CHAIN_LIFETIME_TICKS = 300;

    /**
     * CHAIN_CHANGE 触发节流（tick）：同一世界 tick 内只触发一次通用链反应。
     * <p>防御「triggerReactions: true」配置下的回路风暴——攻击 → CHAIN_CHANGE →
     * 反应 → REACTION 上报 → 再 CHAIN_CHANGE，无深度计数时可能反复横跳。
     * 按 (玩家, tick) 去重，正常多元素快速攻击（不同 tick）不受影响。</p>
     */
    private static final java.util.Map<java.util.UUID, Long> CHAIN_CHANGE_THROTTLE = new java.util.HashMap<>();

    /** 清理 CHAIN_CHANGE 节流表（玩家登出/服务端停止时调用，防止 UUID 累积泄漏） */
    public static void clearChainChangeThrottle() {
        CHAIN_CHANGE_THROTTLE.clear();
    }

    /** 清理单个玩家的 CHAIN_CHANGE 节流记录（玩家登出时调用） */
    public static void clearChainChangeThrottle(java.util.UUID playerUuid) {
        if (playerUuid != null) {
            CHAIN_CHANGE_THROTTLE.remove(playerUuid);
        }
    }

    /** 群体连携扫描半径 */
    public static final float GROUP_SCAN_RADIUS = 8.0f;

    /** 每个附近不同元素贡献的连携层数（v2：扫描节流为每 10 tick，单次贡献相应提高） */
    public static final float GROUP_DISTINCT_CONTRIBUTION = 0.4f;

    /** 群体连携溢出折算为连携贡献的比例（引爆/终结强度结算用） */
    public static final float GROUP_OVERFLOW_FACTOR = 0.5f;
    /** 每点群体溢出提供的引爆半径加成 */
    public static final float GROUP_OVERFLOW_RADIUS_PER_POINT = 0.08f;
    /** 群体溢出半径加成上限 */
    public static final float GROUP_OVERFLOW_RADIUS_CAP = 2.0f;
    /** 群体连携溢出积累上限（防止无限膨胀，见 PlayerChainData.addGroupOverflow） */
    public static final float GROUP_OVERFLOW_CAP = 30.0f;
    /** 溢出条满槽阈值（达到即视为「升格就绪」；视觉上为 10 格 × 每格 3 点） */
    public static final float OVERFLOW_FULL_THRESHOLD = GROUP_OVERFLOW_CAP;

    // ===== v2 风险回报：链龄曲线（时机倍率；默认值，可被 Config 覆盖） =====
    // 全部 volatile：reloadFromConfig 可能由 Forge 配置文件监视线程调用
    // （见 Config.onLoad 的线程说明），而引爆结算在服务端游戏线程读取。
    /** 成长期结束：链刚成型，收益略低，鼓励稍作等待 */
    public static volatile int MOMENTUM_GROWTH_END = 80;
    /** 成熟期结束：最佳引爆窗口终点，此后进入衰退 */
    public static volatile int MOMENTUM_MATURITY_END = 200;
    /** 成长期倍率（刚攒就放） */
    public static volatile float MOMENTUM_GROWTH_MULT = 0.85f;
    /** 成熟期峰值倍率（最佳窗口） */
    public static volatile float MOMENTUM_PEAK_MULT = 1.30f;
    /** 衰退期终点倍率（快烂在手里） */
    public static volatile float MOMENTUM_DECAY_MIN_MULT = 0.70f;

    /** 单条目贡献上限：同一元素反复攻击不能无限堆高引爆伤害 */
    public static volatile float CONTRIBUTION_PER_ENTRY_CAP = 24.0f;

    // ===== v2 档位倍率 =====
    /** 连携引爆 I（1–3 元素） */
    public static final float TIER_1_MULT = 1.0f;
    /** 元素风暴 II（4–5 元素） */
    public static volatile float TIER_2_MULT = 1.35f;
    /** 原命崩解 III（6+ 元素） */
    public static volatile float TIER_3_MULT = 1.8f;

    // ===== v2 升格（群体溢出满槽强化下一次引爆） =====
    /** 升格额外伤害倍率 */
    public static volatile float UPGRADED_DAMAGE_MULT = 1.25f;
    /** 升格半径加成 */
    public static volatile float UPGRADED_RADIUS_BONUS = 2.0f;
    /** 升格领域（风暴/裂隙）时长缩放 */
    public static volatile float UPGRADED_AREA_SCALE = 1.5f;

    /** 群体连携扫描节流间隔（tick）：高频攻击不再每次都做 AABB 扫描 */
    public static volatile int GROUP_SCAN_INTERVAL = 10;

    /** 脱战自动溃散：无任何元素行为持续该时间后清空主链/焦点链 */
    public static volatile int OUT_OF_COMBAT_CLEAR_TICKS = 200;

    /** 终结技最大发动距离（格）的平方 */
    private static final float FINISHER_MAX_REACH_SQR = 16.0f * 16.0f;

    /** 引爆中心焦点目标最大距离（格）的平方：引爆半径只有 4 格，焦点在 16 格外
     *  会抢走爆心导致身边敌人全无伤（审计 #17）。 */
    private static final float DETONATE_FOCUS_MAX_REACH_SQR = 6.0f * 6.0f;

    /** 动作请求最小间隔（tick）：服务端节流，抵御客户端洪泛按键包 */
    private static final int ACTION_REQUEST_MIN_INTERVAL = 2;

    /**
     * 从配置装载连携数值（由 Config.onLoad 调用）。
     *
     * <p>参数依次为：贡献上限、成长期结束、成熟期结束、成长/峰值/衰退谷底倍率、
     * 二档/三档倍率、升格伤害/半径/领域缩放、脱战清空 tick、群体扫描间隔。</p>
     *
     * <p><b>时机阶段钳制</b>：成熟期终点必须严格小于链寿命
     * （{@link #CHAIN_LIFETIME_TICKS}），否则衰退期插值分母 ≤ 0 —— 等于 0 时得到
     * {@code Infinity}/{@code NaN} 倍率（伤害被 {@code hurt} 静默丢弃），
     * 大于 0 时倍率反而随链龄升高、越过峰值，风险回报模型彻底反转。</p>
     */
    public static void reloadFromConfig(float contributionCap,
                                        int growthEnd, int maturityEnd,
                                        float growthMult, float peakMult, float decayMinMult,
                                        float tier2Mult, float tier3Mult,
                                        float upgradedDamage, float upgradedRadius, float upgradedAreaScale,
                                        int outOfCombatTicks, int groupScanInterval) {
        CONTRIBUTION_PER_ENTRY_CAP = Math.max(1.0f, contributionCap);
        // 成长期至少留出 20 tick 的成熟窗口和 20 tick 的衰退窗口
        MOMENTUM_GROWTH_END = Math.min(Math.max(20, growthEnd), CHAIN_LIFETIME_TICKS - 40);
        MOMENTUM_MATURITY_END = Math.min(
                Math.max(MOMENTUM_GROWTH_END + 20, maturityEnd),
                CHAIN_LIFETIME_TICKS - 20);
        MOMENTUM_GROWTH_MULT = Math.max(0.05f, growthMult);
        MOMENTUM_PEAK_MULT = Math.max(MOMENTUM_GROWTH_MULT, peakMult);
        MOMENTUM_DECAY_MIN_MULT = Math.max(0.01f, decayMinMult);
        TIER_2_MULT = Math.max(0.1f, tier2Mult);
        TIER_3_MULT = Math.max(TIER_2_MULT, tier3Mult);
        UPGRADED_DAMAGE_MULT = Math.max(0.1f, upgradedDamage);
        UPGRADED_RADIUS_BONUS = Math.max(0.0f, upgradedRadius);
        UPGRADED_AREA_SCALE = Math.max(0.5f, upgradedAreaScale);
        OUT_OF_COMBAT_CLEAR_TICKS = Math.max(0, outOfCombatTicks);
        GROUP_SCAN_INTERVAL = Math.max(1, groupScanInterval);
    }

    /** 连携引爆半径 */
    public static final float DETONATE_RADIUS = 4.0f;

    /** 连携引爆基础伤害 */
    public static final float DETONATE_BASE_DAMAGE = 5.0f;

    /** 连携总贡献转伤害系数 */
    public static final float DETONATE_CONTRIBUTION_FACTOR = 0.4f;

    /** 原命崩解半径 */
    public static final float CATACLYSM_RADIUS = 8.0f;

    /** 原命崩解基础伤害 */
    public static final float CATACLYSM_BASE_DAMAGE = 6.0f;

    /** 连携引爆后增益时长（tick，10 秒） */
    public static final int CHAIN_BUFF_DURATION = 200;

    /** 连携引爆后的最小冷却（tick） */
    public static final int DETONATE_COOLDOWN = 80;

    /** 扩散时施加的元素状态层数 */
    public static final float DIFFUSION_STACKS = 1.0f;

    /** 扩散时施加的元素状态时长（tick） */
    public static final int DIFFUSION_DURATION = 100;

    private ChainManager() {
    }

    /**
     * 处理一次玩家元素行为。
     *
     * @param player    玩家
     * @param element   元素
     * @param actionType 行为类型
     * @param target    可选：当前攻击目标，用于焦点链
     */
    public static void onElementAction(@Nullable Player player, @Nullable Element element,
                                       @Nullable ElementActionType actionType,
                                       @Nullable LivingEntity target) {
        if (player == null || element == null || actionType == null || player.level().isClientSide) {
            return;
        }
        IPlayerChainData data = PlayerChainCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }

        long now = player.level().getGameTime();
        // v2：记录行为时间（脱战自动溃散判定依据）
        data.markAction(now);
        float weight = actionType.getWeight();
        weight = applyChainContributionModifiers(player, element, actionType, weight);
        weight *= AffinityResonanceManager.getChainContributionMultiplier(player);
        weight *= ElementMasteryManager.getChainContributionMultiplier(player, element);
        ElementMasteryManager.addXp(player, element, 2.0f);
        data.addElement(element, now, weight);

        if (target != null && target != player && target.isAlive()) {
            data.setFocusTarget(target.getId(), target.getUUID());
            data.addFocusElement(element, now, weight);
        }

        // v2：群体连携扫描节流——高频攻击不再每次都做 AABB 全实体扫描
        if (now >= data.getNextGroupScanTime()) {
            data.setNextGroupScanTime(now + GROUP_SCAN_INTERVAL);
            addGroupContribution(player, data);
        }

        // 链变化时触发通用元素链反应（防御：通用链反应是附属可选扩展，单个反应异常
        // 不应中断连携积累/攻击结算——异常一旦冒泡会让 LivingHurtEvent 处理失败、伤害被吞）
        // 同 tick 节流：triggerReactions: true 配置下，反应触发→REACTION 上报→再 CHAIN_CHANGE
        // 会形成无深度计数的回路，按 (玩家, tick) 去重防止风暴（第 5 遍逻辑检查发现）。
        try {
            Long last = CHAIN_CHANGE_THROTTLE.get(player.getUUID());
            if (last == null || last != now) {
                CHAIN_CHANGE_THROTTLE.put(player.getUUID(), now);
                GenericChainReactionExecutor.trigger(player, distinctElements(data.getMainChain()),
                        ChainTriggerTime.CHAIN_CHANGE, target);
            }
        } catch (RuntimeException e) {
            LOGGER.error("[连携] 链变化触发通用元素链反应异常", e);
        }
    }

    /** 提取链上的不同元素（保持入链顺序） */
    private static List<Element> distinctElements(List<ChainEntry> chain) {
        List<Element> elements = new ArrayList<>(chain.size());
        for (ChainEntry entry : chain) {
            if (entry.element() != null && !elements.contains(entry.element())) {
                elements.add(entry.element());
            }
        }
        return elements;
    }

    /**
     * 尝试引爆玩家当前连携链。
     *
     * <p>1-3 种元素触发普通连携引爆；4-5 种额外生成元素风暴；
     * 6 种以上触发原命崩解。</p>
     *
     * @return 是否成功引爆
     */
    public static boolean tryDetonate(Player player) {
        if (player.level().isClientSide) {
            return false;
        }
        IPlayerChainData data = PlayerChainCapability.get(player).orElse(null);
        if (data == null || !data.isChainActive() || data.getDetonateCooldown() > 0) {
            return false;
        }

        ChainPayload payload = ChainPayload.of(data);
        if (payload == null) {
            return false;
        }

        Level level = player.level();
        long now = level.getGameTime();
        // 引爆中心：焦点目标仅在 6 格内才抢走爆心（引爆半径 4 格 + 加成），
        // 否则以玩家自身为中心——旧实现复用终结技 16 格距离，焦点在 15 格外
        // 会让爆炸在空地炸开（审计 #17）。
        LivingEntity centerEntity = resolveFocusTarget(player, data, DETONATE_FOCUS_MAX_REACH_SQR);
        Vec3 center = centerEntity != null ? centerEntity.position() : player.position();

        // v2 风险回报：档位倍率 × 时机（链龄）倍率 × 融合倍率 × 升格倍率
        float tierMult = tierMultiplier(payload.elementCount());
        Momentum momentum = getMomentum(data, now);
        float fusionMultiplier = getFusionMultiplier(player);
        float totalDamage = (DETONATE_BASE_DAMAGE + payload.totalContribution() * DETONATE_CONTRIBUTION_FACTOR)
                * fusionMultiplier * tierMult * momentum.multiplier() * payload.upgradeMultiplier();
        totalDamage = applyDetonateDamageModifiers(player, totalDamage);

        float detonateRadius = applyDetonateRadiusModifiers(player,
                DETONATE_RADIUS + payload.radiusBonus());
        int buffDuration = applyDetonateBuffModifiers(player, CHAIN_BUFF_DURATION);
        int cooldown = applyDetonateCooldownModifiers(player, DETONATE_COOLDOWN);

        applyChainPayload(level, center, payload, totalDamage, detonateRadius, player);
        playDetonateFeedback(level, center, payload.elements(), payload.tier(), payload.upgraded());
        ChainComboEffects.apply(level, center, payload.elements(), player, false);

        sendTierFeedback(player, payload.elementCount(), payload.upgraded());
        grantFusionResources(player, payload.elements());
        dispatchChainDetonate(player, payload.elements(), centerEntity);
        try {
            GenericChainReactionExecutor.trigger(player, payload.elements(), ChainTriggerTime.DETONATE, centerEntity);
        } catch (RuntimeException e) {
            // 防御：引爆演出/资源已结算，单个链反应异常不应阻止清链与冷却
            LOGGER.error("[连携] 引爆触发通用元素链反应异常", e);
        }

        consumeChainResources(data, buffDuration, cooldown);
        return true;
    }

    /**
     * 连携结算载荷：从链上一次性抽取「不同元素 / 总贡献 / 群体溢出 / 档位 / 升格」，
     * 供引爆与终结共用（旧实现两处各自重复这段循环与升格判定，容易漂移）。
     *
     * @param elements          链上不同元素（保持入链顺序）
     * @param totalContribution 总贡献（已折算群体溢出）
     * @param groupOverflow     原始群体溢出值（用于半径加成）
     */
    private record ChainPayload(List<Element> elements, float totalContribution, float groupOverflow) {

        /** 从连携数据构建；链为空返回 null */
        @Nullable
        static ChainPayload of(IPlayerChainData data) {
            List<ChainEntry> chain = data.getMainChain();
            if (chain.isEmpty()) {
                return null;
            }
            List<Element> elements = new ArrayList<>(chain.size());
            float total = 0.0f;
            for (ChainEntry entry : chain) {
                if (entry.element() == null) {
                    continue;
                }
                total += entry.contribution();
                if (!elements.contains(entry.element())) {
                    elements.add(entry.element());
                }
            }
            if (elements.isEmpty()) {
                return null;
            }
            // 群体连携溢出：附近敌人身上的元素多样性折算进引爆/终结强度
            float groupOverflow = data.getGroupOverflow();
            return new ChainPayload(elements, total + groupOverflow * GROUP_OVERFLOW_FACTOR, groupOverflow);
        }

        int elementCount() {
            return elements.size();
        }

        /** 连携档位：1–3 元素=I，4–5=II，6+=III */
        int tier() {
            return chainTier(elementCount());
        }

        /** 群体溢出满槽 → 下一次引爆「升格」 */
        boolean upgraded() {
            return groupOverflow >= OVERFLOW_FULL_THRESHOLD;
        }

        float upgradeMultiplier() {
            return upgraded() ? UPGRADED_DAMAGE_MULT : 1.0f;
        }

        float areaScale() {
            return upgraded() ? UPGRADED_AREA_SCALE : 1.0f;
        }

        /** 溢出带来的半径加成（封顶）+ 升格追加 */
        float radiusBonus() {
            float bonus = Math.min(groupOverflow * GROUP_OVERFLOW_RADIUS_PER_POINT, GROUP_OVERFLOW_RADIUS_CAP);
            return bonus + (upgraded() ? UPGRADED_RADIUS_BONUS : 0.0f);
        }
    }

    /**
     * 统一施加连携范围效果：III 档走原命崩解，其余走引爆（II 档追加元素风暴）。
     */
    private static void applyChainPayload(Level level, Vec3 center, ChainPayload payload,
                                          float totalDamage, float radius, Player player) {
        if (payload.tier() >= 3) {
            applyCataclysm(level, center, payload.elements(), totalDamage, radius,
                    payload.areaScale(), player);
            return;
        }
        applyDetonation(level, center, payload.elements(), radius, totalDamage, player);
        if (payload.tier() >= 2) {
            ChainAreaManager.spawnStorm(level, center, payload.elements(),
                    payload.areaScale(), payload.upgraded() ? 1.2f : 1.0f);
        }
    }

    /** 引爆/终结后统一清空连携资源并进入冷却 */
    private static void consumeChainResources(IPlayerChainData data, int buffDuration, int cooldown) {
        data.clearMainChain();
        data.clearFocusChain();
        data.setGroupOverflow(0.0f);
        data.setChainBuffTicks(buffDuration);
        data.setDetonateCooldown(cooldown);
    }

    /** 档位倍率：1–3 元素 ×1.0，4–5 ×TIER_2_MULT，6+ ×TIER_3_MULT */
    public static float tierMultiplier(int distinctElements) {
        if (distinctElements >= 6) {
            return TIER_3_MULT;
        }
        if (distinctElements >= 4) {
            return TIER_2_MULT;
        }
        return TIER_1_MULT;
    }

    /** 连携档位：0=空链，1–3 元素=I，4–5=II，6+=III */
    public static int chainTier(int distinctElements) {
        if (distinctElements <= 0) {
            return 0;
        }
        return distinctElements >= 6 ? 3 : distinctElements >= 4 ? 2 : 1;
    }

    /**
     * 计算当前链的时机状态（风险回报核心）。
     *
     * <p>以主链上最老条目的年龄驱动：成长期（刚攒就放）收益略低 →
     * 成熟期爬升到峰值（最佳引爆窗口）→ 衰退期跌向谷底（再不放就烂了）。</p>
     */
    public static Momentum getMomentum(IPlayerChainData data, long now) {
        List<ChainEntry> chain = data.getMainChain();
        if (chain.isEmpty()) {
            return new Momentum(MomentumPhase.GROWTH, 1.0f, 0);
        }
        long oldest = Long.MAX_VALUE;
        for (ChainEntry entry : chain) {
            oldest = Math.min(oldest, entry.lastUsedTime());
        }
        int ageMax = (int) Math.max(0, Math.min(Integer.MAX_VALUE, now - oldest));
        if (ageMax <= MOMENTUM_GROWTH_END) {
            return new Momentum(MomentumPhase.GROWTH, MOMENTUM_GROWTH_MULT, ageMax);
        }
        if (ageMax <= MOMENTUM_MATURITY_END) {
            float span = Math.max(1, MOMENTUM_MATURITY_END - MOMENTUM_GROWTH_END);
            float t = (ageMax - MOMENTUM_GROWTH_END) / span;
            return new Momentum(MomentumPhase.MATURITY,
                    MOMENTUM_GROWTH_MULT + (MOMENTUM_PEAK_MULT - MOMENTUM_GROWTH_MULT) * t, ageMax);
        }
        // 衰退期：分母恒 ≥ 1（reloadFromConfig 已保证 maturityEnd < 链寿命，此处再兜底一层，
        // 避免任何路径产出 Infinity/NaN 倍率——NaN 伤害会被 hurt 静默丢弃）
        float declineSpan = Math.max(1, CHAIN_LIFETIME_TICKS - MOMENTUM_MATURITY_END);
        float t = Math.min(1.0f, (ageMax - MOMENTUM_MATURITY_END) / declineSpan);
        return new Momentum(MomentumPhase.DECLINE,
                MOMENTUM_PEAK_MULT + (MOMENTUM_DECAY_MIN_MULT - MOMENTUM_PEAK_MULT) * t, ageMax);
    }

    /**
     * 普通连携引爆：混合伤害 + 元素扩散。
     *
     * <p>对每个目标<b>单次结算</b>总伤害——多元素逐次 {@code hurt} 会被无敌帧吞掉后续伤害，
     * 且旧实现把总伤害 <b>除以元素数量</b>（{@code totalDamage / elements.size()}），
     * 于是「链上元素越多、单体伤害越低」，与档位倍率的设计意图完全相反。
     * 现在总伤害直接结算，多元素的收益体现在档位倍率与元素印记数量上。</p>
     *
     * <p>结算后重置无敌帧：引爆是玩家主动技能，不应把目标的无敌帧「借走」
     * 导致随后的普攻/队友伤害被静默丢弃。</p>
     */
    private static void applyDetonation(Level level, Vec3 center, List<Element> elements,
                                        float radius, float totalDamage, @Nullable Player player) {
        AABB box = new AABB(center, center).inflate(radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player))) {
            // Math.max(1.0f, NaN) 返回 NaN（Math.max 对 NaN 不兜底），旧「下限 1」
            // 是假保底——匠魂词条回调若返回 NaN/Infinity 会穿透造成静默失伤（审计 #25）。
            float raw = totalDamage * dealtLightMultiplier(player, target);
            float damage = Float.isFinite(raw) ? Math.max(1.0f, raw) : DETONATE_BASE_DAMAGE;
            target.hurt(elementSource(player, target, elements), damage);
            target.invulnerableTime = 0;
            for (Element element : elements) {
                IElementalEntity.of(target).addElementState(element, DIFFUSION_STACKS, DIFFUSION_DURATION);
            }
        }
        // 元素痕迹：引爆位置留下短时元素区域
        if (level instanceof ServerLevel serverLevel) {
            for (Element element : elements) {
                ElementTraceManager.spawn(serverLevel, BlockPos.containing(center), element,
                        ElementTraceManager.DEFAULT_DURATION);
            }
        }
    }

    /** 原命崩解：大范围全元素爆发 + 清除残响 + 生成原命裂隙 */
    private static void applyCataclysm(Level level, Vec3 center, List<Element> elements,
                                       float totalDamage, float radius, float areaDurationScale,
                                       @Nullable Player player) {
        // 崩解基础范围 CATACLYSM_RADIUS（8 格），玩家 radius 修正（词条/溢出/升格）只增不减——
        // 旧实现（第 1 遍修复）直接用玩家 radius（引爆半径 4 格 + 加成）导致 6 元素崩解
        // 范围缩水到 4-6 格（第 11 遍 diff 审查发现）。
        float effectiveRadius = Math.max(CATACLYSM_RADIUS, radius);
        AABB box = new AABB(center, center).inflate(effectiveRadius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player))) {
            // 崩解在总伤害之上再按元素数量加成（III 档的「全元素齐发」语义）；
            // NaN 兜底同 applyDetonation（审计 #25）。
            float raw = (totalDamage + CATACLYSM_BASE_DAMAGE * elements.size())
                    * dealtLightMultiplier(player, target);
            float damage = Float.isFinite(raw)
                    ? Math.max(elements.size(), raw)
                    : CATACLYSM_BASE_DAMAGE * elements.size();
            target.hurt(elementSource(player, target, elements), damage);
            target.invulnerableTime = 0;
            for (Element element : elements) {
                IElementalEntity.of(target).addElementState(element, DIFFUSION_STACKS, DIFFUSION_DURATION);
            }
        }
        ElementalEchoManager.clearNear(level, BlockPos.containing(center), effectiveRadius);
        // 裂隙半径与升格缩放保持一致：升格时 radius 已含 UPGRADED_RADIUS_BONUS，
        // 半径比例按「升格半径 / 基础半径」折算给裂隙。
        float baseRadius = CATACLYSM_RADIUS;
        float riftScale = effectiveRadius / Math.max(1.0f, baseRadius);
        ChainAreaManager.spawnRift(level, center, elements, areaDurationScale,
                Math.max(0.5f, Math.min(2.0f, riftScale)));
    }

    /** 光等差伤害修正（无玩家来源时为 1.0） */
    private static float dealtLightMultiplier(@Nullable Player player, LivingEntity target) {
        if (player == null) {
            return 1.0f;
        }
        return LightLevelManager.getDealtDamageMultiplier(
                LightLevelManager.getPlayerAttackLightLevel(player),
                LightLevelManager.getMonsterLightLevel(target));
    }

    /** 连携伤害源：有玩家来源用首个链元素的<b>派生</b>元素伤害（不再触发新反应），否则退回魔法伤害 */
    private static DamageSource elementSource(@Nullable Player player, LivingEntity target, List<Element> elements) {
        return player != null && !elements.isEmpty()
                ? ModDamageSources.derivedElement(player, elements.get(0))
                : target.damageSources().magic();
    }

    /**
     * 引爆演出反馈（v2 档位化）。
     *
     * <ul>
     *   <li>音效分层：I 档爆炸声 / II 档叠加烟花升空 / III 档凋灵破碎低音，升格追加信标激活音；</li>
     *   <li>粒子：链上元素依次升起螺旋粒子柱；III 档追加全元素扩散环；</li>
     *   <li>升格：白色闪光 + 爆发发射器。</li>
     * </ul>
     */
    private static void playDetonateFeedback(Level level, Vec3 center, List<Element> elements,
                                             int tier, boolean upgraded) {
        // ===== 音效分层 =====
        switch (tier) {
            case 3 -> {
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 1.1F, 0.7F);
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 0.9F, 0.8F);
            }
            case 2 -> {
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0F, 1.0F);
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.9F, 1.4F);
            }
            default -> level.playSound(null, center.x, center.y, center.z,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.9F, 1.3F);
        }
        if (upgraded) {
            level.playSound(null, center.x, center.y, center.z,
                    SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8F, 1.6F);
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        // ===== 元素螺旋粒子柱：每元素一根，按入链顺序错开角度 =====
        int n = Math.max(1, elements.size());
        for (int i = 0; i < elements.size(); i++) {
            Element element = elements.get(i);
            double angle = (Math.PI * 2.0 / n) * i;
            for (int h = 0; h <= 6; h++) {
                double radius = 0.4 + h * 0.12;
                double px = center.x + Math.cos(angle + h * 0.55) * radius;
                double pz = center.z + Math.sin(angle + h * 0.55) * radius;
                serverLevel.sendParticles(element.getParticle(),
                        px, center.y + 0.2 + h * 0.45, pz,
                        tier >= 2 ? 6 : 3, 0.08, 0.08, 0.08, 0.02);
            }
        }

        // ===== III 档全元素扩散环 =====
        if (tier >= 3) {
            for (int i = 0; i < 32; i++) {
                double angle = (Math.PI * 2.0 / 32.0) * i;
                double px = center.x + Math.cos(angle) * CATACLYSM_RADIUS * 0.7;
                double pz = center.z + Math.sin(angle) * CATACLYSM_RADIUS * 0.7;
                Element element = elements.get(i % elements.size());
                serverLevel.sendParticles(element.getParticle(), px, center.y + 0.6, pz, 3, 0.1, 0.3, 0.1, 0.01);
            }
        }

        // ===== 升格白闪 =====
        if (upgraded) {
            serverLevel.sendParticles(ParticleTypes.FLASH, center.x, center.y + 1.0, center.z, 1, 0, 0, 0, 0);
            serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y + 0.5, center.z, 1, 0, 0, 0, 0);
        }
    }

    /** 扫描附近敌人身上的不同元素残响，生成群体连携贡献 */
    private static void addGroupContribution(Player player, IPlayerChainData data) {
        Level level = player.level();
        Set<Element> nearbyElements = new HashSet<>();
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(GROUP_SCAN_RADIUS),
                e -> e != player && e.isAlive())) {
            for (Element element : IElementalEntity.of(living).getAllElementStates().keySet()) {
                // 只统计仍有附着量的元素状态：旧实现把「duration 未到但 aura 已衰减为 0」
                // 的残留状态也计入群体溢出，轻微高估群体连携（审计 #30）。
                if (element != null && IElementalEntity.of(living).getAura(element) > 0) {
                    nearbyElements.add(element);
                }
            }
        }
        if (!nearbyElements.isEmpty()) {
            data.addGroupOverflow(nearbyElements.size() * GROUP_DISTINCT_CONTRIBUTION);
        }
    }

    // ===== 匠魂词条 Hook 派发（统一走 TcdexTools 折叠，不再逐个重复样板） =====

    private static float applyChainContributionModifiers(Player player, Element element,
                                                         ElementActionType actionType, float contribution) {
        return TcdexTools.foldHeldFloat(player, contribution,
                (bridge, tool, value) -> bridge.modifyChainContribution(tool, element, actionType, value));
    }

    private static float applyDetonateDamageModifiers(Player player, float damage) {
        return TcdexTools.foldHeldFloat(player, damage,
                (bridge, tool, value) -> bridge.modifyDetonateDamage(tool, value));
    }

    private static float applyDetonateRadiusModifiers(Player player, float radius) {
        return TcdexTools.foldHeldFloat(player, radius,
                (bridge, tool, value) -> bridge.modifyDetonateRadius(tool, value));
    }

    private static int applyDetonateCooldownModifiers(Player player, int cooldown) {
        return TcdexTools.foldHeldInt(player, cooldown,
                (bridge, tool, value) -> bridge.modifyDetonateCooldown(tool, value));
    }

    private static int applyDetonateBuffModifiers(Player player, int duration) {
        return TcdexTools.foldHeldInt(player, duration,
                (bridge, tool, value) -> bridge.modifyDetonateBuffDuration(tool, value));
    }

    private static float applyFinisherDamageModifiers(Player player, float damage) {
        return TcdexTools.foldHeldFloat(player, damage,
                (bridge, tool, value) -> bridge.modifyFinisherDamage(tool, value));
    }

    private static float applyFinisherRadiusModifiers(Player player, float radius) {
        return TcdexTools.foldHeldFloat(player, radius,
                (bridge, tool, value) -> bridge.modifyFinisherRadius(tool, value));
    }

    private static void dispatchChainDetonate(Player player, List<Element> elements, @Nullable LivingEntity center) {
        TcdexTools.dispatchHeld(player, (bridge, tool) -> bridge.onChainDetonate(tool, player, elements, center));
    }

    private static void dispatchChainFinisher(Player player, LivingEntity target, List<Element> elements) {
        TcdexTools.dispatchHeld(player, (bridge, tool) -> bridge.onChainFinisher(tool, player, target, elements));
    }

    /** 计算连携/终结与元素能量、超越融合后的伤害倍率 */
    private static float getFusionMultiplier(Player player) {
        float multiplier = 1.0f;
        if (ElementEnergyManager.getEnergy(player) >= ElementEnergyManager.MAX_ENERGY) {
            multiplier += 0.25f;
        }
        if (TranscendenceManager.isReady(player) || TranscendenceManager.isActive(player, player.level().getGameTime())) {
            multiplier += 0.25f;
        }
        return multiplier;
    }

    /** 连携引爆/终结后反哺元素能量与超越能量 */
    private static void grantFusionResources(Player player, List<Element> elements) {
        ElementEnergyManager.addEnergy(player, 5.0f);
        Element representative = elements.isEmpty() ? null : elements.get(0);
        TranscendenceManager.gainEnergy(player, representative, 2.0f, 2.0f, 1.0f);
    }

    /**
     * 处理客户端发来的连携按键动作。
     *
     * <p><b>服务端节流</b>：恶意/卡顿客户端可能每 tick 洪泛按键包；每次失败的
     * 引爆尝试都要做一次实体解析，成功的还会反哺元素/超越能量。这里按
     * {@link #ACTION_REQUEST_MIN_INTERVAL} 限制请求频率，把权威留在服务端。</p>
     */
    public static boolean handleAction(Player player, ChainActionType action) {
        if (player.level().isClientSide || action == null) {
            return false;
        }
        IPlayerChainData data = PlayerChainCapability.get(player).orElse(null);
        if (data == null) {
            return false;
        }
        long now = player.level().getGameTime();
        long last = data.getLastActionRequestTime();
        if (last != IPlayerChainData.ACTION_NEVER && now - last < ACTION_REQUEST_MIN_INTERVAL) {
            return false;
        }
        data.setLastActionRequestTime(now);

        return switch (action) {
            case DETONATE -> tryDetonate(player);
            case FINISHER -> {
                LivingEntity target = resolveFocusTarget(player, data, FINISHER_MAX_REACH_SQR);
                yield target != null && tryFinisher(player, target);
            }
            case SMART -> {
                LivingEntity target = resolveFocusTarget(player, data, FINISHER_MAX_REACH_SQR);
                if (target != null && IElementalEntity.of(target).isBroken()) {
                    yield tryFinisher(player, target);
                }
                yield tryDetonate(player);
            }
        };
    }

    /**
     * 尝试对破绽目标发动命定终结技。
     *
     * <p>要求目标处于破绽状态；伤害与范围结算与引爆共用
     * {@link ChainPayload}（档位 × 时机 × 融合 × 升格），终结额外享受
     * 双倍基础伤害与 +1 半径，并按破绽来源元素执行专属终结形态。</p>
     */
    public static boolean tryFinisher(Player player, LivingEntity target) {
        if (player.level().isClientSide || target == null || target instanceof Player || !target.isAlive()) {
            return false;
        }
        if (!IElementalEntity.of(target).isBroken()) {
            return false;
        }
        IPlayerChainData data = PlayerChainCapability.get(player).orElse(null);
        if (data == null || !data.isChainActive() || data.getDetonateCooldown() > 0) {
            return false;
        }
        ChainPayload payload = ChainPayload.of(data);
        if (payload == null) {
            return false;
        }

        Level level = player.level();
        long now = level.getGameTime();
        Vec3 center = target.position();

        float tierMult = tierMultiplier(payload.elementCount());
        Momentum momentum = getMomentum(data, now);
        float finisherDamage = (DETONATE_BASE_DAMAGE * 2.0f
                + payload.totalContribution() * DETONATE_CONTRIBUTION_FACTOR)
                * getFusionMultiplier(player) * tierMult * momentum.multiplier() * payload.upgradeMultiplier();
        finisherDamage = applyFinisherDamageModifiers(player, finisherDamage);
        float finisherRadius = applyFinisherRadiusModifiers(player,
                DETONATE_RADIUS + 1.0f + payload.radiusBonus());

        // 以破绽目标为核心结算终结伤害与范围效果（与引爆共用同一条管线）
        applyChainPayload(level, center, payload, finisherDamage, finisherRadius, player);
        playDetonateFeedback(level, center, payload.elements(), payload.tier(), payload.upgraded());
        ChainComboEffects.apply(level, center, payload.elements(), player, true);

        // 按破绽类型执行专属终结演出/效果，并弹字反馈
        Element breakSource = IElementalEntity.of(target).getBreakSource();
        BreakFinisherRegistry.execute(level, player, target, payload.elements(), breakSource);
        sendFinisherFeedback(player, breakSource, payload.elements());

        // 终结后消耗破绽窗口
        grantFusionResources(player, payload.elements());
        dispatchChainFinisher(player, target, payload.elements());
        try {
            GenericChainReactionExecutor.trigger(player, payload.elements(), ChainTriggerTime.FINISHER, target);
        } catch (RuntimeException e) {
            // 防御：终结资源已结算，单个链反应异常不应阻止破绽消耗与清链
            LOGGER.error("[连携] 终结触发通用元素链反应异常", e);
        }
        IElementalEntity.of(target).setBreakTicks(0);
        IElementalEntity.of(target).resetImbalance();

        // 终结后消耗破绽窗口（buff/cooldown 同样走匠魂修正，与引爆共享同一套词条）
        int buffDuration = applyDetonateBuffModifiers(player, CHAIN_BUFF_DURATION);
        int cooldown = applyDetonateCooldownModifiers(player, DETONATE_COOLDOWN);
        consumeChainResources(data, buffDuration, cooldown);
        return true;
    }

    /** 每 tick 维护玩家连携状态 */
    public static void tick(Player player) {
        if (player.level().isClientSide) {
            return;
        }
        IPlayerChainData data = PlayerChainCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        long now = player.level().getGameTime();
        data.removeExpired(now, CHAIN_LIFETIME_TICKS);
        data.tickCooldown();
        data.tickBuff();

        // v2：脱战自动溃散——长时间无元素行为则清空主链/焦点链（设计文档承诺行为）。
        // OUT_OF_COMBAT_CLEAR_TICKS <= 0 视为「关闭脱战溃散」（配置允许 0，
        // 旧实现取 0 时判定恒真、攻击后下一 tick 就清链，连携系统整体失效，见审计 #16）。
        // 旧存档无行为时间戳（ACTION_NEVER）时，把链视为「刚行动过」惰性初始化，
        // 避免重登后首个 tick 整链被清空。
        long lastAction = data.getLastActionTime();
        if (data.isChainActive() && lastAction == IPlayerChainData.ACTION_NEVER) {
            data.markAction(now);
            lastAction = now;
        }
        if (OUT_OF_COMBAT_CLEAR_TICKS > 0
                && data.isChainActive()
                && now - lastAction > OUT_OF_COMBAT_CLEAR_TICKS) {
            data.clearMainChain();
            data.clearFocusChain();
        }

        // 每 10 tick 同步一次连携状态给客户端 HUD（v2 附带时机/档位/升格数据）
        if (now % 10 == 0 && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            Momentum momentum = getMomentum(data, now);
            PacketHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new ChainStateSyncPacket(
                            data.getMainChain(),
                            data.getFocusChain(),
                            data.getGroupOverflow(),
                            data.getDetonateCooldown(),
                            data.getChainBuffTicks(),
                            momentum.phase().ordinal(),
                            momentum.multiplier(),
                            (byte) chainTier(data.getDistinctElementCount()),
                            data.getGroupOverflow() >= OVERFLOW_FULL_THRESHOLD));
        }
    }

    // ===== v2：反馈弹字 =====

    /** 引爆档位反馈：档位名 + 升格标记 */
    private static void sendTierFeedback(Player player, int distinctElements, boolean upgraded) {
        Component text;
        int color;
        if (distinctElements >= 6) {
            text = Component.literal("原命崩解");
            color = 0xFFB455FF;
        } else if (distinctElements >= 4) {
            text = Component.literal("元素风暴");
            color = 0xFFFFC94D;
        } else {
            text = Component.literal("连携引爆");
            color = 0xFFF2F2F2;
        }
        if (upgraded) {
            text = text.copy().append(" ◆升格◆");
        }
        sendFeedback(player, text, color, ChainFeedbackPacket.KIND_TIER);
    }

    /** 终结技反馈：链组合名称优先，其次破绽来源元素着色 */
    private static void sendFinisherFeedback(Player player, @Nullable Element breakSource,
                                             List<Element> elements) {
        String name = BreakFinisherRegistry.finisherName(breakSource, elements);
        int color = breakSource != null ? breakSource.getColor() : 0xFFF2F2F2;
        sendFeedback(player, Component.literal(name), color, ChainFeedbackPacket.KIND_FINISHER);
    }

    private static void sendFeedback(Player player, Component text, int color, int kind) {
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            PacketHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new ChainFeedbackPacket(text, color, kind));
        }
    }

    /**
     * 解析当前焦点目标（供智能键/终结键与引爆中心使用）。
     *
     * <p>校验四项：存活、未移除、在指定距离内、<b>UUID 与记录一致</b>。
     * 最后一项不可省：Minecraft 会复用实体 id，玩家死亡/目标死亡后陈旧 id
     * 可能解析到一个毫不相关的新生怪物并对其发动终结技。</p>
     *
     * @param maxReachSqr 最大距离的平方（终结用 {@link #FINISHER_MAX_REACH_SQR}，
     *                    引爆用 {@link #DETONATE_FOCUS_MAX_REACH_SQR}）
     */
    @Nullable
    private static LivingEntity resolveFocusTarget(Player player, @Nullable IPlayerChainData data,
                                                   float maxReachSqr) {
        if (data == null || data.getFocusTargetEntityId() == IPlayerChainData.NO_FOCUS) {
            return null;
        }
        if (!(player.level().getEntity(data.getFocusTargetEntityId()) instanceof LivingEntity living)) {
            return null;
        }
        UUID expected = data.getFocusTargetUuid();
        if (expected != null && !expected.equals(living.getUUID())) {
            return null; // 实体 id 已被复用，记录失效
        }
        if (!living.isAlive() || living.isRemoved() || living instanceof Player) {
            return null;
        }
        return living.distanceToSqr(player) <= maxReachSqr ? living : null;
    }
}
