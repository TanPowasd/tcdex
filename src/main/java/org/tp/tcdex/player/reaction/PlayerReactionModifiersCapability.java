package org.tp.tcdex.player.reaction;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;

import javax.annotation.Nullable;

/**
 * 玩家反应词条 Capability 注册与存储。
 *
 * <p><b>持久化语义</b>：存的是「被<b>禁用</b>的反应 id 列表」，因此读取时必须调用
 * {@link IPlayerReactionModifiers#removeModifier}（= 禁用）。旧实现读取时调用了
 * {@code addModifier}（= 启用），于是保存的禁用列表在重登后被逐条<b>重新启用</b>，
 * 持久化结果与意图完全相反。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlayerReactionModifiersCapability {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, "reaction_modifiers");

    public static final Capability<IPlayerReactionModifiers> PLAYER_REACTION_MODIFIERS =
            CapabilityManager.get(new CapabilityToken<>() {
            });

    /** NBT 键：被禁用的反应 id 列表 */
    private static final String KEY_DISABLED = "disabled";
    /** 旧版键（语义相同但名字含糊），读取时兼容 */
    private static final String KEY_LEGACY = "modifiers";

    private PlayerReactionModifiersCapability() {
    }

    public static LazyOptional<IPlayerReactionModifiers> get(Player player) {
        return player.getCapability(PLAYER_REACTION_MODIFIERS);
    }

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            event.addCapability(ID, new Provider());
        }
    }

    private static class Provider implements ICapabilitySerializable<CompoundTag> {

        private final PlayerReactionModifiers instance = new PlayerReactionModifiers();
        private final LazyOptional<IPlayerReactionModifiers> optional = LazyOptional.of(() -> instance);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            return cap == PLAYER_REACTION_MODIFIERS ? optional.cast() : LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            ListTag list = new ListTag();
            for (String id : instance.getDisabledModifiers()) {
                list.add(StringTag.valueOf(id));
            }
            tag.put(KEY_DISABLED, list);
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            instance.clear();
            ListTag list = nbt.contains(KEY_DISABLED)
                    ? nbt.getList(KEY_DISABLED, Tag.TAG_STRING)
                    : nbt.getList(KEY_LEGACY, Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                // 列表内容 = 已禁用的反应：读回时应重新禁用
                instance.removeModifier(list.getString(i));
            }
        }
    }
}
