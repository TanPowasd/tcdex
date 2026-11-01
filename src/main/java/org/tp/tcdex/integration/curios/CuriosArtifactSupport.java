package org.tp.tcdex.integration.curios;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.RegistryObject;
import org.tp.tcdex.api.artifact.ArtifactSlot;
import org.tp.tcdex.api.artifact.ArtifactStat;
import org.tp.tcdex.api.spi.ArtifactSlotBridge;
import org.tp.tcdex.core.registry.TcdexItems;
import org.tp.tcdex.domain.artifact.ArtifactItem;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Curios 圣遗物能力动态挂载与槽位遍历桥接实现。
 */
final class CuriosArtifactSupport {

    private static final String MODIFIER_PREFIX = "tcdex_artifact_";

    private CuriosArtifactSupport() {
    }

    static void installSlotBridge() {
        ArtifactSlotBridge.install(CuriosArtifactSupport::findEquippedArtifacts);
    }

    static void registerArtifactCurios() {
        List<RegistryObject<ArtifactItem>> items = List.of(
                TcdexItems.ARTIFACT_FLOWER,
                TcdexItems.ARTIFACT_PLUME,
                TcdexItems.ARTIFACT_SANDS,
                TcdexItems.ARTIFACT_GOBLET,
                TcdexItems.ARTIFACT_CIRCLET
        );
        for (RegistryObject<ArtifactItem> holder : items) {
            ArtifactItem item = holder.get();
            CuriosApi.registerCurio(item, new ArtifactCurioBehavior(item.slot()));
        }
    }

    private static List<ItemStack> findEquippedArtifacts(Player player) {
        if (player == null) {
            return List.of();
        }
        List<ItemStack> result = new ArrayList<>(5);
        CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            for (ArtifactSlot slot : ArtifactSlot.values()) {
                for (SlotResult slotResult : handler.findCurios(slot.id())) {
                    ItemStack stack = slotResult.stack();
                    if (!stack.isEmpty()) {
                        result.add(stack);
                    }
                }
            }
        });
        return result;
    }

    private static final class ArtifactCurioBehavior implements ICurioItem {
        private final ArtifactSlot slot;
        private final UUID modifierUuid;

        private ArtifactCurioBehavior(ArtifactSlot slot) {
            this.slot = slot;
            this.modifierUuid = UUID.nameUUIDFromBytes(
                    (MODIFIER_PREFIX + slot.id()).getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public boolean canEquip(SlotContext slotContext, ItemStack stack) {
            return slot.id().equals(slotContext.identifier());
        }

        @Override
        public Multimap<Attribute, AttributeModifier> getAttributeModifiers(SlotContext slotContext,
                                                                            UUID uuid,
                                                                            ItemStack stack) {
            Multimap<Attribute, AttributeModifier> map = HashMultimap.create();
            CompoundTag tag = stack.getTag();
            if (tag == null) {
                return map;
            }
            addModifier(map, Attributes.MAX_HEALTH, tag, ArtifactStat.MAX_HEALTH, modifierUuid);
            addModifier(map, Attributes.ATTACK_DAMAGE, tag, ArtifactStat.ATTACK_DAMAGE, modifierUuid);
            addModifier(map, Attributes.ARMOR, tag, ArtifactStat.ARMOR, modifierUuid);
            return map;
        }

        private static void addModifier(Multimap<Attribute, AttributeModifier> map,
                                        Attribute attribute,
                                        CompoundTag tag,
                                        ArtifactStat stat,
                                        UUID uuid) {
            float value = ArtifactItem.getStat(tag, stat);
            if (value != 0.0f) {
                map.put(attribute, new AttributeModifier(
                        uuid, MODIFIER_PREFIX + stat.id(), value, AttributeModifier.Operation.ADDITION));
            }
        }
    }
}
