package org.tp.tcdex.difficulty;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.ElementManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 精英怪词缀：怪物<b>首次</b>生成时随机获得词缀，并驱动词缀效果。
 *
 * <p><b>只 roll 一次</b>：词缀结果写入实体持久数据并以 {@link #ROLLED_TAG} 标记。
 * 旧实现在每个 {@code EntityJoinLevelEvent} 都重新 roll——区块卸载重载、跨维度传送
 * 都会让同一只怪重抽词缀，并<b>重复叠加</b> {@code onSpawn} 效果
 * （例如 BARRIER 的吸收护盾会每次进入区块再加一层）。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EliteAffixEvents {

    /** 词缀列表（逗号分隔的词缀 id） */
    private static final String AFFIX_TAG = "tcdex_elite_affixes";
    /** 已完成 roll 的标记：区分「roll 过但没中精英」与「从未 roll」 */
    private static final String ROLLED_TAG = "tcdex_elite_rolled";
    /** 成为精英的概率 */
    private static final float ELITE_CHANCE = 0.15f;
    /** 词缀数量上限（1~2 条） */
    private static final int MAX_AFFIXES = 2;

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        if (living instanceof Player || !ElementManager.isMonster(living)) {
            return;
        }
        CompoundTag data = living.getPersistentData();
        if (data.getBoolean(ROLLED_TAG)) {
            return; // 已经决定过词缀（含「未中精英」），不再重抽
        }
        data.putBoolean(ROLLED_TAG, true);

        if (living.getRandom().nextFloat() >= ELITE_CHANCE) {
            return;
        }
        EliteAffix[] values = EliteAffix.values();
        int count = 1 + living.getRandom().nextInt(MAX_AFFIXES);
        List<String> affixes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            EliteAffix affix = values[living.getRandom().nextInt(values.length)];
            if (affixes.contains(affix.getId())) {
                continue;
            }
            affixes.add(affix.getId());
            affix.onSpawn(living);
        }
        if (!affixes.isEmpty()) {
            data.putString(AFFIX_TAG, String.join(",", affixes));
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        for (EliteAffix affix : getAffixes(entity)) {
            affix.onTick(entity);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        for (EliteAffix affix : getAffixes(event.getEntity())) {
            affix.onDeath(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide || event.isCanceled()) {
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            for (EliteAffix affix : getAffixes(attacker)) {
                affix.onDealDamage(attacker, event.getAmount());
            }
        }
    }

    /** 读取实体已固化的词缀列表（无词缀返回空列表） */
    private static List<EliteAffix> getAffixes(LivingEntity entity) {
        CompoundTag data = entity.getPersistentData();
        String raw = data.getString(AFFIX_TAG);
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<EliteAffix> result = new ArrayList<>(2);
        for (String id : raw.split(",")) {
            EliteAffix affix = EliteAffix.fromId(id.trim());
            if (affix != null && !result.contains(affix)) {
                result.add(affix);
            }
        }
        return result;
    }
}
