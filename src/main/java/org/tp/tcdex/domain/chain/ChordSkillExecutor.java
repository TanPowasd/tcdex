package org.tp.tcdex.domain.chain;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.domain.difficulty.ImbalanceService;
import org.tp.tcdex.domain.element.ElementEnvironmentRegistry;
import org.tp.tcdex.domain.light.EquipmentLightEvaluator;
import org.tp.tcdex.domain.light.LightDamageCurve;
import org.tp.tcdex.domain.light.WorldLightField;
import org.tp.tcdex.domain.progression.ElementEnergyService;
import org.tp.tcdex.domain.progression.TranscendenceService;
import org.tp.tcdex.domain.reaction.ElementDisintegration;
import org.tp.tcdex.domain.reaction.ReactionEngine;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.world.LevelCombatWorld;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 五大和弦原型主动技能执行器：让每一种谱面形态都拥有截然不同的空间几何、反应联动与视觉声效演出。
 */
public final class ChordSkillExecutor {

    public static final float CATACLYSM_RADIUS = 8.0f;
    private static final float FINISHER_DAMAGE_FACTOR = 1.75f;
    private static final float COOP_RADIUS_BONUS = 2.5f;

    private ChordSkillExecutor() {
    }

    public static void executeChord(
            ServerLevel level,
            Vec3 center,
            Player caster,
            List<Player> participants,
            ChordDescriptor chord,
            @Nullable LivingEntity focusTarget,
            boolean isFinisher
    ) {
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        float rawBase = cfg.chordBaseDamage() * (isFinisher ? FINISHER_DAMAGE_FACTOR : 1.0f);
        float scaledDamage = rawBase * chord.totalMultiplier() * getFusionMultiplier(caster);
        scaledDamage = foldHeldFloat(caster, scaledDamage,
                isFinisher
                        ? ToolBridge::modifyFinisherDamage
                        : (bridge, stack, val) -> bridge.modifyChordDamage(stack, chord, val));

        float baseRadius = cfg.chordBaseRadius()
                + (participants.size() > 1 ? COOP_RADIUS_BONUS : 0.0f)
                + (chord.archetype() == ChordArchetype.OMNI_FINALE ? 2.0f : 0.0f);
        float radius = foldHeldFloat(caster, baseRadius,
                isFinisher
                        ? ToolBridge::modifyFinisherRadius
                        : (bridge, stack, val) -> bridge.modifyChordRadius(stack, chord, val));

        switch (chord.archetype()) {
            case MONOCHROME_ARIA -> executeMonochromeAria(level, center, caster, chord, focusTarget, scaledDamage, radius);
            case DUAL_DUET -> executeDualDuet(level, center, caster, chord, scaledDamage, radius);
            case TWILIGHT_ECLIPSE -> executeTwilightEclipse(level, center, caster, participants, chord, scaledDamage, radius);
            case TRIAD_SYMPHONY -> executeTriadSymphony(level, center, caster, chord, scaledDamage, radius);
            case OMNI_FINALE -> executeOmniFinale(level, center, caster, participants, chord, scaledDamage, radius);
        }

        playChordFeedback(level, center, chord);
        grantChordResources(participants, chord);
    }

    private static void executeMonochromeAria(
            ServerLevel level, Vec3 center, Player caster, ChordDescriptor chord,
            @Nullable LivingEntity focusTarget, float baseDamage, float radius
    ) {
        Element lead = chord.leadElement();
        List<LivingEntity> enemies = findEnemies(level, center, radius * 0.9f);
        LivingEntity primary = focusTarget != null && focusTarget.isAlive() ? focusTarget
                : (enemies.isEmpty() ? null : enemies.get(0));

        if (primary != null && !(primary instanceof Player)) {
            float lanceDmg = applyLightScaling(caster, primary, baseDamage * 1.45f);
            DamageHelper.hurtAndResetIFrames(primary, elementSource(caster, primary, lead), lanceDmg);
            EntityElementalComponent comp = ElementalEntityAccess.of(primary);
            comp.addElementState(lead, 3.0f, 120);
            comp.addImbalance(20.0f * chord.stage(), lead, ImbalanceService.BREAK_DURATION_TICKS);
        }

        for (LivingEntity enemy : enemies) {
            if (enemy == primary) {
                continue;
            }
            float splash = applyLightScaling(caster, enemy, baseDamage * 0.85f);
            DamageHelper.hurtAndResetIFrames(enemy, elementSource(caster, enemy, lead), splash);
            EntityElementalComponent comp = ElementalEntityAccess.of(enemy);
            comp.addElementState(lead, 2.0f, 100);
            comp.addImbalance(12.0f * chord.stage(), lead, ImbalanceService.BREAK_DURATION_TICKS);
        }

        if (chord.stage() >= 3) {
            ChainAreaService.spawnField(level, center, LevelCombatWorld.ChainFieldKind.PURE_SANCTUM,
                    List.of(lead), chord.coopMultiplier(), 1.0f);
        }
    }

