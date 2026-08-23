package org.tp.tcdex.affinity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementCategory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 基于玩家元素亲和的“元素共鸣”管理器。
 *
 * <p>当前版本支持内置共鸣：
 * <ul>
 *   <li>同分类共鸣：光能 / 暗影 / 中性 / 特殊</li>
 *   <li>对立共鸣：光暗共鸣</li>
 *   <li>特殊共鸣：棱镜回响 / 月之回响</li>
 *   <li>三元素共鸣：原命共鸣</li>
 * </ul>
 * 附属 Mod 可通过 {@link #register} 注册自定义共鸣。</p>
 */
public final class AffinityResonanceManager {

    public record ActiveResonance(String id, String name, String description) {
    }

    private record Definition(String id, String name, String description,
                              Matcher matcher,
                              float reactionDamage,
                              float energyGain,
                              float chainContribution,
                              float statusDuration,
                              float shieldEfficiency) {
    }

    @FunctionalInterface
    private interface Matcher {
        boolean matches(@Nullable Element primary, List<Element> secondary);
    }

    private static final List<Definition> DEFINITIONS = new ArrayList<>();

    static {
        registerDefaults();
    }

    private AffinityResonanceManager() {
    }

    // ===== 注册与查询 =====

    /**
     * 注册自定义元素共鸣。
     * 附属 Mod 可传入 matcher 与各系数（1.0 = 不生效）。
     */
    public static void register(String id, String name, String description,
                                java.util.function.BiPredicate<Element, List<Element>> matcher,
                                float reactionDamage, float energyGain, float chainContribution,
                                float statusDuration, float shieldEfficiency) {
        DEFINITIONS.add(new Definition(id, name, description,
                (primary, secondary) -> matcher.test(primary, secondary),
                reactionDamage, energyGain, chainContribution, statusDuration, shieldEfficiency));
    }

    /** 设置亲和后播放共鸣激活反馈（服务端） */
    public static void playActivationEffect(Player player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FIREWORK,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    30, 0.4, 0.5, 0.4, 0.08);
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8F, 1.2F);
        }
    }

    /** 获取玩家当前激活的全部元素共鸣 */
    public static List<ActiveResonance> getActive(Player player) {
        IElementAffinity affinity = ElementAffinityManager.get(player);
        return getActive(affinity);
    }

    public static List<ActiveResonance> getActive(@Nullable IElementAffinity affinity) {
        List<ActiveResonance> active = new ArrayList<>();
        if (affinity == null) {
            return active;
        }
        Element primary = affinity.getPrimary();
        List<Element> secondary = affinity.getSecondary();
        for (Definition definition : DEFINITIONS) {
            if (definition.matcher().matches(primary, secondary)) {
                active.add(new ActiveResonance(definition.id(), definition.name(), definition.description()));
            }
        }
        return active;
    }

    /** 获取玩家激活的共鸣 id 列表 */
    public static List<String> getActiveIds(Player player) {
        return getActive(player).stream().map(ActiveResonance::id).toList();
    }

    // ===== 修改器 =====

    public static float getReactionDamageMultiplier(Player player) {
        return activeMultiplier(player, Definition::reactionDamage);
    }

    public static float getEnergyGainMultiplier(Player player) {
        return activeMultiplier(player, Definition::energyGain);
    }

    public static float getChainContributionMultiplier(Player player) {
        return activeMultiplier(player, Definition::chainContribution);
    }

    public static float getStatusDurationMultiplier(Player player) {
        return activeMultiplier(player, Definition::statusDuration);
    }

    public static float getShieldEfficiencyMultiplier(Player player) {
        return activeMultiplier(player, Definition::shieldEfficiency);
    }

    private static float activeMultiplier(Player player, java.util.function.ToDoubleFunction<Definition> extractor) {
        IElementAffinity affinity = ElementAffinityManager.get(player);
        if (affinity == null) {
            return 1.0f;
        }
        float multiplier = 1.0f;
        Element primary = affinity.getPrimary();
        List<Element> secondary = affinity.getSecondary();
        for (Definition definition : DEFINITIONS) {
            if (definition.matcher().matches(primary, secondary)) {
                multiplier *= (float) extractor.applyAsDouble(definition);
            }
        }
        return Math.min(2.0f, Math.max(0.1f, multiplier));
    }

    // ===== 内置共鸣 =====

    private static void registerDefaults() {
        // 同分类共鸣
        register("light", "光能共鸣", "主/副亲和均为光能元素：反应伤害 +8%",
                (p, s) -> hasCategory(p, s, ElementCategory.LIGHT),
                1.08f, 1.0f, 1.0f, 1.0f, 1.0f);

        register("dark", "暗影共鸣", "主/副亲和均为暗影元素：元素状态时长 +15%",
                (p, s) -> hasCategory(p, s, ElementCategory.DARK),
                1.0f, 1.0f, 1.0f, 1.15f, 1.0f);

        register("neutral", "中性共鸣", "主/副亲和均为中性元素：能量获取 +10%",
                (p, s) -> hasCategory(p, s, ElementCategory.NEUTRAL),
                1.0f, 1.10f, 1.0f, 1.0f, 1.0f);

        register("special", "特殊共鸣", "主/副亲和均为特殊元素：破盾效率 +10%",
                (p, s) -> hasCategory(p, s, ElementCategory.SPECIAL),
                1.0f, 1.0f, 1.0f, 1.0f, 1.10f);

        // 对立共鸣
        register("light_dark", "光暗共鸣", "同时拥有光能与暗影亲和：反应伤害 +12%",
                (p, s) -> hasCategory(p, s, ElementCategory.LIGHT) && hasCategory(p, s, ElementCategory.DARK),
                1.12f, 1.0f, 1.0f, 1.0f, 1.0f);

        // 特殊元素共鸣
        register("prism_echo", "棱镜回响", "亲和中包含棱镜：破盾效率 +10%",
                (p, s) -> hasElement(p, s, org.tp.tcdex.element.Elements.PRISM),
                1.0f, 1.0f, 1.0f, 1.0f, 1.10f);

        register("moon_echo", "月之回响", "亲和中包含月：反应链更容易形成",
                (p, s) -> hasElement(p, s, org.tp.tcdex.element.Elements.MOON),
                1.05f, 1.0f, 1.10f, 1.0f, 1.0f);

        // 三元素共鸣
        register("trinity", "原命共鸣", "拥有主亲和 + 至少两个辅助亲和：连携贡献 +10%，能量获取 +5%",
                (p, s) -> distinctAffinityCount(p, s) >= 3,
                1.05f, 1.05f, 1.10f, 1.0f, 1.0f);
    }

    private static boolean hasCategory(@Nullable Element primary, List<Element> secondary, ElementCategory category) {
        if (primary != null && primary.getCategory() == category) {
            return true;
        }
        for (Element element : secondary) {
            if (element != null && element.getCategory() == category) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasElement(@Nullable Element primary, List<Element> secondary, Element target) {
        if (primary != null && primary.equals(target)) {
            return true;
        }
        return secondary.contains(target);
    }

    private static int distinctAffinityCount(@Nullable Element primary, List<Element> secondary) {
        List<Element> all = new ArrayList<>();
        if (primary != null) {
            all.add(primary);
        }
        for (Element element : secondary) {
            if (element != null && !all.contains(element)) {
                all.add(element);
            }
        }
        return all.size();
    }
}
