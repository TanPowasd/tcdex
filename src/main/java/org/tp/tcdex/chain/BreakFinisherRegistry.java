package org.tp.tcdex.chain;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.tp.tcdex.api.BreakFinisher;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.tp.tcdex.element.Elements;

/**
 * 破绽类型化终结技注册表（v2 原命连携）。
 *
 * <p>按破绽来源元素（{@code IElementalEntity#getBreakSource()}）分派专属终结形态。
 * 附属可通过 {@link #register(Element, BreakFinisher)} 覆盖内置形态或
 * 为 null 键（无来源元素）提供自定义回落行为。</p>
 *
 * <p><b>并发安全</b>：附属 mod 可能在游戏运行期间注册/覆盖终结技，而终结结算在
 * 游戏线程读表。FINISHERS/NAMES 用 {@link ConcurrentHashMap}、CHAIN_FINISHERS 用
 * {@link CopyOnWriteArrayList}——旧实现用非并发容器，运行期注册会在终结迭代时抛
 * {@code ConcurrentModificationException}（审计 #12）。</p>
 */
public final class BreakFinisherRegistry {

    /** 破绽终结的范围效果半径 */
    private static final float FINISHER_AREA_RADIUS = 3.5f;
    /** 破绽终结附加伤害（对目标本身） */
    private static final float FINISHER_BONUS_DAMAGE = 6.0f;

    private static final Map<Element, BreakFinisher> FINISHERS = new ConcurrentHashMap<>();
    private static final Map<Element, String> NAMES = new ConcurrentHashMap<>();
    private static final List<ChainFinisherEntry> CHAIN_FINISHERS = new CopyOnWriteArrayList<>();

    /** 未注册来源/动态元素使用的基础回落终结 */
    private static BreakFinisher FALLBACK = new BreakFinisher() {
        @Override
        public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
            if (elements.isEmpty()) {
                return;
            }
            Element element = elements.get(0);
            target.hurt(ModDamageSources.derivedElement(player, element), 4.0f);
            target.invulnerableTime = 0;
            burst(level, target, element, ParticleTypes.FIREWORK, 20);
            play(level, target, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f);
        }