    private static void executeDualDuet(
            ServerLevel level, Vec3 center, Player caster, ChordDescriptor chord, float baseDamage, float radius
    ) {
        Element lead = chord.leadElement();
        Element coda = chord.codaElement().equals(lead) && chord.distinctElements().size() > 1
                ? chord.distinctElements().get(1)
                : chord.codaElement();

        for (LivingEntity enemy : findEnemies(level, center, radius)) {
            EntityElementalComponent comp = ElementalEntityAccess.of(enemy);
            comp.addElementState(lead, 2.5f, 120);
            float strike = applyLightScaling(caster, enemy, baseDamage * 0.65f);
            DamageHelper.hurtAndResetIFrames(enemy, elementSource(caster, enemy, lead), strike);
            DamageHelper.hurtAndResetIFrames(enemy, elementSource(caster, enemy, coda), strike);
            ReactionEngine.tryTriggerReaction(enemy, coda, caster);
            comp.addImbalance(18.0f, coda, ImbalanceService.BREAK_DURATION_TICKS);
        }

        if (chord.stage() >= 3) {
            ChainAreaService.spawnField(level, center, LevelCombatWorld.ChainFieldKind.DUET_VORTEX,
                    chord.distinctElements(), chord.coopMultiplier(), 1.0f);
        }
    }

    private static void executeTwilightEclipse(
            ServerLevel level, Vec3 center, Player caster, List<Player> participants,
            ChordDescriptor chord, float baseDamage, float radius
    ) {
        float eclipseRadius = Math.max(6.5f, radius);
        Element lead = chord.leadElement();
        Element coda = chord.codaElement();

        for (LivingEntity enemy : findEnemies(level, center, eclipseRadius)) {
            Vec3 pull = center.subtract(enemy.position());
            if (pull.lengthSqr() > 0.09) {
                enemy.setDeltaMovement(enemy.getDeltaMovement().add(pull.normalize().scale(0.42)));
            }
            EntityElementalComponent comp = ElementalEntityAccess.of(enemy);
            if (comp.shieldAmount() > 0.0f && comp.shieldElement() != null) {
                comp.consumeShield(baseDamage * 2.5f, true);
            }
            float dmg = applyLightScaling(caster, enemy, baseDamage * 1.15f);
            DamageHelper.hurtAndResetIFrames(enemy, elementSource(caster, enemy, lead), dmg);
            comp.addElementState(lead, 1.8f, 110);
            if (!coda.equals(lead)) {
                comp.addElementState(coda, 1.8f, 110);
            }
            comp.addImbalance(22.0f, lead, ImbalanceService.BREAK_DURATION_TICKS);
        }

        for (Player member : participants) {
            TranscendenceService.setLightEnergy(member, TranscendenceService.getLightEnergy(member) + 12.0f);
            TranscendenceService.setDarkEnergy(member, TranscendenceService.getDarkEnergy(member) + 12.0f);
        }

        if (chord.stage() >= 3) {
            ChainAreaService.spawnField(level, center, LevelCombatWorld.ChainFieldKind.TWILIGHT_RIFT,
                    chord.distinctElements(), chord.coopMultiplier(), 1.0f);
        }
    }

    private static void executeTriadSymphony(
            ServerLevel level, Vec3 center, Player caster, ChordDescriptor chord, float baseDamage, float radius
    ) {
        float stormRadius = Math.max(6.0f, radius);
        List<Element> elements = chord.distinctElements();
        for (LivingEntity enemy : findEnemies(level, center, stormRadius)) {
            float dmg = applyLightScaling(caster, enemy, baseDamage * 1.18f);
            DamageHelper.hurtAndResetIFrames(enemy, elementSource(caster, enemy, chord.leadElement()), dmg);
            EntityElementalComponent comp = ElementalEntityAccess.of(enemy);
            for (Element el : elements) {
                comp.addElementState(el, 1.5f, 110);
            }
            ReactionEngine.tryTriggerReaction(enemy, chord.codaElement(), caster);
            comp.addImbalance(24.0f, chord.codaElement(), ImbalanceService.BREAK_DURATION_TICKS);
        }

        BlockPos tracePos = BlockPos.containing(center);
        for (Element el : elements) {
            ElementEnvironmentRegistry.spawnTrace(level, tracePos, el, ElementEnvironmentRegistry.DEFAULT_TRACE_DURATION);
        }
        ChainAreaService.spawnField(level, center, LevelCombatWorld.ChainFieldKind.ELEMENTAL_STORM,
                elements, chord.coopMultiplier(), 1.0f);
    }

