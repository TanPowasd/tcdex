package org.tp.tcdex.domain.light;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 世界光等场计算与怪物固化光等管理（生成锁定值存于 {@link EntityElementalComponent}）。
 */
public final class WorldLightField {

    public interface EntityLightProvider {
        boolean canProvide(LivingEntity entity);
        int getLightLevel(LivingEntity entity);
        default void setLightLevel(LivingEntity entity, int value) {}
    }

    private static final List<EntityLightProvider> ENTITY_PROVIDERS = new CopyOnWriteArrayList<>();

    private WorldLightField() {
    }

    public static void registerEntityLightProvider(EntityLightProvider provider) {
        if (provider != null && !ENTITY_PROVIDERS.contains(provider)) {
            ENTITY_PROVIDERS.add(provider);
        }
    }

    public static int getWorldTimeBonus(Level level) {
        if (level.isClientSide) {
            return 0;
        }
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        long activeDays = level.getGameTime() / 24000L;
        return Math.min(cfg.maxTimeBonus(), (int) (activeDays / Math.max(1, cfg.daysPerTimeBonus())));
    }

    public static float getTimeSpreadFactor(Level level, BlockPos pos) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        double distance = Math.sqrt(pos.distSqr(level.getSharedSpawnPos()));
        if (distance <= cfg.timeSpreadStart()) {
            return 0.0f;
        }
        int end = Math.max(cfg.timeSpreadStart() + 1, cfg.timeSpreadEnd());
        if (distance >= end) {
            return 1.0f;
        }
        return (float) ((distance - cfg.timeSpreadStart()) / (end - cfg.timeSpreadStart()));
    }

    public static int getDimensionLightOffset(Level level) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        ResourceKey<Level> dimension = level.dimension();
        Integer configured = cfg.dimensionOffsets().get(dimension.location().toString());
        if (configured != null) {
            return configured;
        }
        if (dimension == Level.NETHER) {
            return cfg.netherOffset();
        }
        if (dimension == Level.END) {
            return cfg.endOffset();
        }
        if (dimension == Level.OVERWORLD) {
            return 0;
        }
        return cfg.otherDimensionOffset();
    }

    @Nullable
    private static String getBiomeId(Level level, BlockPos pos) {
        return level.getBiome(pos).unwrapKey()
                .map(key -> key.location().toString())
                .orElse(null);
    }

    public static int getBiomeBaseLight(Level level, BlockPos pos) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        String biome = getBiomeId(level, pos);
        if (biome != null) {
            Integer val = cfg.biomeBaseLights().get(biome);
            if (val != null) {
                return Math.max(1, val);
            }
        }
        return cfg.worldBaseLight();
    }

    public static int getBiomeDistanceGradientStep(Level level, BlockPos pos) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        String biome = getBiomeId(level, pos);
        if (biome != null) {
            Integer val = cfg.biomeGradients().get(biome);
            if (val != null) {
                return Math.max(0, val);
            }
        }
        return cfg.distanceStep();
    }

    public static int getDistanceLightGradient(Level level, BlockPos pos) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        double distance = Math.sqrt(pos.distSqr(level.getSharedSpawnPos()));
        int gradient = (int) (distance / 1000.0 * getBiomeDistanceGradientStep(level, pos));
        return Math.min(cfg.distanceCap(), gradient);
    }

    public static float getCreatureMultiplier(LivingEntity entity) {
        float health = entity.getMaxHealth();
        if (health >= 100.0f) {
            return 2.0f;
        }
        if (health >= 50.0f) {
            return 1.5f;
        }
        return 1.0f;
    }

    public static int getBaseWorldLight(Level level, BlockPos pos) {
        int light = getBiomeBaseLight(level, pos) + getDimensionLightOffset(level) + getDistanceLightGradient(level, pos);
        int timeBonus = Math.round(getWorldTimeBonus(level) * getTimeSpreadFactor(level, pos));
        return Math.max(1, light + timeBonus);
    }

    public static int rollMonsterSpawnLight(Level level, BlockPos pos, LivingEntity entity) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        Integer override = key != null ? cfg.monsterBaseLights().get(key.toString()) : null;
        int base = override != null ? override : Math.round(getBaseWorldLight(level, pos) * getCreatureMultiplier(entity));
        int range = cfg.spawnRandomRange();
        int roll = range <= 0 ? 0 : level.random.nextInt(range * 2 + 1) - range;
        return Math.max(1, base + roll);
    }

    public static void ensureMonsterSpawnLight(Level level, LivingEntity living) {
        if (level.isClientSide || !ElementResistanceService.isMonster(living)) {
            return;
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(living);
        if (comp.spawnLightLevel() <= 0) {
            comp.setSpawnLightLevel(rollMonsterSpawnLight(level, living.blockPosition(), living));
        }
    }

    public static int getMonsterLightLevel(LivingEntity entity) {
        EntityElementalComponent comp = ElementalEntityAccess.of(entity);
        if (comp.spawnLightLevel() > 0) {
            return comp.spawnLightLevel();
        }
        for (EntityLightProvider provider : ENTITY_PROVIDERS) {
            if (provider.canProvide(entity)) {
                return provider.getLightLevel(entity);
            }
        }
        return getDefaultMonsterBaseLight(entity);
    }

    public static void setMonsterLightLevel(LivingEntity entity, int value) {
        int clamped = Math.max(1, value);
        ElementalEntityAccess.of(entity).setSpawnLightLevel(clamped);
        for (EntityLightProvider provider : ENTITY_PROVIDERS) {
            if (provider.canProvide(entity)) {
                provider.setLightLevel(entity, clamped);
            }
        }
    }

    public static int getDefaultMonsterBaseLight(LivingEntity entity) {
        ConfigSnapshot.LightSettings cfg = ConfigSnapshot.get().light();
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (key != null) {
            Integer configured = cfg.monsterBaseLights().get(key.toString());
            if (configured != null) {
                return configured;
            }
        }
        if (entity.level().isClientSide) {
            return cfg.defaultMonsterLight();
        }
        int light = Math.round(getBaseWorldLight(entity.level(), entity.blockPosition()) * getCreatureMultiplier(entity));
        return Math.max(cfg.defaultMonsterLight(), Math.min(200, light));
    }
}
