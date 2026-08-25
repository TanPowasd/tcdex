package org.tp.tcdex.datagen;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.DamageTypeTagsProvider;
import net.minecraft.tags.DamageTypeTags;
import org.tp.tcdex.damage.ModDamageSources;

import java.util.concurrent.CompletableFuture;

/**
 * 生成 {@code data/minecraft/tags/damage_type/*.json}。
 *
 * <ul>
 *   <li>{@code bypasses_invulnerability}：DoT（scorch）与纯粹伤害无视无敌帧；</li>
 *   <li>{@code bypasses_armor} / {@code bypasses_effects} / {@code bypasses_enchantments}：
 *       纯粹伤害（{@code tcdex:pure}）为真伤——其 API 文档一直承诺「无视护甲/无敌帧/魔法保护」，
 *       但 tag 从未生成，导致「毕业词条真伤」实际仍被护甲与保护附魔削减。</li>
 * </ul>
 */
public class ModDamageTypeTagsProvider extends DamageTypeTagsProvider {

    public ModDamageTypeTagsProvider(PackOutput output,
                                     CompletableFuture<HolderLookup.Provider> lookup) {
        super(output, lookup);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        tag(DamageTypeTags.BYPASSES_INVULNERABILITY)
                .add(ModDamageSources.SCORCH_DAMAGE_TYPE)
                .add(ModDamageSources.PURE_DAMAGE_TYPE);
        tag(DamageTypeTags.BYPASSES_ARMOR)
                .add(ModDamageSources.PURE_DAMAGE_TYPE);
        tag(DamageTypeTags.BYPASSES_EFFECTS)
                .add(ModDamageSources.PURE_DAMAGE_TYPE);
        tag(DamageTypeTags.BYPASSES_ENCHANTMENTS)
                .add(ModDamageSources.PURE_DAMAGE_TYPE);
    }
}
