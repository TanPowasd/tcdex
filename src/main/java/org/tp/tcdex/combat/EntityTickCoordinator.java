package org.tp.tcdex.combat;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.core.debug.TcdexDebug;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.domain.difficulty.AdaptationService;
import org.tp.tcdex.domain.difficulty.EliteAffixService;
import org.tp.tcdex.domain.difficulty.ImbalanceService;
import org.tp.tcdex.domain.difficulty.MonsterSynergyService;
import org.tp.tcdex.domain.element.ElementBreakEffectRegistry;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.domain.reaction.ElementDisintegration;
import org.tp.tcdex.domain.shield.MonsterShieldService;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.network.packet.MonsterAuraSyncPacket;
import org.tp.tcdex.network.packet.MonsterCombatSyncPacket;
import org.tp.tcdex.network.packet.MonsterShieldSyncPacket;
import org.tp.tcdex.state.entity.ElementStatus;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.entity.EntityTickHook;

import java.util.Iterator;
import java.util.Map;

/**
 * 生物每 tick 统一协调器（接收极薄 Mixin 转发的 {@link EntityTickHook}，完全运行在常规 Java 包内）。
 *
 * <p>集中执行：环境水/火附着 → 元素状态衰减/DoT/Ignite/冻结疲劳/悬挂/崩解 → 破绽窗口/失衡衰减 →
 * 元素适应衰减 → Boss 棱镜护盾脱战回复 → 精英词缀与怪物协同 → 脏标记批量网络同步。</p>
 */
public final class EntityTickCoordinator {

    private static final Logger LOGGER = LoggerFactory.getLogger(EntityTickCoordinator.class);

    private static final int ENVIRONMENT_INTERVAL = 40;
    private static final int DOT_INTERVAL = 10;
    private static final int FLASH_INTERVAL = 15;

    private static final int FREEZE_TICKS = 60;
    private static final int FREEZE_FATIGUE_STEP = 12;
    private static final int FREEZE_MIN_TICKS = 15;
    private static final int THAW_RECOVERY_TICKS = 200;
    private static final int FREEZE_AMPLIFIER = 250;

    private static final float IGNITE_DAMAGE = 100.0f;
    private static final double IGNITE_RADIUS = 4.0;

    private EntityTickCoordinator() {
    }

    public static void init() {
        EntityElementalComponent.setCallbacks(
                EntityTickCoordinator::broadcastAuraClear,
                EntityTickCoordinator::emitElementFlash
        );
        EntityTickHook.register(EntityTickCoordinator::onLivingTick);
    }

    public static void onLivingTick(LivingEntity self, EntityElementalComponent comp) {
        Level level = self.level();
        if (level.isClientSide) {
            return;
        }
        long now = level.getGameTime();

        // 1. 水中/雨中潮汐附着、火焰/熔岩烈日附着
        tickEnvironmentAttachment(self, comp);

        // 2. 元素状态、DoT、Ignite、冻结、悬挂与元素崩解
        tickElementStates(self, comp, level);

        // 3. 破绽入场演出、窗口维持与失衡自然衰减
        tickBreakWindow(self, comp, level, now);

        // 4. 元素适应每秒衰减
        AdaptationService.tickDecay(comp, now);

        // 5. Boss 棱镜护盾脱战回复
        MonsterShieldService.tickPrismRegen(self, now);

        // 6. 精英词缀与同元素怪物协同
        EliteAffixService.tickEntity(self, comp);
        MonsterSynergyService.tickEntity(self, comp);

        // 7. 脏标记批量同步给追踪客户端
        flushNetworkSync(self, comp);
    }

    private static void tickEnvironmentAttachment(LivingEntity self, EntityElementalComponent comp) {
        if (self.tickCount % ENVIRONMENT_INTERVAL != 0 || !self.isAlive()) {
            return;
        }
        if (self.isInWaterRainOrBubble()) {
            comp.addElementState(Elements.TIDE, 1.0f, 100);
        }
        if (self.isOnFire()) {
            comp.addElementState(Elements.SOLAR, 25.0f, 100);
        }
    }

