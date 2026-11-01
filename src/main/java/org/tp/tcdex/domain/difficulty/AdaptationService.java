package org.tp.tcdex.domain.difficulty;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

import java.util.Iterator;
import java.util.Map;

/**
 * 怪物元素适应服务：一手元素受击逐步积累对应元素抗性（上限 50%），每秒自然衰减 1%。
 */
public final class AdaptationService {

    public static final float ADAPTATION_PER_HIT = 0.02f;
    public static final float ADAPTATION_CAP = 0.5f;
    public static final float DECAY_PER_SECOND = 0.01f;

    private AdaptationService() {
    }

    public static void onLivingDamage(LivingEntity target, DamageSource source) {
        if (target == null || target.level().isClientSide || target instanceof Player) {
            return;
        }
        if (TcdexDamageSources.isDerivedDamage(source)) {
            return;
        }
        Element element = TcdexDamageSources.getElement(source);
        if (element != null) {
            ElementalEntityAccess.of(target).addAdaptation(element, ADAPTATION_PER_HIT, ADAPTATION_CAP);
        }
    }

    public static void tickDecay(EntityElementalComponent comp, long now) {
        Map<Element, Float> map = comp.mutableAdaptations();
        if (map.isEmpty() || now % 20 != 0) {
            return;
        }
        Iterator<Map.Entry<Element, Float>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Element, Float> entry = it.next();
            float next = entry.getValue() - DECAY_PER_SECOND;
            if (next <= 0.0f) {
                it.remove();
            } else {
                entry.setValue(next);
            }
        }
        comp.markCombatDirty();
    }
}
