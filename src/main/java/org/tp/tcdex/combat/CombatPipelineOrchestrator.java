package org.tp.tcdex.combat;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.reaction.ElementReaction;
import org.tp.tcdex.api.spi.ExternalAttackResolver;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.core.debug.TcdexDebug;
import org.tp.tcdex.core.effect.AmplifiedEffect;
import org.tp.tcdex.core.effect.DevourEffect;
import org.tp.tcdex.core.effect.WarBannerEffect;
import org.tp.tcdex.core.registry.TcdexEffects;
import org.tp.tcdex.domain.artifact.ArtifactBonusService;
import org.tp.tcdex.domain.chain.ChainAreaService;
import org.tp.tcdex.domain.chain.ChainFinaleBuffService;
import org.tp.tcdex.domain.chain.ChainJsonLoader;
import org.tp.tcdex.domain.chain.ChainService;
import org.tp.tcdex.domain.chain.CoopChainEngine;
import org.tp.tcdex.domain.chain.ElementalEchoService;
import org.tp.tcdex.domain.chain.SignatureChordRegistry;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.domain.difficulty.AdaptationService;
import org.tp.tcdex.domain.difficulty.EliteAffixService;
import org.tp.tcdex.domain.difficulty.ImbalanceService;
import org.tp.tcdex.domain.element.CustomElementJsonLoader;
import org.tp.tcdex.domain.element.ElementEnvironmentRegistry;
import org.tp.tcdex.domain.element.ElementKeywordRegistry;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.domain.element.WeaponElementResolver;
import org.tp.tcdex.domain.light.LightDamageCurve;
import org.tp.tcdex.domain.light.LightInfusionService;
import org.tp.tcdex.domain.light.WorldLightField;
import org.tp.tcdex.domain.progression.AffinityService;
import org.tp.tcdex.domain.progression.ElementEnergyService;
import org.tp.tcdex.domain.progression.ElementMasteryTreeService;
import org.tp.tcdex.domain.progression.MasteryJsonLoader;
import org.tp.tcdex.domain.progression.PartyElementResonance;
import org.tp.tcdex.domain.progression.PersonalAffinityResonance;
import org.tp.tcdex.domain.progression.ResourceOrbService;
import org.tp.tcdex.domain.progression.ScalarMasteryService;
import org.tp.tcdex.domain.progression.TranscendenceService;
import org.tp.tcdex.domain.reaction.GenshinAmplify;
import org.tp.tcdex.domain.reaction.ReactionEngine;
import org.tp.tcdex.domain.reaction.ReactionPlayerBridge;
import org.tp.tcdex.domain.shield.MonsterShieldService;
import org.tp.tcdex.domain.shield.PlayerOvershieldService;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.network.packet.MonsterAuraSyncPacket;
import org.tp.tcdex.network.packet.MonsterCombatSyncPacket;
import org.tp.tcdex.network.packet.MonsterShieldSyncPacket;
import org.tp.tcdex.network.packet.PlayerStateSyncPacket;
import org.tp.tcdex.state.entity.ElementStatus;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import org.tp.tcdex.state.world.LevelCombatCapability;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Map;

/**
 * 全模组唯一确定性的核心战斗管线编排器。
 *
 * <p>消除了旧版分散在 17 个 {@code @EventBusSubscriber} 中的隐式优先级耦合与执行顺序竞态：
 * 全工程仅有本类订阅 {@link LivingHurtEvent}、{@link LivingDamageEvent} 与 {@link LivingDeathEvent}，
 * 所有结算阶段在单一确定性调用链内自顶向下依次执行。</p>
 */
public final class CombatPipelineOrchestrator {

    private static final Logger LOGGER = LoggerFactory.getLogger(CombatPipelineOrchestrator.class);
    private static final float MONSTER_STACK_SCALE = 0.5f;
    private static final int PLAYER_SYNC_INTERVAL = 10;
    private static final String MODIFIER_WAR_BANNER = "war_banner";

    private CombatPipelineOrchestrator() {
    }

