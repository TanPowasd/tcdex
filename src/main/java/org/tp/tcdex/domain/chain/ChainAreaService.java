package org.tp.tcdex.domain.chain;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.difficulty.ImbalanceService;
import org.tp.tcdex.domain.reaction.ElementDisintegration;
import org.tp.tcdex.domain.reaction.ReactionEngine;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.world.LevelCombatCapability;
import org.tp.tcdex.state.world.LevelCombatWorld;

import java.util.Iterator;
import java.util.List;

/**
 * 原命连携五大和弦持续领域服务（挂载于 {@link LevelCombatWorld}，随维度卸载自动回收）。
 */
public final class ChainAreaService {

    public static final int SANCTUM_DURATION = 80;
    public static final float SANCTUM_RADIUS = 4.5f;
    public static final int VORTEX_DURATION = 100;
    public static final float VORTEX_RADIUS = 5.5f;
    public static final int TWILIGHT_DURATION = 110;
    public static final float TWILIGHT_RADIUS = 6.5f;
    public static final int STORM_DURATION = 110;
    public static final float STORM_RADIUS = 6.0f;
    public static final int RIFT_DURATION = 160;
    public static final float RIFT_RADIUS = 8.0f;
    public static final int TICK_INTERVAL = 10;
    public static final float AREA_DAMAGE = 1.6f;

    private ChainAreaService() {
    }

    public static void spawnField(
            Level level,
            Vec3 center,
            LevelCombatWorld.ChainFieldKind kind,
            List<Element> elements,
            float durationScale,
            float radiusScale
    ) {
        if (level.isClientSide || elements.isEmpty() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        int baseDuration = switch (kind) {
            case PURE_SANCTUM -> SANCTUM_DURATION;
            case DUET_VORTEX -> VORTEX_DURATION;
            case TWILIGHT_RIFT -> TWILIGHT_DURATION;
            case ELEMENTAL_STORM -> STORM_DURATION;
            case PRIMAL_RIFT -> RIFT_DURATION;
        };
        float baseRadius = switch (kind) {
            case PURE_SANCTUM -> SANCTUM_RADIUS;
            case DUET_VORTEX -> VORTEX_RADIUS;
            case TWILIGHT_RIFT -> TWILIGHT_RADIUS;
            case ELEMENTAL_STORM -> STORM_RADIUS;
            case PRIMAL_RIFT -> RIFT_RADIUS;
        };
        LevelCombatCapability.get(serverLevel).ifPresent(world -> {
            world.addArea(new LevelCombatWorld.ActiveChainArea(
                    center,
                    elements,
                    Math.max(20, Math.round(baseDuration * durationScale)),
                    Math.max(2.0f, baseRadius * radiusScale),
                    kind,
                    null
            ));
            playSpawnSound(serverLevel, center, kind == LevelCombatWorld.ChainFieldKind.PRIMAL_RIFT);
        });
    }

    public static void spawnStorm(Level level, Vec3 center, List<Element> elements) {
        spawnField(level, center, LevelCombatWorld.ChainFieldKind.ELEMENTAL_STORM, elements, 1.0f, 1.0f);
    }

    public static void spawnStorm(Level level, Vec3 center, List<Element> elements,
                                  float durationScale, float radiusScale) {
        spawnField(level, center, LevelCombatWorld.ChainFieldKind.ELEMENTAL_STORM, elements, durationScale, radiusScale);
    }

    public static void spawnRift(Level level, Vec3 center, List<Element> elements) {
        spawnField(level, center, LevelCombatWorld.ChainFieldKind.PRIMAL_RIFT, elements, 1.0f, 1.0f);
    }

    public static void spawnRift(Level level, Vec3 center, List<Element> elements,
                                 float durationScale, float radiusScale) {
        spawnField(level, center, LevelCombatWorld.ChainFieldKind.PRIMAL_RIFT, elements, durationScale, radiusScale);
    }

    public static void tickAreas(ServerLevel level, LevelCombatWorld world) {
        List<LevelCombatWorld.ActiveChainArea> areas = world.mutableAreas();
        if (areas.isEmpty()) {
            return;
        }
        Iterator<LevelCombatWorld.ActiveChainArea> it = areas.iterator();
        while (it.hasNext()) {
            LevelCombatWorld.ActiveChainArea area = it.next();
            int rem = area.decrementRemaining();
            int tick = area.incrementTickCounter();
            if (tick % TICK_INTERVAL == 0) {
                applyAreaPulse(level, area, tick / TICK_INTERVAL);
            }
            if (rem <= 0) {
                it.remove();
            }
        }
    }

    private static void applyAreaPulse(ServerLevel level, LevelCombatWorld.ActiveChainArea area, int pulseIndex) {
        List<Element> elements = area.elements();
        if (elements.isEmpty()) {
            return;
        }
        AABB box = new AABB(area.center(), area.center()).inflate(area.radius());
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player));

