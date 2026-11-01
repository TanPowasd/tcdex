package org.tp.tcdex.integration.irons_spellbooks;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.spi.ExternalAttackResolver;
import org.tp.tcdex.api.spi.TcdexIntegration;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * 铁魔法（Iron's Spellbooks）软联动模块：通过 {@link ExternalAttackResolver} 将各派系法术无缝接入核心元素反应、破盾、连携与能量管线。
 */
public final class IronSpellsIntegration implements TcdexIntegration {

    public static final String MOD_ID = "irons_spellbooks";
    private static final float SPELL_STACK_SCALE = 0.6f;

    @Override
    public String modId() {
        return MOD_ID;
    }

    @Override
    public String displayName() {
        return "Iron's Spells 'n Spellbooks";
    }

    @Override
    public void init(IEventBus modEventBus) {
        ExternalAttackResolver.register(IronSpellsIntegration::resolveSpellAttack);
    }

    @Nullable
    private static ExternalAttackResolver.ResolvedExternalAttack resolveSpellAttack(DamageSource source, LivingEntity target) {
        Element element = elementFromEntity(source.getDirectEntity());
        if (element == null) {
            element = elementFromEntity(source.getEntity());
        }
        if (element == null) {
            return null;
        }
        return new ExternalAttackResolver.ResolvedExternalAttack(
                element, SPELL_STACK_SCALE, ElementActionType.SKILL, true);
    }

    @Nullable
    private static Element elementFromEntity(@Nullable Entity entity) {
        if (entity == null) {
            return null;
        }
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (key == null || !MOD_ID.equals(key.getNamespace())) {
            return null;
        }
        return matchSpellElement(key.getPath());
    }

    @Nullable
    private static Element matchSpellElement(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.contains("fire") || p.contains("flame") || p.contains("burn") || p.contains("magma")
                || p.contains("blaze") || p.contains("holy") || p.contains("light")) {
            return Elements.SOLAR;
        }
        if (p.contains("ice") || p.contains("frost") || p.contains("snow") || p.contains("cold")) {
            return Elements.STASIS;
        }
        if (p.contains("lightning") || p.contains("electro") || p.contains("volt") || p.contains("thunder")) {
            return Elements.ARC;
        }
        if (p.contains("void") || p.contains("evocation") || p.contains("shadow") || p.contains("wither")
                || p.contains("ender") || p.contains("blood") || p.contains("dark")) {
            return Elements.VOID;
        }
        if (p.contains("nature") || p.contains("poison") || p.contains("vine") || p.contains("thorn")
                || p.contains("root") || p.contains("leaf")) {
            return Elements.STRAND;
        }
        if (p.contains("wind") || p.contains("air") || p.contains("gust") || p.contains("storm")
                || p.contains("cyclone")) {
            return Elements.MISTFLOW;
        }
        if (p.contains("gravity") || p.contains("star") || p.contains("black_hole") || p.contains("magnet")
                || p.contains("telekin")) {
            return Elements.SINKSTAR;
        }
        return null;
    }
}
