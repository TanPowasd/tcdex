package org.tp.tcdex.domain.chain;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.state.world.LevelCombatCapability;
import org.tp.tcdex.state.world.LevelCombatWorld;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * 元素残响服务（挂载在 {@link LevelCombatWorld} 上，消除跨世界静态表残留）。
 */
public final class ElementalEchoService {

    public static final int DEFAULT_DURATION = 100;
    private static final double DETONATE_RADIUS = 2.0;
    private static final float ECHO_DAMAGE = 6.0f;
    private static final double EXPLODE_RADIUS = 2.0;
    private static final int EXPIRING_TICKS = 20;

    public record EchoView(BlockPos pos, Element element, int remainingTicks) {}

    private ElementalEchoService() {
    }

    public static void addEcho(Level level, BlockPos pos, @Nullable Element element, int duration) {
        if (level.isClientSide || element == null || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelCombatCapability.get(serverLevel).ifPresent(world ->
                world.addOrRefreshEcho(pos, element, duration));
    }

    @Nullable
    public static Element peekNearestElement(Level level, BlockPos pos, double radius) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        LevelCombatWorld world = LevelCombatCapability.get(serverLevel).orElse(null);
        if (world == null || world.mutableEchoes().isEmpty()) {
            return null;
        }
        double bestDistSqr = radius * radius;
        Element best = null;
        for (LevelCombatWorld.ActiveEcho echo : world.mutableEchoes()) {
            double distSqr = echo.pos().distSqr(pos);
            if (distSqr <= bestDistSqr) {
                bestDistSqr = distSqr;
                best = echo.element();
            }
        }
        return best;
    }

    public static int detonateNear(Level level, BlockPos pos, @Nullable LivingEntity attacker) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return 0;
        }
        LevelCombatWorld world = LevelCombatCapability.get(serverLevel).orElse(null);
        if (world == null || world.mutableEchoes().isEmpty()) {
            return 0;
        }

        double radiusSqr = DETONATE_RADIUS * DETONATE_RADIUS;
        List<LevelCombatWorld.ActiveEcho> detonated = new ArrayList<>();
        Iterator<LevelCombatWorld.ActiveEcho> it = world.mutableEchoes().iterator();
        while (it.hasNext()) {
            LevelCombatWorld.ActiveEcho echo = it.next();
            if (echo.pos().distSqr(pos) <= radiusSqr) {
                detonated.add(echo);
                it.remove();
            }
        }
        if (detonated.isEmpty()) {
            return 0;
        }
        for (LevelCombatWorld.ActiveEcho echo : detonated) {
            explode(serverLevel, echo, attacker);
        }
        if (attacker instanceof Player player) {
            Set<Element> distinct = new HashSet<>();
            for (LevelCombatWorld.ActiveEcho echo : detonated) {
                distinct.add(echo.element());
            }
            for (Element el : distinct) {
                ChainService.report(player, el, ElementActionType.ECHO, null);
            }
        }
        return detonated.size();
    }

    public static void clearNear(Level level, BlockPos pos, double radius) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelCombatCapability.get(serverLevel).ifPresent(world -> {
            double radiusSqr = radius * radius;
            world.mutableEchoes().removeIf(echo -> echo.pos().distSqr(pos) <= radiusSqr);
        });
    }

    public static List<EchoView> snapshot(ServerLevel level) {
        LevelCombatWorld world = LevelCombatCapability.get(level).orElse(null);
        if (world == null || world.mutableEchoes().isEmpty()) {
            return List.of();
        }
        List<EchoView> views = new ArrayList<>(world.mutableEchoes().size());
        for (LevelCombatWorld.ActiveEcho echo : world.mutableEchoes()) {
            views.add(new EchoView(echo.pos(), echo.element(), echo.remainingTicks()));
        }
        return views;
    }

    public static void tickEchoes(ServerLevel level, LevelCombatWorld world) {
        List<LevelCombatWorld.ActiveEcho> echoes = world.mutableEchoes();
        if (echoes.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        Iterator<LevelCombatWorld.ActiveEcho> it = echoes.iterator();
        while (it.hasNext()) {
            LevelCombatWorld.ActiveEcho echo = it.next();
            if (echo.decrementRemaining() <= 0) {
                it.remove();
                continue;
            }
            playAmbient(level, echo, now);
        }
    }

    private static void playAmbient(ServerLevel level, LevelCombatWorld.ActiveEcho echo, long now) {
        boolean expiring = echo.remainingTicks() <= EXPIRING_TICKS;
        if (now % (expiring ? 5 : 10) == 0) {
            level.sendParticles(echo.element().particle(),
                    echo.pos().getX() + 0.5, echo.pos().getY() + 0.9, echo.pos().getZ() + 0.5,
                    expiring ? 4 : 2, 0.12, 0.35, 0.12, 0.005);
        }
        if (!expiring && now % 40 == 0) {
            level.sendParticles(ParticleTypes.END_ROD,
                    echo.pos().getX() + 0.5, echo.pos().getY() + 1.1, echo.pos().getZ() + 0.5,
                    1, 0.05, 0.1, 0.05, 0.001);
        }
    }

    private static void explode(ServerLevel level, LevelCombatWorld.ActiveEcho echo, @Nullable LivingEntity attacker) {
        level.sendParticles(echo.element().particle(),
                echo.pos().getX() + 0.5, echo.pos().getY() + 0.5, echo.pos().getZ() + 0.5,
                20, 0.5, 0.5, 0.5, 0.1);
        level.playSound(null, echo.pos().getX(), echo.pos().getY(), echo.pos().getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.7F, 1.2F);

        AABB box = new AABB(echo.pos()).inflate(EXPLODE_RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != attacker && e.isAlive() && !(e instanceof Player))) {
            DamageHelper.hurtAndResetIFrames(target,
                    attacker != null
                            ? TcdexDamageSources.derivedElement(attacker, echo.element())
                            : target.damageSources().magic(),
                    ECHO_DAMAGE);
        }
    }
}
