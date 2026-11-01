package org.tp.tcdex.core.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code config/tcdex-common.toml} 定义与解析器（整块原子更新至 {@link ConfigSnapshot}）。
 */
public final class TcdexConfig {

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> MONSTER_BASE_LIGHTS = BUILDER
            .comment("Monster light level table. Format: entity_registry_name=light_level")
            .defineListAllowEmpty("monsterBaseLights", List.of(
                    "minecraft:zombie=20", "minecraft:husk=25", "minecraft:drowned=25",
                    "minecraft:skeleton=20", "minecraft:stray=25", "minecraft:creeper=25",
                    "minecraft:spider=20", "minecraft:cave_spider=25", "minecraft:slime=15",
                    "minecraft:magma_cube=30", "minecraft:zombified_piglin=30", "minecraft:piglin=30",
                    "minecraft:piglin_brute=45", "minecraft:hoglin=35", "minecraft:zoglin=40",
                    "minecraft:enderman=45", "minecraft:endermite=20", "minecraft:silverfish=15",
                    "minecraft:witch=40", "minecraft:phantom=35", "minecraft:shulker=45",
                    "minecraft:vex=35", "minecraft:pillager=35", "minecraft:vindicator=40",
                    "minecraft:evoker=50", "minecraft:ravager=55", "minecraft:blaze=45",
                    "minecraft:ghast=50", "minecraft:wither_skeleton=45",
                    "minecraft:wither=100", "minecraft:ender_dragon=120", "minecraft:warden=150"
            ), obj -> obj instanceof String);

