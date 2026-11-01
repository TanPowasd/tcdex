package org.tp.tcdex.core.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 战争旗帜（War Banner）：击杀叠层（上限 4 层），周围 8 格友方增伤与持续治疗。
 */
public class WarBannerEffect extends MobEffect {

    public static final int DURATION = 160;
    public static final int MAX_AMPLIFIER = 3;
    public static final float RADIUS = 8.0f;
    public static final float DAMAGE_PER_STACK = 0.08f;
    public static final float HEAL_PER_STACK = 0.5f;

    public WarBannerEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xD4A017);
    }
}
