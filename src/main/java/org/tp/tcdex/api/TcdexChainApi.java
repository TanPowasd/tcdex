package org.tp.tcdex.api;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.chain.BreakFinisher;
import org.tp.tcdex.api.chain.ChainModePreference;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionSource;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.chain.SignatureChord;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.domain.chain.BreakFinisherRegistry;
import org.tp.tcdex.domain.chain.ChainFinaleBuffService;
import org.tp.tcdex.domain.chain.ChainService;
import org.tp.tcdex.domain.chain.ChordAnalyzer;
import org.tp.tcdex.domain.chain.SignatureChordRegistry;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 原命连携 v3（双轨交响谱面系统）对外公开 API 门面。
 */
public final class TcdexChainApi {

    private TcdexChainApi() {
    }

    // ===== 签名和弦曲目与元素动作源注册 =====

    public static void registerSignatureChord(SignatureChord chord) {
        SignatureChordRegistry.registerSignatureChord(chord);
    }

    public static void unregisterSignatureChord(String id) {
        SignatureChordRegistry.unregisterSignatureChord(id);
    }

    public static List<SignatureChord> getAllSignatureChords() {
        return SignatureChordRegistry.getAllSignatureChords();
    }

    public static void registerElementActionSource(ElementActionSource source) {
        SignatureChordRegistry.registerElementActionSource(source);
    }

    // ===== 破绽命定终结技注册 =====

    public static void registerBreakFinisher(@Nullable Element breakSource, BreakFinisher finisher) {
        BreakFinisherRegistry.register(breakSource, finisher);
    }

    public static void registerBreakFinisher(@Nullable Element breakSource, BreakFinisher finisher, String name) {
        BreakFinisherRegistry.register(breakSource, finisher, name);
    }

    public static void registerChainFinisher(List<Element> required, BreakFinisher finisher, String name, int priority) {
        BreakFinisherRegistry.registerChainFinisher(required, finisher, name, priority);
    }

    public static void setFallbackFinisher(BreakFinisher finisher) {
        BreakFinisherRegistry.setFallback(finisher);
    }

    // ===== 运行时谱面读写与智能动作执行 =====

    public static void reportElementAction(
            Player player, Element element, ElementActionType actionType, @Nullable LivingEntity target
    ) {
        ChainService.report(player, element, actionType, target);
    }

    public static boolean triggerSmartAction(Player player) {
        return ChainService.handleSmartAction(player, -1);
    }

    public static boolean triggerSmartAction(Player player, int aimedEntityId) {
        return ChainService.handleSmartAction(player, aimedEntityId);
    }

    public static List<ChainNote> getActiveNotes(Player player) {
        return ChainService.getActiveNotes(player);
    }

    @Nullable
    public static ChordDescriptor peekCurrentChord(Player player) {
        return ChainService.peekCurrentChord(player);
    }

    @Nullable
    public static ChordDescriptor analyzeNotes(List<ChainNote> notes, boolean cadenzaActive) {
        return ChordAnalyzer.analyze(notes, cadenzaActive);
    }

    public static ChainModePreference getModePreference(Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? ChainModePreference.AUTO : profile.chainModePreference();
    }

    public static void setModePreference(Player player, ChainModePreference preference) {
        ChainService.setModePreference(player, preference);
    }

    public static boolean isFinaleBuffActive(Player player) {
        return ChainFinaleBuffService.isActive(player);
    }

    public static void clearChain(Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.clearAllChains();
        }
    }
}
