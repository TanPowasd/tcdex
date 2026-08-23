package org.tp.tcdex.chain;

import net.minecraft.network.chat.Component;
import net.minecraftforge.network.PacketDistributor;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.network.PacketHandler;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.reaction.ReactionType;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 连携二元组合专属效果执行器。
 *
 * <p>v2.2：组合名反馈下沉到<b>引爆位置的世界空间</b>（浮动文字，
 * 借鉴原神的反馈位置学）；屏幕中央只保留档位名 / 终结名等宏观演出。</p>
 */
public final class ChainComboEffects {

    private ChainComboEffects() {
    }

    /**
     * 应用链中所有二元连携组合的专属效果。
     *
     * @param finisher 是否为终结技（终结技效果增强）
     */
    public static void apply(Level level, Vec3 center, List<Element> elements,
                             @Nullable Player player, boolean finisher) {
        float multiplier = finisher ? 1.2f : 0.6f;
        int maxCombos = finisher ? 3 : 2;
        int applied = 0;
        for (ComboEffect effect : ComboEffectRegistry.findFor(elements)) {
            if (applied >= maxCombos) {
                break;
            }
            applied++;
            // v2.2：首个命中的组合 → 组合名浮动在引爆位置（世界空间，非屏幕中央）
            if (applied == 1) {
                int rgb = mixColor(effect.first(), effect.second());
                Component comboName = Component.literal(effect.nameCn() + "!").withStyle(
                        style -> style.withColor(net.minecraft.network.chat.TextColor.fromRgb(rgb)));
                PacketHandler.CHANNEL.send(PacketDistributor.NEAR.with(() ->
                                new PacketDistributor.TargetPoint(center.x, center.y, center.z,
                                        64 * 64, level.dimension())),
                        new org.tp.tcdex.network.WorldFloatingTextPacket(level.dimension(), center.x, center.y + 1.4, center.z, comboName));
            }
            float radius = effect.radius() > 0 ? effect.radius() : 3.0f;
            AABB box = new AABB(center, center).inflate(radius);
            List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && !(e instanceof Player));

            switch (effect.type()) {
                case DAMAGE -> {
                    float damage = effect.damage() * multiplier;
                    for (LivingEntity target : targets) {
                        if (player != null) {
                            target.hurt(ModDamageSources.element(player, effect.first()), damage);
                        } else {
                            target.hurt(target.damageSources().magic(), damage);
                        }
                    }
                }
                case CONTROL -> {
                    int duration = effect.duration();
                    for (LivingEntity target : targets) {
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 2, false, true));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 1, false, true));
                    }
                }
                case SHIELD -> {
                    if (player != null) {
                        int amplifier = Math.max(0, (int) effect.intensity() - 1);
                        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, effect.duration(), amplifier, false, true));
                    }
                }
                case DIFFUSION -> {
                    for (LivingEntity target : targets) {
                        IElementalEntity.of(target).addElementState(effect.first(), 1, 100);
                        IElementalEntity.of(target).addElementState(effect.second(), 1, 100);
                    }
                }
                case AMPLIFY -> {
                    if (player != null) {
                        int amplifier = Math.max(0, (int) effect.intensity() - 1);
                        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, effect.duration(), amplifier, false, true));
                    }
                }
            }
        }

        // ===== 多元素组合（三元及以上） =====
        int maxMulti = finisher ? 2 : 1;
        int multiApplied = 0;
        for (MultiComboEffect effect : MultiComboEffectRegistry.findFor(elements)) {
            if (multiApplied >= maxMulti) {
                break;
            }
            multiApplied++;
            float radius = effect.radius() > 0 ? effect.radius() : 4.0f;
            AABB box = new AABB(center, center).inflate(radius);
            List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && !(e instanceof Player));
            switch (effect.type()) {
                case DAMAGE -> {
                    float damage = effect.damage() * multiplier;
                    for (LivingEntity target : targets) {
                        if (player != null) {
                            target.hurt(ModDamageSources.element(player, effect.elements().get(0)), damage);
                        } else {
                            target.hurt(target.damageSources().magic(), damage);
                        }
                    }
                }
                case CONTROL -> {
                    for (LivingEntity target : targets) {
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, effect.duration(), 2, false, true));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, effect.duration(), 1, false, true));
                    }
                }
                case SHIELD -> {
                    if (player != null) {
                        int amplifier = Math.max(0, (int) effect.intensity() - 1);
                        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, effect.duration(), amplifier, false, true));
                    }
                }
                case DIFFUSION -> {
                    for (LivingEntity target : targets) {
                        for (Element element : effect.elements()) {
                            IElementalEntity.of(target).addElementState(element, 1, 100);
                        }
                    }
                }
                case AMPLIFY -> {
                    if (player != null) {
                        int amplifier = Math.max(0, (int) effect.intensity() - 1);
                        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, effect.duration(), amplifier, false, true));
                    }
                }
            }
        }
    }

    /** 两元素显示色的混合（世界空间浮动文字颜色用，纯 RGB） */
    private static int mixColor(Element a, Element b) {
        int ca = a.getColor(), cb = b.getColor();
        int r = (((ca >> 16) & 0xFF) + ((cb >> 16) & 0xFF)) / 2;
        int g = (((ca >> 8) & 0xFF) + ((cb >> 8) & 0xFF)) / 2;
        int bl = ((ca & 0xFF) + (cb & 0xFF)) / 2;
        return (r << 16) | (g << 8) | bl;
    }
}
