package org.tp.tcdex;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.light.LightLevelManager;
import org.tp.tcdex.reaction.ElementReactionEngine;
import org.tp.tcdex.shield.PlayerShieldManager;
import org.tp.tcdex.shield.PrismShieldConfig;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.HashMap;
import org.tp.tcdex.element.Elements;

// An example config class. This is not required, but it's a good idea to have one to keep your config organized.
// Demonstrates how to use Forge's config APIs
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Config {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    private static final ForgeConfigSpec.BooleanValue LOG_DIRT_BLOCK = BUILDER.comment("Whether to log the dirt block on common setup").define("logDirtBlock", true);

    private static final ForgeConfigSpec.IntValue MAGIC_NUMBER = BUILDER.comment("A magic number").defineInRange("magicNumber", 42, 0, Integer.MAX_VALUE);

    public static final ForgeConfigSpec.ConfigValue<String> MAGIC_NUMBER_INTRODUCTION = BUILDER.comment("What you want the introduction message to be for the magic number").define("magicNumberIntroduction", "The magic number is... ");

    // a list of strings that are treated as resource locations for items
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> ITEM_STRINGS = BUILDER.comment("A list of items to log on common setup.").defineListAllowEmpty("items", List.of("minecraft:iron_ingot"), Config::validateItemName);

    // 怪物光等表
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> MONSTER_BASE_LIGHTS = BUILDER
            .comment(
                    "Monster light level table.",
                    "Format: entity_registry_name=light_level",
                    "Example: minecraft:zombie=20",
                    "You can add mobs from other mods, e.g. modid:mob=50"
            )
            .defineListAllowEmpty("monsterBaseLights", List.of(
                    "minecraft:zombie=20",
                    "minecraft:husk=25",
                    "minecraft:drowned=25",
                    "minecraft:skeleton=20",
                    "minecraft:stray=25",
                    "minecraft:creeper=25",
                    "minecraft:spider=20",
                    "minecraft:cave_spider=25",
                    "minecraft:slime=15",
                    "minecraft:magma_cube=30",
                    "minecraft:zombified_piglin=30",
                    "minecraft:piglin=30",
                    "minecraft:piglin_brute=45",
                    "minecraft:hoglin=35",
                    "minecraft:zoglin=40",
                    "minecraft:enderman=45",
                    "minecraft:endermite=20",
                    "minecraft:silverfish=15",
                    "minecraft:witch=40",
                    "minecraft:phantom=35",
                    "minecraft:shulker=45",
                    "minecraft:vex=35",
                    "minecraft:pillager=35",
                    "minecraft:vindicator=40",
                    "minecraft:evoker=50",
                    "minecraft:ravager=55",
                    "minecraft:blaze=45",
                    "minecraft:ghast=50",
                    "minecraft:wither_skeleton=45",
                    "minecraft:wither=100",
                    "minecraft:ender_dragon=120",
                    "minecraft:warden=150"
            ), obj -> obj instanceof String);

    // 未配置的怪物默认光等
    private static final ForgeConfigSpec.IntValue DEFAULT_MONSTER_LIGHT = BUILDER
            .comment("Default light level for monsters not listed in monsterBaseLights.")
            .defineInRange("defaultMonsterLight", 20, 1, 10000);

    // 怪物生成光等随机浮动范围
    private static final ForgeConfigSpec.IntValue MONSTER_SPAWN_RANDOM_RANGE = BUILDER
            .comment("Monster spawn light random roll range (+/-). Small value keeps same-type monsters consistent. Default: 5.")
            .defineInRange("monsterSpawnRandomRange", 5, 0, 1000);

    // 元素护盾黑名单（绝对不带元素盾的生物，兼容其他 mod，entity id 匹配）
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> SHIELD_BLACKLIST = BUILDER
            .comment(
                    "Entities that never get an elemental shield (also: no elemental attacks, since attack element = shield element).",
                    "Format: modid:entity, e.g. minecraft:slime, othermod:boss",
                    "Applies to monsters from any mod (matched by registry name)."
            )
            .defineListAllowEmpty("shieldBlacklist", List.of(), obj -> obj instanceof String);

    // 元素护盾生成权重（相对权重，0 = 不生成该元素盾）
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_SOLAR = BUILDER
            .comment("Relative weight for Solar shields on random assignment.")
            .defineInRange("shieldWeightSolar", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_ARC = BUILDER
            .comment("Relative weight for Arc shields on random assignment.")
            .defineInRange("shieldWeightArc", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_VOID = BUILDER
            .comment("Relative weight for Void shields on random assignment.")
            .defineInRange("shieldWeightVoid", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_STASIS = BUILDER
            .comment("Relative weight for Stasis shields on random assignment.")
            .defineInRange("shieldWeightStasis", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_STRAND = BUILDER
            .comment("Relative weight for Strand shields on random assignment.")
            .defineInRange("shieldWeightStrand", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_SINKSTAR = BUILDER
            .comment("Relative weight for Sinkstar shields on random assignment.")
            .defineInRange("shieldWeightSinkstar", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_MISTFLOW = BUILDER
            .comment("Relative weight for Mistflow shields on random assignment.")
            .defineInRange("shieldWeightMistflow", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_TIDE = BUILDER
            .comment("Relative weight for Tide shields on random assignment.")
            .defineInRange("shieldWeightTide", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_MOON = BUILDER
            .comment("Relative weight for Moon shields on random assignment.")
            .defineInRange("shieldWeightMoon", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_KINETIC = BUILDER
            .comment("Relative weight for Kinetic shields on random assignment. Kinetic shields are worn down fast by kinetic attacks and slowly by elemental attacks.")
            .defineInRange("shieldWeightKinetic", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue SHIELD_WEIGHT_PRISM = BUILDER
            .comment("Relative weight for Prism shields on random assignment. Default: 0 (boss-only). Set >0 to let normal monsters spawn with prism shields (absorption-type, regenerates out of combat).")
            .defineInRange("shieldWeightPrism", 0, 0, 100);

    // 元素充能随机元素权重（相对权重，0 = 不会随机到该元素）
    // 月/水/棱镜无法通过元素充能获得（ElementManager.canBeCharged 硬排除），故不提供对应配置项
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_SOLAR = BUILDER
            .comment("Relative weight for Solar when Elemental Charge rolls an element.")
            .defineInRange("elementWeightSolar", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_ARC = BUILDER
            .comment("Relative weight for Arc when Elemental Charge rolls an element.")
            .defineInRange("elementWeightArc", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_VOID = BUILDER
            .comment("Relative weight for Void when Elemental Charge rolls an element.")
            .defineInRange("elementWeightVoid", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_STASIS = BUILDER
            .comment("Relative weight for Stasis when Elemental Charge rolls an element.")
            .defineInRange("elementWeightStasis", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_STRAND = BUILDER
            .comment("Relative weight for Strand when Elemental Charge rolls an element.")
            .defineInRange("elementWeightStrand", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_SINKSTAR = BUILDER
            .comment("Relative weight for Sinkstar when Elemental Charge rolls an element.")
            .defineInRange("elementWeightSinkstar", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_MISTFLOW = BUILDER
            .comment("Relative weight for Mistflow when Elemental Charge rolls an element.")
            .defineInRange("elementWeightMistflow", 1, 0, 100);
    private static final ForgeConfigSpec.IntValue ELEMENT_WEIGHT_PRISM = BUILDER
            .comment("Hard-excluded from Elemental Charge (boss-only element). Value ignored, kept only for config compatibility.")
            .defineInRange("elementWeightPrism", 0, 0, 100);

    // 元素反应系统
    private static final ForgeConfigSpec.BooleanValue ELEMENT_REACTIONS_ENABLED = BUILDER
            .comment("Enable TCDEX element reactions (Genshin-style aura/consume reactions).")
            .define("elementReactionsEnabled", true);
    private static final ForgeConfigSpec.DoubleValue AURA_DECAY_PER_TICK = BUILDER
            .comment("Element aura decay per tick. Default 0.01 means 1.0 aura decays over ~5 seconds.")
            .defineInRange("auraDecayPerTick", 0.01, 0.0, 1.0);

    // 世界光等场：出生点附近基线
    private static final ForgeConfigSpec.IntValue WORLD_BASE_LIGHT = BUILDER
            .comment("World base light level: monster light near world spawn in the overworld. Monster light is fixed by world position, not player average.")
            .defineInRange("worldBaseLight", 20, 1, 10000);

    // 维度光等偏移
    private static final ForgeConfigSpec.IntValue NETHER_LIGHT_OFFSET = BUILDER
            .comment("Extra monster light offset in the Nether.")
            .defineInRange("netherLightOffset", 25, 0, 1000);
    private static final ForgeConfigSpec.IntValue END_LIGHT_OFFSET = BUILDER
            .comment("Extra monster light offset in the End.")
            .defineInRange("endLightOffset", 50, 0, 1000);

    // 维度光等偏移表（含其他 mod 维度）与其他维度默认偏移
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> DIMENSION_LIGHT_OFFSETS = BUILDER
            .comment(
                    "Dimension light offsets (overrides built-in Nether/End and the default for other dimensions).",
                    "Format: dimension_registry_name=offset",
                    "Example: twilightforest:twilight_forest=40",
                    "Works with dimensions from any mod."
            )
            .defineListAllowEmpty("dimensionLightOffsets", List.of(), obj -> obj instanceof String);
    private static final ForgeConfigSpec.IntValue OTHER_DIMENSION_OFFSET = BUILDER
            .comment("Default monster light offset for dimensions not listed above (dimensions added by other mods).")
            .defineInRange("dimensionOffsetOther", 30, 0, 1000);

    // 距离梯度：越远离出生点越难
    private static final ForgeConfigSpec.IntValue DISTANCE_GRADIENT_STEP = BUILDER
            .comment("Monster light gained per 1000 blocks away from world spawn.")
            .defineInRange("distanceGradientStep", 3, 0, 100);
    private static final ForgeConfigSpec.IntValue DISTANCE_GRADIENT_CAP = BUILDER
            .comment("Max monster light gained from distance to world spawn.")
            .defineInRange("distanceGradientCap", 45, 0, 1000);

    // 地形（生物群系）光等：不同地形拥有不同的基础光等与距离光等增加速度
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> BIOME_BASE_LIGHTS = BUILDER
            .comment(
                    "Biome-specific base light level. When set, this replaces worldBaseLight for monsters spawning in that biome.",
                    "Format: biome_registry_name=light",
                    "Example: minecraft:desert=35, minecraft:swamp=28",
                    "Works with biomes from any mod."
            )
            .defineListAllowEmpty("biomeBaseLights", List.of(), obj -> obj instanceof String);
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> BIOME_LIGHT_GRADIENTS = BUILDER
            .comment(
                    "Biome-specific light increase speed (monster light gained per 1000 blocks away from world spawn).",
                    "Format: biome_registry_name=step",
                    "Example: minecraft:desert=6, minecraft:plains=3",
                    "If a biome is not listed here, the global distanceGradientStep is used."
            )
            .defineListAllowEmpty("biomeLightGradients", List.of(), obj -> obj instanceof String);

    // 时间压力：黑暗从世界边缘向中心蔓延
    private static final ForgeConfigSpec.IntValue DAYS_PER_TIME_BONUS = BUILDER
            .comment("Active days (server runtime days) per +1 monster light from time pressure. Server time does not advance while nobody plays.")
            .defineInRange("daysPerTimeBonus", 5, 1, 1000);
    private static final ForgeConfigSpec.IntValue MAX_TIME_BONUS = BUILDER
            .comment("Max monster light gained from time pressure.")
            .defineInRange("maxTimeBonus", 30, 0, 1000);
    private static final ForgeConfigSpec.IntValue TIME_SPREAD_START = BUILDER
            .comment("Time pressure starts applying beyond this distance from spawn (blocks). Spawn area stays easy for new players.")
            .defineInRange("timeSpreadStart", 2000, 0, 1000000);
    private static final ForgeConfigSpec.IntValue TIME_SPREAD_END = BUILDER
            .comment("Time pressure reaches full strength at this distance from spawn (blocks).")
            .defineInRange("timeSpreadEnd", 10000, 1, 1000000);

    // 玩家攻击怪物时的伤害修正系数
    private static final ForgeConfigSpec.DoubleValue DEALT_OVERLEVEL_STEP = BUILDER
            .comment("Damage dealt bonus per light level when player is higher than monster. Default: 0.01 (1%).")
            .defineInRange("dealtOverlevelStep", 0.01, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue DEALT_OVERLEVEL_CAP = BUILDER
            .comment("Max light level advantage counted for damage dealt. Default: 20 (matches Destiny 2's +20 power advantage cap).")
            .defineInRange("dealtOverlevelCap", 20.0, 0.0, 1000.0);
    private static final ForgeConfigSpec.DoubleValue DEALT_UNDERLEVEL_STEP = BUILDER
            .comment("Damage dealt penalty per light level when player is lower than monster. Default: 0.02 (2%).")
            .defineInRange("dealtUnderlevelStep", 0.02, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue DEALT_UNDERLEVEL_MIN = BUILDER
            .comment("Minimum damage dealt multiplier when player is much lower than monster. Default: 0.02 (2%).")
            .defineInRange("dealtUnderlevelMin", 0.02, 0.0, 1.0);

    // 怪物攻击玩家时的伤害修正系数
    private static final ForgeConfigSpec.DoubleValue TAKEN_UNDERLEVEL_STEP = BUILDER
            .comment("Damage taken bonus per light level when player is lower than monster. Default: 0.04 (4%).")
            .defineInRange("takenUnderlevelStep", 0.04, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue TAKEN_UNDERLEVEL_CAP = BUILDER
            .comment("Max damage taken multiplier when player is much lower than monster. Default: 2.0 (200%).")
            .defineInRange("takenUnderlevelCap", 2.0, 0.0, 100.0);
    private static final ForgeConfigSpec.DoubleValue TAKEN_OVERLEVEL_STEP = BUILDER
            .comment("Damage taken reduction per light level when player is higher than monster. Default: 0.01 (1%).")
            .defineInRange("takenOverlevelStep", 0.01, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue TAKEN_OVERLEVEL_MIN = BUILDER
            .comment("Minimum damage taken multiplier when player is much higher than monster. Default: 0.8 (80%, corresponding to the +20 power advantage cap).")
            .defineInRange("takenOverlevelMin", 0.8, 0.0, 1.0);

    // 光等伤害调试开关
    private static final ForgeConfigSpec.BooleanValue DEBUG_LIGHT_DAMAGE = BUILDER
            .comment("Enable debug output in chat for light level damage calculation.")
            .define("debugLightDamage", false);

    // 光等 HUD 开关
    private static final ForgeConfigSpec.BooleanValue SHOW_LIGHT_HUD = BUILDER
            .comment("Show light level HUD on the screen.")
            .define("showLightHud", true);
    private static final ForgeConfigSpec.IntValue NON_TINKERS_WEAPON_LIGHT = BUILDER
            .comment("Light level for normal (non-Tinkers) weapons. Default: 20.")
            .defineInRange("nonTinkersWeaponLight", 20, 1, 10000);

    // 玩家脱战自动回复护盾（命运2 风格）
    private static final ForgeConfigSpec.BooleanValue PLAYER_SHIELD_ENABLED = BUILDER
            .comment("Enable player auto-regenerating shield (Destiny 2 style).")
            .define("playerShieldEnabled", true);
    private static final ForgeConfigSpec.DoubleValue PLAYER_SHIELD_RATIO = BUILDER
            .comment("Shield max = player max health × ratio. Default: 1.0 (shield equals health).")
            .defineInRange("playerShieldRatio", 1.0, 0.0, 10.0);
    private static final ForgeConfigSpec.IntValue PLAYER_SHIELD_REGEN_DELAY = BUILDER
            .comment("Seconds out of combat (no damage taken, no attacks) before shield starts regenerating. Default: 5.")
            .defineInRange("playerShieldRegenDelay", 5, 0, 60);
    private static final ForgeConfigSpec.DoubleValue PLAYER_SHIELD_REGEN_RATE = BUILDER
            .comment("Shield points regenerated per tick while out of combat. Default: 0.4 (8/s, full in ~2.5s).")
            .defineInRange("playerShieldRegenRate", 0.4, 0.0, 100.0);
    private static final ForgeConfigSpec.BooleanValue PLAYER_SHIELD_HUD = BUILDER
            .comment("Show player shield bar on HUD.")
            .define("playerShieldHud", true);
    private static final ForgeConfigSpec.IntValue PLAYER_SHIELD_HUD_X_OFFSET = BUILDER
            .comment("Horizontal offset (GUI pixels) for the player shield HUD. Positive = right.")
            .defineInRange("playerShieldHudXOffset", 0, -200, 200);
    private static final ForgeConfigSpec.IntValue PLAYER_SHIELD_HUD_Y_OFFSET = BUILDER
            .comment("Vertical offset (GUI pixels) for the player shield HUD. Positive = down.")
            .defineInRange("playerShieldHudYOffset", 0, -100, 100);
    private static final ForgeConfigSpec.BooleanValue PLAYER_BUFF_HUD = BUILDER
            .comment("Show Destiny 2 style buff list HUD (eager edge, all permitted, elemental states).")
            .define("playerBuffHud", true);
    private static final ForgeConfigSpec.IntValue PLAYER_BUFF_HUD_X_OFFSET = BUILDER
            .comment("Horizontal offset (GUI pixels) for the player buff HUD. Positive = right.")
            .defineInRange("playerBuffHudXOffset", 0, -200, 200);
    private static final ForgeConfigSpec.IntValue PLAYER_BUFF_HUD_Y_OFFSET = BUILDER
            .comment("Vertical offset (GUI pixels) for the player buff HUD. Positive = down.")
            .defineInRange("playerBuffHudYOffset", 0, -200, 200);
    private static final ForgeConfigSpec.BooleanValue PLAYER_BUFF_HUD_IMMERSIVE = BUILDER
            .comment("Immersive buff HUD: hide passive energy-charge rows, show only active/timed effects.")
            .define("playerBuffHudImmersive", false);
    private static final ForgeConfigSpec.BooleanValue MONSTER_SHIELD_HUD = BUILDER
            .comment("Show monster elemental shield HUD (name tag marker + crosshair shield bar).")
            .define("monsterShieldHud", true);
    private static final ForgeConfigSpec.BooleanValue MONSTER_AURA_HUD = BUILDER
            .comment("Show monster elemental aura HUD (name tag marker + crosshair aura list).")
            .define("monsterAuraHud", true);
    private static final ForgeConfigSpec.BooleanValue MONSTER_BREAK_HUD = BUILDER
            .comment("Show monster imbalance/break HUD (crosshair gauge + name tag [Break]/[Resist] markers).")
            .define("monsterBreakHud", true);
    private static final ForgeConfigSpec.BooleanValue ELEMENT_ENERGY_HUD = BUILDER
            .comment("Show player elemental energy bar HUD.")
            .define("elementEnergyHud", true);

    // 元素怪物：怪物元素攻击（命中玩家时施加元素状态）
    private static final ForgeConfigSpec.BooleanValue MONSTER_ELEMENTAL_ATTACKS = BUILDER
            .comment("Monsters with elemental attacks (from the attack table) apply their element state to players on hit.")
            .define("monsterElementalAttacks", true);
    private static final ForgeConfigSpec.DoubleValue MONSTER_ELEMENTAL_ATTACK_CHANCE = BUILDER
            .comment("Chance per hit for an elemental monster attack to apply its element state (0-1). Default: 1.0 (always applies).")
            .defineInRange("monsterElementalAttackChance", 1.0, 0.0, 1.0);

    // 怪物元素抗性/弱点表（entityid:element=倍率）
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> MONSTER_ELEMENT_RESISTANCES = BUILDER
            .comment(
                    "Monster elemental resistance/weakness table.",
                    "Format: entity_registry_name:element_id=multiplier",
                    "Example: minecraft:blaze:solar=0.5 (blaze takes 50% solar damage), minecraft:enderman:void=1.5 (enderman takes 150% void damage)",
                    "1.0 = normal, >1 = weakness (takes more), <1 = resistance (takes less). Works with entities from any mod."
            )
            .defineListAllowEmpty("monsterElementResistances", List.of(
                    "minecraft:blaze:solar=0.5",
                    "minecraft:blaze:void=1.5",
                    "minecraft:blaze:stasis=1.5",
                    "minecraft:snow_golem:solar=1.5",
                    "minecraft:snow_golem:stasis=0.5",
                    "minecraft:enderman:void=1.5",
                    "minecraft:enderman:strand=0.5",
                    "minecraft:wither:void=0.5"
            ), obj -> obj instanceof String);

    // 护盾破盾效率表（同元素/克制/反克制/其他 可配置）
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> SHIELD_ELEMENT_EFFICIENCIES = BUILDER
            .comment(
                    "Shield break efficiency table. Format: shield_element:attack_element=multiplier",
                    "attack_element can be an element id or 'kinetic'.",
                    "Example: solar:solar=0.5, solar:stasis=3.0, solar:arc=1.0",
                    "If not set, defaults are: same=0.5, counter=3.0, reverse=0.25, other=1.0."
            )
            .defineListAllowEmpty("shieldElementEfficiencies", List.of(), obj -> obj instanceof String);

    // 棱镜盾参数（凋零/末影龙 Boss 专属）
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_MATCH_EFFICIENCY = BUILDER
            .comment("Prism shield wear efficiency for Prism damage (matching). Default: 2.0.")
            .defineInRange("prismShieldMatchEfficiency", 2.0, 0.0, 10.0);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_ELEMENT_EFFICIENCY = BUILDER
            .comment("Prism shield wear efficiency for other elemental damage (slow break). Default: 0.5.")
            .defineInRange("prismShieldElementEfficiency", 0.5, 0.0, 10.0);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_KINETIC_EFFICIENCY = BUILDER
            .comment("Prism shield wear efficiency for kinetic damage (slowest break). Default: 0.1.")
            .defineInRange("prismShieldKineticEfficiency", 0.1, 0.0, 10.0);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_ELEMENT_REDUCTION = BUILDER
            .comment("Damage reduction for non-player non-prism damage while the prism shield is up (0.5 = 50% reduction). Default: 0.5.")
            .defineInRange("prismShieldElementReduction", 0.5, 0.0, 1.0);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_KINETIC_REDUCTION = BUILDER
            .comment("Damage reduction for non-player kinetic damage while the prism shield is up (0.1 = 90% reduction). Default: 0.1.")
            .defineInRange("prismShieldKineticReduction", 0.1, 0.0, 1.0);
    private static final ForgeConfigSpec.IntValue PRISM_SHIELD_REGEN_DELAY = BUILDER
            .comment("Seconds out of combat before the prism shield starts regenerating. Default: 10.")
            .defineInRange("prismShieldRegenDelay", 10, 0, 3600);
    private static final ForgeConfigSpec.IntValue PRISM_SHIELD_REGEN_CYCLE = BUILDER
            .comment("Ticks per prism shield regen tick. Default: 5.")
            .defineInRange("prismShieldRegenCycle", 5, 1, 1000);
    private static final ForgeConfigSpec.DoubleValue PRISM_SHIELD_REGEN_PERCENT = BUILDER
            .comment("Prism shield regen per cycle, as a fraction of max shield. Default: 0.1 (10%).")
            .defineInRange("prismShieldRegenPercent", 0.1, 0.0, 1.0);

    // 玩家护盾 × 元素联动：元素状态干扰回复
    private static final ForgeConfigSpec.DoubleValue PLAYER_SHIELD_ELEMENT_FACTOR = BUILDER
            .comment("Player shield regen rate multiplier while carrying any elemental state (1.0 = no effect). Default: 0.8 (slightly reduced).")
            .defineInRange("playerShieldElementFactor", 0.8, 0.0, 1.0);

    // ===== 原命连携（v2 风险回报模型） =====
    private static final ForgeConfigSpec.BooleanValue CHAIN_TIMELINE_HUD = BUILDER
            .comment("Show the chain timeline HUD (element blocks above the hotbar + group overflow bar + tier badge).")
            .define("chainTimelineHud", true);
    private static final ForgeConfigSpec.BooleanValue CHAIN_TITLE_HUD = BUILDER
            .comment("Show center-screen chain feedback titles (tier names, finisher names).")
            .define("chainTitleHud", true);
    private static final ForgeConfigSpec.BooleanValue CHAIN_WORLD_TEXT_HUD = BUILDER
            .comment("Show world-space floating combo names at the detonation position.")
            .define("chainWorldTextHud", true);
    private static final ForgeConfigSpec.DoubleValue CHAIN_CONTRIBUTION_CAP = BUILDER
            .comment("Per-element contribution cap in the chain. Prevents detonate damage from scaling without bound. Default: 24 (~8 melee hits).")
            .defineInRange("chainContributionCap", 24.0, 1.0, 1000.0);
    private static final ForgeConfigSpec.IntValue CHAIN_MOMENTUM_GROWTH_END = BUILDER
            .comment("Chain age (ticks) where the growth phase ends. Before this, detonate deals less. Default: 80 (4s).")
            .defineInRange("chainMomentumGrowthEnd", 80, 20, 600);
    private static final ForgeConfigSpec.IntValue CHAIN_MOMENTUM_MATURITY_END = BUILDER
            .comment("Chain age (ticks) where the maturity peak ends; after this the multiplier decays. Default: 200 (10s).")
            .defineInRange("chainMomentumMaturityEnd", 200, 40, 1200);
    private static final ForgeConfigSpec.DoubleValue CHAIN_MOMENTUM_GROWTH = BUILDER
            .comment("Damage multiplier while the chain is young (growth phase). Default: 0.85.")
            .defineInRange("chainMomentumGrowthMult", 0.85, 0.05, 10.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_MOMENTUM_PEAK = BUILDER
            .comment("Peak damage multiplier during the maturity window. Default: 1.3.")
            .defineInRange("chainMomentumPeakMult", 1.3, 0.05, 10.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_MOMENTUM_DECAY_MIN = BUILDER
            .comment("Damage multiplier at the end of the decline phase (chain about to expire). Default: 0.7.")
            .defineInRange("chainMomentumDecayMinMult", 0.7, 0.01, 10.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_TIER2_MULT = BUILDER
            .comment("Detonate damage multiplier at tier II (4-5 elements, Elemental Storm). Default: 1.35.")
            .defineInRange("chainTier2Mult", 1.35, 0.1, 20.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_TIER3_MULT = BUILDER
            .comment("Detonate damage multiplier at tier III (6+ elements, Cataclysm). Default: 1.8.")
            .defineInRange("chainTier3Mult", 1.8, 0.1, 20.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_UPGRADED_DAMAGE = BUILDER
            .comment("Extra damage multiplier when detonating with a FULL group overflow bar (Overcharge). Default: 1.25.")
            .defineInRange("chainUpgradedDamageMult", 1.25, 0.1, 20.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_UPGRADED_RADIUS = BUILDER
            .comment("Extra detonate radius (blocks) when Overcharged. Default: 2.0.")
            .defineInRange("chainUpgradedRadiusBonus", 2.0, 0.0, 16.0);
    private static final ForgeConfigSpec.DoubleValue CHAIN_UPGRADED_AREA_SCALE = BUILDER
            .comment("Storm/Rift duration scale when Overcharged. Default: 1.5 (+50%).")
            .defineInRange("chainUpgradedAreaScale", 1.5, 0.5, 10.0);
    private static final ForgeConfigSpec.IntValue CHAIN_OUT_OF_COMBAT_TICKS = BUILDER
            .comment("Ticks without any elemental action before the chain quietly dissolves out of combat. Default: 200 (10s).")
            .defineInRange("chainOutOfCombatClearTicks", 200, 0, 12000);
    private static final ForgeConfigSpec.IntValue CHAIN_GROUP_SCAN_INTERVAL = BUILDER
            .comment("Ticks between group-overflow scans (performance throttle for the 8-block entity scan). Default: 10.")
            .defineInRange("chainGroupScanInterval", 10, 1, 100);
    private static final ForgeConfigSpec.IntValue CHAIN_HUD_Y_OFFSET = BUILDER
            .comment("Vertical offset (GUI pixels) of the chain timeline HUD above the hotbar. Positive = higher. Default: 0.")
            .defineInRange("chainHudYOffset", 0, -40, 40);
    private static final ForgeConfigSpec.BooleanValue CHAIN_HUD_MINIMAL = BUILDER
            .comment("Minimal chain HUD: hide the timeline by default, fade it in only when attention is needed (maturity window, decline, overflow charged).")
            .define("chainHudMinimal", false);

    static final ForgeConfigSpec SPEC = BUILDER.build();

    public static boolean logDirtBlock;
    public static int magicNumber;
    public static String magicNumberIntroduction;
    public static Set<Item> items;
    public static boolean playerShieldHud;
    public static int playerShieldHudXOffset;
    public static int playerShieldHudYOffset;
    public static boolean playerBuffHud;
    public static int playerBuffHudXOffset;
    public static int playerBuffHudYOffset;
    public static boolean playerBuffHudImmersive;
    public static boolean monsterShieldHud;
    public static boolean monsterAuraHud;
    public static boolean monsterBreakHud;
    public static boolean elementEnergyHud;
    /** 原命连携时间轴 HUD 开关（v2） */
    public static boolean chainTimelineHud;
    /** 原命连携中央弹字 HUD 开关（v2.2） */
    public static boolean chainTitleHud;
    /** 原命连携世界浮动文字 HUD 开关（v2.2） */
    public static boolean chainWorldTextHud;
    /** 原命连携时间轴 HUD 垂直偏移（v2.1） */
    public static int chainHudYOffset;
    /** 原命连携极简 HUD：平时隐藏，注意力事件时淡入（v2.2） */
    public static boolean chainHudMinimal;

    private static boolean validateItemName(final Object obj) {
        if (!(obj instanceof final String itemName)) {
            return false;
        }
        ResourceLocation location = ResourceLocation.tryParse(itemName);
        return location != null && ForgeRegistries.ITEMS.containsKey(location);
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        logDirtBlock = LOG_DIRT_BLOCK.get();
        magicNumber = MAGIC_NUMBER.get();
        magicNumberIntroduction = MAGIC_NUMBER_INTRODUCTION.get();

        // convert the list of strings into a set of items
        items = ITEM_STRINGS.get().stream()
                .map(ResourceLocation::tryParse)
                .filter(location -> location != null)
                .map(ForgeRegistries.ITEMS::getValue)
                .collect(Collectors.toSet());

        LightLevelManager.reloadFromConfig(MONSTER_BASE_LIGHTS.get(), DEFAULT_MONSTER_LIGHT.get());
        LightLevelManager.setMonsterSpawnRandomRange(MONSTER_SPAWN_RANDOM_RANGE.get());
        LightLevelManager.reloadWorldLightConfig(
                WORLD_BASE_LIGHT.get(), NETHER_LIGHT_OFFSET.get(), END_LIGHT_OFFSET.get(),
                DISTANCE_GRADIENT_STEP.get(), DISTANCE_GRADIENT_CAP.get(),
                DAYS_PER_TIME_BONUS.get(), MAX_TIME_BONUS.get(),
                TIME_SPREAD_START.get(), TIME_SPREAD_END.get()
        );
        LightLevelManager.reloadDimensionConfig(DIMENSION_LIGHT_OFFSETS.get(), OTHER_DIMENSION_OFFSET.get());
        LightLevelManager.reloadBiomeConfig(BIOME_BASE_LIGHTS.get(), BIOME_LIGHT_GRADIENTS.get());
        // 元素护盾黑名单与生成权重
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
        ElementManager.reloadShieldConfig(SHIELD_BLACKLIST.get(), shieldWeights);
        // 元素充能随机元素权重
        Map<Element, Integer> elementWeights = new HashMap<>();
        elementWeights.put(Elements.SOLAR, ELEMENT_WEIGHT_SOLAR.get());
        elementWeights.put(Elements.ARC, ELEMENT_WEIGHT_ARC.get());
        elementWeights.put(Elements.VOID, ELEMENT_WEIGHT_VOID.get());
        elementWeights.put(Elements.STASIS, ELEMENT_WEIGHT_STASIS.get());
        elementWeights.put(Elements.STRAND, ELEMENT_WEIGHT_STRAND.get());
        elementWeights.put(Elements.SINKSTAR, ELEMENT_WEIGHT_SINKSTAR.get());
        elementWeights.put(Elements.MISTFLOW, ELEMENT_WEIGHT_MISTFLOW.get());
        elementWeights.put(Elements.PRISM, ELEMENT_WEIGHT_PRISM.get());
        ElementManager.reloadElementWeights(elementWeights);
        ElementManager.reloadAttackConfig(MONSTER_ELEMENTAL_ATTACKS.get(), MONSTER_ELEMENTAL_ATTACK_CHANCE.get());
        // 元素抗性/弱点表
        ElementManager.reloadResistances(MONSTER_ELEMENT_RESISTANCES.get());
        // 护盾破盾效率表（同/克/反克/其他）
        ElementManager.reloadShieldEfficiencyTable(SHIELD_ELEMENT_EFFICIENCIES.get());
        // 元素反应系统
        ElementReactionEngine.setEnabled(ELEMENT_REACTIONS_ENABLED.get());
        ElementManager.setAuraDecayPerTick((float) (double) AURA_DECAY_PER_TICK.get());
        // 棱镜盾参数（磨损效率/减免/回复）
        PrismShieldConfig.reload(
                PRISM_SHIELD_MATCH_EFFICIENCY.get(), PRISM_SHIELD_ELEMENT_EFFICIENCY.get(),
                PRISM_SHIELD_KINETIC_EFFICIENCY.get(), PRISM_SHIELD_ELEMENT_REDUCTION.get(),
                PRISM_SHIELD_KINETIC_REDUCTION.get(), PRISM_SHIELD_REGEN_DELAY.get(),
                PRISM_SHIELD_REGEN_CYCLE.get(), PRISM_SHIELD_REGEN_PERCENT.get());
        PlayerShieldManager.reloadConfig(
                PLAYER_SHIELD_ENABLED.get(), PLAYER_SHIELD_RATIO.get(),
                PLAYER_SHIELD_REGEN_DELAY.get(), PLAYER_SHIELD_REGEN_RATE.get(),
                PLAYER_SHIELD_ELEMENT_FACTOR.get());
        playerShieldHud = PLAYER_SHIELD_HUD.get();
        playerShieldHudXOffset = PLAYER_SHIELD_HUD_X_OFFSET.get();
        playerShieldHudYOffset = PLAYER_SHIELD_HUD_Y_OFFSET.get();
        playerBuffHud = PLAYER_BUFF_HUD.get();
        playerBuffHudXOffset = PLAYER_BUFF_HUD_X_OFFSET.get();
        playerBuffHudYOffset = PLAYER_BUFF_HUD_Y_OFFSET.get();
        playerBuffHudImmersive = PLAYER_BUFF_HUD_IMMERSIVE.get();
        monsterShieldHud = MONSTER_SHIELD_HUD.get();
        monsterAuraHud = MONSTER_AURA_HUD.get();
        monsterBreakHud = MONSTER_BREAK_HUD.get();
        elementEnergyHud = ELEMENT_ENERGY_HUD.get();
        LightLevelManager.reloadDamageConfig(
                DEALT_OVERLEVEL_STEP.get(), DEALT_OVERLEVEL_CAP.get(),
                DEALT_UNDERLEVEL_STEP.get(), DEALT_UNDERLEVEL_MIN.get(),
                TAKEN_UNDERLEVEL_STEP.get(), TAKEN_UNDERLEVEL_CAP.get(),
                TAKEN_OVERLEVEL_STEP.get(), TAKEN_OVERLEVEL_MIN.get()
        );
        LightLevelManager.setDebugEnabled(DEBUG_LIGHT_DAMAGE.get());
        LightLevelManager.setHudEnabled(SHOW_LIGHT_HUD.get());
        LightLevelManager.setNonTinkerWeaponLight(NON_TINKERS_WEAPON_LIGHT.get());
        // 原命连携（v2）
        chainTimelineHud = CHAIN_TIMELINE_HUD.get();
        chainTitleHud = CHAIN_TITLE_HUD.get();
        chainWorldTextHud = CHAIN_WORLD_TEXT_HUD.get();
        chainHudYOffset = CHAIN_HUD_Y_OFFSET.get();
        chainHudMinimal = CHAIN_HUD_MINIMAL.get();
        org.tp.tcdex.chain.ChainManager.reloadFromConfig(
                (float) (double) CHAIN_CONTRIBUTION_CAP.get(),
                CHAIN_MOMENTUM_GROWTH_END.get(), CHAIN_MOMENTUM_MATURITY_END.get(),
                (float) (double) CHAIN_MOMENTUM_GROWTH.get(),
                (float) (double) CHAIN_MOMENTUM_PEAK.get(),
                (float) (double) CHAIN_MOMENTUM_DECAY_MIN.get(),
                (float) (double) CHAIN_TIER2_MULT.get(),
                (float) (double) CHAIN_TIER3_MULT.get(),
                (float) (double) CHAIN_UPGRADED_DAMAGE.get(),
                (float) (double) CHAIN_UPGRADED_RADIUS.get(),
                (float) (double) CHAIN_UPGRADED_AREA_SCALE.get(),
                CHAIN_OUT_OF_COMBAT_TICKS.get(), CHAIN_GROUP_SCAN_INTERVAL.get());
    }
}
