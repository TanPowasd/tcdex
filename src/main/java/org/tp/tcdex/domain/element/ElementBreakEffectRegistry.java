package org.tp.tcdex.domain.element;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.state.entity.ElementalEntityAccess;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 怪物失衡破绽窗口效果注册表（进入破绽瞬发 + 破绽期间周期触发）。
 */
public final class ElementBreakEffectRegistry {

    public interface BreakEffect {
        default void onBreakEnter(Level level, LivingEntity self, Element source) {}
        default void onBreakTick(Level level, LivingEntity self, Element source) {}
    }

    private static final BreakEffect NOOP = new BreakEffect() {};
    private static final Map<Element, BreakEffect> EFFECTS = new ConcurrentHashMap<>();

    static {
        registerDefaults();
    }

    private ElementBreakEffectRegistry() {
    }

    public static void register(Element element, BreakEffect effect) {
        if (element != null && effect != null) {
            EFFECTS.put(element, effect);
        }
    }

    public static BreakEffect get(@Nullable Element element) {
        return element == null ? NOOP : EFFECTS.getOrDefault(element, NOOP);
    }

    public static void onBreakEnter(Level level, LivingEntity self, @Nullable Element source) {
        if (source != null && !level.isClientSide) {
            get(source).onBreakEnter(level, self, source);
        }
    }

    public static void onBreakTick(Level level, LivingEntity self, @Nullable Element source) {
        if (source != null && !level.isClientSide) {
            get(source).onBreakTick(level, self, source);
        }
    }

    private static void registerDefaults() {
        register(Elements.SOLAR, new BreakEffect() {
            @Override
            public void onBreakEnter(Level level, LivingEntity self, Element source) {
                self.setSecondsOnFire(3);
                playParticles(level, self, source);
            }

            @Override
            public void onBreakTick(Level level, LivingEntity self, Element source) {
                self.setSecondsOnFire(2);
            }
        });

        register(Elements.ARC, new BreakEffect() {
            @Override
            public void onBreakEnter(Level level, LivingEntity self, Element source) {
                DamageSource zap = TcdexDamageSources.derivedElement(self, Elements.ARC);
                for (LivingEntity e : area(level, self, 3.0)) {
                    DamageHelper.hurtAndResetIFrames(e, zap, 3.0f);
                }
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 0.7F, 1.5F);
                playParticles(level, self, source);
            }

            @Override
            public void onBreakTick(Level level, LivingEntity self, Element source) {
                LivingEntity nearest = null;
                double best = 9.0;
                for (LivingEntity e : area(level, self, 3.0)) {
                    double d = e.distanceToSqr(self);
                    if (d < best) {
                        best = d;
                        nearest = e;
                    }
                }
                if (nearest != null) {
                    DamageHelper.hurtAndResetIFrames(nearest, TcdexDamageSources.derivedElement(self, Elements.ARC), 2.0f);
                    if (level instanceof ServerLevel server) {
                        server.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                                nearest.getX(), nearest.getY() + 1.0, nearest.getZ(),
                                6, 0.2, 0.2, 0.2, 0.05);
                    }
                }
            }
        });

        register(Elements.VOID, new BreakEffect() {
            @Override
            public void onBreakEnter(Level level, LivingEntity self, Element source) {
                DamageSource boom = TcdexDamageSources.derivedElement(self, Elements.VOID);
                for (LivingEntity e : area(level, self, 2.5)) {
                    DamageHelper.hurtAndResetIFrames(e, boom, 4.0f);
                }
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.7F, 1.3F);
                playParticles(level, self, source);
            }
        });

        register(Elements.MISTFLOW, new BreakEffect() {
            @Override
            public void onBreakEnter(Level level, LivingEntity self, Element source) {
                pull(level, self, 5.0, 0.8, false);
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 0.8F, 1.2F);
                playParticles(level, self, source);
            }

            @Override
            public void onBreakTick(Level level, LivingEntity self, Element source) {
                pull(level, self, 4.0, 0.15, false);
            }
        });

        register(Elements.SINKSTAR, new BreakEffect() {
            @Override
            public void onBreakEnter(Level level, LivingEntity self, Element source) {
                pull(level, self, 5.0, 0.8, true);
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.WITHER_BREAK_BLOCK, SoundSource.HOSTILE, 0.8F, 1.2F);
                playParticles(level, self, source);
            }
        });

        register(Elements.PRISM, new BreakEffect() {
            @Override
            public void onBreakEnter(Level level, LivingEntity self, Element source) {
                DamageSource splash = TcdexDamageSources.derivedElement(self, Elements.PRISM);
                for (LivingEntity e : area(level, self, 3.0)) {
                    DamageHelper.hurtAndResetIFrames(e, splash, 3.0f);
                }
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.9F, 1.4F);
                playParticles(level, self, source);
            }
        });

        register(Elements.STASIS, new BreakEffect() {
            @Override
            public void onBreakEnter(Level level, LivingEntity self, Element source) {
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.9F, 1.3F);
                playParticles(level, self, source);
            }
        });

        register(Elements.STRAND, new BreakEffect() {
            @Override
            public void onBreakTick(Level level, LivingEntity self, Element source) {
                DamageHelper.hurtAndResetIFrames(self, self.damageSources().magic(), 1.0f);
            }
        });

        register(Elements.MOON, new BreakEffect() {
            @Override
            public void onBreakTick(Level level, LivingEntity self, Element source) {
                DamageHelper.hurtAndResetIFrames(self, self.damageSources().magic(), 1.0f);
                if (level instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SCULK_SOUL,
                            self.getX(), self.getY() + 1.0, self.getZ(), 6, 0.25, 0.25, 0.25, 0.02);
                }
            }
        });

        register(Elements.TIDE, new BreakEffect() {
            @Override
            public void onBreakTick(Level level, LivingEntity self, Element source) {
                ElementalEntityAccess.of(self).addElementState(Elements.TIDE, 1.0f, 60);
            }
        });

        register(Elements.KINETIC, new BreakEffect() {
            @Override
            public void onBreakTick(Level level, LivingEntity self, Element source) {
                DamageHelper.hurtAndResetIFrames(self, TcdexDamageSources.pure(self), 1.5f);
            }
        });
    }

    private static List<LivingEntity> area(Level level, LivingEntity center, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(radius),
                e -> e != center && e.isAlive() && !(e instanceof Player));
    }

    private static void pull(Level level, LivingEntity center, double radius, double scale, boolean sinkstarDamage) {
        Vec3 c = center.position();
        DamageSource sinkstarSrc = sinkstarDamage ? TcdexDamageSources.derivedElement(center, Elements.SINKSTAR) : null;
        for (LivingEntity e : area(level, center, radius)) {
            Vec3 dir = c.subtract(e.position());
            if (dir.lengthSqr() > 0.001) {
                e.setDeltaMovement(e.getDeltaMovement().add(dir.normalize().scale(scale)));
                e.hurtMarked = true;
            }
            if (sinkstarSrc != null) {
                DamageHelper.hurtAndResetIFrames(e, sinkstarSrc, 2.0f);
            }
        }
    }

    private static void playParticles(Level level, LivingEntity self, Element source) {
        if (level instanceof ServerLevel server) {
            server.sendParticles(source.particle(), self.getX(), self.getY() + 0.9, self.getZ(),
                    24, 0.4, 0.4, 0.4, 0.08);
        }
    }
}
