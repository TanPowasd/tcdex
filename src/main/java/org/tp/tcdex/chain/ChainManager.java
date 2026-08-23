package org.tp.tcdex.chain;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.affinity.AffinityResonanceManager;
import org.tp.tcdex.api.ChainTriggerTime;
import org.tp.tcdex.api.ITinkersBridge;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.echo.ElementalEchoManager;
import org.tp.tcdex.energy.ElementEnergyManager;
import org.tp.tcdex.transcendence.TranscendenceManager;
import org.tp.tcdex.element.ElementTraceManager;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.integration.tinkers.TinkersBridgeHolder;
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

/**
 * 连携链核心管理器。
 *
 * <p>负责把元素行为折算成连携贡献、更新主链/焦点链、扫描附近群体连携，
 * 并处理连携引爆、元素风暴、原命崩解、增益和衰减。</p>
 */
public final class ChainManager {

    /** 连携链持续时间（tick），15 秒 */
    public static final int CHAIN_LIFETIME_TICKS = 300;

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
    /** 成长期结束：链刚成型，收益略低，鼓励稍作等待 */
    public static int MOMENTUM_GROWTH_END = 80;
    /** 成熟期结束：最佳引爆窗口终点，此后进入衰退 */
    public static int MOMENTUM_MATURITY_END = 200;
    /** 成长期倍率（刚攒就放） */
    public static float MOMENTUM_GROWTH_MULT = 0.85f;
    /** 成熟期峰值倍率（最佳窗口） */
    public static float MOMENTUM_PEAK_MULT = 1.30f;
    /** 衰退期终点倍率（快烂在手里） */
    public static float MOMENTUM_DECAY_MIN_MULT = 0.70f;

    /** 单条目贡献上限：同一元素反复攻击不能无限堆高引爆伤害 */
    public static float CONTRIBUTION_PER_ENTRY_CAP = 24.0f;

    // ===== v2 档位倍率 =====
    /** 连携引爆 I（1–3 元素） */
    public static final float TIER_1_MULT = 1.0f;
    /** 元素风暴 II（4–5 元素） */
    public static float TIER_2_MULT = 1.35f;
    /** 原命崩解 III（6+ 元素） */
    public static float TIER_3_MULT = 1.8f;

    // ===== v2 升格（群体溢出满槽强化下一次引爆） =====
    /** 升格额外伤害倍率 */
    public static float UPGRADED_DAMAGE_MULT = 1.25f;
    /** 升格半径加成 */
    public static float UPGRADED_RADIUS_BONUS = 2.0f;
    /** 升格领域（风暴/裂隙）时长缩放 */
    public static float UPGRADED_AREA_SCALE = 1.5f;

    /** 群体连携扫描节流间隔（tick）：高频攻击不再每次都做 AABB 扫描 */
    public static int GROUP_SCAN_INTERVAL = 10;

    /** 脱战自动溃散：无任何元素行为持续该时间后清空主链/焦点链 */
    public static int OUT_OF_COMBAT_CLEAR_TICKS = 200;

    /** 终结技最大发动距离（格）的平方 */
    private static final float FINISHER_MAX_REACH_SQR = 16.0f * 16.0f;

    /**
     * 从配置装载连携数值（由 Config.onLoad 调用）。
     *
     * <p>参数依次为：贡献上限、成长期结束、成熟期结束、成长/峰值/衰退谷底倍率、
     * 二档/三档倍率、升格伤害/半径/领域缩放、脱战清空 tick、群体扫描间隔。</p>
     */
    public static void reloadFromConfig(float contributionCap,
                                        int growthEnd, int maturityEnd,
                                        float growthMult, float peakMult, float decayMinMult,
                                        float tier2Mult, float tier3Mult,
                                        float upgradedDamage, float upgradedRadius, float upgradedAreaScale,
                                        int outOfCombatTicks, int groupScanInterval) {
        CONTRIBUTION_PER_ENTRY_CAP = Math.max(1.0f, contributionCap);
        MOMENTUM_GROWTH_END = Math.max(20, growthEnd);
        MOMENTUM_MATURITY_END = Math.max(MOMENTUM_GROWTH_END + 20, maturityEnd);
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
            data.setFocusTargetEntityId(target.getId());
            data.addFocusElement(element, now, weight);
        }