        @Override
        public String displayName() {
            return "命定终结";
        }
    };

    static {
        registerDefaults();
    }

    private BreakFinisherRegistry() {
    }

    /** 注册/覆盖某来源元素的破绽终结形态 */
    public static void register(@Nullable Element breakSource, BreakFinisher finisher) {
        if (finisher == null) {
            return;
        }
        FINISHERS.put(breakSource, finisher);
        if (finisher.displayName() != null) {
            NAMES.put(breakSource, finisher.displayName());
        }
    }

    /** 注册/覆盖某来源元素的破绽终结形态（显式指定显示名） */
    public static void register(@Nullable Element breakSource, BreakFinisher finisher, String name) {
        if (finisher == null) {
            return;
        }
        FINISHERS.put(breakSource, finisher);
        NAMES.put(breakSource, name);
    }

    public static void unregister(@Nullable Element breakSource) {
        FINISHERS.remove(breakSource);
        NAMES.remove(breakSource);
    }

    /** 重新装配内置默认终结形态（注销自定义覆盖后调用） */
    public static void reloadDefaults() {
        registerDefaults();
    }

    /**
     * 注册一个按连携元素组合匹配的终结技。
     *
     * @param required 连携链中必须包含的元素
     * @param finisher 终结执行器
     * @param name     显示名
     * @param priority 数值越大越优先
     */
    public static void registerChainFinisher(List<Element> required, BreakFinisher finisher, String name, int priority) {
        if (required == null || required.isEmpty() || finisher == null) {
            return;
        }
        CHAIN_FINISHERS.add(new ChainFinisherEntry(
                new LinkedHashSet<>(required), finisher, name, priority));
        CHAIN_FINISHERS.sort(Comparator.comparingInt(ChainFinisherEntry::priority).reversed());
    }

    /** 设置无匹配来源时的通用回落终结 */
    public static void setFallback(BreakFinisher finisher) {
        if (finisher != null) {
            FALLBACK = finisher;
        }
    }

    /** 根据连携元素与破绽来源解析实际执行的终结技 */
    @Nullable
    private static BreakFinisher resolve(ServerLevel level, Player player, LivingEntity target,
                                         List<Element> elements, @Nullable Element breakSource) {
        for (ChainFinisherEntry entry : CHAIN_FINISHERS) {
            if (entry.required().stream().allMatch(elements::contains)) {
                return entry.finisher();
            }
        }
        BreakFinisher source = FINISHERS.get(breakSource);
        return source != null ? source : FALLBACK;
    }

    @Nullable
    public static BreakFinisher get(@Nullable Element breakSource) {
        return FINISHERS.get(breakSource);
    }

    /** 终结名称（弹字用） */
    public static String finisherName(@Nullable Element breakSource) {
        return finisherName(breakSource, List.of());
    }

    /** 根据连携元素与破绽来源解析终结名称（链组合优先） */
    public static String finisherName(@Nullable Element breakSource, List<Element> elements) {
        if (elements != null) {
            for (ChainFinisherEntry entry : CHAIN_FINISHERS) {
                if (entry.required().stream().allMatch(elements::contains)) {
                    return entry.name();
                }
            }
        }
        return NAMES.getOrDefault(breakSource, FALLBACK.displayName() != null ? FALLBACK.displayName() : "命定终结");
    }

    /**
     * 执行破绽终结：按来源元素分派；无匹配时静默回落（基础终结伤害已由 ChainManager 结算）。
     */
    public static void execute(net.minecraft.world.level.Level level, Player player, LivingEntity target,
                               List<Element> elements, @Nullable Element breakSource) {
        if (level.isClientSide) {
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        BreakFinisher finisher = resolve(serverLevel, player, target, elements, breakSource);
        if (finisher != null) {
            finisher.execute(serverLevel, player, target, elements);
        }
    }

    private record ChainFinisherEntry(Set<Element> required, BreakFinisher finisher,
                                       String name, int priority) {
    }

    // ===== 内置形态 =====

    private static void registerDefaults() {
        // 烈日·燃尽终结：目标猛烈点燃，火焰向周围蔓延
        register(Elements.SOLAR, new BreakFinisher() {
            @Override
            public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
                target.setSecondsOnFire(5);
                hurtArea(level, player, target, Elements.SOLAR, FINISHER_BONUS_DAMAGE * 0.5f);
                for (LivingEntity near : areaTargets(level, target)) {
                    near.setSecondsOnFire(3);
                }
                burst(level, target, Elements.SOLAR, ParticleTypes.FLAME, 40);
                play(level, target, SoundEvents.BLAZE_SHOOT, 1.4f);
            }
        }, "燃尽终结");

        // 电能·过载终结：连锁闪电跳跃至最多 4 个额外目标并致盲
        register(Elements.ARC, new BreakFinisher() {
            @Override
            public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
                hurtTarget(level, player, target, Elements.ARC, FINISHER_BONUS_DAMAGE);
                int jumps = 0;
                for (LivingEntity near : areaTargets(level, target)) {
                    if (jumps >= 4) {
                        break;
                    }
                    jumps++;
                    near.hurt(ModDamageSources.derivedElement(player, Elements.ARC), FINISHER_BONUS_DAMAGE * 0.6f);
                    near.invulnerableTime = 0;
                    near.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, true));
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            near.getX(), near.getY() + 1, near.getZ(), 12, 0.3, 0.5, 0.3, 0.05);
                }
                burst(level, target, Elements.ARC, ParticleTypes.ELECTRIC_SPARK, 30);
                play(level, target, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.2f);
            }
        }, "过载终结");

        // 虚空·湮灭终结：目标最大生命 10% 的湮灭爆炸 + 周围虚弱（Weaken）
        register(Elements.VOID, new BreakFinisher() {
            @Override
            public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
                float volatileDamage = Math.max(4.0f, target.getMaxHealth() * 0.10f);
                hurtTarget(level, player, target, Elements.VOID, volatileDamage);
                for (LivingEntity near : areaTargets(level, target)) {
                    near.hurt(ModDamageSources.derivedElement(player, Elements.VOID), volatileDamage * 0.5f);
                    near.invulnerableTime = 0;
                    near.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1, false, true));
                }
                burst(level, target, Elements.VOID, ParticleTypes.PORTAL, 40);
                play(level, target, SoundEvents.WITHER_HURT, 0.8f);
            }
        }, "湮灭终结");

        // 冰影·碎裂终结：冻结粉碎 + 减速碎片场
        register(Elements.STASIS, new BreakFinisher() {
            @Override
            public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
                hurtTarget(level, player, target, Elements.STASIS, FINISHER_BONUS_DAMAGE * 1.25f);
                for (LivingEntity near : areaTargets(level, target)) {
                    near.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3, false, true));
                }
                level.sendParticles(ParticleTypes.ITEM_SNOWBALL,
                        target.getX(), target.getY() + 1, target.getZ(), 30, 0.5, 0.6, 0.5, 0.15);
                play(level, target, SoundEvents.GLASS_BREAK, 0.9f);
            }
        }, "碎裂终结");

        // 缚丝·绞断终结：范围悬挂（Levitation）+ 虚弱（Sever）
        register(Elements.STRAND, new BreakFinisher() {
            @Override
            public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
                hurtTarget(level, player, target, Elements.STRAND, FINISHER_BONUS_DAMAGE);
                target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30, 1, false, true));
                for (LivingEntity near : areaTargets(level, target)) {
                    near.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 25, 0, false, true));
                    near.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1, false, true));
                }
                burst(level, target, Elements.STRAND, ParticleTypes.END_ROD, 24);
                play(level, target, SoundEvents.WEEPING_VINES_BREAK, 1.3f);
            }
        }, "绞断终结");

        // 月·月蚀终结：暗影迸发 + 黑暗笼罩
        register(Elements.MOON, new BreakFinisher() {
            @Override
            public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
                hurtTarget(level, player, target, Elements.MOON, FINISHER_BONUS_DAMAGE * 1.2f);
                for (LivingEntity near : areaTargets(level, target)) {
                    near.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, true));
                    near.hurt(ModDamageSources.derivedElement(player, Elements.MOON), FINISHER_BONUS_DAMAGE * 0.4f);
                    near.invulnerableTime = 0;
                }
                level.sendParticles(ParticleTypes.SQUID_INK,
                        target.getX(), target.getY() + 1, target.getZ(), 36, 0.6, 0.7, 0.6, 0.02);
                play(level, target, SoundEvents.WARDEN_SONIC_CHARGE, 1.1f);
            }
        }, "月蚀终结");

        // 动能·防御崩坏终结：破甲——目标短时间受到伤害提高（抗性 -2 ≈ +40% 承伤）
        register(Elements.KINETIC, new BreakFinisher() {
            @Override
            public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
                target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, -2, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
                level.sendParticles(ParticleTypes.CRIT,
                        target.getX(), target.getY() + 1, target.getZ(), 24, 0.4, 0.6, 0.4, 0.2);
                play(level, target, SoundEvents.SHIELD_BREAK, 0.9f);
            }
        }, "防御崩坏终结");
    }

    // ===== 工具方法 =====

    private static void hurtArea(ServerLevel level, Player player, LivingEntity target,
                                 Element element, float damage) {
        for (LivingEntity near : areaTargets(level, target)) {
            near.hurt(ModDamageSources.derivedElement(player, element), damage);
            near.invulnerableTime = 0;
        }
    }

    private static void hurtTarget(ServerLevel level, Player player, LivingEntity target,
                                   Element element, float damage) {
        target.hurt(ModDamageSources.derivedElement(player, element), damage);
        target.invulnerableTime = 0;
    }

    private static List<LivingEntity> areaTargets(ServerLevel level, LivingEntity center) {
        AABB box = center.getBoundingBox().inflate(FINISHER_AREA_RADIUS);
        return level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != center && e.isAlive() && !(e instanceof Player));
    }

    private static void burst(ServerLevel level, LivingEntity center, Element element,
                              net.minecraft.core.particles.SimpleParticleType fallback, int count) {
        level.sendParticles(element.getParticle(),
                center.getX(), center.getY() + 1, center.getZ(), count, 0.5, 0.6, 0.5, 0.12);
        level.sendParticles(fallback,
                center.getX(), center.getY() + 1, center.getZ(), count / 2, 0.4, 0.5, 0.4, 0.08);
    }

    private static void play(ServerLevel level, LivingEntity center,
                             net.minecraft.sounds.SoundEvent sound, float pitch) {
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                sound, SoundSource.PLAYERS, 0.9f, pitch);
    }
}