    private static void tickElementStates(LivingEntity self, EntityElementalComponent comp, Level level) {
        Map<Element, ElementStatus> states = comp.mutableStates();
        if (states.isEmpty()) {
            if (comp.frozenTicks() > 0) {
                comp.setFrozenTicks(comp.frozenTicks() - 1);
                comp.setThawRecovery(0);
            } else if (comp.freezeFatigue() > 0) {
                int nextThaw = comp.thawRecovery() + 1;
                if (nextThaw >= THAW_RECOVERY_TICKS) {
                    comp.setThawRecovery(0);
                    comp.setFreezeFatigue(comp.freezeFatigue() - 1);
                } else {
                    comp.setThawRecovery(nextThaw);
                }
            }
            return;
        }

        boolean scorchTick = comp.incrementScorchCounter() >= DOT_INTERVAL;
        boolean moonTick = comp.incrementMoonCounter() >= DOT_INTERVAL;
        if (scorchTick) {
            comp.resetScorchCounter();
        }
        if (moonTick) {
            comp.resetMoonCounter();
        }

        if (comp.frozenTicks() > 0) {
            comp.setFrozenTicks(comp.frozenTicks() - 1);
            comp.setThawRecovery(0);
        } else if (comp.freezeFatigue() > 0) {
            int nextThaw = comp.thawRecovery() + 1;
            if (nextThaw >= THAW_RECOVERY_TICKS) {
                comp.setThawRecovery(0);
                comp.setFreezeFatigue(comp.freezeFatigue() - 1);
            } else {
                comp.setThawRecovery(nextThaw);
            }
        }

        float auraDecay = ConfigSnapshot.get().elements().auraDecayPerTick();
        Iterator<Map.Entry<Element, ElementStatus>> it = states.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Element, ElementStatus> entry = it.next();
            Element type = entry.getKey();
            ElementStatus status = entry.getValue();

            if (status.decrementDuration() <= 0) {
                broadcastAuraClear(self, type);
                it.remove();
                continue;
            }

            if (status.aura() > 0.0f) {
                status.consumeAura(auraDecay);
                if (status.aura() <= 0.0f) {
                    broadcastAuraClear(self, type);
                }
            }

            if (Elements.SOLAR.equals(type) && status.stacks() >= ElementStatus.MAX_STACKS) {
                ignite(self, type);
                broadcastAuraClear(self, type);
                it.remove();
                if (TcdexDebug.isElementalEnabled()) {
                    LOGGER.info("[元素调试] {} Ignite 引爆!", self.getDisplayName().getString());
                }
                continue;
            }

            if (scorchTick && Elements.SOLAR.equals(type)) {
                applyDot(self, type, status);
            }

            if (moonTick && Elements.MOON.equals(type)) {
                applyDot(self, type, status);
            }

            if (Elements.STASIS.equals(type)) {
                applyStasis(self, comp, status);
            }

            if (Elements.STRAND.equals(type) && status.stacks() >= ElementStatus.MAX_STACKS) {
                applySuspend(self, level, type);
            }
        }

