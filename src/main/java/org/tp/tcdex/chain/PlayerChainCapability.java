package org.tp.tcdex.chain;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementRegistry;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 玩家连携数据 Capability。
 *
 * <p>序列化使用结构化 CompoundTag 列表（旧版把三个字段拼成
 * {@code "id:time:contribution"} 字符串，元素 id 含冒号时会解析错位，
 * 且 {@code Long.parseLong} 抛出的异常会中断整个存档读取）。
 * 主链、焦点链、焦点目标 UUID、行为时间戳全部纳入往返，
 * 保证重登后连携状态一致（旧版只存主链，焦点链静默丢失）。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlayerChainCapability {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, "player_chain");

    public static final Capability<IPlayerChainData> PLAYER_CHAIN =
            CapabilityManager.get(new CapabilityToken<>() {
            });

    private static final String KEY_MAIN_CHAIN = "mainChain";
    private static final String KEY_FOCUS_CHAIN = "focusChain";
    private static final String KEY_FOCUS_TARGET = "focusTarget";
    private static final String KEY_FOCUS_UUID = "focusUuid";
    private static final String KEY_GROUP_OVERFLOW = "groupOverflow";
    private static final String KEY_DETONATE_COOLDOWN = "detonateCooldown";
    private static final String KEY_BUFF_TICKS = "chainBuffTicks";
    private static final String KEY_LAST_ACTION = "lastActionTime";
    private static final String KEY_LAST_ACTION_REQUEST = "lastActionRequestTime";

    private static final String ENTRY_ELEMENT = "element";
    private static final String ENTRY_TIME = "time";
    private static final String ENTRY_CONTRIBUTION = "contribution";

    private PlayerChainCapability() {
    }

    public static LazyOptional<IPlayerChainData> get(Player player) {
        return player.getCapability(PLAYER_CHAIN);
    }

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            event.addCapability(ID, new Provider());
        }
    }

    private static class Provider implements ICapabilitySerializable<CompoundTag> {

        private final PlayerChainData instance = new PlayerChainData();
        private final LazyOptional<IPlayerChainData> optional = LazyOptional.of(() -> instance);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            return cap == PLAYER_CHAIN ? optional.cast() : LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            tag.put(KEY_MAIN_CHAIN, writeChain(instance.getMainChain()));
            tag.put(KEY_FOCUS_CHAIN, writeChain(instance.getFocusChain()));
            tag.putInt(KEY_FOCUS_TARGET, instance.getFocusTargetEntityId());
            UUID focusUuid = instance.getFocusTargetUuid();
            if (focusUuid != null) {
                tag.putUUID(KEY_FOCUS_UUID, focusUuid);
            }
            tag.putFloat(KEY_GROUP_OVERFLOW, instance.getGroupOverflow());
            tag.putInt(KEY_DETONATE_COOLDOWN, instance.getDetonateCooldown());
            tag.putInt(KEY_BUFF_TICKS, instance.getChainBuffTicks());
            tag.putLong(KEY_LAST_ACTION, instance.getLastActionTime());
            tag.putLong(KEY_LAST_ACTION_REQUEST, instance.getLastActionRequestTime());
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            instance.clearAll();
            readChain(nbt.getList(KEY_MAIN_CHAIN, Tag.TAG_COMPOUND), instance::addElement);
            readChain(nbt.getList(KEY_FOCUS_CHAIN, Tag.TAG_COMPOUND), instance::addFocusElement);
            instance.setFocusTarget(
                    nbt.contains(KEY_FOCUS_TARGET) ? nbt.getInt(KEY_FOCUS_TARGET) : IPlayerChainData.NO_FOCUS,
                    nbt.hasUUID(KEY_FOCUS_UUID) ? nbt.getUUID(KEY_FOCUS_UUID) : null);
            instance.setGroupOverflow(nbt.getFloat(KEY_GROUP_OVERFLOW));
            instance.setDetonateCooldown(nbt.getInt(KEY_DETONATE_COOLDOWN));
            instance.setChainBuffTicks(nbt.getInt(KEY_BUFF_TICKS));
            // 旧存档可能无 KEY_LAST_ACTION：lastActionTime 保持 ACTION_NEVER，
            // 由 ChainManager.tick 在「链非空」时惰性初始化为当前时间，避免首个
            // tick 被脱战溃散整体清空（审计 #16）。
            if (nbt.contains(KEY_LAST_ACTION)) {
                instance.markAction(nbt.getLong(KEY_LAST_ACTION));
            }
            // lastActionRequestTime（服务端按键节流）也纳入往返——旧存档无该键时
            // 保持 ACTION_NEVER（重登后首个按键包放行 1 次，影响极小，见审计 #21/#27）。
            if (nbt.contains(KEY_LAST_ACTION_REQUEST)) {
                instance.setLastActionRequestTime(nbt.getLong(KEY_LAST_ACTION_REQUEST));
            }
        }

        private static ListTag writeChain(List<ChainEntry> chain) {
            ListTag list = new ListTag();
            for (ChainEntry entry : chain) {
                if (entry.element() == null) {
                    continue;
                }
                CompoundTag entryTag = new CompoundTag();
                entryTag.putString(ENTRY_ELEMENT, entry.element().getId());
                entryTag.putLong(ENTRY_TIME, entry.lastUsedTime());
                entryTag.putFloat(ENTRY_CONTRIBUTION, entry.contribution());
                list.add(entryTag);
            }
            return list;
        }

        /** 逐条读取；未注册的元素 id 静默跳过（元素可能来自已卸载的附属 mod） */
        private static void readChain(ListTag list, ChainConsumer consumer) {
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entryTag = list.getCompound(i);
                Element element = ElementRegistry.getElement(entryTag.getString(ENTRY_ELEMENT));
                if (element != null) {
                    consumer.accept(element, entryTag.getLong(ENTRY_TIME), entryTag.getFloat(ENTRY_CONTRIBUTION));
                }
            }
        }

        @FunctionalInterface
        private interface ChainConsumer {
            void accept(Element element, long time, float contribution);
        }
    }
}
