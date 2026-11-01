package org.tp.tcdex.domain.artifact;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.api.artifact.ArtifactStat;
import org.tp.tcdex.api.spi.ArtifactSlotBridge;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.List;

/**
 * 圣遗物属性汇总与按 Tick 会话缓存服务（零外部 Mod 导入，缓存直接随 {@link PlayerCombatProfile} 生命周期自然回收）。
 */
public final class ArtifactBonusService {

    private ArtifactBonusService() {
    }

    public static List<ItemStack> getEquippedArtifacts(@Nullable Player player) {
        if (player == null || !ArtifactSlotBridge.isActive()) {
            return List.of();
        }
        return ArtifactSlotBridge.get().getEquippedArtifacts(player);
    }

    public static float getTotalStat(@Nullable Player player, @Nullable ArtifactStat stat) {
        if (player == null || stat == null || !ArtifactSlotBridge.isActive()) {
            return 0.0f;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            long now = player.level().getGameTime();
            EnumMap<ArtifactStat, Float> cache = profile.artifactStatCache();
            if (profile.artifactCacheTick() != now) {
                cache.clear();
                populate(player, cache);
                profile.setArtifactCacheTick(now);
            }
            return cache.getOrDefault(stat, 0.0f);
        }
        float sum = 0.0f;
        for (ItemStack stack : getEquippedArtifacts(player)) {
            sum += ArtifactItem.getStat(stack, stat);
        }
        return sum;
    }

    private static void populate(Player player, EnumMap<ArtifactStat, Float> out) {
        for (ItemStack stack : getEquippedArtifacts(player)) {
            if (stack.isEmpty() || !stack.hasTag()) {
                continue;
            }
            for (ArtifactStat stat : ArtifactStat.values()) {
                float val = ArtifactItem.getStat(stack, stat);
                if (val != 0.0f) {
                    out.merge(stat, val, Float::sum);
                }
            }
        }
    }

    public static int getTotalMastery(@Nullable Player player) {
        return (int) getTotalStat(player, ArtifactStat.ELEMENTAL_MASTERY);
    }

    public static float getTotalRechargeEfficiency(@Nullable Player player) {
        return getTotalStat(player, ArtifactStat.RECHARGE_EFFICIENCY) / 100.0f;
    }

    public static int getTotalLight(@Nullable Player player) {
        return (int) getTotalStat(player, ArtifactStat.LIGHT_LEVEL);
    }

    public static float getTotalElementDamageBonus(@Nullable Player player) {
        return getTotalStat(player, ArtifactStat.ELEMENTAL_DAMAGE_BONUS) / 100.0f;
    }

    public static float getTotalShieldBonus(@Nullable Player player) {
        return getTotalStat(player, ArtifactStat.SHIELD_BONUS) / 100.0f;
    }

    public static float getTotalHealingBonus(@Nullable Player player) {
        return getTotalStat(player, ArtifactStat.HEALING_BONUS) / 100.0f;
    }
}
