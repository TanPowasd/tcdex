package org.tp.tcdex.domain.progression;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementCategory;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * 玩家个人元素亲和共鸣注册表与倍率汇总（主/副亲和元素组合被动共鸣）。
 */
public final class PersonalAffinityResonance {

    private static final float MIN_MULT = 0.1f;
    private static final float MAX_MULT = 2.0f;

    public record Resonance(
            String id,
            String name,
            Predicate<Set<Element>> condition,
            float reactionDamageBonus,
            float statusDurationBonus,
            float energyGainBonus,
            float shieldEfficiencyBonus,
            float chainContributionBonus
    ) {
        public Resonance {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(condition, "condition");
        }
    }

    private static final List<Resonance> RESONANCES = new CopyOnWriteArrayList<>();

    static {
        register(new Resonance("light", "光能共鸣",
                set -> countCategory(set, ElementCategory.LIGHT) >= 2,
                0.08f, 0.0f, 0.0f, 0.0f, 0.0f));
        register(new Resonance("dark", "暗影共鸣",
                set -> countCategory(set, ElementCategory.DARK) >= 2,
                0.0f, 0.15f, 0.0f, 0.0f, 0.0f));
        register(new Resonance("neutral", "中性共鸣",
                set -> countCategory(set, ElementCategory.NEUTRAL) >= 2,
                0.0f, 0.0f, 0.10f, 0.0f, 0.0f));
        register(new Resonance("special", "特殊共鸣",
                set -> countCategory(set, ElementCategory.SPECIAL) >= 1,
                0.0f, 0.0f, 0.0f, 0.10f, 0.0f));
        register(new Resonance("light_dark", "光暗调和",
                set -> countCategory(set, ElementCategory.LIGHT) >= 1
                        && countCategory(set, ElementCategory.DARK) >= 1,
                0.12f, 0.0f, 0.0f, 0.0f, 0.0f));
        register(new Resonance("prism_echo", "棱镜回响",
                set -> set.contains(Elements.PRISM),
                0.0f, 0.0f, 0.0f, 0.10f, 0.0f));
        register(new Resonance("moon_echo", "月蚀回响",
                set -> set.contains(Elements.MOON),
                0.05f, 0.0f, 0.0f, 0.0f, 0.10f));
        register(new Resonance("trinity", "三相共鸣",
                set -> set.size() >= 3,
                0.05f, 0.0f, 0.05f, 0.0f, 0.10f));
    }

    private PersonalAffinityResonance() {
    }

    private static int countCategory(Set<Element> elements, ElementCategory category) {
        int count = 0;
        for (Element el : elements) {
            if (ElementRegistry.getCategory(el) == category) {
                count++;
            }
        }
        return count;
    }

    public static void register(Resonance resonance) {
        if (resonance != null) {
            RESONANCES.removeIf(r -> r.id().equals(resonance.id()));
            RESONANCES.add(resonance);
        }
    }

    public static List<Resonance> getAll() {
        return Collections.unmodifiableList(RESONANCES);
    }

    public static List<Resonance> getActive(@Nullable Player player) {
        Set<Element> affinities = AffinityService.getAllAffinities(player);
        if (affinities.isEmpty()) {
            return List.of();
        }
        List<Resonance> active = new ArrayList<>();
        for (Resonance resonance : RESONANCES) {
            if (resonance.condition().test(affinities)) {
                active.add(resonance);
            }
        }
        return active;
    }

    public static List<String> getActiveNames(@Nullable Player player) {
        List<Resonance> active = getActive(player);
        if (active.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>(active.size());
        for (Resonance r : active) {
            names.add(r.name());
        }
        return names;
    }

    public static float getReactionDamageMultiplier(@Nullable Player player) {
        float sum = 1.0f;
        for (Resonance r : getActive(player)) {
            sum += r.reactionDamageBonus();
        }
        return clamp(sum);
    }

    public static float getStatusDurationMultiplier(@Nullable Player player) {
        float sum = 1.0f;
        for (Resonance r : getActive(player)) {
            sum += r.statusDurationBonus();
        }
        return clamp(sum);
    }

    public static float getEnergyGainMultiplier(@Nullable Player player) {
        float sum = 1.0f;
        for (Resonance r : getActive(player)) {
            sum += r.energyGainBonus();
        }
        return clamp(sum);
    }

    public static float getShieldEfficiencyMultiplier(@Nullable Player player) {
        float sum = 1.0f;
        for (Resonance r : getActive(player)) {
            sum += r.shieldEfficiencyBonus();
        }
        return clamp(sum);
    }

    public static float getChainContributionMultiplier(@Nullable Player player) {
        float sum = 1.0f;
        for (Resonance r : getActive(player)) {
            sum += r.chainContributionBonus();
        }
        return clamp(sum);
    }

    public static void playActivationEffect(@Nullable Player player) {
        if (player == null || player.level().isClientSide || getActive(player).isEmpty()) {
            return;
        }
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FIREWORK,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    30, 0.5, 0.5, 0.5, 0.08);
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8F, 1.3F);
        }
    }

    private static float clamp(float value) {
        return Math.max(MIN_MULT, Math.min(MAX_MULT, value));
    }
}
