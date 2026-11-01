package org.tp.tcdex.datagen;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.DamageTypeTagsProvider;
import net.minecraft.tags.DamageTypeTags;
import net.minecraftforge.common.data.ExistingFileHelper;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.damage.TcdexDamageTypes;

import javax.annotation.Nullable;
import java.util.concurrent.CompletableFuture;

/**
 * 生成伤害类型标签（{@code data/minecraft/tags/damage_type/*.json}）。
 */
public final class ModDamageTypeTagsProvider extends DamageTypeTagsProvider {

    public ModDamageTypeTagsProvider(PackOutput output,
                                     CompletableFuture<HolderLookup.Provider> lookup,
                                     @Nullable ExistingFileHelper helper) {
        super(output, lookup, TcdexConstants.MODID, helper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        tag(DamageTypeTags.BYPASSES_INVULNERABILITY)
                .add(TcdexDamageTypes.SCORCH)
                .add(TcdexDamageTypes.PURE);
        tag(DamageTypeTags.BYPASSES_ARMOR)
                .add(TcdexDamageTypes.PURE);
        tag(DamageTypeTags.BYPASSES_EFFECTS)
                .add(TcdexDamageTypes.PURE);
        tag(DamageTypeTags.BYPASSES_ENCHANTMENTS)
                .add(TcdexDamageTypes.PURE);
    }
}