        // v2：群体连携扫描节流——高频攻击不再每次都做 AABB 全实体扫描
        if (now >= data.getNextGroupScanTime()) {
            data.setNextGroupScanTime((int) Math.min(Integer.MAX_VALUE, now + GROUP_SCAN_INTERVAL));
            addGroupContribution(player, data);
        }

        // 链变化时触发通用元素链反应
        List<Element> currentElements = new ArrayList<>();
        for (ChainEntry entry : data.getMainChain()) {
            if (!currentElements.contains(entry.element())) {
                currentElements.add(entry.element());
            }
        }
        GenericChainReactionExecutor.trigger(player, currentElements, ChainTriggerTime.CHAIN_CHANGE, target);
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

        List<ChainEntry> chain = new ArrayList<>(data.getMainChain());
        if (chain.isEmpty()) {
            return false;
        }

        List<Element> elements = new ArrayList<>();
        float totalContribution = 0.0f;
        for (ChainEntry entry : chain) {
            totalContribution += entry.contribution();
            if (!elements.contains(entry.element())) {
                elements.add(entry.element());
            }
        }
        if (elements.isEmpty()) {
            return false;
        }

        // 群体连携溢出：附近敌人身上的元素多样性折算进引爆/终结强度
        // （战前铺场与群体作战的回报；见 addGroupContribution 与 GROUP_OVERFLOW_* 常量）
        float groupOverflow = data.getGroupOverflow();
        totalContribution += groupOverflow * GROUP_OVERFLOW_FACTOR;
        // v2：满槽溢出使下一次引爆「升格」
        boolean upgraded = groupOverflow >= OVERFLOW_FULL_THRESHOLD;

        Level level = player.level();
        long now = level.getGameTime();
        Vec3 center = player.position();
        LivingEntity centerEntity = null;
        if (data.getFocusTargetEntityId() >= 0) {
            var focus = level.getEntity(data.getFocusTargetEntityId());
            if (focus instanceof LivingEntity living && living.isAlive()) {
                centerEntity = living;
                center = living.position();
            }
        }

        // v2 风险回报：档位倍率 × 时机（链龄）倍率 × 升格倍率
        float tierMult = tierMultiplier(elements.size());
        Momentum momentum = getMomentum(data, now);
        float fusionMultiplier = getFusionMultiplier(player);
        float totalDamage = (DETONATE_BASE_DAMAGE + totalContribution * DETONATE_CONTRIBUTION_FACTOR)
                * fusionMultiplier * tierMult * momentum.multiplier();
        if (upgraded) {
            totalDamage *= UPGRADED_DAMAGE_MULT;
        }
        totalDamage = applyDetonateDamageModifiers(player, totalDamage);
        float overflowRadiusBonus = Math.min(groupOverflow * GROUP_OVERFLOW_RADIUS_PER_POINT, GROUP_OVERFLOW_RADIUS_CAP);
        if (upgraded) {
            overflowRadiusBonus += UPGRADED_RADIUS_BONUS;
        }
        float detonateRadius = applyDetonateRadiusModifiers(player, DETONATE_RADIUS + overflowRadiusBonus);
        int buffDuration = applyDetonateBuffModifiers(player, CHAIN_BUFF_DURATION);
        int cooldown = applyDetonateCooldownModifiers(player, DETONATE_COOLDOWN);

        if (elements.size() >= 6) {
            float cataclysmPerHit = CATACLYSM_BASE_DAMAGE * tierMult * momentum.multiplier()
                    * fusionMultiplier * (upgraded ? UPGRADED_DAMAGE_MULT : 1.0f);
            applyCataclysm(level, center, elements, cataclysmPerHit,
                    upgraded ? UPGRADED_AREA_SCALE : 1.0f, player);
        } else {
            applyDetonation(level, center, elements, detonateRadius, totalDamage, player);
            if (elements.size() >= 4) {
                ChainAreaManager.spawnStorm(level, center, elements,
                        upgraded ? UPGRADED_AREA_SCALE : 1.0f, upgraded ? 1.2f : 1.0f);
            }
        }
        // v2：档位化音效 + 元素螺旋粒子柱（升格追加白闪）
        playDetonateFeedback(level, center, elements,
                elements.size() >= 6 ? 3 : elements.size() >= 4 ? 2 : 1, upgraded);
        ChainComboEffects.apply(level, center, elements, player, false);

