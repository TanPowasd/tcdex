package org.tp.tcdex.datagen;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageType;
import net.minecraftforge.common.data.DatapackBuiltinEntriesProvider;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.damage.TcdexDamageTypes;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * 生成 TCDEX 全部 13 种数据驱动伤害类型（{@code data/tcdex/damage_type/*.json}）。
 */
public final class ModDamageTypeProvider extends DatapackBuiltinEntriesProvider {

    public static final RegistrySetBuilder BUILDER = new RegistrySetBuilder()
            .add(Registries.DAMAGE_TYPE, bootstrap -> {
                bootstrap.register(TcdexDamageTypes.PURE,
                        new DamageType("tcdex.pure", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.0f));
                bootstrap.register(TcdexDamageTypes.KINETIC,
                        new DamageType("tcdex.kinetic", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.SCORCH,
                        new DamageType("tcdex.scorch", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.0f));
                bootstrap.register(TcdexDamageTypes.SOLAR,
                        new DamageType("tcdex.solar", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.ARC,
                        new DamageType("tcdex.arc", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.VOID,
                        new DamageType("tcdex.void", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.STASIS,
                        new DamageType("tcdex.stasis", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.STRAND,
                        new DamageType("tcdex.strand", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.MOON,
                        new DamageType("tcdex.moon", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.SINKSTAR,
                        new DamageType("tcdex.sinkstar", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.MISTFLOW,
                        new DamageType("tcdex.mistflow", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.TIDE,
                        new DamageType("tcdex.tide", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
                bootstrap.register(TcdexDamageTypes.PRISM,
                        new DamageType("tcdex.prism", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
            });

    public ModDamageTypeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries, BUILDER, Set.of(TcdexConstants.MODID));
    }
}
