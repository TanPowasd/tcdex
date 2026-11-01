package org.tp.tcdex.api.element;

/**
 * TCDEX 内置元素常量。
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
    /** 护盾/破绽专用伪元素（非反应参与者） */
    public static final Element KINETIC = new Element("kinetic", ElementCategory.SPECIAL);

    private Elements() {
    }
}