        ElementDisintegration.tryDisintegrate(self);
    }

    private static void applyDot(LivingEntity self, Element type, ElementStatus status) {
        var def = ElementRegistry.get(type);
        float perStack = def == null ? 0.0f : def.doTPerStack();
        if (perStack <= 0.0f || status.stacks() <= 0.0f) {
            return;
        }
        float resistance = ElementResistanceService.getResistance(self, type);
        float dot = status.stacks() * perStack * DOT_INTERVAL * resistance;
        if (dot > 0.01f) {
            DamageHelper.hurtAndResetIFrames(self, TcdexDamageSources.scorch(self), dot);
        }
    }

    private static void applyStasis(LivingEntity self, EntityElementalComponent comp, ElementStatus status) {
        if (status.stacks() >= ElementStatus.MAX_STACKS) {
            if (comp.frozenTicks() <= 0) {
                int freezeDuration = Math.max(FREEZE_MIN_TICKS,
                        FREEZE_TICKS - FREEZE_FATIGUE_STEP * comp.freezeFatigue());
                comp.setFreezeFatigue(comp.freezeFatigue() + 1);
                comp.setFrozenTicks(freezeDuration);
                self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        freezeDuration, FREEZE_AMPLIFIER, false, true));
                if (TcdexDebug.isElementalEnabled()) {
                    LOGGER.info("[元素调试] {} 冻结!", self.getDisplayName().getString());
                }
            }
        } else if (status.stacks() >= 75.0f) {
            self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
        } else if (status.stacks() >= 50.0f) {
            self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, true));
        }
    }

    private static void applySuspend(LivingEntity self, Level level, Element type) {
        self.setDeltaMovement(0.0, 0.0, 0.0);
        self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, true));
        if (self instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        if (self.tickCount % 20 == 0 && level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(type.particle(),
                    self.getX(), self.getY() + 0.8, self.getZ(), 4, 0.3, 0.4, 0.3, 0.02);
        }
    }

    private static void ignite(LivingEntity self, Element type) {
        Level level = self.level();
        float damage = IGNITE_DAMAGE * ElementResistanceService.getResistance(self, type);
        DamageSource source = self.damageSources().indirectMagic(self, null);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                self.getBoundingBox().inflate(IGNITE_RADIUS),
                e -> e != self && e.isAlive() && !(e instanceof Player))) {
            DamageHelper.hurtAndResetIFrames(entity, source, damage);
            entity.setSecondsOnFire(3);
        }
        level.playSound(null, self.getX(), self.getY(), self.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.0F, 1.0F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                    self.getX(), self.getY() + 0.5, self.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private static void tickBreakWindow(LivingEntity self, EntityElementalComponent comp, Level level, long now) {
        if (comp.consumeBreakJustEntered()) {
            ElementBreakEffectRegistry.onBreakEnter(level, self, comp.breakSource());
        }
        if (comp.breakTicks() > 0) {
            int remaining = comp.breakTicks() - 1;
            self.setDeltaMovement(0.0, 0.0, 0.0);
            self.hurtMarked = true;
            if (self instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setTarget(null);
            }
            self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, true));
            self.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 10, 2, false, true));

            if (comp.breakSource() != null && now % 20 == 0) {
                ElementBreakEffectRegistry.onBreakTick(level, self, comp.breakSource());
            }

            comp.setBreakTicks(remaining);
        } else if (comp.imbalance() > 0.0f
                && comp.incrementImbalanceDecayCounter() >= ImbalanceService.DECAY_INTERVAL_TICKS) {
            comp.resetImbalanceDecayCounter();
            comp.decayImbalance(ImbalanceService.DECAY_AMOUNT);
        }
    }

    public static void flushNetworkSync(LivingEntity self, EntityElementalComponent comp) {
        if (self.level().isClientSide) {
            return;
        }
        if (comp.consumeAuraDirty()) {
            for (Map.Entry<Element, ElementStatus> entry : comp.statesView().entrySet()) {
                float aura = entry.getValue().aura();
                if (aura > 0.0f) {
                    TcdexNetwork.sendToTracking(self,
                            new MonsterAuraSyncPacket(self.getId(), entry.getKey().id(), aura));
                }
            }
        }
        if (comp.consumeCombatDirty()) {
            Element breakSrc = comp.breakSource();
            TcdexNetwork.sendToTracking(self, new MonsterCombatSyncPacket(
                    self.getId(),
                    comp.imbalance(),
                    comp.breakTicks(),
                    breakSrc != null ? breakSrc.id() : "",
                    comp.adaptationsView()
            ));
        }
        if (comp.consumeShieldDirty()) {
            Element shieldEl = comp.shieldElement();
            TcdexNetwork.sendToTracking(self, new MonsterShieldSyncPacket(
                    self.getId(),
                    shieldEl != null ? shieldEl.id() : "",
                    comp.shieldAmount()
            ));
        }
    }

    private static void broadcastAuraClear(LivingEntity self, Element type) {
        if (!self.level().isClientSide && type != null) {
            TcdexNetwork.sendToTracking(self, new MonsterAuraSyncPacket(self.getId(), type.id(), 0.0f));
        }
    }

    private static void emitElementFlash(LivingEntity self, Element type) {
        if (type == null || !(self.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        EntityElementalComponent comp = org.tp.tcdex.state.entity.ElementalEntityAccess.of(self);
        long now = serverLevel.getGameTime();
        long lastFlash = comp.getLastFlashTime(type);
        if (lastFlash != Long.MIN_VALUE && now - lastFlash < FLASH_INTERVAL) {
            return;
        }
        comp.setLastFlashTime(type, now);
        serverLevel.sendParticles(type.particle(),
                self.getX(), self.getY() + 0.8, self.getZ(), 6, 0.25, 0.35, 0.25, 0.03);
    }
}
