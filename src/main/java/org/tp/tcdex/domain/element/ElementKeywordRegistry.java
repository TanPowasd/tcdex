package org.tp.tcdex.domain.element;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementCategory;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.state.entity.ElementStatus;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 命运2 元素关键词与月蚀光能净化处理器注册中心。
 */
public final class ElementKeywordRegistry {

    private static final float SHATTER_MULTIPLIER = 1.5f;
    private static final float WEAKEN_MULTIPLIER = 1.15f;
    private static final float SEVER_MULTIPLIER = 0.6f;

    private static final float VOLATILE_HEALTH_PERCENT = 0.1f;
    private static final float VOLATILE_RADIUS = 1.5f;
    private static final float VOLATILE_SELF_RATIO = 0.5f;

    private static final float JOLT_DAMAGE = 4.0f;
    private static final float JOLT_RADIUS = 2.5f;
    private static final int JOLT_TARGETS = 3;
    private static final int BLIND_DURATION = 80;

    private static final float REFRACT_SPLASH_RATIO = 0.3f;
    private static final float REFRACT_RADIUS = 2.5f;
    private static final float REFRACT_MIN_SPLASH = 0.5f;

    private static final float MOON_PURIFY_MAX_DAMAGE = 4.0f;

    public static final class KeywordContext {
        private final LivingEntity target;
        @Nullable
        private final LivingEntity attacker;
        private final Element keywordElement;
        @Nullable
        private final Element attackElement;
        private final float amount;
        private final List<ItemStack> attackerTools;

        public KeywordContext(LivingEntity target, @Nullable LivingEntity attacker,
                              Element keywordElement, @Nullable Element attackElement, float amount) {
            this.target = target;
            this.attacker = attacker;
            this.keywordElement = keywordElement;
            this.attackElement = attackElement;
            this.amount = amount;
            if (attacker instanceof Player player) {
                this.attackerTools = ToolBridge.get().heldUsableTools(player);
            } else if (target instanceof Player targetPlayer) {
                this.attackerTools = ToolBridge.get().heldUsableTools(targetPlayer);
            } else {
                this.attackerTools = List.of();
            }
        }

        public LivingEntity target() { return target; }
        @Nullable public LivingEntity attacker() { return attacker; }
        public Element keywordElement() { return keywordElement; }
        @Nullable public Element attackElement() { return attackElement; }
        public float amount() { return amount; }

        public float applyHookMultiplier(float baseMultiplier) {
            float mult = baseMultiplier;
            ToolBridge bridge = ToolBridge.get();
            for (ItemStack tool : attackerTools) {
                mult = bridge.modifyKeywordMultiplier(tool, keywordElement, mult);
            }
            return mult;
        }

        public float applyDamageModifier(float baseDamage) {
            float dmg = baseDamage;
            ToolBridge bridge = ToolBridge.get();
            for (ItemStack tool : attackerTools) {
                dmg = bridge.modifyKeywordDamage(tool, keywordElement, dmg);
            }
            return dmg;
        }

        public float applyRadiusModifier(float baseRadius) {
            float rad = baseRadius;
            ToolBridge bridge = ToolBridge.get();
            for (ItemStack tool : attackerTools) {
                rad = bridge.modifyKeywordRadius(tool, keywordElement, rad);
            }
            return rad;
        }
    }

    public interface KeywordHandler {
        default float modifyHurt(KeywordContext context) {
            return context.amount();
        }

        default float onHurtEffect(KeywordContext context) {
            return 0.0f;
        }
    }

    private static final KeywordHandler DEFAULT_HANDLER = new KeywordHandler() {};
    private static final Map<Element, KeywordHandler> HANDLERS = new ConcurrentHashMap<>();

    static {
        registerDefaults();
    }

    private ElementKeywordRegistry() {
    }

    public static void register(Element element, KeywordHandler handler) {
        if (element != null && handler != null) {
            HANDLERS.put(element, handler);
        }
    }

    public static KeywordHandler get(Element element) {
        return element == null ? DEFAULT_HANDLER : HANDLERS.getOrDefault(element, DEFAULT_HANDLER);
    }

    /**
     * 对一次非派生的受击结算全部已注册关键词：月蚀光能净化 → 伤害倍率（Sever/Shatter/Weaken） → 受击爆发（Volatile/Jolt/Refract）。
     */
    public static float processHurt(LivingEntity target, @Nullable LivingEntity attacker,
                                    @Nullable Element attackElement, float initialAmount) {
        EntityElementalComponent targetComp = ElementalEntityAccess.of(target);

        // 1. 月蚀光能净化：光能或动能命中带月标记的目标时，净化月标记并造成暗影附加伤害
        float moonStacks = targetComp.getStacks(Elements.MOON);
        if (moonStacks > 0.0f && (attackElement == null
                || ElementRegistry.getCategory(attackElement) == ElementCategory.LIGHT)) {
            float purifyDmg = MOON_PURIFY_MAX_DAMAGE * (moonStacks / (float) ElementStatus.MAX_STACKS);
            DamageHelper.hurtAndResetIFrames(target,
                    attacker != null ? attacker.damageSources().magic() : target.damageSources().magic(),
                    purifyDmg);
            targetComp.clearElementState(Elements.MOON);
        }

        // 2. 伤害倍率修正（如缚丝 Sever、冰影 Shatter、虚空 Weaken 及自定义元素关键词）
        float current = initialAmount;
        for (Map.Entry<Element, KeywordHandler> entry : HANDLERS.entrySet()) {
            KeywordContext ctx = new KeywordContext(target, attacker, entry.getKey(), attackElement, current);
            current = entry.getValue().modifyHurt(ctx);
        }

        // 3. 受击附带触发效果（如虚空 Volatile、电能 Jolt、棱镜 Refract）
        float bonusSelfDamage = 0.0f;
        for (Map.Entry<Element, KeywordHandler> entry : HANDLERS.entrySet()) {
            KeywordContext ctx = new KeywordContext(target, attacker, entry.getKey(), attackElement, current);
            bonusSelfDamage += entry.getValue().onHurtEffect(ctx);
        }
        return Math.max(0.0f, current + bonusSelfDamage);
    }

