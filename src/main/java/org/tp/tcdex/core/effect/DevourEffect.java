package org.tp.tcdex.core.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 吞噬（Devour）：持有期间任意击杀回满生命并刷新时长。
 */
public class DevourEffect extends MobEffect {

    public static final int DURATION = 200;

    public DevourEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x9B59B6);
    }
}
