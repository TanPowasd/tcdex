package org.tp.tcdex.artifact;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * 圣遗物物品：可装备到 Curios 的 5 个圣遗物槽位。
 *
 * <p>属性以 NBT 存储，支持生命/攻击/防御/精通/充能/暴击/元素伤害/护盾/治疗/光等。</p>
 *
 * <p><b>Curios 为硬依赖</b>（见 {@code mods.toml}）：本类直接实现 {@link ICurioItem}，
 * 且在 {@code ModItems} 中无条件注册——缺少 Curios 会在物品注册阶段
 * {@code NoClassDefFoundError}。若将来要改为软依赖，必须同时：
 * ①把本类拆成「无 Curios 引用的基础物品 + Curios 能力附加」；
 * ②让注册本身走 {@code ModList.get().isLoaded("curios")} 判定。</p>
 */
public class ArtifactItem extends Item implements ICurioItem {

    /** 属性修饰符名前缀 */
    private static final String MODIFIER_PREFIX = "tcdex_artifact_";

    private final ArtifactSlot slot;

    public ArtifactItem(ArtifactSlot slot) {
        super(new Item.Properties().stacksTo(1));
        this.slot = slot;
    }

    public ArtifactSlot getSlot() {
        return slot;
    }

    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        return slot.getId().equals(slotContext.identifier());
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(SlotContext slotContext, UUID uuid, ItemStack stack) {
        Multimap<Attribute, AttributeModifier> map = HashMultimap.create();
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return map;
        }
        // 每槽位一个稳定 UUID：同槽位只可能装备一件，不会互相覆盖
        UUID modUuid = UUID.nameUUIDFromBytes((MODIFIER_PREFIX + slot.getId()).getBytes(StandardCharsets.UTF_8));

        addAttr(map, Attributes.MAX_HEALTH, tag, ArtifactStat.MAX_HEALTH, modUuid);
        addAttr(map, Attributes.ATTACK_DAMAGE, tag, ArtifactStat.ATTACK_DAMAGE, modUuid);
        addAttr(map, Attributes.ARMOR, tag, ArtifactStat.ARMOR, modUuid);
        return map;
    }

    private static void addAttr(Multimap<Attribute, AttributeModifier> map, Attribute attribute,
                                CompoundTag tag, ArtifactStat stat, UUID uuid) {
        float value = getStat(tag, stat);
        if (value != 0) {
            map.put(attribute, new AttributeModifier(uuid, MODIFIER_PREFIX + stat.getId(),
                    value, AttributeModifier.Operation.ADDITION));
        }
    }

    // ===== NBT 工具 =====

    public static void setStat(ItemStack stack, ArtifactStat stat, float value) {
        stack.getOrCreateTag().putFloat(stat.getId(), value);
    }

    /**
     * 读取属性值（<b>只读</b>：不会给物品创建 NBT）。
     *
     * <p>旧实现用 {@code getOrCreateTag()}，导致每次<b>读取</b>都可能给
     * 物品堆栈附加空 NBT——而读取发生在每 tick 的属性汇总里，
     * 会让原本无 NBT 的物品变得与其他堆栈不可合并。</p>
     */
    public static float getStat(ItemStack stack, ArtifactStat stat) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0.0f : getStat(tag, stat);
    }

    public static float getStat(CompoundTag tag, ArtifactStat stat) {
        return tag.getFloat(stat.getId());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tcdex.artifact.slot", Component.translatable("item.tcdex.artifact.slot." + slot.getId())));
        for (ArtifactStat stat : ArtifactStat.values()) {
            float value = getStat(stack, stat);
            if (value != 0) {
                tooltip.add(Component.literal("  " + stat.getId() + ": " + value));
            }
        }
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