    private static void executeOmniFinale(
            ServerLevel level, Vec3 center, Player caster, List<Player> participants,
            ChordDescriptor chord, float baseDamage, float radius
    ) {
        float cataclysmRadius = Math.max(CATACLYSM_RADIUS, radius);
        List<Element> elements = chord.distinctElements();
        ElementalEchoService.detonateNear(level, BlockPos.containing(center), caster);
        ElementalEchoService.clearNear(level, BlockPos.containing(center), cataclysmRadius);

        for (LivingEntity enemy : findEnemies(level, center, cataclysmRadius)) {
            float dmg = applyLightScaling(caster, enemy, baseDamage * 1.35f + elements.size() * 4.0f);
            DamageHelper.hurtAndResetIFrames(enemy, elementSource(caster, enemy, chord.leadElement()), dmg);
            EntityElementalComponent comp = ElementalEntityAccess.of(enemy);
            for (Element el : elements) {
                comp.addElementState(el, 2.0f, 140);
            }
            ElementDisintegration.tryDisintegrate(enemy);
            comp.addImbalance(35.0f, chord.codaElement(), ImbalanceService.BREAK_DURATION_TICKS);
        }

        ChainAreaService.spawnField(level, center, LevelCombatWorld.ChainFieldKind.PRIMAL_RIFT,
                elements, chord.coopMultiplier(), Math.min(1.6f, cataclysmRadius / 8.0f));

        for (Player member : participants) {
            ElementEnergyService.addEnergy(member, 15.0f);
            TranscendenceService.setLightEnergy(member, TranscendenceService.getLightEnergy(member) + 10.0f);
            TranscendenceService.setDarkEnergy(member, TranscendenceService.getDarkEnergy(member) + 10.0f);
        }
    }

    private static void grantChordResources(List<Player> participants, ChordDescriptor chord) {
        float energyGrant = 4.0f + chord.stage() * 2.0f;
        Element lead = chord.leadElement();
        for (Player member : participants) {
            ElementEnergyService.addEnergy(member, energyGrant);
            TranscendenceService.gainEnergy(member, lead, 3.0f, 3.0f, 1.5f);
        }
    }

    private static void playChordFeedback(ServerLevel level, Vec3 center, ChordDescriptor chord) {
        switch (chord.archetype()) {
            case OMNI_FINALE -> {
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 1.0F, 0.75F);
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.5F);
                level.sendParticles(ParticleTypes.FLASH, center.x, center.y + 1.0, center.z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y + 0.5, center.z, 1, 0, 0, 0, 0);
            }
            case TWILIGHT_ECLIPSE -> {
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 0.9F);
                level.sendParticles(ParticleTypes.GLOW, center.x, center.y + 1.0, center.z, 28, 1.2, 0.6, 1.2, 0.04);
                level.sendParticles(ParticleTypes.SCULK_SOUL, center.x, center.y + 1.0, center.z, 28, 1.2, 0.6, 1.2, 0.04);
            }
            case TRIAD_SYMPHONY -> {
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1.0F, 1.05F);
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1.3F);
            }
            case DUAL_DUET -> {
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.1F, 1.25F);
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.85F, 1.35F);
            }
            case MONOCHROME_ARIA -> level.playSound(null, center.x, center.y, center.z,
                    SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.85F, 1.35F);
        }

        List<Element> elements = chord.distinctElements();
        int n = elements.size();
        for (int i = 0; i < n; i++) {
            Element element = elements.get(i);
            double angle = (Math.PI * 2.0 / n) * i;
            for (int h = 0; h <= 6; h++) {
                double r = 0.45 + h * 0.22;
                double px = center.x + Math.cos(angle + h * 0.55) * r;
                double pz = center.z + Math.sin(angle + h * 0.55) * r;
                level.sendParticles(element.particle(),
                        px, center.y + 0.25 + h * 0.4, pz,
                        chord.stage() >= 3 ? 6 : 4, 0.08, 0.08, 0.08, 0.02);
            }
        }
    }

    private static List<LivingEntity> findEnemies(ServerLevel level, Vec3 center, float radius) {
        AABB box = new AABB(center, center).inflate(radius);
        return level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player));
    }

    private static float applyLightScaling(Player caster, LivingEntity target, float raw) {
        float mult = LightDamageCurve.getDealtMultiplier(
                EquipmentLightEvaluator.getPlayerAttackLightLevel(caster),
                WorldLightField.getMonsterLightLevel(target));
        float scaled = raw * mult;
        return Float.isFinite(scaled) ? Math.max(1.0f, scaled) : Math.max(1.0f, raw);
    }

    private static DamageSource elementSource(Player caster, LivingEntity target, @Nullable Element element) {
        return element != null ? TcdexDamageSources.derivedElement(caster, element) : target.damageSources().magic();
    }

    private static float getFusionMultiplier(Player player) {
        float multiplier = 1.0f;
        if (ElementEnergyService.getEnergy(player) >= ElementEnergyService.MAX_ENERGY) {
            multiplier += 0.25f;
        }
        if (TranscendenceService.isReady(player)
                || TranscendenceService.isActive(player, player.level().getGameTime())) {
            multiplier += 0.25f;
        }
        return multiplier;
    }

    @FunctionalInterface
    private interface HeldFloatFold {
        float apply(ToolBridge bridge, ItemStack stack, float value);
    }

    private static float foldHeldFloat(Player player, float initial, HeldFloatFold fold) {
        if (!ToolBridge.isActive()) {
            return initial;
        }
        ToolBridge bridge = ToolBridge.get();
        float cur = initial;
        for (ItemStack tool : bridge.heldUsableTools(player)) {
            cur = fold.apply(bridge, tool, cur);
        }
        return cur;
    }
}
