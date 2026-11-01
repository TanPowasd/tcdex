package org.tp.tcdex.domain.difficulty;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 精英怪词缀服务（词缀状态固化在 {@link EntityElementalComponent} 的结构化存档段中，首次进世界仅 roll 一次）。
 */
public final class EliteAffixService {

    public static final float ELITE_CHANCE = 0.15f;
    public static final int MAX_AFFIXES = 2;

    private EliteAffixService() {
    }

    public static void ensureRolledOnSpawn(LivingEntity living) {
        if (living == null || living.level().isClientSide
                || living instanceof Player || !ElementResistanceService.isMonster(living)) {
            return;
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(living);
        if (comp.isEliteRolled()) {
            return;
        }
        comp.setEliteRolled(true);
        if (living.getRandom().nextFloat() >= ELITE_CHANCE) {
            return;
        }

        EliteAffix[] values = EliteAffix.values();
        int count = 1 + living.getRandom().nextInt(MAX_AFFIXES);
        for (int i = 0; i < count; i++) {
            EliteAffix affix = values[living.getRandom().nextInt(values.length)];
            if (comp.eliteAffixIds().contains(affix.id())) {
                continue;
            }
            comp.addEliteAffixId(affix.id());
            affix.onSpawn(living);
        }
    }

    public static List<EliteAffix> getAffixes(LivingEntity entity) {
        Set<String> ids = ElementalEntityAccess.of(entity).eliteAffixIds();
        if (ids.isEmpty()) {
            return List.of();
        }
        List<EliteAffix> list = new ArrayList<>(ids.size());
        for (String id : ids) {
            EliteAffix affix = EliteAffix.fromId(id);
            if (affix != null && !list.contains(affix)) {
                list.add(affix);
            }
        }
        return list;
    }

    public static void tickEntity(LivingEntity entity, EntityElementalComponent comp) {
        if (comp.eliteAffixIds().isEmpty()) {
            return;
        }
        for (String id : comp.eliteAffixIds()) {
            EliteAffix affix = EliteAffix.fromId(id);
            if (affix != null) {
                affix.onTick(entity);
            }
        }
    }

    public static void onDealDamage(LivingEntity attacker, float amount) {
        Set<String> ids = ElementalEntityAccess.of(attacker).eliteAffixIds();
        if (ids.isEmpty() || amount <= 0.0f) {
            return;
        }
        for (String id : ids) {
            EliteAffix affix = EliteAffix.fromId(id);
            if (affix != null) {
                affix.onDealDamage(attacker, amount);
            }
        }
    }

    public static void onDeath(LivingEntity entity) {
        Set<String> ids = ElementalEntityAccess.of(entity).eliteAffixIds();
        if (ids.isEmpty()) {
            return;
        }
        for (String id : ids) {
            EliteAffix affix = EliteAffix.fromId(id);
            if (affix != null) {
                affix.onDeath(entity);
            }
        }
    }
}