        switch (area.kind()) {
            case PURE_SANCTUM -> {
                Element lead = elements.get(0);
                for (LivingEntity entity : targets) {
                    DamageHelper.hurtAndResetIFrames(entity, entity.damageSources().magic(), 2.2f);
                    EntityElementalComponent comp = ElementalEntityAccess.of(entity);
                    comp.addElementState(lead, 1.5f, 80);
                    comp.addImbalance(8.0f, lead, ImbalanceService.BREAK_DURATION_TICKS);
                }
            }
            case DUET_VORTEX -> {
                Element active = elements.get(pulseIndex % elements.size());
                for (LivingEntity entity : targets) {
                    DamageHelper.hurtAndResetIFrames(entity, entity.damageSources().magic(), 2.0f);
                    ElementalEntityAccess.of(entity).addElementState(active, 1.2f, 90);
                    ReactionEngine.tryTriggerReaction(entity, active, null);
                }
            }
            case TWILIGHT_RIFT -> {
                for (LivingEntity entity : targets) {
                    Vec3 pull = area.center().subtract(entity.position());
                    if (pull.lengthSqr() > 0.09) {
                        entity.setDeltaMovement(entity.getDeltaMovement().add(pull.normalize().scale(0.18)));
                    }
                    entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1, false, true));
                    DamageHelper.hurtAndResetIFrames(entity, entity.damageSources().magic(), 2.2f);
                    for (Element el : elements) {
                        ElementalEntityAccess.of(entity).addElementState(el, 1.0f, 80);
                    }
                }
            }
            case ELEMENTAL_STORM -> {
                float dmg = AREA_DAMAGE * elements.size();
                for (LivingEntity entity : targets) {
                    DamageHelper.hurtAndResetIFrames(entity, entity.damageSources().magic(), dmg);
                    for (Element el : elements) {
                        ElementalEntityAccess.of(entity).addElementState(el, 1.0f, 100);
                    }
                }
            }
            case PRIMAL_RIFT -> {
                float dmg = 2.0f * elements.size();
                for (LivingEntity entity : targets) {
                    Vec3 pull = area.center().subtract(entity.position());
                    if (pull.lengthSqr() > 0.09) {
                        entity.setDeltaMovement(entity.getDeltaMovement().add(pull.normalize().scale(0.14)));
                    }
                    DamageHelper.hurtAndResetIFrames(entity, entity.damageSources().magic(), dmg);
                    for (Element el : elements) {
                        ElementalEntityAccess.of(entity).addElementState(el, 1.2f, 110);
                    }
                    ElementDisintegration.tryDisintegrate(entity);
                }
            }
        }

        for (Element element : elements) {
            level.sendParticles(element.particle(),
                    area.center().x, area.center().y + 0.5, area.center().z,
                    4, area.radius() * 0.25, area.radius() * 0.25, area.radius() * 0.25, 0.01);
        }
    }

    private static void playSpawnSound(ServerLevel level, Vec3 center, boolean rift) {
        level.playSound(null, center.x, center.y, center.z,
                rift ? SoundEvents.DRAGON_FIREBALL_EXPLODE : SoundEvents.FIREWORK_ROCKET_LAUNCH,
                SoundSource.PLAYERS, 0.8F, 1.3F);
        level.sendParticles(rift ? ParticleTypes.DRAGON_BREATH : ParticleTypes.FIREWORK,
                center.x, center.y + 1.0, center.z, 36, 0.5, 0.5, 0.5, 0.1);
    }
}