    private static final ForgeConfigSpec.IntValue DEFAULT_MONSTER_LIGHT = BUILDER
            .defineInRange("defaultMonsterLight", 20, 1, 10000);
    private static final ForgeConfigSpec.IntValue MONSTER_SPAWN_RANDOM_RANGE = BUILDER
            .defineInRange("monsterSpawnRandomRange", 5, 0, 1000);

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> SHIELD_BLACKLIST = BUILDER
            .defineListAllowEmpty("shieldBlacklist", List.of(), obj -> obj instanceof String);

    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_SOLAR = BUILDER.defineInRange("shieldWeightSolar", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_ARC = BUILDER.defineInRange("shieldWeightArc", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_VOID = BUILDER.defineInRange("shieldWeightVoid", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_STASIS = BUILDER.defineInRange("shieldWeightStasis", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_STRAND = BUILDER.defineInRange("shieldWeightStrand", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_SINKSTAR = BUILDER.defineInRange("shieldWeightSinkstar", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_MISTFLOW = BUILDER.defineInRange("shieldWeightMistflow", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_TIDE = BUILDER.defineInRange("shieldWeightTide", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_MOON = BUILDER.defineInRange("shieldWeightMoon", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_KINETIC = BUILDER.defineInRange("shieldWeightKinetic", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_PRISM = BUILDER.defineInRange("shieldWeightPrism", 0, 0, 100);

    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_SOLAR = BUILDER.defineInRange("elementWeightSolar", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_ARC = BUILDER.defineInRange("elementWeightArc", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_VOID = BUILDER.defineInRange("elementWeightVoid", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_STASIS = BUILDER.defineInRange("elementWeightStasis", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_STRAND = BUILDER.defineInRange("elementWeightStrand", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_SINKSTAR = BUILDER.defineInRange("elementWeightSinkstar", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_MISTFLOW = BUILDER.defineInRange("elementWeightMistflow", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_PRISM = BUILDER.defineInRange("elementWeightPrism", 0, 0, 100);

    private static final ForgeConfigSpec.BooleanValue ELEMENT_REACTIONS_ENABLED = BUILDER.define("elementReactionsEnabled", true);
    private static final ForgeConfigSpec.DoubleValue AURA_DECAY_PER_TICK = BUILDER.defineInRange("auraDecayPerTick", 0.01, 0.0, 1.0);

    private static final ForgeConfigSpec.IntValue WORLD_BASE_LIGHT = BUILDER.defineInRange("worldBaseLight", 20, 1, 10000);
    private static final ForgeConfigSpec.IntValue NETHER_LIGHT_OFFSET = BUILDER.defineInRange("netherLightOffset", 25, 0, 1000);
    private static final ForgeConfigSpec.IntValue END_LIGHT_OFFSET = BUILDER.defineInRange("endLightOffset", 50, 0, 1000);
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> DIMENSION_LIGHT_OFFSETS = BUILDER
            .defineListAllowEmpty("dimensionLightOffsets", List.of(), obj -> obj instanceof String);
    private static final ForgeConfigSpec.IntValue OTHER_DIMENSION_OFFSET = BUILDER.defineInRange("dimensionOffsetOther", 30, 0, 1000);
    private static final ForgeConfigSpec.IntValue DISTANCE_GRADIENT_STEP = BUILDER.defineInRange("distanceGradientStep", 3, 0, 100);
    private static final ForgeConfigSpec.IntValue DISTANCE_GRADIENT_CAP = BUILDER.defineInRange("distanceGradientCap", 45, 0, 1000);
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> BIOME_BASE_LIGHTS = BUILDER
            .defineListAllowEmpty("biomeBaseLights", List.of(), obj -> obj instanceof String);
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> BIOME_LIGHT_GRADIENTS = BUILDER
            .defineListAllowEmpty("biomeLightGradients", List.of(), obj -> obj instanceof String);
    private static final ForgeConfigSpec.IntValue DAYS_PER_TIME_BONUS = BUILDER.defineInRange("daysPerTimeBonus", 5, 1, 1000);
    private static final ForgeConfigSpec.IntValue MAX_TIME_BONUS = BUILDER.defineInRange("maxTimeBonus", 30, 0, 1000);
    private static final ForgeConfigSpec.IntValue TIME_SPREAD_START = BUILDER.defineInRange("timeSpreadStart", 2000, 0, 1000000);
    private static final ForgeConfigSpec.IntValue TIME_SPREAD_END = BUILDER.defineInRange("timeSpreadEnd", 10000, 1, 1000000);

    private static final ForgeConfigSpec.DoubleValue DEALT_OVERLEVEL_STEP = BUILDER.defineInRange("dealtOverlevelStep", 0.01, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue DEALT_OVERLEVEL_CAP = BUILDER.defineInRange("dealtOverlevelCap", 20.0, 0.0, 1000.0);
    private static final ForgeConfigSpec.DoubleValue DEALT_UNDERLEVEL_STEP = BUILDER.defineInRange("dealtUnderlevelStep", 0.02, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue DEALT_UNDERLEVEL_MIN = BUILDER.defineInRange("dealtUnderlevelMin", 0.02, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue TAKEN_UNDERLEVEL_STEP = BUILDER.defineInRange("takenUnderlevelStep", 0.04, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue TAKEN_UNDERLEVEL_CAP = BUILDER.defineInRange("takenUnderlevelCap", 2.0, 0.0, 100.0);
    private static final ForgeConfigSpec.DoubleValue TAKEN_OVERLEVEL_STEP = BUILDER.defineInRange("takenOverlevelStep", 0.01, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue TAKEN_OVERLEVEL_MIN = BUILDER.defineInRange("takenOverlevelMin", 0.8, 0.0, 1.0);

    private static final ForgeConfigSpec.BooleanValue DEBUG_LIGHT_DAMAGE = BUILDER.define("debugLightDamage", false);
    private static final ForgeConfigSpec.BooleanValue SHOW_LIGHT_HUD = BUILDER.define("showLightHud", true);
    private static final ForgeConfigSpec.IntValue NON_TINKERS_WEAPON_LIGHT = BUILDER.defineInRange("nonTinkersWeaponLight", 20, 1, 10000);

    private static final ForgeConfigSpec.BooleanValue PLAYER_SHIELD_ENABLED = BUILDER.define("playerShieldEnabled", true);
    private static final ForgeConfigSpec.DoubleValue PLAYER_SHIELD_RATIO = BUILDER.defineInRange("playerShieldRatio", 1.0, 0.0, 10.0);
    private static final ForgeConfigSpec.IntValue PLAYER_SHIELD_REGEN_DELAY = BUILDER.defineInRange("playerShieldRegenDelay", 5, 0, 60);
    private static final ForgeConfigSpec.DoubleValue PLAYER_SHIELD_REGEN_RATE = BUILDER.defineInRange("playerShieldRegenRate", 0.4, 0.0, 100.0);
    private static final ForgeConfigSpec.DoubleValue PLAYER_SHIELD_ELEMENT_FACTOR = BUILDER.defineInRange("playerShieldElementFactor", 0.8, 0.0, 1.0);

    private static final ForgeConfigSpec.BooleanValue PLAYER_SHIELD_HUD = BUILDER.define("playerShieldHud", true);
    private static final ForgeConfigSpec.BooleanValue DESTINY_TAKEOVER_VANILLA_HEALTH = BUILDER
            .comment("When true, hides vanilla hearts and armor icons and displays Destiny 2 two-stage health + shield vitality bar at top-center.")
            .define("destinyTakeoverVanillaHealth", true);
    private static final ForgeConfigSpec.IntValue PLAYER_SHIELD_HUD_X_OFFSET = BUILDER.defineInRange("playerShieldHudXOffset", 0, -200, 200);
    private static final ForgeConfigSpec.IntValue PLAYER_SHIELD_HUD_Y_OFFSET = BUILDER.defineInRange("playerShieldHudYOffset", 0, -100, 100);
    private static final ForgeConfigSpec.BooleanValue PLAYER_BUFF_HUD = BUILDER.define("playerBuffHud", true);
    private static final ForgeConfigSpec.IntValue PLAYER_BUFF_HUD_X_OFFSET = BUILDER.defineInRange("playerBuffHudXOffset", 0, -200, 200);
    private static final ForgeConfigSpec.IntValue PLAYER_BUFF_HUD_Y_OFFSET = BUILDER.defineInRange("playerBuffHudYOffset", 0, -200, 200);
    private static final ForgeConfigSpec.BooleanValue PLAYER_BUFF_HUD_IMMERSIVE = BUILDER.define("playerBuffHudImmersive", false);
    private static final ForgeConfigSpec.BooleanValue MONSTER_SHIELD_HUD = BUILDER.define("monsterShieldHud", true);
    private static final ForgeConfigSpec.BooleanValue MONSTER_AURA_HUD = BUILDER.define("monsterAuraHud", true);
    private static final ForgeConfigSpec.BooleanValue MONSTER_BREAK_HUD = BUILDER.define("monsterBreakHud", true);
    private static final ForgeConfigSpec.BooleanValue ELEMENT_ENERGY_HUD = BUILDER.define("elementEnergyHud", true);

    private static final ForgeConfigSpec.BooleanValue MONSTER_ELEMENTAL_ATTACKS = BUILDER.define("monsterElementalAttacks", true);
    private static final ForgeConfigSpec.DoubleValue MONSTER_ELEMENTAL_ATTACK_CHANCE = BUILDER.defineInRange("monsterElementalAttackChance", 1.0, 0.0, 1.0);

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> MONSTER_ELEMENT_RESISTANCES = BUILDER
            .defineListAllowEmpty("monsterElementResistances", List.of(
                    "minecraft:blaze:solar=0.5", "minecraft:blaze:void=1.5", "minecraft:blaze:stasis=1.5",
                    "minecraft:snow_golem:solar=1.5", "minecraft:snow_golem:stasis=0.5",
                    "minecraft:enderman:void=1.5", "minecraft:enderman:strand=0.5",
                    "minecraft:wither:void=0.5"
            ), obj -> obj instanceof String);

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> SHIELD_ELEMENT_EFFICIENCIES = BUILDER
            .defineListAllowEmpty("shieldElementEfficiencies", List.of(), obj -> obj instanceof String);

    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_MATCH_EFFICIENCY = BUILDER.defineInRange("prismShieldMatchEfficiency", 2.0, 0.0, 10.0);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_ELEMENT_EFFICIENCY = BUILDER.defineInRange("prismShieldElementEfficiency", 0.5, 0.0, 10.0);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_KINETIC_EFFICIENCY = BUILDER.defineInRange("prismShieldKineticEfficiency", 0.1, 0.0, 10.0);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_ELEMENT_REDUCTION = BUILDER.defineInRange("prismShieldElementReduction", 0.5, 0.0, 10.0);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_KINETIC_REDUCTION = BUILDER.defineInRange("prismShieldKineticReduction", 0.1, 0.0, 1.0);
    private static final ForgeConfigSpec.IntValue PRISM_SHIELD_REGEN_DELAY = BUILDER.defineInRange("prismShieldRegenDelay", 10, 0, 3600);
    private static final ForgeConfigSpec.IntValue PRISM_SHIELD_REGEN_CYCLE = BUILDER.defineInRange("prismShieldRegenCycle", 5, 1, 1000);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_REGEN_PERCENT = BUILDER.defineInRange("prismShieldRegenPercent", 0.1, 0.0, 1.0);

    // ===== 双轨交响连携配置项 =====
    private static final ForgeConfigSpec.BooleanValue CHAIN_SYMPHONY_HUD = BUILDER.define("chainSymphonyHud", true);
    private static final ForgeConfigSpec.BooleanValue CHAIN_TITLE_HUD = BUILDER.define("chainTitleHud", true);
    private static final ForgeConfigSpec.BooleanValue CHAIN_WORLD_TEXT_HUD = BUILDER.define("chainWorldTextHud", true);
    private static final ForgeConfigSpec.IntValue CHAIN_HUD_Y_OFFSET = BUILDER.defineInRange("chainHudYOffset", 0, -80, 80);
    private static final ForgeConfigSpec.BooleanValue CHAIN_HUD_MINIMAL = BUILDER.define("chainHudMinimal", false);

    private static final ForgeConfigSpec.IntValue CHAIN_NOTE_LIFETIME_TICKS = BUILDER.defineInRange("chainNoteLifetimeTicks", 240, 40, 2400);
    private static final ForgeConfigSpec.IntValue CHAIN_OUT_OF_COMBAT_TICKS = BUILDER.defineInRange("chainOutOfCombatClearTicks", 200, 0, 12000);
    private static final ForgeConfigSpec.IntValue CHAIN_CADENZA_WINDOW_TICKS = BUILDER.defineInRange("chainCadenzaWindowTicks", 80, 20, 600);
    private static final ForgeConfigSpec.DoubleValue CHAIN_CADENZA_BONUS_MULT = BUILDER.defineInRange("chainCadenzaBonusMult", 1.25, 1.0, 5.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_STAGE2_MULT = BUILDER.defineInRange("chainStage2Mult", 1.0, 0.1, 20.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_STAGE3_MULT = BUILDER.defineInRange("chainStage3Mult", 1.45, 0.1, 20.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_STAGE4_MULT = BUILDER.defineInRange("chainStage4Mult", 2.0, 0.1, 20.0);
    private static final ForgeConfigSpec.IntValue CHAIN_CHORD_COOLDOWN_TICKS = BUILDER.defineInRange("chainChordCooldownTicks", 80, 10, 1200);
    private static final ForgeConfigSpec.IntValue CHAIN_FINALE_BUFF_TICKS = BUILDER.defineInRange("chainFinaleBuffTicks", 200, 20, 2400);

    private static final ForgeConfigSpec.DoubleValue SOLO_CONCERTO_PER_MELEE = BUILDER.defineInRange("soloConcertoPerMelee", 35.0, 5.0, 100.0);
    private static final ForgeConfigSpec.IntValue SOLO_SWAP_WINDOW_TICKS = BUILDER.defineInRange("soloSwapWindowTicks", 60, 10, 400);

    private static final ForgeConfigSpec.DoubleValue COOP_SCAN_RADIUS = BUILDER.defineInRange("coopScanRadius", 16.0, 4.0, 64.0);
    private static final ForgeConfigSpec.IntValue COOP_RELAY_WINDOW_TICKS = BUILDER.defineInRange("coopRelayWindowTicks", 100, 20, 600);
    private static final ForgeConfigSpec.DoubleValue COOP_BONUS_PER_MEMBER = BUILDER.defineInRange("coopBonusPerMember", 0.22, 0.0, 2.0);
    private static final ForgeConfigSpec.IntValue COOP_SUPPORT_STRIKE_COOLDOWN = BUILDER.defineInRange("coopSupportStrikeCooldown", 40, 10, 400);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private TcdexConfig() {
    }

    public static synchronized void onConfigEvent(final ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) {
            return;
        }
        Map<Element, Integer> chargeWeights = new HashMap<>();
        chargeWeights.put(Elements.SOLAR, ELEMENT_WEIGHT_SOLAR.get());
        chargeWeights.put(Elements.ARC, ELEMENT_WEIGHT_ARC.get());
        chargeWeights.put(Elements.VOID, ELEMENT_WEIGHT_VOID.get());
        chargeWeights.put(Elements.STASIS, ELEMENT_WEIGHT_STASIS.get());
        chargeWeights.put(Elements.STRAND, ELEMENT_WEIGHT_STRAND.get());
        chargeWeights.put(Elements.SINKSTAR, ELEMENT_WEIGHT_SINKSTAR.get());
        chargeWeights.put(Elements.MISTFLOW, ELEMENT_WEIGHT_MISTFLOW.get());

        Map<Element, Integer> shieldWeights = new HashMap<>();
        shieldWeights.put(Elements.SOLAR, SHIELD_WEIGHT_SOLAR.get());
        shieldWeights.put(Elements.ARC, SHIELD_WEIGHT_ARC.get());
        shieldWeights.put(Elements.VOID, SHIELD_WEIGHT_VOID.get());
        shieldWeights.put(Elements.STASIS, SHIELD_WEIGHT_STASIS.get());
        shieldWeights.put(Elements.STRAND, SHIELD_WEIGHT_STRAND.get());
        shieldWeights.put(Elements.SINKSTAR, SHIELD_WEIGHT_SINKSTAR.get());
        shieldWeights.put(Elements.MISTFLOW, SHIELD_WEIGHT_MISTFLOW.get());
        shieldWeights.put(Elements.TIDE, SHIELD_WEIGHT_TIDE.get());
        shieldWeights.put(Elements.MOON, SHIELD_WEIGHT_MOON.get());
        shieldWeights.put(Elements.KINETIC, SHIELD_WEIGHT_KINETIC.get());
        shieldWeights.put(Elements.PRISM, SHIELD_WEIGHT_PRISM.get());

        Set<String> blacklist = new HashSet<>();
        for (String s : SHIELD_BLACKLIST.get()) {
            if (s != null && !s.isBlank()) {
                blacklist.add(s.trim());
            }
        }

        ConfigSnapshot snapshot = new ConfigSnapshot(
                new ConfigSnapshot.ElementSettings(
                        ELEMENT_REACTIONS_ENABLED.get(),
                        AURA_DECAY_PER_TICK.get().floatValue(),
                        MONSTER_ELEMENTAL_ATTACKS.get(),
                        MONSTER_ELEMENTAL_ATTACK_CHANCE.get().floatValue(),
                        Map.copyOf(chargeWeights),
                        parseResistanceTable(MONSTER_ELEMENT_RESISTANCES.get())
                ),
                new ConfigSnapshot.ShieldSettings(
                        Set.copyOf(blacklist),
                        Map.copyOf(shieldWeights),
                        parseFloatTable(SHIELD_ELEMENT_EFFICIENCIES.get()),
                        new ConfigSnapshot.PrismSettings(
                                PRISM_SHIELD_MATCH_EFFICIENCY.get().floatValue(),
                                PRISM_SHIELD_ELEMENT_EFFICIENCY.get().floatValue(),
                                PRISM_SHIELD_KINETIC_EFFICIENCY.get().floatValue(),
                                PRISM_SHIELD_ELEMENT_REDUCTION.get().floatValue(),
                                PRISM_SHIELD_KINETIC_REDUCTION.get().floatValue(),
                                PRISM_SHIELD_REGEN_DELAY.get() * 20,
                                PRISM_SHIELD_REGEN_CYCLE.get(),
                                PRISM_SHIELD_REGEN_PERCENT.get().floatValue()
                        ),
                        new ConfigSnapshot.PlayerShieldSettings(
                                PLAYER_SHIELD_ENABLED.get(),
                                PLAYER_SHIELD_RATIO.get().floatValue(),
                                PLAYER_SHIELD_REGEN_DELAY.get() * 20,
                                PLAYER_SHIELD_REGEN_RATE.get().floatValue(),
                                PLAYER_SHIELD_ELEMENT_FACTOR.get().floatValue()
                        )
                ),
                new ConfigSnapshot.LightSettings(
                        parseIntTable(MONSTER_BASE_LIGHTS.get(), 1),
                        DEFAULT_MONSTER_LIGHT.get(),
                        MONSTER_SPAWN_RANDOM_RANGE.get(),
                        WORLD_BASE_LIGHT.get(),
                        NETHER_LIGHT_OFFSET.get(),
                        END_LIGHT_OFFSET.get(),
                        OTHER_DIMENSION_OFFSET.get(),
                        parseIntTable(DIMENSION_LIGHT_OFFSETS.get(), 0),
                        parseIntTable(BIOME_BASE_LIGHTS.get(), 1),
                        parseIntTable(BIOME_LIGHT_GRADIENTS.get(), 0),
                        DISTANCE_GRADIENT_STEP.get(),
                        DISTANCE_GRADIENT_CAP.get(),
                        DAYS_PER_TIME_BONUS.get(),
                        MAX_TIME_BONUS.get(),
                        TIME_SPREAD_START.get(),
                        TIME_SPREAD_END.get(),
                        DEALT_OVERLEVEL_STEP.get().floatValue(),
                        DEALT_OVERLEVEL_CAP.get().floatValue(),
                        DEALT_UNDERLEVEL_STEP.get().floatValue(),
                        DEALT_UNDERLEVEL_MIN.get().floatValue(),
                        TAKEN_UNDERLEVEL_STEP.get().floatValue(),
                        TAKEN_UNDERLEVEL_CAP.get().floatValue(),
                        TAKEN_OVERLEVEL_STEP.get().floatValue(),
                        TAKEN_OVERLEVEL_MIN.get().floatValue(),
                        NON_TINKERS_WEAPON_LIGHT.get(),
                        DEBUG_LIGHT_DAMAGE.get()
                ),
                new ConfigSnapshot.ChainSettings(
                        CHAIN_NOTE_LIFETIME_TICKS.get(),
                        CHAIN_OUT_OF_COMBAT_TICKS.get(),
                        CHAIN_CADENZA_WINDOW_TICKS.get(),
                        CHAIN_CADENZA_BONUS_MULT.get().floatValue(),
                        CHAIN_STAGE2_MULT.get().floatValue(),
                        CHAIN_STAGE3_MULT.get().floatValue(),
                        CHAIN_STAGE4_MULT.get().floatValue(),
                        CHAIN_CHORD_COOLDOWN_TICKS.get(),
                        CHAIN_FINALE_BUFF_TICKS.get(),
                        SOLO_CONCERTO_PER_MELEE.get().floatValue(),
                        SOLO_SWAP_WINDOW_TICKS.get(),
                        COOP_SCAN_RADIUS.get(),
                        COOP_RELAY_WINDOW_TICKS.get(),
                        COOP_BONUS_PER_MEMBER.get().floatValue(),
                        COOP_SUPPORT_STRIKE_COOLDOWN.get()
                ),
                new ConfigSnapshot.HudSettings(
                        SHOW_LIGHT_HUD.get(),
                        PLAYER_SHIELD_HUD.get(),
                        DESTINY_TAKEOVER_VANILLA_HEALTH.get(),
                        PLAYER_SHIELD_HUD_X_OFFSET.get(),
                        PLAYER_SHIELD_HUD_Y_OFFSET.get(),
                        PLAYER_BUFF_HUD.get(),
                        PLAYER_BUFF_HUD_X_OFFSET.get(),
                        PLAYER_BUFF_HUD_Y_OFFSET.get(),
                        PLAYER_BUFF_HUD_IMMERSIVE.get(),
                        MONSTER_SHIELD_HUD.get(),
                        MONSTER_AURA_HUD.get(),
                        MONSTER_BREAK_HUD.get(),
                        ELEMENT_ENERGY_HUD.get(),
                        CHAIN_SYMPHONY_HUD.get(),
                        CHAIN_TITLE_HUD.get(),
                        CHAIN_WORLD_TEXT_HUD.get(),
                        CHAIN_HUD_Y_OFFSET.get(),
                        CHAIN_HUD_MINIMAL.get()
                )
        );
        ConfigSnapshot.replace(snapshot);
    }

    private static Map<String, Integer> parseIntTable(List<? extends String> raw, int minVal) {
        Map<String, Integer> out = new HashMap<>();
        for (String line : raw) {
            if (line == null) continue;
            int eq = line.indexOf('=');
            if (eq <= 0 || eq >= line.length() - 1) continue;
            String key = line.substring(0, eq).trim();
            try {
                int val = Integer.parseInt(line.substring(eq + 1).trim());
                out.put(key, Math.max(minVal, val));
            } catch (NumberFormatException ignored) {
            }
        }
        return Map.copyOf(out);
    }

    private static Map<String, Float> parseFloatTable(List<? extends String> raw) {
        Map<String, Float> out = new HashMap<>();
        for (String line : raw) {
            if (line == null) continue;
            int eq = line.indexOf('=');
            if (eq <= 0 || eq >= line.length() - 1) continue;
            String key = line.substring(0, eq).trim();
            try {
                float val = Float.parseFloat(line.substring(eq + 1).trim());
                if (!Float.isNaN(val) && !Float.isInfinite(val)) {
                    out.put(key, Math.max(0.0f, val));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return Map.copyOf(out);
    }

    private static Map<String, Map<Element, Float>> parseResistanceTable(List<? extends String> raw) {
        Map<String, Map<Element, Float>> temp = new HashMap<>();
        for (String line : raw) {
            if (line == null) continue;
            int eq = line.indexOf('=');
            int lastColon = eq > 0 ? line.lastIndexOf(':', eq) : -1;
            if (lastColon <= 0 || eq >= line.length() - 1) continue;
            String entityId = line.substring(0, lastColon).trim();
            String elemId = line.substring(lastColon + 1, eq).trim();
            Element element = ElementRegistry.getElement(elemId);
            if (element == null) continue;
            try {
                float val = Float.parseFloat(line.substring(eq + 1).trim());
                if (!Float.isNaN(val) && !Float.isInfinite(val)) {
                    temp.computeIfAbsent(entityId, k -> new HashMap<>()).put(element, Math.max(0.0f, val));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        Map<String, Map<Element, Float>> frozen = new HashMap<>();
        temp.forEach((k, v) -> frozen.put(k, Map.copyOf(v)));
        return Map.copyOf(frozen);
    }
}
