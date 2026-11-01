package org.tp.tcdex.core.config;

import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 线程安全的不可变全局配置快照（通过单 volatile 引用整块原子换入，消除半更新与并发异常）。
 */
public record ConfigSnapshot(
        ElementSettings elements,
        ShieldSettings shields,
        LightSettings light,
        ChainSettings chain,
        HudSettings hud
) {
    public static final int DEFAULT_NOTE_LIFETIME_TICKS = 240;

    private static volatile ConfigSnapshot current = defaults();

    public static ConfigSnapshot get() {
        return current;
    }

    public static void replace(ConfigSnapshot next) {
        if (next != null) {
            current = next;
        }
    }

    public record ElementSettings(
            boolean reactionsEnabled,
            float auraDecayPerTick,
            boolean monsterAttacksEnabled,
            float monsterAttackChance,
            Map<Element, Integer> chargeWeights,
            Map<String, Map<Element, Float>> monsterResistances
    ) {}

    public record PrismSettings(
            float matchEfficiency,
            float elementEfficiency,
            float kineticEfficiency,
            float elementReduction,
            float kineticReduction,
            int regenDelayTicks,
            int regenCycleTicks,
            float regenPercent
    ) {}

    public record PlayerShieldSettings(
            boolean enabled,
            float ratio,
            int regenDelayTicks,
            float regenRate,
            float elementFactor
    ) {}

    public record ShieldSettings(
            Set<String> blacklist,
            Map<Element, Integer> shieldWeights,
            Map<String, Float> efficiencyTable,
            PrismSettings prism,
            PlayerShieldSettings player
    ) {}

    public record LightSettings(
            Map<String, Integer> monsterBaseLights,
            int defaultMonsterLight,
            int spawnRandomRange,
            int worldBaseLight,
            int netherOffset,
            int endOffset,
            int otherDimensionOffset,
            Map<String, Integer> dimensionOffsets,
            Map<String, Integer> biomeBaseLights,
            Map<String, Integer> biomeGradients,
            int distanceStep,
            int distanceCap,
            int daysPerTimeBonus,
            int maxTimeBonus,
            int timeSpreadStart,
            int timeSpreadEnd,
            float dealtOverStep,
            float dealtOverCap,
            float dealtUnderStep,
            float dealtUnderMin,
            float takenUnderStep,
            float takenUnderCap,
            float takenOverStep,
            float takenOverMin,
            int nonTinkersWeaponLight,
            boolean debugLightDamage
    ) {}

    /**
     * 双轨交响连携（单人独奏套 + 多人战团合奏套）原子配置参数。
     */
    public record ChainSettings(
            int noteLifetimeTicks,
            int outOfCombatClearTicks,
            int cadenzaWindowTicks,
            float cadenzaBonusMult,
            float stage2Mult,
            float stage3Mult,
            float stage4Mult,
            int chordCooldownTicks,
            int finaleBuffTicks,
            float soloConcertoPerMelee,
            int soloSwapWindowTicks,
            double coopScanRadius,
            int coopRelayWindowTicks,
            float coopBonusPerMember,
            int coopSupportStrikeCooldown
    ) {
        public ChainSettings {
            noteLifetimeTicks = Math.max(40, noteLifetimeTicks);
            outOfCombatClearTicks = Math.max(0, outOfCombatClearTicks);
            cadenzaWindowTicks = Math.max(20, cadenzaWindowTicks);
            cadenzaBonusMult = Math.max(1.0f, cadenzaBonusMult);
            stage2Mult = Math.max(0.1f, stage2Mult);
            stage3Mult = Math.max(stage2Mult, stage3Mult);
            stage4Mult = Math.max(stage3Mult, stage4Mult);
            chordCooldownTicks = Math.max(10, chordCooldownTicks);
            finaleBuffTicks = Math.max(20, finaleBuffTicks);
            soloConcertoPerMelee = Math.max(5.0f, soloConcertoPerMelee);
            soloSwapWindowTicks = Math.max(10, soloSwapWindowTicks);
            coopScanRadius = Math.max(4.0, coopScanRadius);
            coopRelayWindowTicks = Math.max(20, coopRelayWindowTicks);
            coopBonusPerMember = Math.max(0.0f, coopBonusPerMember);
            coopSupportStrikeCooldown = Math.max(10, coopSupportStrikeCooldown);
        }

        public float chordBaseDamage() {
            return 8.0f;
        }

        public float chordBaseRadius() {
            return 5.5f;
        }

        public int baseCooldownTicks() {
            return chordCooldownTicks;
        }

        public int soloFinaleDurationTicks() {
            return finaleBuffTicks;
        }

        public int coopFinaleDurationTicks() {
            return Math.max(20, Math.round(finaleBuffTicks * 1.2f));
        }

        public float soloConcertoPerHit() {
            return soloConcertoPerMelee;
        }

        public int swapWindowTicks() {
            return soloSwapWindowTicks;
        }

        public int relayWindowTicks() {
            return coopRelayWindowTicks;
        }

        public float coopParticipantBonus() {
            return coopBonusPerMember;
        }

        public int relaySupportCooldownTicks() {
            return coopSupportStrikeCooldown;
        }
    }

    public record HudSettings(
            boolean showLightHud,
            boolean playerShieldHud,
            boolean destinyTakeoverVanillaHealth,
            int playerShieldHudXOffset,
            int playerShieldHudYOffset,
            boolean playerBuffHud,
            int playerBuffHudXOffset,
            int playerBuffHudYOffset,
            boolean playerBuffHudImmersive,
            boolean monsterShieldHud,
            boolean monsterAuraHud,
            boolean monsterBreakHud,
            boolean elementEnergyHud,
            boolean chainSymphonyHud,
            boolean chainTitleHud,
            boolean chainWorldTextHud,
            int chainHudYOffset,
            boolean chainHudMinimal
    ) {}

    public static ConfigSnapshot defaults() {
        Map<Element, Integer> chargeWeights = Map.of(
                Elements.SOLAR, 1, Elements.ARC, 1, Elements.VOID, 1,
                Elements.STASIS, 1, Elements.STRAND, 1,
                Elements.SINKSTAR, 1, Elements.MISTFLOW, 1
        );
        Map<Element, Integer> shieldWeights = new HashMap<>();
        shieldWeights.put(Elements.SOLAR, 1);
        shieldWeights.put(Elements.ARC, 1);
        shieldWeights.put(Elements.VOID, 1);
        shieldWeights.put(Elements.STASIS, 1);
        shieldWeights.put(Elements.STRAND, 1);
        shieldWeights.put(Elements.SINKSTAR, 1);
        shieldWeights.put(Elements.MISTFLOW, 1);
        shieldWeights.put(Elements.TIDE, 1);
        shieldWeights.put(Elements.MOON, 1);
        shieldWeights.put(Elements.KINETIC, 1);
        shieldWeights.put(Elements.PRISM, 0);

        Map<String, Integer> monsterLights = new HashMap<>();
        monsterLights.put("minecraft:zombie", 20);
        monsterLights.put("minecraft:husk", 25);
        monsterLights.put("minecraft:drowned", 25);
        monsterLights.put("minecraft:skeleton", 20);
        monsterLights.put("minecraft:stray", 25);
        monsterLights.put("minecraft:creeper", 25);
        monsterLights.put("minecraft:spider", 20);
        monsterLights.put("minecraft:cave_spider", 25);
        monsterLights.put("minecraft:slime", 15);
        monsterLights.put("minecraft:magma_cube", 30);
        monsterLights.put("minecraft:zombified_piglin", 30);
        monsterLights.put("minecraft:piglin", 30);
        monsterLights.put("minecraft:piglin_brute", 45);
        monsterLights.put("minecraft:hoglin", 35);
        monsterLights.put("minecraft:zoglin", 40);
        monsterLights.put("minecraft:enderman", 45);
        monsterLights.put("minecraft:endermite", 20);
        monsterLights.put("minecraft:silverfish", 15);
        monsterLights.put("minecraft:witch", 40);
        monsterLights.put("minecraft:phantom", 35);
        monsterLights.put("minecraft:shulker", 45);
        monsterLights.put("minecraft:vex", 35);
        monsterLights.put("minecraft:pillager", 35);
        monsterLights.put("minecraft:vindicator", 40);
        monsterLights.put("minecraft:evoker", 50);
        monsterLights.put("minecraft:ravager", 55);
        monsterLights.put("minecraft:blaze", 45);
        monsterLights.put("minecraft:ghast", 50);
        monsterLights.put("minecraft:wither_skeleton", 45);
        monsterLights.put("minecraft:wither", 100);
        monsterLights.put("minecraft:ender_dragon", 120);
        monsterLights.put("minecraft:warden", 150);

        Map<String, Map<Element, Float>> defaultRes = Map.of(
                "minecraft:blaze", Map.of(Elements.SOLAR, 0.5f, Elements.VOID, 1.5f, Elements.STASIS, 1.5f),
                "minecraft:snow_golem", Map.of(Elements.SOLAR, 1.5f, Elements.STASIS, 0.5f),
                "minecraft:enderman", Map.of(Elements.VOID, 1.5f, Elements.STRAND, 0.5f),
                "minecraft:wither", Map.of(Elements.VOID, 0.5f)
        );

        return new ConfigSnapshot(
                new ElementSettings(true, 0.01f, true, 1.0f, chargeWeights, defaultRes),
                new ShieldSettings(
                        Set.of(),
                        Map.copyOf(shieldWeights),
                        Map.of(),
                        new PrismSettings(2.0f, 0.5f, 0.1f, 0.5f, 0.1f, 200, 5, 0.1f),
                        new PlayerShieldSettings(true, 1.0f, 100, 0.4f, 0.8f)
                ),
                new LightSettings(
                        Map.copyOf(monsterLights), 20, 5,
                        20, 25, 50, 30, Map.of(), Map.of(), Map.of(),
                        3, 45, 5, 30, 2000, 10000,
                        0.01f, 20.0f, 0.02f, 0.02f,
                        0.04f, 2.0f, 0.01f, 0.8f,
                        20, false
                ),
                new ChainSettings(
                        DEFAULT_NOTE_LIFETIME_TICKS,
                        200,
                        80,
                        1.25f,
                        1.0f,
                        1.45f,
                        2.0f,
                        80,
                        200,
                        35.0f,
                        60,
                        16.0,
                        100,
                        0.22f,
                        40
                ),
                new HudSettings(true, true, true, 0, 0, true, 0, 0, false, true, true, true, true, true, true, true, 0, false)
        );
    }
}
