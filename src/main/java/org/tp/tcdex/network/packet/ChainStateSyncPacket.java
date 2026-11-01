package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.api.chain.ChainModePreference;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.chain.NoteSource;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 原命连携 v3 双轨交响状态同步包（S2C）。
 */
public final class ChainStateSyncPacket {

    private static final int MAX_NOTES = 4;
    private static final int MAX_ID_LENGTH = 64;
    private static final int MAX_TAG_LENGTH = 8;

    private final ChainModePreference modePreference;
    private final boolean coopMode;
    private final int coopParticipants;
    private final boolean canRelaySupport;
    private final boolean swapWindowActive;
    private final int cadenzaTicks;
    private final List<ChainNote> notes;
    private final float concerto;
    private final int chainCooldown;
    @Nullable
    private final ChordArchetype finaleArchetype;
    @Nullable
    private final Element finaleLeadElement;
    @Nullable
    private final Element finaleCodaElement;
    private final int finaleStage;
    private final int finaleTicks;
    private final int focusBrokenEntityId;

    public ChainStateSyncPacket(
            ChainModePreference modePreference,
            boolean coopMode,
            int coopParticipants,
            boolean canRelaySupport,
            boolean swapWindowActive,
            int cadenzaTicks,
            List<ChainNote> notes,
            float concerto,
            int chainCooldown,
            @Nullable ChordArchetype finaleArchetype,
            @Nullable Element finaleLeadElement,
            @Nullable Element finaleCodaElement,
            int finaleStage,
            int finaleTicks,
            int focusBrokenEntityId
    ) {
        this.modePreference = modePreference == null ? ChainModePreference.AUTO : modePreference;
        this.coopMode = coopMode;
        this.coopParticipants = Math.max(1, coopParticipants);
        this.canRelaySupport = canRelaySupport;
        this.swapWindowActive = swapWindowActive;
        this.cadenzaTicks = Math.max(0, cadenzaTicks);
        this.notes = notes == null ? List.of() : List.copyOf(notes);
        this.concerto = Math.max(0.0f, concerto);
        this.chainCooldown = Math.max(0, chainCooldown);
        this.finaleArchetype = finaleArchetype;
        this.finaleLeadElement = finaleLeadElement;
        this.finaleCodaElement = finaleCodaElement;
        this.finaleStage = finaleStage;
        this.finaleTicks = Math.max(0, finaleTicks);
        this.focusBrokenEntityId = focusBrokenEntityId;
    }

    public static void encode(ChainStateSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.modePreference.ordinal());
        buf.writeBoolean(msg.coopMode);
        buf.writeVarInt(msg.coopParticipants);
        buf.writeBoolean(msg.canRelaySupport);
        buf.writeBoolean(msg.swapWindowActive);
        buf.writeVarInt(msg.cadenzaTicks);

        int count = Math.min(msg.notes.size(), MAX_NOTES);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            ChainNote note = msg.notes.get(i);
            buf.writeUtf(note.element().id(), MAX_ID_LENGTH);
            buf.writeByte(note.source().ordinal());
            buf.writeLong(note.createdTick());
            buf.writeUtf(note.contributorTag(), MAX_TAG_LENGTH);
        }

        buf.writeFloat(msg.concerto);
        buf.writeVarInt(msg.chainCooldown);
        buf.writeByte(msg.finaleArchetype == null ? -1 : msg.finaleArchetype.ordinal());
        buf.writeUtf(msg.finaleLeadElement == null ? "" : msg.finaleLeadElement.id(), MAX_ID_LENGTH);
        buf.writeUtf(msg.finaleCodaElement == null ? "" : msg.finaleCodaElement.id(), MAX_ID_LENGTH);
        buf.writeByte(msg.finaleStage);
        buf.writeVarInt(msg.finaleTicks);
        buf.writeVarInt(msg.focusBrokenEntityId);
    }

    public static ChainStateSyncPacket decode(FriendlyByteBuf buf) {
        ChainModePreference[] modes = ChainModePreference.values();
        int modeOrd = buf.readByte();
        ChainModePreference mode = (modeOrd >= 0 && modeOrd < modes.length) ? modes[modeOrd] : ChainModePreference.AUTO;
        boolean coop = buf.readBoolean();
        int participants = Math.max(1, buf.readVarInt());
        boolean relaySupport = buf.readBoolean();
        boolean swapActive = buf.readBoolean();
        int cadenza = buf.readVarInt();

        int count = TcdexNetwork.readBoundedSize(buf.readVarInt(), MAX_NOTES);
        NoteSource[] sources = NoteSource.values();
        List<ChainNote> notes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Element el = ElementRegistry.getElement(buf.readUtf(MAX_ID_LENGTH));
            int srcOrd = buf.readByte();
            long tick = buf.readLong();
            String tag = buf.readUtf(MAX_TAG_LENGTH);
            if (el != null) {
                NoteSource src = (srcOrd >= 0 && srcOrd < sources.length) ? sources[srcOrd] : NoteSource.WEAPON;
                notes.add(new ChainNote(el, src, tick, null, tag));
            }
        }

        float concerto = buf.readFloat();
        int cooldown = buf.readVarInt();
        int archOrd = buf.readByte();
        ChordArchetype[] archetypes = ChordArchetype.values();
        ChordArchetype archetype = (archOrd >= 0 && archOrd < archetypes.length) ? archetypes[archOrd] : null;
        String leadId = buf.readUtf(MAX_ID_LENGTH);
        String codaId = buf.readUtf(MAX_ID_LENGTH);
        Element lead = leadId.isEmpty() ? null : ElementRegistry.getElement(leadId);
        Element coda = codaId.isEmpty() ? null : ElementRegistry.getElement(codaId);
        int stage = buf.readByte();
        int finaleTicks = buf.readVarInt();
        int brokenId = buf.readVarInt();

        return new ChainStateSyncPacket(
                mode, coop, participants, relaySupport, swapActive, cadenza,
                notes, concerto, cooldown, archetype, lead, coda, stage, finaleTicks, brokenId
        );
    }

    public static void handle(ChainStateSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnClient(ctx, () -> ClientCombatStateCache.syncChainState(
                msg.modePreference, msg.coopMode, msg.coopParticipants,
                msg.canRelaySupport, msg.swapWindowActive, msg.cadenzaTicks,
                msg.notes, msg.concerto, msg.chainCooldown,
                msg.finaleArchetype, msg.finaleLeadElement, msg.finaleCodaElement,
                msg.finaleStage, msg.finaleTicks, msg.focusBrokenEntityId
        ));
    }
}
