package org.tp.tcdex.domain.shield;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.core.debug.TcdexDebug;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.domain.damage.TcdexDamageTypes;
import org.tp.tcdex.domain.element.ElementEmpowerment;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.domain.element.ElementWeightRoller;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 怪物元素护盾统一服务（生成分配、克制效率计算、破盾爆炸、元素使徒多层护盾与 Boss 棱镜脱战回复）。
 */
public final class MonsterShieldService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MonsterShieldService.class);

    public static final float PRISM_MATCH_EFFICIENCY = 2.0f;
    public static final float BREAK_HEALTH_PERCENT = 0.1f;
    public static final float BREAK_RADIUS = 1.5f;
    public static final float SHIELD_HEALTH_PERCENT = 0.5f;
    private static final float BREAK_STATE_STACKS = 50.0f;
    private static final int BREAK_STATE_DURATION = 100;
    private static final int EMPOWER_DURATION = 120;
    private static final float APOSTLE_CHANCE = 0.10f;
    private static final double DOMINANT_SCAN_RADIUS = 16.0;

    private static final float DEFAULT_SAME_EFFICIENCY = 0.5f;
    private static final float DEFAULT_COUNTER_EFFICIENCY = 3.0f;
    private static final float DEFAULT_REVERSE_EFFICIENCY = 0.25f;
    private static final float DEFAULT_NEUTRAL_EFFICIENCY = 1.0f;
    private static final float KINETIC_SHIELD_MATCH_EFFICIENCY = 3.0f;
    private static final float KINETIC_SHIELD_ELEMENT_EFFICIENCY = 0.5f;

    @FunctionalInterface
    public interface ShieldProvider {
        @Nullable
        Element getShieldElement(LivingEntity entity);
    }

    public interface PlayerBridge {
        PlayerBridge NOOP = new PlayerBridge() {};

        default float resonanceShieldEfficiencyMult(Player player) { return 1.0f; }
        default float treeShieldEfficiencyMult(Player player, Element shieldElement) { return 1.0f; }
        default void onMonsterShieldBroken(Player player, LivingEntity target,
                                           Element shieldElement, @Nullable Element attackElement) {}
    }

    public record Result(boolean hadShield, boolean broken, float overflow) {
        private static final Result NO_SHIELD = new Result(false, false, 0.0f);
        public static Result noShield() { return NO_SHIELD; }
        public boolean absorbedAll() { return hadShield && !broken; }
    }

    private static final List<ShieldProvider> PROVIDERS = new CopyOnWriteArrayList<>();
    private static final Set<String> RUNTIME_BLACKLIST_ADD = ConcurrentHashMap.newKeySet();
    private static final Set<String> RUNTIME_BLACKLIST_REMOVE = ConcurrentHashMap.newKeySet();
    private static volatile PlayerBridge playerBridge = PlayerBridge.NOOP;

    static {
        registerShieldProvider(entity -> {
            ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
            if (key != null && ("minecraft:wither".equals(key.toString())
                    || "minecraft:ender_dragon".equals(key.toString()))) {
                return Elements.PRISM;
            }
            return null;
        });
    }

    private MonsterShieldService() {
    }

    public static void bindPlayerBridge(PlayerBridge bridge) {
        playerBridge = Objects.requireNonNull(bridge, "bridge");
    }

    public static void registerShieldProvider(ShieldProvider provider) {
        if (provider != null && !PROVIDERS.contains(provider)) {
            PROVIDERS.add(provider);
        }
    }

    public static void addBlacklistOverride(String entityId) {
        if (entityId != null && !entityId.isBlank()) {
            String trimmed = entityId.trim();
            RUNTIME_BLACKLIST_REMOVE.remove(trimmed);
            RUNTIME_BLACKLIST_ADD.add(trimmed);
        }
    }

    public static void removeBlacklistOverride(String entityId) {
        if (entityId != null && !entityId.isBlank()) {
            String trimmed = entityId.trim();
            RUNTIME_BLACKLIST_ADD.remove(trimmed);
            RUNTIME_BLACKLIST_REMOVE.add(trimmed);
        }
    }

    public static boolean isBlacklisted(@Nullable String entityId) {
        if (entityId == null || RUNTIME_BLACKLIST_REMOVE.contains(entityId)) {
            return false;
        }
        return RUNTIME_BLACKLIST_ADD.contains(entityId)
                || ConfigSnapshot.get().shields().blacklist().contains(entityId);
    }

    public static boolean isBlacklisted(LivingEntity entity) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return key != null && isBlacklisted(key.toString());
    }

    @Nullable
    public static Element getProviderShieldElement(LivingEntity entity) {
        for (ShieldProvider provider : PROVIDERS) {
            Element el = provider.getShieldElement(entity);
            if (el != null) {
                return el;
            }
        }
        return null;
    }

    public static void assignOnSpawn(LivingEntity living) {
        if (living.level().isClientSide || !ElementResistanceService.isMonster(living)) {
            return;
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(living);
        if (comp.isShieldInitialized()) {
            return;
        }
        comp.markShieldInitialized();
        if (isBlacklisted(living)) {
            return;
        }
        Element element = getProviderShieldElement(living);
        if (element == null) {
            Element dominant = findDominantNearbyElement(living, DOMINANT_SCAN_RADIUS);
            element = ElementWeightRoller.rollShieldElement(living.getRandom(), dominant);
        }
        if (element == null) {
            return;
        }
        comp.setShield(element, living.getMaxHealth() * SHIELD_HEALTH_PERCENT);
        if (!Elements.PRISM.equals(element) && living.getRandom().nextFloat() < APOSTLE_CHANCE) {
            comp.setShieldLayers(2 + living.getRandom().nextInt(2));
        }
        if (TcdexDebug.isElementalEnabled()) {
            LOGGER.info("[元素调试] {} 生成, 分配护盾: {} ({} 点)",
                    living.getType().getDescription().getString(), element.id(),
                    living.getMaxHealth() * SHIELD_HEALTH_PERCENT);
        }
    }

    @Nullable
    private static Element findDominantNearbyElement(LivingEntity self, double radius) {
        Map<Element, Integer> counts = new HashMap<>();
        for (LivingEntity other : self.level().getEntitiesOfClass(LivingEntity.class,
                self.getBoundingBox().inflate(radius),
                e -> e != self && e.isAlive() && !(e instanceof Player) && ElementResistanceService.isMonster(e))) {
            Element el = ElementalEntityAccess.of(other).shieldElement();
            if (el != null && !Elements.PRISM.equals(el) && !Elements.TIDE.equals(el)) {
                counts.merge(el, 1, Integer::sum);
            }
        }
        Element best = null;
        int bestCount = 0;
        for (Map.Entry<Element, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > bestCount) {
                best = entry.getKey();
                bestCount = entry.getValue();
            }
        }
        return best;
    }

    public static float getShieldEfficiency(Element shield, @Nullable Element attack) {
        return getShieldEfficiency(shield, attack, true);
    }

    public static float getShieldEfficiency(Element shield, @Nullable Element attack, boolean allowCounter) {
        String key = shield.id() + ":" + (attack != null ? attack.id() : "kinetic");
        Float configured = ConfigSnapshot.get().shields().efficiencyTable().get(key);
        if (configured != null) {
            return configured;
        }
        if (Elements.KINETIC.equals(shield)) {
            return attack == null ? KINETIC_SHIELD_MATCH_EFFICIENCY : KINETIC_SHIELD_ELEMENT_EFFICIENCY;
        }
        if (attack == null) {
            return DEFAULT_NEUTRAL_EFFICIENCY;
        }
        if (shield.equals(attack)) {
            return DEFAULT_SAME_EFFICIENCY;
        }
        if (allowCounter && ElementResistanceService.isCounter(shield, attack)) {
            return DEFAULT_COUNTER_EFFICIENCY;
        }
        if (allowCounter && ElementResistanceService.isCounter(attack, shield)) {
            return DEFAULT_REVERSE_EFFICIENCY;
        }
        return DEFAULT_NEUTRAL_EFFICIENCY;
    }

    public static Result resolveAttack(LivingEntity target, @Nullable Element attackElement, float amount,
                                       @Nullable Player attacker, @Nullable ItemStack tool) {
        if (target == null || target.level().isClientSide || amount <= 0.0f) {
            return Result.noShield();
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(target);
        Element shieldElement = comp.shieldElement();
        if (shieldElement == null || comp.shieldAmount() <= 0.0f) {
            return Result.noShield();
        }

        boolean prismShield = Elements.PRISM.equals(shieldElement);
        boolean prismAttack = Elements.PRISM.equals(attackElement);
        float efficiency = computeEfficiency(shieldElement, attackElement, prismShield);
        if (tool != null && ToolBridge.isActive()) {
            ToolBridge bridge = ToolBridge.get();
            efficiency = attackElement == null
                    ? bridge.modifyKineticShieldEfficiency(tool, shieldElement, efficiency)
                    : bridge.modifyShieldEfficiency(tool, shieldElement, efficiency);
        }
        if (attacker != null) {
            efficiency *= playerBridge.resonanceShieldEfficiencyMult(attacker)
                    * playerBridge.treeShieldEfficiencyMult(attacker, shieldElement);
        }
        efficiency = Math.max(0.01f, efficiency);

        if (prismShield) {
            comp.markShieldHit(target.level().getGameTime());
        }

        boolean permanent = !prismShield || prismAttack;
        float overflow = comp.consumeShield(amount * efficiency, permanent);
        if (comp.shieldAmount() > 0.0f) {
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 0.8F, 1.2F);
            return new Result(true, false, 0.0f);
        }

        // 破盾结算
        float breakDamage = target.getMaxHealth() * BREAK_HEALTH_PERCENT;
        if (tool != null && ToolBridge.isActive()) {
            ToolBridge bridge = ToolBridge.get();
            breakDamage = bridge.modifyBreakExplosion(tool, target, shieldElement, breakDamage);
            bridge.onShieldBreak(tool, target, shieldElement, attacker);
        }
        explodeOnBreak(target, shieldElement, breakDamage, attacker, attackElement);

        if (comp.shieldLayers() > 0) {
            comp.setShieldLayers(comp.shieldLayers() - 1);
            Element next = ElementWeightRoller.rollShieldElement(target.getRandom(), null);
            if (next != null) {
                comp.setShield(next, target.getMaxHealth() * SHIELD_HEALTH_PERCENT);
            }
        }
        return new Result(true, true, overflow / efficiency);
    }

    public static float damageExternalShield(LivingEntity target, @Nullable Element attackElement, float amount,
                                             @Nullable Player attacker, @Nullable ItemStack tool) {
        Result result = resolveAttack(target, attackElement, amount, attacker, tool);
        if (!result.hadShield()) {
            return amount;
        }
        return result.broken() ? result.overflow() : 0.0f;
    }

    public static void explodeOnBreak(LivingEntity target, Element shieldElement, float baseDamage,
                                      @Nullable Player breaker, @Nullable Element attackElement) {
        Level level = target.level();
        float damage = baseDamage * ElementResistanceService.getResistance(target, shieldElement);
        DamageSource src = breaker != null
                ? TcdexDamageSources.derivedElement(breaker, shieldElement)
                : TcdexDamageSources.derivedElement(target, shieldElement);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(BREAK_RADIUS),
                e -> e != target && e.isAlive() && !(e instanceof Player))) {
            DamageHelper.hurtAndResetIFrames(entity, src, damage);
        }
        if (!Elements.KINETIC.equals(shieldElement)) {
            ElementalEntityAccess.of(target).addElementState(shieldElement, BREAK_STATE_STACKS, BREAK_STATE_DURATION);
        }
        if (breaker != null) {
            ElementEmpowerment.applyShieldBreak(breaker, shieldElement, EMPOWER_DURATION);
            playerBridge.onMonsterShieldBroken(breaker, target, shieldElement, attackElement);
        }
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.8F, 1.4F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.EXPLOSION,
                    target.getX(), target.getY() + 0.5, target.getZ(), 8, 0.4, 0.4, 0.4, 0.02);
        }
    }

    /** 非玩家伤害打在 Boss 棱镜盾上的减免结算 */
    public static float applyNonPlayerPrismReduction(LivingEntity target, DamageSource source, float amount) {
        EntityElementalComponent comp = ElementalEntityAccess.of(target);
        if (!Elements.PRISM.equals(comp.shieldElement())) {
            return amount;
        }
        comp.markShieldHit(target.level().getGameTime());
        if (comp.shieldAmount() <= 0.0f || source.is(TcdexDamageTypes.PRISM)) {
            return amount;
        }
        ConfigSnapshot.PrismSettings prism = ConfigSnapshot.get().shields().prism();
        float reduction = source.is(TcdexDamageTypes.KINETIC)
                ? prism.kineticReduction()
                : prism.elementReduction();
        return amount * reduction;
    }

    public static void tickPrismRegen(LivingEntity self, long now) {
        EntityElementalComponent comp = ElementalEntityAccess.of(self);
        if (!Elements.PRISM.equals(comp.shieldElement())) {
            return;
        }
        ConfigSnapshot.PrismSettings prism = ConfigSnapshot.get().shields().prism();
        float maxShield = self.getMaxHealth() * SHIELD_HEALTH_PERCENT;
        long lastHit = comp.lastShieldHitTime();
        if (comp.shieldAmount() >= maxShield
                || (lastHit != Long.MIN_VALUE && now - lastHit < prism.regenDelayTicks())) {
            comp.resetShieldRegenCounter();
            return;
        }
        if (comp.incrementShieldRegenCounter() >= prism.regenCycleTicks()) {
            comp.resetShieldRegenCounter();
            comp.setShieldAmount(Math.min(maxShield, comp.shieldAmount() + maxShield * prism.regenPercent()));
        }
    }

    private static float computeEfficiency(Element shieldElement, @Nullable Element attackElement, boolean prismShield) {
        if (prismShield) {
            ConfigSnapshot.PrismSettings prism = ConfigSnapshot.get().shields().prism();
            if (Elements.PRISM.equals(attackElement)) {
                return prism.matchEfficiency();
            }
            return attackElement == null ? prism.kineticEfficiency() : prism.elementEfficiency();
        }
        if (Elements.PRISM.equals(attackElement)) {
            return PRISM_MATCH_EFFICIENCY;
        }
        return getShieldEfficiency(shieldElement, attackElement);
    }
}
