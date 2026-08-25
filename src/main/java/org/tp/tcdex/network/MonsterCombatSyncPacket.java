package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.hud.MonsterBreakHud;

import java.util.Map;
import java.util.function.Supplier;
import java.util.HashMap;
import org.tp.tcdex.element.ElementManager;

/**
 * 怪物战斗状态同步包（服务端 → 追踪该实体的玩家）：
 * <ul>
 *   <li><b>失衡值</b>（0~100）与<b>破绽剩余 tick</b>——驱动准星「破绽量表」（原创机制可视化）</li>
 *   <li><b>元素适应表</b>——驱动名字标签的 [抗X] 标记（原创机制可视化）</li>
 * </ul>
 * 变化时由 {@link org.tp.tcdex.mixin.LivingEntityElementalMixin} 广播，
 * 客户端缓存供 {@link MonsterBreakHud} 渲染。
 */
public class MonsterCombatSyncPacket {

    /** 元素 id 最大长度（防御超长字符串） */
    private static final int MAX_ID_LENGTH = 128;
    /** 元素适应表最大条目数（元素总数量级） */
    private static final int MAX_ADAPTATIONS = 64;

    private final int entityId;
    private final float imbalance;
    private final int breakTicks;
    /** 破绽来源元素 id（空串=无） */
    private final String breakElement;
    private final Map<Element, Float> adaptations;

    public MonsterCombatSyncPacket(int entityId, float imbalance, int breakTicks,
                                   String breakElement, Map<Element, Float> adaptations) {
        this.entityId = entityId;
        this.imbalance = imbalance;
        this.breakTicks = breakTicks;
        this.breakElement = breakElement;
        this.adaptations = adaptations;
    }

    public static void encode(MonsterCombatSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeFloat(msg.imbalance);
        buf.writeVarInt(msg.breakTicks);
        buf.writeUtf(msg.breakElement, MAX_ID_LENGTH);
        buf.writeVarInt(msg.adaptations.size());
        for (Map.Entry<Element, Float> entry : msg.adaptations.entrySet()) {
            buf.writeUtf(entry.getKey().getId(), MAX_ID_LENGTH);
            buf.writeFloat(entry.getValue());
        }
    }

    public static MonsterCombatSyncPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        float imbalance = buf.readFloat();
        int breakTicks = buf.readVarInt();
        String breakElement = buf.readUtf(MAX_ID_LENGTH);
        Map<Element, Float> adaptations = new HashMap<>();
        // 长度受限：恶意包不能声明超大表来迫使客户端做无界读取
        int count = PacketHandler.readBoundedSize(buf.readVarInt(), MAX_ADAPTATIONS);
        for (int i = 0; i < count; i++) {
            Element element = ElementManager.parseElement(buf.readUtf(MAX_ID_LENGTH));
            float value = buf.readFloat();
            if (element != null) {
                adaptations.put(element, value);
            }
        }
        return new MonsterCombatSyncPacket(entityId, imbalance, breakTicks, breakElement, adaptations);
    }

    public static void handle(MonsterCombatSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        PacketHandler.handleOnClient(ctx, () -> MonsterBreakHud.onCombatSync(
                msg.entityId, msg.imbalance, msg.breakTicks, msg.breakElement, msg.adaptations));
    }
}
