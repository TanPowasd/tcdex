package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

/**
 * TCDEX 旧元素身份枚举（<b>兼容层</b>，已废弃）。
 *
 * <p>新代码请统一使用 {@link Element} / {@link Elements} 动态元素身份；
 * 本枚举仅保留给旧 API 和外部附属 Mod 在迁移期内使用。</p>
 *
 * <p>数据与身份均以 {@link ElementRegistry} / {@link ElementDefinition} 为单一事实源；
 * 网络同步已改为字符串元素 id（{@link org.tp.tcdex.network.ElementCodec}），不再依赖 ordinal。</p>
 *
 * <p>全元素关键词化：命中只叠加元素状态（stacksPerHit / stateDuration），
 * 效果全部由状态系统结算——烈日灼烧 DoT（doTPerStack）+ Ignite 引爆、
 * 冰影渐进减速/冻结/Shatter、虚空 Volatile 爆炸/Weaken/Devour、
 * 电弧 Jolt 连锁/Blind/Amplified、缚丝 Sever/Suspend/Woven Mail、
 * 棱镜 Refract 折射溅射（命运2 Prismatic 风格）、破绽类型化（燃尽/脆裂/防御崩坏……见 Mixin 结算）。</p>
 *
 * <p>auraPerHit 表示每次施加该元素时附加到目标身上的“元素附着量”，
 * 用于 TCDEX 元素反应系统（原神式附着/消耗模型）。</p>
 */
@Deprecated
public enum ElementType {

    /** 烈日：命中 +25 层，持续灼烧（每 tick 层数×系数×抗性），满 100 Ignite 引爆 */
    SOLAR("solar"),
    /** 电能：标记型，受击时 Jolt 连锁闪电（连锁目标致盲），击杀带电弧标记目标获得强化（Amplified） */
    ARC("arc"),
    /** 虚空：标记型，受击时 Volatile 爆炸（10% 最大生命 AOE）+ 期间受击增伤（Weaken），击杀回血（Devour） */
    VOID("void"),
    /** 冰影：命中 +50 层，渐进减速（≥50 缓慢 I / ≥75 缓慢 II），满 100 冻结，冻结中受击 Shatter +50% */
    STASIS("stasis"),
    /** 缚丝：叠层（+25/击），期间攻击者伤害 -40%（Sever），满 100 悬挂（Suspend），击杀带标记目标获得织甲（Woven Mail） */
    STRAND("strand"),
    /** 月：暗影元素，月蚀标记 + 持续暗影伤害，可被光能净化触发爆发，与棱镜有特殊暗面反应 */
    MOON("moon"),
    /** 棱镜：标记型（+1），受击时折射（Refract）——本击 25% 伤害溅射周围；棱镜攻击对所有元素护盾按匹配效率破盾（折射所有光 = 匹配所有盾）。不参与常规七元素反应 */
    PRISM("prism"),
    /** 落星：重力与星核，定位压制/聚怪/护盾；参与元素反应 */
    SINKSTAR("sinkstar"),
    /** 罡流：风与气流，定位扩散/位移/控制；参与元素反应 */
    MISTFLOW("mistflow"),
    /** 水（伪元素）：仅用于环境附着/反应媒介，不进入七元素、不参与元素充能（可参与护盾随机） */
    TIDE("tide"),
    /**
     * 动能（伪元素）：<b>仅作为怪物护盾类型使用</b>（动能护盾：被动能攻击高效磨损，
     * 元素攻击磨损缓慢），不作为伤害元素 / 元素状态 / 充能来源。
     * <p>注意：仅作为兼容常量保留；网络同步已使用字符串 id。</p>
     * <p>语义约定：{@code ModDamageSources.getElement()} 对动能伤害仍返回 null
     * （"null = 动能" 的既有判定不被破坏）；KINETIC 枚举值只出现在护盾上下文中。</p>
     */
    KINETIC("kinetic");

    private final String id;

    ElementType(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    /** 转换为动态元素身份（新代码应直接使用该动态身份） */
    public Element toElement() {
        return ElementRegistry.getElement(getId());
    }

    // ====================================================================
    //  数据委托：全部取值转发到 ElementRegistry 的权威定义。
    //  定义缺失时回退安全默认值（正常情况下注册表静态初始化先于一切调用）。
    // ====================================================================

    private ElementDefinition def() {
        return ElementRegistry.get(toElement());
    }

    /** 元素粒子（演出/HUD 用） */
    public ParticleOptions getParticle() {
        ElementDefinition def = def();
        return def != null ? def.getParticle() : ParticleTypes.CLOUD;
    }

    /** 每击叠加的元素状态层数 */
    public float getStacksPerHit() {
        ElementDefinition def = def();
        return def != null ? def.getStacksPerHit() : 1.0f;
    }

    /** 元素状态有效时长（tick） */
    public int getStateDuration() {
        ElementDefinition def = def();
        return def != null ? def.getStateDuration() : 100;
    }

    /** 灼烧 DoT：每 tick 伤害 = 当前层数 × 系数 × 元素抗性（0 = 无 DoT） */
    public float getDoTPerStack() {
        ElementDefinition def = def();
        return def != null ? def.getDoTPerStack() : 0.0f;
    }

    /** 每次施加时附加到目标身上的元素附着量（用于元素反应） */
    public float getAuraPerHit() {
        ElementDefinition def = def();
        return def != null ? def.getAuraPerHit() : 0.0f;
    }

    /** TCDEX 元素色（ARGB，HUD/护盾/词条显示统一使用） */
    public int getColor() {
        ElementDefinition def = def();
        return def != null ? def.getColor() : 0xFFFFFFFF;
    }

    /**
     * 是否可以通过「元素充能」获得（玩家武器随机池资格）。
     * 月/水/棱镜/动能为 false；数据来源为注册表定义，附属可用
     * {@link org.tp.tcdex.api.TcdexElementAPI} 相关权重接口调整已具备资格元素的权重。
     */
    public boolean chargeable() {
        ElementDefinition def = def();
        return def != null && def.isChargeable();
    }
}
