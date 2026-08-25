package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleTypes;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TCDEX 元素注册中心：元素身份（{@link Element}）与元素定义（{@link ElementDefinition}）的唯一来源。
 *
 * <p>身份表按 id 建哈希索引，{@link #getElement(String)} 为 O(1)——它处在网络包解码、
 * NBT 读取与 HUD 渲染的热路径上。</p>
 *
 * <p><b>并发模型</b>：注册发生在（Forge <b>并行</b>执行的）mod 初始化阶段与 JSON 加载，
 * 而 {@link #allElements()} / {@link #get} 在游戏线程与配置重载线程被读取。两张表都用
 * {@link ConcurrentHashMap}——普通 HashMap 在「一边注册一边遍历」时会抛
 * {@code ConcurrentModificationException}，或让读侧撞上扩容读到 null。</p>
 */
public final class ElementRegistry {

    private static final Map<Element, ElementDefinition> DEFINITIONS = new ConcurrentHashMap<>();

    /** 动态元素身份注册表（唯一身份源；id → Element） */
    private static final Map<String, Element> ELEMENTS = new ConcurrentHashMap<>();

    static {
        registerDefaultElements();
        registerBuiltinElements();
    }

    private ElementRegistry() {
    }

    public static void register(ElementDefinition definition) {
        if (definition == null || definition.getType() == null) {
            return;
        }
        // 定义注册时同步注册其动态身份，保证 parseElement / getElement 能解析该元素
        register(definition.getType());
        DEFINITIONS.put(definition.getType(), definition);
    }

    /** 主查询：按动态元素身份获取定义 */
    public static ElementDefinition get(Element element) {
        return element == null ? null : DEFINITIONS.get(element);
    }

    public static ElementDefinition getById(String id) {
        if (id == null) {
            return null;
        }
        return get(getElement(id));
    }

    public static Collection<ElementDefinition> all() {
        return Collections.unmodifiableCollection(new ArrayList<>(DEFINITIONS.values()));
    }

    // ===== 动态元素身份 =====

    /** 注册一个动态元素身份 */
    public static void register(Element element) {
        if (element != null) {
            ELEMENTS.put(element.getId(), element);
        }
    }

    /** 按 id 获取动态元素身份；未注册返回 null */
    public static Element getElement(String id) {
        return id == null ? null : ELEMENTS.get(id);
    }

    /** 获取全部动态元素身份 */
    public static Collection<Element> allElements() {
        return java.util.Collections.unmodifiableCollection(new ArrayList<>(ELEMENTS.values()));
    }

    public static Collection<ElementDefinition> byCategory(ElementCategory category) {
        List<ElementDefinition> result = new ArrayList<>();
        for (ElementDefinition definition : DEFINITIONS.values()) {
            if (definition.getCategory() == category) {
                result.add(definition);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 获取元素分类；未注册返回 null */
    @Nullable
    public static ElementCategory getCategory(Element element) {
        ElementDefinition definition = get(element);
        return definition == null ? null : definition.getCategory();
    }

    public static boolean isCategory(Element element, ElementCategory category) {
        ElementDefinition definition = get(element);
        return definition != null && definition.getCategory() == category;
    }

    private static void registerBuiltinElements() {
        register(Elements.SOLAR);
        register(Elements.ARC);
        register(Elements.VOID);
        register(Elements.STASIS);
        register(Elements.STRAND);
        register(Elements.MOON);
        register(Elements.MISTFLOW);
        register(Elements.TIDE);
        register(Elements.SINKSTAR);
        register(Elements.PRISM);
        register(Elements.KINETIC);
    }

    private static void registerDefaultElements() {
        // 光能元素
        register(ElementDefinition.builder(Elements.SOLAR, "solar", ElementCategory.LIGHT)
                .displayName("烈日")
                .color(0xFFFF9A3C)
                .particle(ParticleTypes.FLAME)
                .stacksPerHit(25f)
                .stateDuration(100)
                .doTPerStack(0.01f)
                .auraPerHit(1.0f)
                .addKeyword("ignite")
                .counter(Elements.ARC)
                .build());
        register(ElementDefinition.builder(Elements.VOID, "void", ElementCategory.LIGHT)
                .displayName("虚空")
                .color(0xFF9B59B6)
                .particle(ParticleTypes.SCULK_SOUL)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("volatile")
                .addKeyword("weaken")
                .addKeyword("devour")
                .counter(Elements.STASIS)
                .build());
        register(ElementDefinition.builder(Elements.ARC, "arc", ElementCategory.LIGHT)
                .displayName("电能")
                .color(0xFF5CC8FF)
                .particle(ParticleTypes.ELECTRIC_SPARK)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("jolt")
                .addKeyword("blind")
                .addKeyword("amplified")
                .counter(Elements.VOID)
                .build());

        // 暗影元素
        register(ElementDefinition.builder(Elements.STASIS, "stasis", ElementCategory.DARK)
                .displayName("冰影")
                .color(0xFF7FD8E6)
                .particle(ParticleTypes.SNOWFLAKE)
                .stacksPerHit(50f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("shatter")
                .counter(Elements.STRAND)
                .build());
        register(ElementDefinition.builder(Elements.STRAND, "strand", ElementCategory.DARK)
                .displayName("缚丝")
                .color(0xFF8FDB6A)
                .particle(ParticleTypes.ENCHANT)
                .stacksPerHit(25f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("sever")
                .addKeyword("suspend")
                .addKeyword("woven_mail")
                .counter(Elements.SINKSTAR)
                .build());
        register(ElementDefinition.builder(Elements.MOON, "moon", ElementCategory.DARK)
                .displayName("月")
                .chargeable(false)
                .color(0xFFC0C0FF)
                .particle(ParticleTypes.SCULK_SOUL)
                .stacksPerHit(10f)
                .stateDuration(100)
                .doTPerStack(0.01f)
                .auraPerHit(1.0f)
                .addKeyword("moon_mark")
                .addKeyword("purify")
                .build());

        // 中性元素
        register(ElementDefinition.builder(Elements.MISTFLOW, "mistflow", ElementCategory.NEUTRAL)
                .displayName("罡流")
                .color(0xFFA8E6CF)
                .particle(ParticleTypes.CLOUD)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("diffusion")
                .counter(Elements.SOLAR)
                .build());
        register(ElementDefinition.builder(Elements.TIDE, "tide", ElementCategory.NEUTRAL)
                .displayName("水")
                .chargeable(false)
                .color(0xFF3B9EFF)
                .particle(ParticleTypes.SPLASH)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("wet")
                .build());
        register(ElementDefinition.builder(Elements.SINKSTAR, "sinkstar", ElementCategory.NEUTRAL)
                .displayName("落星")
                .counter(Elements.MISTFLOW)
                .color(0xFF5B7DB1)
                .particle(ParticleTypes.END_ROD)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("gravity")
                .addKeyword("crystal")
                .build());

        // 特殊元素
        register(ElementDefinition.builder(Elements.PRISM, "prism", ElementCategory.SPECIAL)
                .displayName("棱镜")
                .chargeable(false)
                .shieldWeight(0)
                .color(0xFFA78BFA)
                .particle(ParticleTypes.FIREWORK)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("refract")
                .reactionParticipant(true)
                .build());

        // 动能（护盾专属伪元素）：仅作为怪物护盾类型存在，不参与反应 / 充能 / 元素状态
        register(ElementDefinition.builder(Elements.KINETIC, "kinetic", ElementCategory.SPECIAL)
                .displayName("动能")
                .chargeable(false)
                .color(0xFFB8B8B8)
                .particle(ParticleTypes.SMOKE)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(0f)
                .addKeyword("kinetic_shield")
                .reactionParticipant(false)
                .pseudo(true)
                .build());
    }
}
