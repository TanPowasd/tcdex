package org.tp.tcdex.artifact;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
/**
 * 圣遗物管理器：读取玩家已装备的 Curios 圣遗物并汇总属性。
 *
 * <p><b>为什么需要缓存</b>：{@code getTotalStat} 会做一次 Curios 能力查询 + 5 个槽位遍历 +
 * 每件圣遗物的 NBT 解析。它的调用点全都在热路径上：
 * {@code LightLevelManager.getPlayerAttackLightLevel}（每次伤害事件 + 每帧 HUD）、
 * {@code ElementalMasteryManager.getMastery}（每次元素反应结算）、
 * {@code ElementEnergyManager.getRechargeEfficiency}（每次充能）。
 * 一次攻击可能触发十几次相同查询。</p>
 *
 * <p>现在按「玩家 UUID + gameTime tick」缓存整套属性：同一 tick 内的重复查询直接命中缓存，
 * 换装/摘取圣遗物最迟下一 tick 生效（对玩家不可感知）。玩家登出时清理条目。</p>
 */
public final class ArtifactManager {

    private static final String[] SLOT_IDS = {
            "artifact_flower",
            "artifact_plume",
            "artifact_sands",
            "artifact_goblet",
            "artifact_circlet"
    };

    /** 每玩家的属性快照缓存 */
    private static final Map<UUID, StatSnapshot> CACHE = new HashMap<>();

    private ArtifactManager() {
    }

    /** 某一 tick 的属性快照 */
    private record StatSnapshot(long tick, Map<ArtifactStat, Float> stats) {
    }

    /** 获取玩家已装备的全部圣遗物（Curios 未安装时返回空列表） */
    public static List<ItemStack> getEquippedArtifacts(Player player) {
        List<ItemStack> result = new ArrayList<>();
        if (player == null || !ModList.get().isLoaded("curios")) {
            return result;
        }
        CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            for (String slot : SLOT_IDS) {
                for (SlotResult slotResult : handler.findCurios(slot)) {
                    result.add(slotResult.stack());
                }
            }
        });
        return result;
    }

    /**
     * 获取某类圣遗物属性总值（按 tick 缓存）。
     */
    public static float getTotalStat(Player player, ArtifactStat stat) {
        if (player == null || stat == null) {
            return 0.0f;
        }
        return snapshot(player).stats().getOrDefault(stat, 0.0f);
    }

    /** 取得（或重建）该玩家本 tick 的属性快照 */
    private static StatSnapshot snapshot(Player player) {
        long tick = player.level().getGameTime();
        UUID id = player.getUUID();
        StatSnapshot cached = CACHE.get(id);
        if (cached != null && cached.tick() == tick) {
            return cached;
        }
        Map<ArtifactStat, Float> stats = new EnumMap<>(ArtifactStat.class);
        for (ItemStack stack : getEquippedArtifacts(player)) {
            for (ArtifactStat stat : ArtifactStat.values()) {
                float value = ArtifactItem.getStat(stack, stat);
                if (value != 0.0f) {
                    stats.merge(stat, value, Float::sum);
                }
            }
        }
        StatSnapshot fresh = new StatSnapshot(tick, stats);
        CACHE.put(id, fresh);
        return fresh;
    }

    /** 清除某玩家缓存（登出 / 换维度） */
    public static void clearCache(UUID playerId) {
        CACHE.remove(playerId);
    }

    /** 清空全部缓存（服务端停止） */
    public static void clearCaches() {
        CACHE.clear();
    }

    // ===== 语义化聚合 =====

    /** 圣遗物提供的元素精通总值 */
    public static int getTotalMastery(Player player) {
        return (int) getTotalStat(player, ArtifactStat.ELEMENTAL_MASTERY);
    }

    /** 圣遗物提供的元素充能效率（百分比小数，如 20 → 0.2） */
    public static float getTotalRechargeEfficiency(Player player) {
        return getTotalStat(player, ArtifactStat.RECHARGE_EFFICIENCY) / 100.0f;
    }

    /** 圣遗物提供的光等总值 */
    public static int getTotalLight(Player player) {
        return (int) getTotalStat(player, ArtifactStat.LIGHT_LEVEL);
    }

    /** 圣遗物提供的元素伤害加成（百分比小数） */
    public static float getTotalElementDamageBonus(Player player) {
        return getTotalStat(player, ArtifactStat.ELEMENTAL_DAMAGE_BONUS) / 100.0f;
    }

    /** 圣遗物提供的护盾加成（百分比小数） */
    public static float getTotalShieldBonus(Player player) {
        return getTotalStat(player, ArtifactStat.SHIELD_BONUS) / 100.0f;
    }

    /** 圣遗物提供的治疗加成（百分比小数） */
    public static float getTotalHealingBonus(Player player) {
        return getTotalStat(player, ArtifactStat.HEALING_BONUS) / 100.0f;
    }
}