    private static void registerDefaults() {
        // 冰影 Shatter
        register(Elements.STASIS, new KeywordHandler() {
            @Override
            public float modifyHurt(KeywordContext ctx) {
                if (ElementalEntityAccess.of(ctx.target()).getStacks(Elements.STASIS) >= ElementStatus.MAX_STACKS) {
                    return ctx.amount() * ctx.applyHookMultiplier(SHATTER_MULTIPLIER);
                }
                return ctx.amount();
            }
        });

        // 虚空 Weaken + Volatile
        register(Elements.VOID, new KeywordHandler() {
            @Override
            public float modifyHurt(KeywordContext ctx) {
                if (ElementalEntityAccess.of(ctx.target()).getStacks(Elements.VOID) > 0.0f) {
                    return ctx.amount() * ctx.applyHookMultiplier(WEAKEN_MULTIPLIER);
                }
                return ctx.amount();
            }

            @Override
            public float onHurtEffect(KeywordContext ctx) {
                LivingEntity target = ctx.target();
                EntityElementalComponent comp = ElementalEntityAccess.of(target);
                if (comp.getStacks(Elements.VOID) <= 0.0f) {
                    return 0.0f;
                }
                comp.clearElementState(Elements.VOID);
                float resistance = ElementResistanceService.getResistance(target, Elements.VOID);
                float percent = ctx.applyDamageModifier(VOLATILE_HEALTH_PERCENT);
                float radius = ctx.applyRadiusModifier(VOLATILE_RADIUS);
                float explosion = target.getMaxHealth() * percent * resistance;
                DamageHelper.derivedElementDamageAround(target, ctx.attacker(), Elements.VOID, explosion, radius);
                playExplosion(target, ParticleTypes.POOF);
                return explosion * VOLATILE_SELF_RATIO;
            }
        });

        // 电能 Jolt
        register(Elements.ARC, new KeywordHandler() {
            @Override
            public float onHurtEffect(KeywordContext ctx) {
                LivingEntity target = ctx.target();
                EntityElementalComponent comp = ElementalEntityAccess.of(target);
                if (comp.getStacks(Elements.ARC) <= 0.0f) {
                    return 0.0f;
                }
                comp.clearElementState(Elements.ARC);
                joltChain(target, ctx.attacker(),
                        ctx.applyDamageModifier(JOLT_DAMAGE),
                        ctx.applyRadiusModifier(JOLT_RADIUS));
                return 0.0f;
            }
        });

        // 棱镜 Refract
        register(Elements.PRISM, new KeywordHandler() {
            @Override
            public float onHurtEffect(KeywordContext ctx) {
                LivingEntity target = ctx.target();
                EntityElementalComponent comp = ElementalEntityAccess.of(target);
                if (comp.getStacks(Elements.PRISM) <= 0.0f) {
                    return 0.0f;
                }
                comp.clearElementState(Elements.PRISM);
                float splash = ctx.amount() * ctx.applyDamageModifier(REFRACT_SPLASH_RATIO);
                if (splash > REFRACT_MIN_SPLASH) {
                    DamageHelper.derivedElementDamageAround(target, ctx.attacker(), Elements.PRISM,
                            splash, ctx.applyRadiusModifier(REFRACT_RADIUS));
                    playExplosion(target, ParticleTypes.FIREWORK);
                }
                return 0.0f;
            }
        });

        // 缚丝 Sever
        register(Elements.STRAND, new KeywordHandler() {
            @Override
            public float modifyHurt(KeywordContext ctx) {
                LivingEntity attacker = ctx.attacker();
                if (attacker != null && ElementalEntityAccess.of(attacker).getStacks(Elements.STRAND) > 0.0f) {
                    return ctx.amount() * ctx.applyHookMultiplier(SEVER_MULTIPLIER);
                }
                return ctx.amount();
            }
        });
    }

    private static void joltChain(LivingEntity center, @Nullable LivingEntity attacker, float damage, float radius) {
        Level level = center.level();
        int count = 0;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                center.getBoundingBox().inflate(radius),
                e -> e != center && e != attacker && e.isAlive() && !(e instanceof Player))) {
            if (count++ >= JOLT_TARGETS) {
                break;
            }
            DamageHelper.derivedElementDamage(entity, attacker, Elements.ARC, damage);
            entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_DURATION, 0, false, true));
            if (entity instanceof Mob mob) {
                mob.setTarget(null);
            }
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        entity.getX(), entity.getY() + 0.8, entity.getZ(), 6, 0.2, 0.2, 0.2, 0.05);
            }
        }
    }

    private static void playExplosion(LivingEntity center, ParticleOptions particle) {
        Level level = center.level();
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.6F, 1.2F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(particle, center.getX(), center.getY() + 0.5, center.getZ(),
                    10, 0.3, 0.3, 0.3, 0.02);
        }
    }
}
