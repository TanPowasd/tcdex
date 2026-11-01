package org.tp.tcdex.core.registry;

import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.core.effect.AmplifiedEffect;
import org.tp.tcdex.core.effect.DevourEffect;
import org.tp.tcdex.core.effect.WarBannerEffect;

/**
 * TCDEX 药水效果注册表。
 */
public final class TcdexEffects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, TcdexConstants.MODID);

    public static final RegistryObject<DevourEffect> DEVOUR =
            EFFECTS.register("devour", DevourEffect::new);

    public static final RegistryObject<WarBannerEffect> WAR_BANNER =
            EFFECTS.register("war_banner", WarBannerEffect::new);

    public static final RegistryObject<AmplifiedEffect> AMPLIFIED =
            EFFECTS.register("amplified", AmplifiedEffect::new);

    private TcdexEffects() {
    }

    public static void register(IEventBus bus) {
        EFFECTS.register(bus);
    }
}