    public static void init(IEventBus forgeBus) {
        EntityTickCoordinator.init();
        bindCrossDomainBridges();

        Tcdex.addCommonSetupHook(() -> {
            CustomElementJsonLoader.loadAll();
            ChainJsonLoader.loadAll();
            MasteryJsonLoader.loadAll();
        });

        forgeBus.addListener(CombatPipelineOrchestrator::onEntityJoinLevel);
        forgeBus.addListener(CombatPipelineOrchestrator::onStartTracking);
        forgeBus.addListener(CombatPipelineOrchestrator::onLivingHurt);
        forgeBus.addListener(CombatPipelineOrchestrator::onLivingDamage);
        forgeBus.addListener(CombatPipelineOrchestrator::onLivingDeath);
        forgeBus.addListener(CombatPipelineOrchestrator::onPlayerTick);
        forgeBus.addListener(CombatPipelineOrchestrator::onLevelTick);
        forgeBus.addListener(CombatPipelineOrchestrator::onItemPickup);
        forgeBus.addListener(CombatPipelineOrchestrator::onRightClickItem);
    }

    private static void bindCrossDomainBridges() {
        ReactionPlayerBridge.bind(new ReactionPlayerBridge() {
            @Override
            public float scalarMasteryDamageMult(Player player) {
                return ScalarMasteryService.getReactionDamageMultiplier(player);
            }

            @Override
            public float scalarMasteryDurationMult(Player player) {
                return ScalarMasteryService.getDurationMultiplier(player);
            }

            @Override
            public float scalarMasteryRadiusBonus(Player player) {
                return ScalarMasteryService.getRadiusBonus(player);
            }

            @Override
            public float scalarMasteryCooldownMult(Player player) {
                return ScalarMasteryService.getCooldownMultiplier(player)
                        * ChainFinaleBuffService.getReactionCooldownMultiplier(player);
            }

            @Override
            public float scalarMasteryAuraCostMult(Player player) {
                return ScalarMasteryService.getAuraCostMultiplier(player);
            }

            @Override
            public float affinityReactionDamageMult(Player player, Element aura, Element trigger) {
                return AffinityService.getReactionDamageMultiplier(player, aura, trigger);
            }

            @Override
            public float resonanceReactionDamageMult(Player player) {
                return PersonalAffinityResonance.getReactionDamageMultiplier(player);
            }

            @Override
            public float resonanceStatusDurationMult(Player player) {
                return PersonalAffinityResonance.getStatusDurationMultiplier(player);
            }

            @Override
            public float treeReactionDamageMult(Player player, Element aura, Element trigger) {
                return ElementMasteryTreeService.getReactionDamageMultiplier(player, aura, trigger);
            }

            @Override
            public float treeStatusDurationMult(Player player, Element element) {
                return ElementMasteryTreeService.getStatusDurationMultiplier(player, element);
            }

            @Override
            public void onReactionCompleted(Player player, LivingEntity target, ElementReaction reaction) {
                ChainService.onReactionCompleted(player, target, reaction.auraElement(), reaction.triggerElement());
                ElementMasteryTreeService.addXp(player, reaction.auraElement(), 4.0f);
                ElementMasteryTreeService.addXp(player, reaction.triggerElement(), 4.0f);
                for (Element catalyst : reaction.catalystElements()) {
                    ElementMasteryTreeService.addXp(player, catalyst, 2.0f);
                }
            }
        });

        MonsterShieldService.bindPlayerBridge(new MonsterShieldService.PlayerBridge() {
            @Override
            public float resonanceShieldEfficiencyMult(Player player) {
                return PersonalAffinityResonance.getShieldEfficiencyMultiplier(player)
                        * ChainFinaleBuffService.getShieldEfficiencyMultiplier(player);
            }

            @Override
            public float treeShieldEfficiencyMult(Player player, Element shieldElement) {
                return ElementMasteryTreeService.getShieldEfficiencyMultiplier(player, shieldElement);
            }

            @Override
            public void onMonsterShieldBroken(Player player, LivingEntity target,
                                              Element shieldElement, @Nullable Element attackElement) {
                ChainService.onMonsterShieldBroken(player, target, shieldElement, attackElement);
                ElementMasteryTreeService.addXp(player, shieldElement, 12.0f);
            }
        });

        ElementEnergyService.bindBurstChainReporter(ChainService::onElementBurst);

        TcdexNetwork.bindServerActions(
                sender -> TranscendenceService.tryActivate(sender, sender.level().getGameTime()),
                sender -> ElementEnergyService.tryActivateBurst(sender, sender.level().getGameTime()),
                ChainService::handleSmartAction
        );
    }

