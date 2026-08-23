package org.tp.tcdex.element;

/**
 * 内置元素常量。
 *
 * <p>这些常量是 {@link Element} 的静态入口，供现有代码逐步迁移；
 * 未来可以完全替代 {@link Element} 枚举引用。</p>
 */
public final class Elements {

    public static final Element SOLAR = new Element("solar", ElementCategory.LIGHT);
    public static final Element ARC = new Element("arc", ElementCategory.LIGHT);
    public static final Element VOID = new Element("void", ElementCategory.LIGHT);
    public static final Element STASIS = new Element("stasis", ElementCategory.DARK);
    public static final Element STRAND = new Element("strand", ElementCategory.DARK);
    public static final Element MOON = new Element("moon", ElementCategory.DARK);
    public static final Element MISTFLOW = new Element("mistflow", ElementCategory.NEUTRAL);
    public static final Element TIDE = new Element("tide", ElementCategory.NEUTRAL);
    public static final Element SINKSTAR = new Element("sinkstar", ElementCategory.NEUTRAL);
    public static final Element PRISM = new Element("prism", ElementCategory.SPECIAL);
    public static final Element KINETIC = new Element("kinetic", ElementCategory.SPECIAL);

    private Elements() {
    }
}
