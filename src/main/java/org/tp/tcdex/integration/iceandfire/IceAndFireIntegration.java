package org.tp.tcdex.integration.iceandfire;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.api.TcdexElementsApi;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.spi.ExternalAttackResolver;
import org.tp.tcdex.api.spi.TcdexIntegration;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * 冰与火之舞（Ice and Fire）软联动模块：护盾提供器、龙类与魔物抗性弱点表、龙息/龙爪攻击元素化桥接。
 */
public final class IceAndFireIntegration implements TcdexIntegration {

    public static final String MOD_ID = "iceandfire";
    private static final float IAF_STACK_SCALE = 0.6f;

    @Override
    public String modId() {
        return MOD_ID;
    }

    @Override
    public String displayName() {
        return "Ice and Fire: Dragons";
    }

    @Override
    public void init(IEventBus modEventBus) {
        TcdexElementsApi.registerShieldProvider(entity -> {
            ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
            if (key == null || !MOD_ID.equals(key.getNamespace())) {
                return null;
            }
            return switch (key.getPath()) {
                case "fire_dragon", "ifrit", "salamander" -> Elements.SOLAR;
                case "ice_dragon" -> Elements.STASIS;
                case "lightning_dragon" -> Elements.ARC;
                case "sea_serpent", "amphithere", "siren" -> Elements.TIDE;
                case "hippogryph", "pixie", "stymphalian_bird" -> Elements.MISTFLOW;
                case "myrmex_worker", "myrmex_soldier", "myrmex_queen", "hydra" -> Elements.STRAND;
                case "deathworm", "ghost", "lich", "troll", "cyclops", "cockatrice", "gorgon" -> Elements.VOID;
                default -> null;
            };
        });

        registerResistances();
        ExternalAttackResolver.register(IceAndFireIntegration::resolveAttack);
    }

    @Nullable
    private static ExternalAttackResolver.ResolvedExternalAttack resolveAttack(DamageSource source, LivingEntity target) {
        Entity direct = source.getDirectEntity();
        Entity causing = source.getEntity();

        // 怪物普通近战命中玩家已由 CombatPipelineOrchestrator 怪物元素攻击阶段处理，避免重复叠加；
        // 但冰火投射物/龙息（direct != causing）或对非玩家目标的攻击通过外部攻击解析器统一结算。
        if (target instanceof Player && causing instanceof LivingEntity && !(causing instanceof Player) && direct == causing) {
            return null;
        }

        Element element = elementFromEntity(direct);
        if (element == null) {
            element = elementFromEntity(causing);
        }
        if (element == null) {
            return null;
        }
        return new ExternalAttackResolver.ResolvedExternalAttack(
                element, IAF_STACK_SCALE, ElementActionType.SKILL, true);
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
        return matchElement(key.getPath());
    }

    @Nullable
    private static Element matchElement(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.contains("fire_dragon") || p.contains("ifrit") || p.contains("salamander") || p.contains("fire")) {
            return Elements.SOLAR;
        }
        if (p.contains("ice_dragon") || p.contains("frost") || p.contains("snow") || p.contains("ice")) {
            return Elements.STASIS;
        }
        if (p.contains("lightning_dragon") || p.contains("lightning") || p.contains("electric")) {
            return Elements.ARC;
        }
        if (p.contains("sea_serpent") || p.contains("amphithere") || p.contains("siren")) {
            return Elements.TIDE;
        }
        if (p.contains("hippogryph") || p.contains("pixie") || p.contains("stymphalian")) {
            return Elements.MISTFLOW;
        }
        if (p.contains("myrmex") || p.contains("hydra")) {
            return Elements.STRAND;
        }
        if (p.contains("deathworm") || p.contains("ghost") || p.contains("lich") || p.contains("troll")
                || p.contains("cyclops") || p.contains("cockatrice") || p.contains("gorgon")) {
            return Elements.VOID;
        }
        return null;
    }

    private static void registerResistances() {
        TcdexElementsApi.registerResistance("iceandfire:fire_dragon", Elements.SOLAR, 0.3f);
        TcdexElementsApi.registerResistance("iceandfire:fire_dragon", Elements.STASIS, 1.8f);
        TcdexElementsApi.registerResistance("iceandfire:fire_dragon", Elements.ARC, 1.2f);

        TcdexElementsApi.registerResistance("iceandfire:ice_dragon", Elements.STASIS, 0.3f);
        TcdexElementsApi.registerResistance("iceandfire:ice_dragon", Elements.SOLAR, 1.8f);
        TcdexElementsApi.registerResistance("iceandfire:ice_dragon", Elements.ARC, 1.2f);

        TcdexElementsApi.registerResistance("iceandfire:lightning_dragon", Elements.ARC, 0.3f);
        TcdexElementsApi.registerResistance("iceandfire:lightning_dragon", Elements.VOID, 1.5f);
        TcdexElementsApi.registerResistance("iceandfire:lightning_dragon", Elements.SOLAR, 1.2f);

        TcdexElementsApi.registerResistance("iceandfire:ifrit", Elements.SOLAR, 0.5f);
        TcdexElementsApi.registerResistance("iceandfire:ifrit", Elements.STASIS, 1.5f);
        TcdexElementsApi.registerResistance("iceandfire:salamander", Elements.SOLAR, 0.5f);
        TcdexElementsApi.registerResistance("iceandfire:salamander", Elements.STASIS, 1.5f);

        TcdexElementsApi.registerResistance("iceandfire:sea_serpent", Elements.TIDE, 0.5f);
        TcdexElementsApi.registerResistance("iceandfire:sea_serpent", Elements.ARC, 1.5f);
        TcdexElementsApi.registerResistance("iceandfire:amphithere", Elements.TIDE, 0.6f);
        TcdexElementsApi.registerResistance("iceandfire:amphithere", Elements.ARC, 1.4f);

        TcdexElementsApi.registerResistance("iceandfire:ghost", Elements.VOID, 0.5f);
        TcdexElementsApi.registerResistance("iceandfire:ghost", Elements.SOLAR, 1.5f);
        TcdexElementsApi.registerResistance("iceandfire:lich", Elements.VOID, 0.5f);
        TcdexElementsApi.registerResistance("iceandfire:lich", Elements.SOLAR, 1.5f);
        TcdexElementsApi.registerResistance("iceandfire:deathworm", Elements.VOID, 0.6f);
        TcdexElementsApi.registerResistance("iceandfire:deathworm", Elements.SOLAR, 1.4f);

        TcdexElementsApi.registerResistance("iceandfire:hydra", Elements.STRAND, 0.6f);
        TcdexElementsApi.registerResistance("iceandfire:hydra", Elements.SOLAR, 1.5f);
        TcdexElementsApi.registerResistance("iceandfire:myrmex_worker", Elements.STRAND, 0.7f);
        TcdexElementsApi.registerResistance("iceandfire:myrmex_soldier", Elements.STRAND, 0.6f);
        TcdexElementsApi.registerResistance("iceandfire:myrmex_queen", Elements.STRAND, 0.5f);
    }
}