    // ===== 1. 实体入场与追踪初始同步 =====

    private static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        WorldLightField.ensureMonsterSpawnLight(event.getLevel(), living);
        MonsterShieldService.assignOnSpawn(living);
        EliteAffixService.ensureRolledOnSpawn(living);
    }

    private static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer viewer)
                || !(event.getTarget() instanceof LivingEntity target)
                || target.level().isClientSide) {
            return;
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(target);
        if (comp.shieldElement() != null && comp.shieldAmount() > 0.0f) {
            TcdexNetwork.sendToPlayer(viewer, new MonsterShieldSyncPacket(
                    target.getId(), comp.shieldElement().id(), comp.shieldAmount()));
        }
        for (Map.Entry<Element, ElementStatus> entry : comp.statesView().entrySet()) {
            if (entry.getValue().aura() > 0.0f) {
                TcdexNetwork.sendToPlayer(viewer, new MonsterAuraSyncPacket(
                        target.getId(), entry.getKey().id(), entry.getValue().aura()));
            }
        }
        if (comp.imbalance() > 0.0f || comp.breakTicks() > 0 || !comp.adaptationsView().isEmpty()) {
            Element breakSrc = comp.breakSource();
            TcdexNetwork.sendToPlayer(viewer, new MonsterCombatSyncPacket(
                    target.getId(), comp.imbalance(), comp.breakTicks(),
                    breakSrc != null ? breakSrc.id() : "", comp.adaptationsView()));
        }
    }

    // ===== 2. 唯一受击编排管线（LivingHurtEvent） =====

    private static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        Level level = target.level();
        if (level.isClientSide || event.isCanceled()) {
            return;
        }

        DamageSource source = event.getSource();
        LivingEntity causingLiving = source.getEntity() instanceof LivingEntity l ? l : null;

        // A. 内部派生伤害（反应、关键词爆炸、连携引爆、残响、灼烧/月蚀 DoT）：严禁再触发反应/关键词/护盾重置
        if (TcdexDamageSources.isDerivedDamage(source)) {
            if (!(causingLiving instanceof Player)) {
                event.setAmount(MonsterShieldService.applyNonPlayerPrismReduction(target, source, event.getAmount()));
            }
            if (causingLiving != null) {
                EliteAffixService.onDealDamage(causingLiving, event.getAmount());
            }
            return;
        }

        long now = level.getGameTime();
        Player directPlayer = resolveDirectOrProjectilePlayer(source);
        Player causingPlayer = directPlayer != null ? directPlayer : (causingLiving instanceof Player p ? p : null);

        ExternalAttackResolver.ResolvedExternalAttack external = null;
        Element nonToolWeaponElement = null;

        if (!TcdexDamageSources.isTcdexDamage(source)) {
            // B. 外部 Mod 法术/龙息元素化接入（铁魔法 / 冰与火 / 附属 Mod）
            external = ExternalAttackResolver.resolveAny(source, target);
            if (external != null) {
                Element extEl = external.element();
                if (causingPlayer != null) {
                    PlayerOvershieldService.markAttack(causingPlayer, now);
                    event.setAmount(TranscendenceService.applyDamageMultiplier(causingPlayer, event.getAmount()));
                    event.setAmount(event.getAmount() * AffinityService.getDamageDealtMultiplier(causingPlayer, extEl));
                    ChainService.report(causingPlayer, extEl, external.actionType(), target);
                }

                boolean monsterToPlayer = target instanceof Player
                        && causingLiving != null && !(causingLiving instanceof Player);
                if (!monsterToPlayer) {
                    ReactionEngine.tryTriggerReaction(target, extEl, causingLiving);
                    float stacks = Math.max(1.0f, extEl.stacksPerHit() * external.stackScale());
                    ElementalEntityAccess.of(target).addElementState(extEl, stacks, extEl.stateDuration());
                    if (target instanceof Player targetPlayer) {
                        ElementEnergyService.onPlayerDamagedByElement(targetPlayer, extEl);
                        event.setAmount(event.getAmount() * AffinityService.getDamageTakenMultiplier(targetPlayer, extEl));
                    }
                }

                if (external.damagesShield() && !(target instanceof Player)) {
                    float remaining = MonsterShieldService.damageExternalShield(
                            target, extEl, event.getAmount(), causingPlayer, null);
                    if (remaining <= 0.0f) {
                        event.setCanceled(true);
                        return;
                    }
                    event.setAmount(remaining);
                }
            } else if (!(target instanceof Player) && directPlayer != null) {
                // C. 玩家常规近战/弹射物攻击非玩家目标（超越倍率 → 武器元素 → 怪物护盾 → 抗性/增幅 → 工具伤害类型重派发）
                PlayerOvershieldService.markAttack(directPlayer, now);
                event.setAmount(TranscendenceService.applyDamageMultiplier(directPlayer, event.getAmount()));

                WeaponElementResolver.ResolvedAttack attack = WeaponElementResolver.resolveForAttack(directPlayer);
                Element element = attack.element();
                ItemStack tool = attack.tool();

                if (element != null) {
                    event.setAmount(event.getAmount() * AffinityService.getDamageDealtMultiplier(directPlayer, element));
                    ElementActionType actionType = SignatureChordRegistry.resolveElementAction(
                            directPlayer, tool != null ? tool : directPlayer.getMainHandItem(), target, element);
                    ChainService.report(directPlayer, element,
                            actionType != null ? actionType : ElementActionType.MELEE, target);
                    if (tool != null && ToolBridge.isActive()) {
                        ToolBridge.get().addCatalystProgress(tool, 1);
                    }
                    ElementalEchoService.detonateNear(level, target.blockPosition(), directPlayer);
                    ElementalEchoService.addEcho(level, target.blockPosition(), element, ElementalEchoService.DEFAULT_DURATION);
                }

                MonsterShieldService.Result shield = MonsterShieldService.resolveAttack(
                        target, element, event.getAmount(), directPlayer, tool);
                if (shield.hadShield()) {
                    event.setCanceled(true);
                    if (shield.broken()) {
                        target.invulnerableTime = 0;
                        target.hurt(attackSource(directPlayer, element), shield.overflow());
                    }
                    debugShield(directPlayer, target, element, shield);
                    return;
                }

                float original = event.getAmount();
                float amount = original;
                float resistance = 1.0f;
                if (element != null) {
                    resistance = ElementResistanceService.getResistance(target, element);
                    amount *= resistance;
                    if (tool != null && ToolBridge.isActive()) {
                        amount = ToolBridge.get().modifyElementalDamage(tool, element, amount);
                    }
                    amount *= 1.0f + ArtifactBonusService.getTotalElementDamageBonus(directPlayer);
                    amount *= GenshinAmplify.tryAmplify(target, element, directPlayer);
                    if (attack.fiveForces() && tool != null && ToolBridge.isActive()) {
                        ToolBridge.get().applyFiveForcesHitState(tool, directPlayer, target, element);
                    }
                } else if (tool != null && ToolBridge.isActive()) {
                    amount = ToolBridge.get().modifyKineticDamage(tool, target, amount);
                }

                debugDamage(directPlayer, target, element, resistance, original, amount);

                if (tool != null) {
                    event.setCanceled(true);
                    target.invulnerableTime = 0;
                    target.hurt(attackSource(directPlayer, element), amount);
                    return;
                }
                event.setAmount(amount);
                nonToolWeaponElement = element;
            }
        }

        // D. 元素反应触发（处理 TCDEX 元素伤害源及非匠魂 ElementalWeaponItem）
        Element attackElement = TcdexDamageSources.getElement(source);
        if (attackElement == null) {
            attackElement = nonToolWeaponElement;
        }
        if (external == null && attackElement != null && ReactionEngine.isEnabled()) {
            ReactionEngine.tryTriggerReaction(target, attackElement, causingLiving);
        }

        // E. 怪物对玩家的元素攻击结算
        if (target instanceof Player targetPlayer && causingLiving != null && !(causingLiving instanceof Player)) {
            handleMonsterElementalAttack(level, causingLiving, targetPlayer, external, event);
        }

        Element keywordAttackEl = attackElement != null
                ? attackElement
                : (external != null ? external.element() : null);

        // F. 战争旗帜盟友光环与连携终章余韵增伤（对非玩家目标最终乘算一次）
        if (!(target instanceof Player)) {
            if (directPlayer != null) {
                int bannerStacks = getNearbyWarBannerStacks(directPlayer, now);
                if (bannerStacks > 0) {
                    event.setAmount(event.getAmount() * (1.0f + bannerStacks * WarBannerEffect.DAMAGE_PER_STACK));
                }
            }
            if (causingPlayer != null) {
                event.setAmount(event.getAmount()
                        * ChainFinaleBuffService.getDamageDealtMultiplier(causingPlayer, keywordAttackEl));
            }
        }

        // G. Boss 棱镜护盾对非玩家伤害的减免
        if (causingPlayer == null) {
            event.setAmount(MonsterShieldService.applyNonPlayerPrismReduction(target, source, event.getAmount()));
        }

        // H. 命运2 关键词（Sever / Shatter / Weaken / Volatile / Jolt / Refract）与月蚀光能净化
        event.setAmount(ElementKeywordRegistry.processHurt(target, causingLiving, keywordAttackEl, event.getAmount()));

        // I. 玩家脱战回复护盾吸收与破碎词条 Hook
        if (causingPlayer != null && causingPlayer != target) {
            PlayerOvershieldService.markAttack(causingPlayer, now);
        }
        if (target instanceof Player targetPlayer) {
            float remaining = PlayerOvershieldService.handlePlayerHurt(targetPlayer, source, event.getAmount(), now);
            if (remaining <= 0.0f) {
                event.setCanceled(true);
                return;
            }
            event.setAmount(remaining);
        }

        // J. 精英词缀吸血（LIFESTEAL）
        if (causingLiving != null) {
            EliteAffixService.onDealDamage(causingLiving, event.getAmount());
        }

        // K. 玩家有效命中积累元素能量、超越双槽与终章尾音协奏追击（re-hurt 后仅在最终未取消的命中执行一次）
        if (causingPlayer != null && causingPlayer != target) {
            Element gainEl = keywordAttackEl != null
                    ? keywordAttackEl
                    : WeaponElementResolver.peekHeldElement(causingPlayer, null);
            TranscendenceService.onPlayerAttackHit(causingPlayer, gainEl);
            ElementEnergyService.onPlayerAttack(causingPlayer, gainEl);
            ChainFinaleBuffService.tryTriggerEchoPursuit(causingPlayer, target, event.getAmount());
        }
    }

    private static void handleMonsterElementalAttack(Level level, LivingEntity attacker, Player targetPlayer,
                                                     @Nullable ExternalAttackResolver.ResolvedExternalAttack external,
                                                     LivingHurtEvent event) {
        Element element = null;
        float stackScale = MONSTER_STACK_SCALE;

        ConfigSnapshot.ElementSettings cfg = ConfigSnapshot.get().elements();
        if (cfg.monsterAttacksEnabled() && !MonsterShieldService.isBlacklisted(attacker)) {
            Element monsterEl = ElementalEntityAccess.of(attacker).attackElement();
            if (monsterEl != null && (cfg.monsterAttackChance() >= 1.0f
                    || level.random.nextFloat() < cfg.monsterAttackChance())) {
                element = monsterEl;
            }
        }
        if (element == null && external != null) {
            element = external.element();
            stackScale = external.stackScale();
        }
        if (element == null) {
            return;
        }

        ReactionEngine.tryTriggerReaction(targetPlayer, element, attacker);
        float stacks = Math.max(1.0f, element.stacksPerHit() * stackScale);
        ElementalEntityAccess.of(targetPlayer).addElementState(element, stacks, element.stateDuration());
        ElementEnergyService.onPlayerDamagedByElement(targetPlayer, element);
        event.setAmount(event.getAmount() * AffinityService.getDamageTakenMultiplier(targetPlayer, element));

        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(element.particle(),
                    targetPlayer.getX(), targetPlayer.getY() + 1.0, targetPlayer.getZ(),
                    12, 0.3, 0.3, 0.3, 0.1);
        }
        if (TcdexDebug.isElementalEnabled()) {
            String msg = String.format(Locale.ROOT,
                    "[元素调试] 元素怪物 %s 命中 %s, 施加 %s 状态 (%.0f 层)",
                    attacker.getDisplayName().getString(), targetPlayer.getDisplayName().getString(),
                    element.id(), stacks);
            LOGGER.info(msg);
            targetPlayer.sendSystemMessage(Component.literal(msg));
        }
    }

    // ===== 3. 唯一护甲后伤害结算管线（LivingDamageEvent） =====

    private static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.isCanceled()) {
            return;
        }
        DamageSource source = event.getSource();

        // 1. 一手元素受击推进怪物元素适应
        AdaptationService.onLivingDamage(target, source);

        // 2. 破绽窗口增伤（通用 ×1.5 / 冰影脆裂 ×2.0）或失衡累积
        event.setAmount(ImbalanceService.applyAndAccumulate(target, source, event.getAmount()));

        // 3. 玩家与怪物光等差伤害曲线修正
        if (source.getEntity() instanceof LivingEntity attacker) {
            event.setAmount(LightDamageCurve.applyCombatScaling(attacker, target, event.getAmount()));
        }
    }

    // ===== 4. 唯一击杀与死亡编排管线（LivingDeathEvent） =====

    private static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        Level level = victim.level();
        if (level.isClientSide) {
            return;
        }
        DamageSource source = event.getSource();
        Player killer = resolveCausingPlayer(source);

        // A. 击杀者结算（严格先于受害者元素状态清理，根绝原 LOWEST 优先级竞态）
        if (killer != null && killer != victim) {
            MobEffectInstance devour = killer.getEffect(TcdexEffects.DEVOUR.get());
            if (devour != null) {
                killer.setHealth(killer.getMaxHealth());
                killer.addEffect(new MobEffectInstance(TcdexEffects.DEVOUR.get(),
                        DevourEffect.DURATION, devour.getAmplifier(), false, true));
            }

            if (ElementalEntityAccess.of(victim).getStacks(Elements.ARC) > 0.0f) {
                killer.addEffect(new MobEffectInstance(TcdexEffects.AMPLIFIED.get(),
                        AmplifiedEffect.DURATION, 0, false, true));
            }

            if (hasWarBannerModifier(killer)) {
                MobEffectInstance current = killer.getEffect(TcdexEffects.WAR_BANNER.get());
                int amp = current != null
                        ? Math.min(WarBannerEffect.MAX_AMPLIFIER, current.getAmplifier() + 1)
                        : 0;
                killer.addEffect(new MobEffectInstance(TcdexEffects.WAR_BANNER.get(),
                        WarBannerEffect.DURATION, amp, false, true));
            }

            if (!TcdexDamageSources.isDerivedDamage(source)) {
                Element killEl = TcdexDamageSources.getElement(source);
                if (killEl == null) {
                    killEl = WeaponElementResolver.peekHeldElement(killer, null);
                }
                TranscendenceService.onPlayerKill(killer, killEl);
                ElementEnergyService.onPlayerKill(killer, killEl);
            }
        }

        if (source.getEntity() instanceof LivingEntity livingAttacker && ToolBridge.isActive()) {
            ToolBridge.get().onLivingDeath(event, livingAttacker, victim);
        }

        // B. 持有增幅（Amplified）的玩家死亡时释放电弧爆发
        if (victim instanceof Player deadPlayer && deadPlayer.hasEffect(TcdexEffects.AMPLIFIED.get())) {
            for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class,
                    deadPlayer.getBoundingBox().inflate(AmplifiedEffect.BURST_RADIUS),
                    e -> e != deadPlayer && e.isAlive() && !(e instanceof Player))) {
                DamageHelper.derivedElementDamage(nearby, deadPlayer, Elements.ARC, AmplifiedEffect.BURST_DAMAGE);
                ElementalEntityAccess.of(nearby).addElementState(Elements.ARC, 1.0f, 100);
            }
            level.playSound(null, deadPlayer.getX(), deadPlayer.getY(), deadPlayer.getZ(),
                    SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.AMBIENT, 0.6F, 1.6F);
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        deadPlayer.getX(), deadPlayer.getY() + 1.0, deadPlayer.getZ(),
                        30, 0.6, 0.6, 0.6, 0.1);
            }
        }

        // C. 精英怪死亡效果（OVERLOAD 自爆）与能量球/光能微粒掉落
        EliteAffixService.onDeath(victim);
        ResourceOrbService.dropMonsterOrbs(victim);

        // D. 最后清空死亡实体的元素状态
        ElementalEntityAccess.of(victim).mutableStates().clear();
    }

    // ===== 5. 玩家与世界每 Tick 协调及交互事件 =====

    private static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) {
            return;
        }
        Player player = event.player;
        long now = player.level().getGameTime();

        PlayerOvershieldService.tickRegen(player, now);
        ChainService.tickPlayer(player);
        PartyElementResonance.tickPlayer(player);
        tickWarBannerHeal(player, now);

        if (now % PLAYER_SYNC_INTERVAL == 0 && player instanceof ServerPlayer serverPlayer) {
            PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(serverPlayer);
            if (profile != null && (profile.consumeHudDirty() || hasActiveHudStates(serverPlayer, profile, now))) {
                sendPlayerStateSync(serverPlayer, profile, now);
            }
        }
    }

    private static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || event.level.isClientSide
                || !(event.level instanceof ServerLevel serverLevel)) {
            return;
        }
        LevelCombatCapability.get(serverLevel).ifPresent(world -> {
            CoopChainEngine.tickSessions(serverLevel, world);
            ChainAreaService.tickAreas(serverLevel, world);
            ElementalEchoService.tickEchoes(serverLevel, world);
            ElementEnvironmentRegistry.tickTraces(serverLevel, world);
        });
    }

    private static void onItemPickup(EntityItemPickupEvent event) {
        if (ResourceOrbService.tryConsumePickup(event.getEntity(), event.getItem())) {
            event.setCanceled(true);
        }
    }

    private static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (LightInfusionService.tryInfuseWithEssence(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    // ===== 内部辅助 =====

    private static void tickWarBannerHeal(Player holder, long now) {
        if (now % 20 != 0) {
            return;
        }
        MobEffectInstance banner = holder.getEffect(TcdexEffects.WAR_BANNER.get());
        if (banner == null) {
            return;
        }
        float heal = WarBannerEffect.HEAL_PER_STACK * (banner.getAmplifier() + 1);
        for (Player ally : holder.level().getEntitiesOfClass(
                Player.class, holder.getBoundingBox().inflate(WarBannerEffect.RADIUS))) {
            ally.heal(heal);
        }
    }

    private static int getNearbyWarBannerStacks(Player center, long now) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(center);
        if (profile != null && profile.warBannerCacheTick() == now) {
            return profile.warBannerStacks();
        }
        int best = 0;
        for (Player p : center.level().getEntitiesOfClass(
                Player.class, center.getBoundingBox().inflate(WarBannerEffect.RADIUS))) {
            MobEffectInstance banner = p.getEffect(TcdexEffects.WAR_BANNER.get());
            if (banner != null) {
                best = Math.max(best, banner.getAmplifier() + 1);
            }
        }
        if (profile != null) {
            profile.setWarBannerCache(now, best);
        }
        return best;
    }

    private static boolean hasWarBannerModifier(Player player) {
        if (!ToolBridge.isActive()) {
            return false;
        }
        ToolBridge bridge = ToolBridge.get();
        for (ItemStack tool : bridge.heldUsableTools(player)) {
            if (bridge.hasModifier(tool, MODIFIER_WAR_BANNER)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasActiveHudStates(Player player, PlayerCombatProfile profile, long now) {
        if (profile.overshield() < PlayerOvershieldService.getMaxShield(player)) {
            return true;
        }
        if (profile.eagerBuffUntil() > now || profile.eagerCooldownUntil() > now) {
            return true;
        }
        if (player.hasEffect(TcdexEffects.DEVOUR.get())) {
            return true;
        }
        if (!ElementalEntityAccess.of(player).statesView().isEmpty()) {
            return true;
        }
        if (profile.transLight() > 0.0f || profile.transDark() > 0.0f || profile.isTranscendenceActive(now)) {
            return true;
        }
        if (profile.elementEnergy() > 0.0f || ConfigSnapshot.get().hud().elementEnergyHud()) {
            return true;
        }
        ItemStack mainHand = player.getMainHandItem();
        if (ToolBridge.isActive() && ToolBridge.get().isModifiableTool(mainHand)) {
            ToolBridge bridge = ToolBridge.get();
            if (bridge.getApModeCode(mainHand) != 0
                    || bridge.getApSinTicks(mainHand) > 0
                    || bridge.getApCombo(mainHand) > 0) {
                return true;
            }
        }
        return false;
    }

    private static void sendPlayerStateSync(ServerPlayer player, PlayerCombatProfile profile, long now) {
        int eagerBuff = profile.eagerBuffUntil() > now ? (int) (profile.eagerBuffUntil() - now) : 0;
        int eagerCd = profile.eagerCooldownUntil() > now ? (int) (profile.eagerCooldownUntil() - now) : 0;

        byte apMode = 0;
        float apForbidden = 0.0f;
        int apSin = 0;
        int apCombo = 0;
        ItemStack mainHand = player.getMainHandItem();
        if (ToolBridge.isActive() && ToolBridge.get().isModifiableTool(mainHand)) {
            ToolBridge bridge = ToolBridge.get();
            apMode = bridge.getApModeCode(mainHand);
            apForbidden = bridge.getApForbidden(mainHand);
            apSin = bridge.getApSinTicks(mainHand);
            apCombo = bridge.getApCombo(mainHand);
        }

        MobEffectInstance devour = player.getEffect(TcdexEffects.DEVOUR.get());
        int devourTicks = devour != null ? devour.getDuration() : 0;

        Element burstEl = ElementEnergyService.getCurrentElement(player);
        String burstElementId = burstEl != null ? burstEl.id() : "";

        TcdexNetwork.sendToPlayer(player, new PlayerStateSyncPacket(
                profile.overshield(),
                PlayerOvershieldService.getMaxShield(player),
                eagerBuff, eagerCd,
                apMode, apForbidden, apSin, apCombo,
                devourTicks,
                profile.transLight(),
                profile.transDark(),
                profile.transcendenceRemainingTicks(now),
                profile.elementEnergy(),
                ElementEnergyService.MAX_ENERGY,
                ElementEnergyService.getRechargeEfficiency(player),
                burstElementId,
                ElementalEntityAccess.of(player).statesView(),
                PersonalAffinityResonance.getActiveNames(player)
        ));
    }

    @Nullable
    private static Player resolveDirectOrProjectilePlayer(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof Player p) {
            return p;
        }
        if (direct instanceof Projectile projectile && projectile.getOwner() instanceof Player p) {
            return p;
        }
        return null;
    }

    @Nullable
    private static Player resolveCausingPlayer(DamageSource source) {
        Player direct = resolveDirectOrProjectilePlayer(source);
        if (direct != null) {
            return direct;
        }
        return source.getEntity() instanceof Player p ? p : null;
    }

    private static DamageSource attackSource(Player player, @Nullable Element element) {
        return element != null
                ? TcdexDamageSources.element(player, element)
                : TcdexDamageSources.kinetic(player);
    }

    private static void debugShield(Player player, LivingEntity target, @Nullable Element element,
                                    MonsterShieldService.Result result) {
        if (!TcdexDebug.isElementalEnabled()) {
            return;
        }
        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                "[元素调试] 护盾结算 | 目标: %s | 攻击元素: %s | %s | 溢出伤血: %.2f",
                target.getDisplayName().getString(),
                element != null ? element.id() : "kinetic",
                result.broken() ? "破盾!" : "未破盾",
                result.overflow())));
    }

    private static void debugDamage(Player player, LivingEntity target, @Nullable Element element,
                                    float resistance, float original, float actual) {
        if (!TcdexDebug.isElementalEnabled()) {
            return;
        }
        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                "[元素调试] %s 攻击 %s | 类型: %s | 抗性: %.2f | 伤害: %.2f → %.2f",
                player.getDisplayName().getString(), target.getDisplayName().getString(),
                element != null ? element.id() : "kinetic", resistance, original, actual)));
    }
}
