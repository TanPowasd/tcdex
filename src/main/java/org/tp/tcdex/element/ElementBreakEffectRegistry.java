package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

import java.util.Map;
import java.util.HashMap;

/**
 * 破绽类型效果注册表。
 *
 * <p>替代 Mixin 中硬编码的破绽 switch，允许附属 Mod 覆盖或注册自定义破绽行为。</p>
 */
public final class ElementBreakEffectRegistry {

    private static final Map<Element, ElementBreakEffect> EFFECTS = new HashMap<>();

    static {
        registerDefaults();
    }

    private ElementBreakEffectRegistry() {
    }

    public static void register(Element type, ElementBreakEffect effect) {
        if (type != null && effect != null) {
            EFFECTS.put(type, effect);
        }
    }

    public static ElementBreakEffect get(Element type) {
        return EFFECTS.getOrDefault(type, new ElementBreakEffect() {
        });
    }

    public static void onBreakEnter(Level level, LivingEntity self, Element source) {
        if (source != null && !level.isClientSide) {
            get(source).onBreakEnter(level, self, source);
        }
    }

    public static void onBreakTick(Level level, LivingEntity self, Element source) {
        if (source != null && !level.isClientSide) {
            get(source).onBreakTick(level, self, source);
        }
    }

    private static void registerDefaults() {
        register(Elements.SOLAR, new ElementBreakEffect() {
            @Override public void onBreakEnter(Level level, LivingEntity self, Element source) {
                self.setSecondsOnFire(3);
                playParticles(level, self, source);
            }
            @Override public void onBreakTick(Level level, LivingEntity self, Element source) {
                self.setSecondsOnFire(2);
            }
        });

        register(Elements.ARC, new ElementBreakEffect() {
            @Override public void onBreakEnter(Level level, LivingEntity self, Element source) {
                DamageSource zap = ModDamageSources.derivedElement(self, Elements.ARC);
                for (LivingEntity e : area(level, self, 3.0)) {
                    e.hurt(zap, 3.0f);
                    e.invulnerableTime = 0;
                }
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 0.7F, 1.5F);
                playParticles(level, self, source);
            }
            @Override public void onBreakTick(Level level, LivingEntity self, Element source) {
                LivingEntity nearest = null;
                double best = 9.0;
                for (LivingEntity e : area(level, self, 3.0)) {
                    double d = e.distanceToSqr(self);
                    if (d < best) { best = d; nearest = e; }
                }
                if (nearest != null) {
                    nearest.hurt(ModDamageSources.derivedElement(self, Elements.ARC), 2.0f);
                    nearest.invulnerableTime = 0;
                    if (level instanceof ServerLevel server) {
                        server.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                                nearest.getX(), nearest.getY() + 1.0, nearest.getZ(),
                                6, 0.2, 0.2, 0.2, 0.05);
                    }
                }
            }
        });

        register(Elements.VOID, new ElementBreakEffect() {
            @Override public void onBreakEnter(Level level, LivingEntity self, Element source) {
                DamageSource boom = ModDamageSources.derivedElement(self, Elements.VOID);
                for (LivingEntity e : area(level, self, 2.5)) {
                    e.hurt(boom, 4.0f);
                    e.invulnerableTime = 0;
                }
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.7F, 1.3F);
                playParticles(level, self, source);
            }
        });

        register(Elements.MISTFLOW, new ElementBreakEffect() {
            @Override public void onBreakEnter(Level level, LivingEntity self, Element source) {
                pull(level, self, 5.0, 0.8, false);
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 0.8F, 1.2F);
                playParticles(level, self, source);
            }
            @Override public void onBreakTick(Level level, LivingEntity self, Element source) {
                pull(level, self, 4.0, 0.15, false);
            }
        });

        register(Elements.SINKSTAR, new ElementBreakEffect() {
            @Override public void onBreakEnter(Level level, LivingEntity self, Element source) {
                pull(level, self, 5.0, 0.8, true);
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.WITHER_BREAK_BLOCK, SoundSource.HOSTILE, 0.8F, 1.2F);
                playParticles(level, self, source);
            }
        });

        register(Elements.PRISM, new ElementBreakEffect() {
            @Override public void onBreakEnter(Level level, LivingEntity self, Element source) {
                DamageSource splash = ModDamageSources.derivedElement(self, Elements.PRISM);
                for (LivingEntity e : area(level, self, 3.0)) {
                    e.hurt(splash, 3.0f);
                    e.invulnerableTime = 0;
                }
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.9F, 1.4F);
                playParticles(level, self, source);
            }
        });

        register(Elements.STASIS, new ElementBreakEffect() {
            @Override public void onBreakEnter(Level level, LivingEntity self, Element source) {
                level.playSound(null, self.getX(), self.getY(), self.getZ(),
                        SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.9F, 1.3F);
                playParticles(level, self, source);
            }
        });

        register(Elements.STRAND, new ElementBreakEffect() {
            @Override public void onBreakTick(Level level, LivingEntity self, Element source) {
                self.hurt(self.damageSources().magic(), 1.0f);
            }
        });

        register(Elements.MOON, new ElementBreakEffect() {
            @Override public void onBreakTick(Level level, LivingEntity self, Element source) {
                self.hurt(self.damageSources().magic(), 1.0f);
                if (level instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SCULK_SOUL,
                            self.getX(), self.getY() + 1.0, self.getZ(), 6, 0.25, 0.25, 0.25, 0.02);
                }
            }
        });

        register(Elements.TIDE, new ElementBreakEffect() {
            @Override public void onBreakTick(Level level, LivingEntity self, Element source) {
                IElementalEntity.of(self).addElementState(Elements.TIDE, 1, 60);
            }
        });

        register(Elements.KINETIC, new ElementBreakEffect() {
            @Override public void onBreakTick(Level level, LivingEntity self, Element source) {
                self.hurt(ModDamageSources.pure(self), 1.5f);
                self.invulnerableTime = 0;
            }
        });
    }

    private static java.util.List<LivingEntity> area(Level level, LivingEntity center, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(radius),
                e -> e != center && e.isAlive() && !(e instanceof Player));
    }

    private static void pull(Level level, LivingEntity center, double radius, double scale, boolean sinkstar) {
        Vec3 c = center.position();
        for (LivingEntity e : area(level, center, radius)) {
            Vec3 dir = c.subtract(e.position());
            if (dir.lengthSqr() > 0.001) {
                e.setDeltaMovement(e.getDeltaMovement().add(dir.normalize().scale(scale)));
                e.hurtMarked = true;
            }
            if (sinkstar) {
                e.hurt(ModDamageSources.derivedElement(center, Elements.SINKSTAR), 2.0f);
                e.invulnerableTime = 0;
            }
        }
    }

    private static void playParticles(Level level, LivingEntity self, Element source) {
        if (level instanceof ServerLevel server) {
            server.sendParticles(source.getParticle(), self.getX(), self.getY() + 0.9, self.getZ(),
                    24, 0.4, 0.4, 0.4, 0.08);
        }
    }
}
