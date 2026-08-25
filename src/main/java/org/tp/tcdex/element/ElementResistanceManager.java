package org.tp.tcdex.element;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 元素抗性 / 弱点管理。
 *
 * <p>负责实体类型级元素抗性表、Add 包动态抗性，以及元素适应对最终抗性的影响。</p>
 *
 * <p><b>并发模型</b>：{@link #reload} 可能被 Forge 的配置文件监视线程调用
 * （见 {@code Config.onLoad} 的说明），与游戏线程上的 {@link #getResistance} 并发。
 * 因此配置表采用<b>快照换入</b>：本地构建完成后一次性写入 volatile 字段，
 * 读侧永远看到一张完整的表。旧实现是 {@code clear()} + {@code computeIfAbsent}
 * 直接改一张共享 HashMap —— 与另一个线程的 {@code clear()} 撞车时
 * {@code computeIfAbsent} 抛 {@code ConcurrentModificationException} 崩在配置加载阶段；
 * 侥幸不崩时读侧会读到半空的表，全部抗性静默退化为 1.0。</p>
 */
public final class ElementResistanceManager {

    /**
     * 配置加载的元素抗性表（优先级最高）。
     * 不可变快照：构建完成后不再修改，volatile 写入即完成安全发布。
     */
    private static volatile Map<String, Map<Element, Float>> resistances = Map.of();

    /**
     * Add 包注册的额外抗性（优先级低于配置）。
     * 运行期由附属 mod 在初始化阶段写入、游戏线程读取，用并发容器保证可见性与安全迭代。
     */
    private static final Map<String, Map<Element, Float>> RESISTANCE_OVERRIDES = new ConcurrentHashMap<>();

    private ElementResistanceManager() {
    }

    public static void reload(List<? extends String> entries) {
        if (entries == null) {
            resistances = Map.of();
            return;
        }
        Map<String, Map<Element, Float>> next = new HashMap<>();
        for (String entry : entries) {
            if (entry == null) {
                continue;
            }
            String trimmed = entry.trim();
            int eq = trimmed.lastIndexOf('=');
            if (eq <= 0 || eq == trimmed.length() - 1) {
                continue;
            }
            String target = trimmed.substring(0, eq).trim();
            String value = trimmed.substring(eq + 1).trim();
            int colon = target.lastIndexOf(':');
            if (colon <= 0 || colon == target.length() - 1) {
                continue;
            }
            String entityId = target.substring(0, colon);
            String elementId = target.substring(colon + 1);
            Element element = ElementManager.parseElement(elementId);
            if (element == null) {
                continue;
            }
            try {
                float multiplier = Float.parseFloat(value);
                next.computeIfAbsent(entityId, k -> new HashMap<>())
                        .put(element, Math.max(0.0f, multiplier));
            } catch (NumberFormatException ignored) {
                // 忽略无法解析的行
            }
        }
        // 一次性换入：读侧看到的要么是旧表，要么是完整的新表，不存在中间态
        resistances = next;
    }

    public static void registerResistance(String entityId, Element element, float multiplier) {
        if (entityId == null || element == null) {
            return;
        }
        RESISTANCE_OVERRIDES.computeIfAbsent(entityId, k -> new ConcurrentHashMap<>())
                .put(element, Math.max(0.05f, multiplier));
    }

    public static float getResistance(LivingEntity entity, Element element) {
        float resistance = 1.0f;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (key != null) {
            String entityId = key.toString();
            Map<Element, Float> configMap = resistances.get(entityId);
            Float configured = configMap == null ? null : configMap.get(element);
            if (configured != null) {
                resistance = configured;
            } else {
                Map<Element, Float> overrideMap = RESISTANCE_OVERRIDES.get(entityId);
                if (overrideMap != null) {
                    resistance = overrideMap.getOrDefault(element, 1.0f);
                }
            }
        }
        if (entity instanceof IElementalEntity elemental) {
            resistance *= (1.0f - elemental.getElementAdaptation(element));
        }
        return Math.max(0.05f, resistance);
    }
}
