package org.tp.tcdex.domain.element;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementDefinition;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.state.entity.ElementalEntityAccess;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 怪物分类判定、元素克制关系与元素抗性（融合配置表、附属 Mod 覆盖与元素适应值）服务。
 */
public final class ElementResistanceService {

    private static final Map<String, Map<Element, Float>> ADDON_RESISTANCES = new ConcurrentHashMap<>();

    private ElementResistanceService() {
    }

    public static boolean isMonster(@Nullable LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        return entity instanceof Enemy || entity.getType().getCategory() == MobCategory.MONSTER;
    }

    public static void registerResistance(String entityId, Element element, float multiplier) {
        if (entityId != null && !entityId.isBlank() && element != null && Float.isFinite(multiplier)) {
            ADDON_RESISTANCES
                    .computeIfAbsent(entityId.trim(), k -> new ConcurrentHashMap<>())
                    .put(element, Math.max(0.0f, multiplier));
        }
    }

    public static float getResistance(LivingEntity entity, @Nullable Element element) {
        if (entity == null || element == null) {
            return 1.0f;
        }
        float resistance = 1.0f;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (key != null) {
            String entityId = key.toString();
            Map<Element, Float> configured = ConfigSnapshot.get().elements().monsterResistances().get(entityId);
            if (configured != null && configured.containsKey(element)) {
                resistance = configured.get(element);
            } else {
                Map<Element, Float> addon = ADDON_RESISTANCES.get(entityId);
                if (addon != null && addon.containsKey(element)) {
                    resistance = addon.get(element);
                }
            }
        }
        float adaptation = ElementalEntityAccess.of(entity).getAdaptation(element);
        resistance *= (1.0f - adaptation);
        return Math.max(0.05f, resistance);
    }

    /**
     * 判断 {@code attackerElement} 是否克制 {@code defenderShieldElement}。
     */
    public static boolean isCounter(@Nullable Element defenderShieldElement, @Nullable Element attackerElement) {
        if (defenderShieldElement == null || attackerElement == null) {
            return false;
        }
        ElementDefinition def = ElementRegistry.get(defenderShieldElement);
        return def != null && attackerElement.equals(def.counter());
    }
}