        // v2：引爆反馈弹字（档位名 + 升格标记）
        sendTierFeedback(player, elements.size(), upgraded);
        grantFusionResources(player, elements);
        dispatchChainDetonate(player, elements, centerEntity);
        GenericChainReactionExecutor.trigger(player, elements, ChainTriggerTime.DETONATE, centerEntity);

        // 清空资源、施加增益、进入自然冷却
        data.clearMainChain();
        data.clearFocusChain();
        data.setGroupOverflow(0.0f);
        data.setChainBuffTicks(buffDuration);
        data.setDetonateCooldown(cooldown);
        return true;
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
        int ageMax = (int) Math.max(0, now - oldest);
        if (ageMax <= MOMENTUM_GROWTH_END) {
            return new Momentum(MomentumPhase.GROWTH, MOMENTUM_GROWTH_MULT, ageMax);
        }
        if (ageMax <= MOMENTUM_MATURITY_END) {
            float t = (ageMax - MOMENTUM_GROWTH_END) / (float) (MOMENTUM_MATURITY_END - MOMENTUM_GROWTH_END);
            return new Momentum(MomentumPhase.MATURITY,
                    MOMENTUM_GROWTH_MULT + (MOMENTUM_PEAK_MULT - MOMENTUM_GROWTH_MULT) * t, ageMax);
        }
        float t = Math.min(1.0f, (ageMax - MOMENTUM_MATURITY_END)
                / (float) (CHAIN_LIFETIME_TICKS - MOMENTUM_MATURITY_END));
        return new Momentum(MomentumPhase.DECLINE,
                MOMENTUM_PEAK_MULT + (MOMENTUM_DECAY_MIN_MULT - MOMENTUM_PEAK_MULT) * t, ageMax);
    }

    /**
     * 普通连携引爆：混合伤害 + 元素扩散。
     *
     * <p>v2：对每个目标<b>单次结算</b>总伤害（多元素逐次 hurt 会被无敌帧吞掉后续伤害）；
     * 使用元素伤害源（与组合效果一致）；应用攻击者光等差修正（与终结技一致，
     * 旧实现只有终结技吃光等——行为不一致）。演出反馈统一由调用方 {@link #playDetonateFeedback} 处理。</p>
     */
    private static void applyDetonation(Level level, Vec3 center, List<Element> elements,
                                        float radius, float totalDamage, @Nullable Player player) {
        AABB box = new AABB(center, center).inflate(radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player))) {
            float lightMult = LightLevelManager.getDealtDamageMultiplier(
                    LightLevelManager.getPlayerAttackLightLevel(player),
                    LightLevelManager.getMonsterLightLevel(target));
            float damage = Math.max(1.0f, totalDamage / elements.size()) * lightMult;
            target.hurt(ModDamageSources.element(player, elements.get(0)), damage);
            for (Element element : elements) {
                IElementalEntity.of(target).addElementState(element, DIFFUSION_STACKS, DIFFUSION_DURATION);
            }
        }
        // 元素痕迹：引爆位置留下短时元素区域
        if (level instanceof ServerLevel serverLevel) {
            for (Element element : elements) {
                ElementTraceManager.spawn(serverLevel, BlockPos.containing(center), element,
                        org.tp.tcdex.element.ElementTraceManager.DEFAULT_DURATION);
            }
        }
    }

    /** 原命崩解：大范围全元素爆发 + 清除残响 + 生成原命裂隙 */
    private static void applyCataclysm(Level level, Vec3 center, List<Element> elements,
                                       float perHitDamage, float areaDurationScale, @Nullable Player player) {
        AABB box = new AABB(center, center).inflate(CATACLYSM_RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player))) {
            float lightMult = player != null
                    ? LightLevelManager.getDealtDamageMultiplier(
                            LightLevelManager.getPlayerAttackLightLevel(player),
                            LightLevelManager.getMonsterLightLevel(target))
                    : 1.0f;
            // 单次结算总伤害（逐元素 hurt 会被无敌帧吞掉后续伤害），元素印记照常逐个施加
            float total = Math.max(elements.size(), perHitDamage * lightMult * elements.size());
            target.hurt(player != null
                    ? ModDamageSources.element(player, elements.get(0))
                    : target.damageSources().magic(), total);
            for (Element element : elements) {
                IElementalEntity.of(target).addElementState(element, DIFFUSION_STACKS, DIFFUSION_DURATION);
            }
        }
        ElementalEchoManager.clearNear(level, BlockPos.containing(center), CATACLYSM_RADIUS);
        ChainAreaManager.spawnRift(level, center, elements, areaDurationScale, 1.0f);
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
                if (element != null) {
                    nearbyElements.add(element);
                }
            }
        }
        if (!nearbyElements.isEmpty()) {
            data.addGroupOverflow(nearbyElements.size() * GROUP_DISTINCT_CONTRIBUTION);
        }
    }

   
    // ===== 匠魂词条 Hook 派发 =====

    private static float applyChainContributionModifiers(Player player, Element element,
                                                         ElementActionType actionType, float contribution) {
        if (!TinkersBridgeHolder.isAvailable()) {
            return contribution;
        }
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) {
                contribution = bridge.modifyChainContribution(stack, element, actionType, contribution);
            }
        }
        return contribution;
    }

    private static float applyDetonateDamageModifiers(Player player, float damage) {
        if (!TinkersBridgeHolder.isAvailable()) return damage;
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) damage = bridge.modifyDetonateDamage(stack, damage);
        }
        return damage;
    }

    private static float applyDetonateRadiusModifiers(Player player, float radius) {
        if (!TinkersBridgeHolder.isAvailable()) return radius;
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) radius = bridge.modifyDetonateRadius(stack, radius);
        }
        return radius;
    }

    private static int applyDetonateCooldownModifiers(Player player, int cooldown) {
        if (!TinkersBridgeHolder.isAvailable()) return cooldown;
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) cooldown = bridge.modifyDetonateCooldown(stack, cooldown);
        }
        return cooldown;
    }

    private static int applyDetonateBuffModifiers(Player player, int duration) {
        if (!TinkersBridgeHolder.isAvailable()) return duration;
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) duration = bridge.modifyDetonateBuffDuration(stack, duration);
        }
        return duration;
    }

    private static float applyFinisherDamageModifiers(Player player, float damage) {
        if (!TinkersBridgeHolder.isAvailable()) return damage;
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) damage = bridge.modifyFinisherDamage(stack, damage);
        }
        return damage;
    }

    private static float applyFinisherRadiusModifiers(Player player, float radius) {
        if (!TinkersBridgeHolder.isAvailable()) return radius;
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) radius = bridge.modifyFinisherRadius(stack, radius);
        }
        return radius;
    }

    private static void dispatchChainDetonate(Player player, List<Element> elements, @Nullable LivingEntity center) {
        if (!TinkersBridgeHolder.isAvailable()) return;
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) {
                bridge.onChainDetonate(stack, player, elements, center);
            }
        }
    }

    private static void dispatchChainFinisher(Player player, LivingEntity target, List<Element> elements) {
        if (!TinkersBridgeHolder.isAvailable()) return;
        ITinkersBridge bridge = TinkersBridgeHolder.get();
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (bridge.isUsableTinkersTool(stack)) {
                bridge.onChainFinisher(stack, player, target, elements);
            }
        }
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

    /** 处理客户端发来的连携按键动作 */
    public static boolean handleAction(Player player, ChainActionType action) {
        if (player.level().isClientSide) {
            return false;
        }
        return switch (action) {
            case DETONATE -> tryDetonate(player);
            case FINISHER -> {
                IPlayerChainData data = PlayerChainCapability.get(player).orElse(null);
                LivingEntity target = resolveFocusTarget(player, data);
                yield target != null && tryFinisher(player, target);
            }
            case SMART -> {
                IPlayerChainData data = PlayerChainCapability.get(player).orElse(null);
                LivingEntity target = resolveFocusTarget(player, data);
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
     * <p>要求目标处于破绽状态；根据连携中不同元素数量决定普通终结、
     * 元素风暴或原命崩解，并清空连携资源。</p>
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

        List<ChainEntry> chain = new ArrayList<>(data.getMainChain());
        List<Element> elements = new ArrayList<>();
        float totalContribution = 0.0f;
        for (ChainEntry entry : chain) {
            totalContribution += entry.contribution();
            if (!elements.contains(entry.element())) {
                elements.add(entry.element());
            }
        }
        if (elements.isEmpty()) {
            return false;
        }

        // 群体连携溢出：附近敌人身上的元素多样性折算进引爆/终结强度
        // （战前铺场与群体作战的回报；见 addGroupContribution 与 GROUP_OVERFLOW_* 常量）
        float groupOverflow = data.getGroupOverflow();
        totalContribution += groupOverflow * GROUP_OVERFLOW_FACTOR;
        boolean upgraded = groupOverflow >= OVERFLOW_FULL_THRESHOLD;

        Level level = player.level();
        long now = level.getGameTime();
        Vec3 center = target.position();

        // v2 风险回报：档位 × 时机 × 升格；光等差修正由 applyDetonation 按目标统一结算
        float tierMult = tierMultiplier(elements.size());
        Momentum momentum = getMomentum(data, now);
        float finisherDamage = (DETONATE_BASE_DAMAGE * 2.0f + totalContribution * DETONATE_CONTRIBUTION_FACTOR)
                * getFusionMultiplier(player) * tierMult * momentum.multiplier();
        if (upgraded) {
            finisherDamage *= UPGRADED_DAMAGE_MULT;
        }
        finisherDamage = applyFinisherDamageModifiers(player, finisherDamage);
        float finisherOverflowRadius = Math.min(groupOverflow * GROUP_OVERFLOW_RADIUS_PER_POINT, GROUP_OVERFLOW_RADIUS_CAP);
        if (upgraded) {
            finisherOverflowRadius += UPGRADED_RADIUS_BONUS;
        }
        float finisherRadius = applyFinisherRadiusModifiers(player, DETONATE_RADIUS + 1.0f + finisherOverflowRadius);

        // 以破绽目标为核心造成终结伤害与范围效果
        applyDetonation(level, center, elements, finisherRadius, finisherDamage, player);
        if (elements.size() >= 6) {
            float cataclysmPerHit = CATACLYSM_BASE_DAMAGE * tierMult * momentum.multiplier()
                    * getFusionMultiplier(player) * (upgraded ? UPGRADED_DAMAGE_MULT : 1.0f);
            applyCataclysm(level, center, elements, cataclysmPerHit,
                    upgraded ? UPGRADED_AREA_SCALE : 1.0f, player);
        } else if (elements.size() >= 4) {
            ChainAreaManager.spawnStorm(level, center, elements,
                    upgraded ? UPGRADED_AREA_SCALE : 1.0f, upgraded ? 1.2f : 1.0f);
        }
        playDetonateFeedback(level, center, elements,
                elements.size() >= 6 ? 3 : elements.size() >= 4 ? 2 : 1, upgraded);
        ChainComboEffects.apply(level, center, elements, player, true);

        // v2：按破绽类型执行专属终结演出/效果，并弹字反馈
        Element breakSource = IElementalEntity.of(target).getBreakSource();
        BreakFinisherRegistry.execute(level, player, target, elements, breakSource);
        sendFinisherFeedback(player, breakSource, elements);

        // 终结后消耗破绽窗口
        dispatchChainFinisher(player, target, elements);
        GenericChainReactionExecutor.trigger(player, elements, ChainTriggerTime.FINISHER, target);
        IElementalEntity.of(target).setBreakTicks(0);
        IElementalEntity.of(target).resetImbalance();

        data.clearMainChain();
        data.clearFocusChain();
        data.setGroupOverflow(0.0f);
        data.setChainBuffTicks(CHAIN_BUFF_DURATION);
        data.setDetonateCooldown(DETONATE_COOLDOWN);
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

        // v2：脱战自动溃散——长时间无元素行为则清空主链/焦点链（设计文档承诺行为）
        long lastAction = data.getLastActionTime();
        if (data.isChainActive()
                && (lastAction == IPlayerChainData.ACTION_NEVER || now - lastAction > OUT_OF_COMBAT_CLEAR_TICKS)) {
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
     * 解析当前焦点目标（供智能键/终结键使用）。
     *
     * <p>v2：校验存活、未移除且在终结技发动距离内——旧实现会对手持的
     * 死亡/超远焦点目标照常尝试终结。</p>
     */
    @Nullable
    private static LivingEntity resolveFocusTarget(Player player, @Nullable IPlayerChainData data) {
        if (data == null || data.getFocusTargetEntityId() < 0) {
            return null;
        }
        if (player.level().getEntity(data.getFocusTargetEntityId()) instanceof LivingEntity living
                && living.isAlive() && !living.isRemoved()
                && living.distanceToSqr(player) <= FINISHER_MAX_REACH_SQR) {
            return living;
        }
        return null;
    }
}
