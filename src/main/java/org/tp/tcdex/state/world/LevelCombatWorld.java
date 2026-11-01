package org.tp.tcdex.state.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 绑定在 {@code ServerLevel} 实例上的世界级临时战斗状态（替代旧版跨存档泄漏的静态 Map）。
 *
 * <p>维度卸载或单人退出重开存档时，随 {@code ServerLevel} 实例自然被 GC 回收。</p>
 */
public final class LevelCombatWorld {

    public static final int MAX_ECHOES_PER_LEVEL = 512;
    public static final int MAX_TRACES_PER_LEVEL = 512;
    public static final int MAX_COOP_SESSIONS_PER_LEVEL = 64;

    public enum ChainFieldKind {
        PURE_SANCTUM,
        DUET_VORTEX,
        TWILIGHT_RIFT,
        ELEMENTAL_STORM,
        PRIMAL_RIFT
    }

    public static final class ActiveChainArea {
        private final Vec3 center;
        private final List<Element> elements;
        private final float radius;
        private final ChainFieldKind kind;
        @Nullable
        private final UUID ownerUuid;
        private int remainingTicks;
        private int tickCounter;

        public ActiveChainArea(Vec3 center, List<Element> elements, int durationTicks,
                               float radius, ChainFieldKind kind, @Nullable UUID ownerUuid) {
            this.center = center;
            this.elements = List.copyOf(elements);
            this.remainingTicks = Math.max(1, durationTicks);
            this.radius = Math.max(0.5f, radius);
            this.kind = kind == null ? ChainFieldKind.ELEMENTAL_STORM : kind;
            this.ownerUuid = ownerUuid;
        }

        public Vec3 center() {
            return center;
        }

        public List<Element> elements() {
            return elements;
        }

        public float radius() {
            return radius;
        }

        public ChainFieldKind kind() {
            return kind;
        }

        @Nullable
        public UUID ownerUuid() {
            return ownerUuid;
        }

        public boolean rift() {
            return kind == ChainFieldKind.TWILIGHT_RIFT || kind == ChainFieldKind.PRIMAL_RIFT;
        }

        public int remainingTicks() {
            return remainingTicks;
        }

        public int decrementRemaining() {
            return --remainingTicks;
        }

        public int incrementTickCounter() {
            return ++tickCounter;
        }
    }

    public static final class ActiveEcho {
        private final BlockPos pos;
        private final Element element;
        private int remainingTicks;

        public ActiveEcho(BlockPos pos, Element element, int remainingTicks) {
            this.pos = pos.immutable();
            this.element = element;
            this.remainingTicks = Math.max(1, remainingTicks);
        }

        public BlockPos pos() {
            return pos;
        }

        public Element element() {
            return element;
        }

        public int remainingTicks() {
            return remainingTicks;
        }

        public void refreshDuration(int minDuration) {
            this.remainingTicks = Math.max(this.remainingTicks, minDuration);
        }

        public int decrementRemaining() {
            return --remainingTicks;
        }
    }

    public static final class ActiveTrace {
        private final BlockPos pos;
        private final Element element;
        private int remainingTicks;

        public ActiveTrace(BlockPos pos, Element element, int remainingTicks) {
            this.pos = pos.immutable();
            this.element = element;
            this.remainingTicks = Math.max(1, remainingTicks);
        }

        public BlockPos pos() {
            return pos;
        }

        public Element element() {
            return element;
        }

        public int remainingTicks() {
            return remainingTicks;
        }

        public void refreshDuration(int minDuration) {
            this.remainingTicks = Math.max(this.remainingTicks, minDuration);
        }

        public int decrementRemaining() {
            return --remainingTicks;
        }
    }

    private final List<ActiveChainArea> areas = new ArrayList<>();
    private final List<ActiveEcho> echoes = new ArrayList<>();
    private final List<ActiveTrace> traces = new ArrayList<>();
    private final List<CoopEnsembleSession> coopSessions = new ArrayList<>();

    public List<ActiveChainArea> mutableAreas() {
        return areas;
    }

    public List<ActiveEcho> mutableEchoes() {
        return echoes;
    }

    public List<ActiveTrace> mutableTraces() {
        return traces;
    }

    public List<CoopEnsembleSession> mutableCoopSessions() {
        return coopSessions;
    }

    public void addArea(ActiveChainArea area) {
        if (area != null) {
            areas.add(area);
        }
    }

    public void addCoopSession(CoopEnsembleSession session) {
        if (session == null) {
            return;
        }
        if (coopSessions.size() >= MAX_COOP_SESSIONS_PER_LEVEL) {
            coopSessions.remove(0);
        }
        coopSessions.add(session);
    }

    @Nullable
    public CoopEnsembleSession findCoopSession(@Nullable UUID sessionId) {
        if (sessionId == null) {
            return null;
        }
        for (CoopEnsembleSession session : coopSessions) {
            if (sessionId.equals(session.sessionId())) {
                return session;
            }
        }
        return null;
    }

    @Nullable
    public CoopEnsembleSession findSessionById(@Nullable UUID sessionId) {
        return findCoopSession(sessionId);
    }

    public boolean removeCoopSession(@Nullable UUID sessionId) {
        if (sessionId == null) {
            return false;
        }
        return coopSessions.removeIf(s -> sessionId.equals(s.sessionId()));
    }

    public void addOrRefreshEcho(BlockPos pos, Element element, int duration) {
        if (pos == null || element == null) {
            return;
        }
        BlockPos immutable = pos.immutable();
        for (ActiveEcho echo : echoes) {
            if (echo.pos().equals(immutable) && element.equals(echo.element())) {
                echo.refreshDuration(Math.max(1, duration));
                return;
            }
        }
        if (echoes.size() >= MAX_ECHOES_PER_LEVEL) {
            echoes.remove(0);
        }
        echoes.add(new ActiveEcho(immutable, element, duration));
    }

    public void addOrRefreshTrace(BlockPos pos, Element element, int duration) {
        if (pos == null || element == null) {
            return;
        }
        BlockPos immutable = pos.immutable();
        for (ActiveTrace trace : traces) {
            if (trace.pos().equals(immutable) && element.equals(trace.element())) {
                trace.refreshDuration(Math.max(1, duration));
                return;
            }
        }
        if (traces.size() >= MAX_TRACES_PER_LEVEL) {
            traces.remove(0);
        }
        traces.add(new ActiveTrace(immutable, element, duration));
    }

    public void clearAll() {
        areas.clear();
        echoes.clear();
        traces.clear();
        coopSessions.clear();
    }
}
