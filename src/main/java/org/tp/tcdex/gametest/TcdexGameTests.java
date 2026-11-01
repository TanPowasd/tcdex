package org.tp.tcdex.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.tp.tcdex.api.chain.ChainModePreference;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.chain.NoteSource;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.chain.ChainFinaleBuffService;
import org.tp.tcdex.domain.chain.ChainService;
import org.tp.tcdex.domain.chain.ChordAnalyzer;
import org.tp.tcdex.domain.light.LightDamageCurve;
import org.tp.tcdex.domain.progression.ElementEnergyService;
import org.tp.tcdex.domain.progression.ElementMasteryTreeService;
import org.tp.tcdex.domain.reaction.ReactionEngine;
import org.tp.tcdex.domain.shield.MonsterShieldService;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import org.tp.tcdex.state.world.CoopEnsembleSession;
import org.tp.tcdex.state.world.LevelCombatCapability;
import org.tp.tcdex.state.world.LevelCombatWorld;

import java.util.List;
import java.util.UUID;

/**
 * TCDEX v2/v3 核心机制服务端自动化 GameTest 套件。
 *
 * <p>覆盖：二元正逆元素反应、三元月系催化与无催化剂回落、怪物元素护盾克制与棱镜盾脱战再生/永久击碎、
 * 光等差伤害修正曲线、五大和弦乐理判定、单人独奏套（起手/切武变奏/反应吸音/破盾剥离/处决回流）、
 * 多人战团合奏套（异名接力/远程支援防抢爆/全队共享余韵结算），以及 {@link PlayerCombatProfile} NBT 持久化与克隆迁移。</p>
 */
@GameTestHolder(TcdexConstants.MODID)
@PrefixGameTestTemplate(false)
public final class TcdexGameTests {

    private static final BlockPos TEST_POS = new BlockPos(2, 1, 2);

    private TcdexGameTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        event.register(TcdexGameTests.class);
    }

    @GameTest(template = "empty")
    public static void binaryAndReverseReactions(GameTestHelper helper) {
        Zombie targetA = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        EntityElementalComponent compA = ElementalEntityAccess.of(targetA);
        compA.clearAllElementStates();
        compA.setShield(null, 0.0f);
        float initialHpA = targetA.getHealth();

        // 正向：烈日附着 + 水触发 -> 蒸发伤害反应
        compA.addAura(Elements.SOLAR, 2.0f, 100);
        ReactionEngine.tryTriggerReaction(targetA, Elements.TIDE, null);
        assertApprox(helper, compA.getAura(Elements.SOLAR), 1.0f, 0.01f, "正向蒸发应扣除 1.0 点烈日附着");
        assertTrue(helper, targetA.getHealth() < initialHpA, "正向蒸发应对目标造成反应伤害");

        // 反向（自动生成反向反应）：水附着 + 烈日触发 -> 同样正常结算
        Zombie targetB = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        EntityElementalComponent compB = ElementalEntityAccess.of(targetB);
        compB.clearAllElementStates();
        compB.setShield(null, 0.0f);
        float initialHpB = targetB.getHealth();

        compB.addAura(Elements.TIDE, 2.0f, 100);
        ReactionEngine.tryTriggerReaction(targetB, Elements.SOLAR, null);
        assertApprox(helper, compB.getAura(Elements.TIDE), 1.0f, 0.01f, "反向蒸发应扣除 1.0 点水附着");
        assertTrue(helper, targetB.getHealth() < initialHpB, "反向蒸发应对目标造成反应伤害");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void ternaryMoonCatalystAndFallback(GameTestHelper helper) {
        // 1. 具备催化剂（水）：月 + 电能 + 水 -> 优先触发三元月感电，同时扣除月附着与水催化剂
        Zombie ternaryTarget = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        EntityElementalComponent compTernary = ElementalEntityAccess.of(ternaryTarget);
        compTernary.clearAllElementStates();
        compTernary.setShield(null, 0.0f);

        compTernary.addAura(Elements.MOON, 2.0f, 100);
        compTernary.addAura(Elements.TIDE, 2.0f, 100);
        ReactionEngine.tryTriggerReaction(ternaryTarget, Elements.ARC, null);
        assertApprox(helper, compTernary.getAura(Elements.MOON), 1.0f, 0.01f, "三元月感电应扣除月附着");
        assertApprox(helper, compTernary.getAura(Elements.TIDE), 1.5f, 0.01f, "三元月感电应原子扣除 0.5 点水催化剂");

        // 2. 缺少水催化剂：月 + 电能 -> 自动回落至二元反应（绝不死锁吞附着）
        Zombie fallbackTarget = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        EntityElementalComponent compFallback = ElementalEntityAccess.of(fallbackTarget);
        compFallback.clearAllElementStates();
        compFallback.setShield(null, 0.0f);
        float hpBefore = fallbackTarget.getHealth();

        compFallback.addAura(Elements.MOON, 2.0f, 100);
        ReactionEngine.tryTriggerReaction(fallbackTarget, Elements.ARC, null);
        assertApprox(helper, compFallback.getAura(Elements.MOON), 1.0f, 0.01f, "缺少催化剂时应回落至月+电二元反应并消耗附着");
        assertTrue(helper, fallbackTarget.getHealth() < hpBefore, "二元回落反应应正常造成伤害");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void monsterShieldCounterAndPrismRegen(GameTestHelper helper) {
        // 1. 普通护盾同元素减半（×0.5）与克制三倍（ARC 盾被 VOID 克制 ×3.0）
        Zombie normalMob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        EntityElementalComponent normalComp = ElementalEntityAccess.of(normalMob);
        normalComp.setShieldLayers(0);
        normalComp.setShield(Elements.ARC, 9.0f);

        MonsterShieldService.Result sameHit = MonsterShieldService.resolveAttack(normalMob, Elements.ARC, 4.0f, null, null);
        assertTrue(helper, sameHit.absorbedAll(), "同元素 4*0.5=2 点不应击破 9 点护盾");
        assertApprox(helper, normalComp.shieldAmount(), 7.0f, 0.01f, "同元素命中后剩余护盾应为 7.0");

        MonsterShieldService.Result counterHit = MonsterShieldService.resolveAttack(normalMob, Elements.VOID, 3.0f, null, null);
        assertTrue(helper, counterHit.broken(), "克制元素 3*3.0=9 点应击破剩余 7 点护盾");
        assertTrue(helper, normalComp.shieldElement() == null, "普通护盾击破后应彻底清除");

        // 2. Boss 棱镜护盾：非棱镜攻击打空后保留护盾元素供脱战回复；棱镜攻击永久击碎
        Zombie bossSim = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        EntityElementalComponent prismComp = ElementalEntityAccess.of(bossSim);
        prismComp.setShieldLayers(0);
        prismComp.setShield(Elements.PRISM, 10.0f);

        MonsterShieldService.Result nonPrismBreak = MonsterShieldService.resolveAttack(bossSim, Elements.SOLAR, 20.0f, null, null);
        assertTrue(helper, nonPrismBreak.broken(), "20*0.5=10 点非棱镜元素应打空 10 点棱镜盾");
        assertTrue(helper, Elements.PRISM.equals(prismComp.shieldElement()), "非棱镜攻击打空棱镜盾后必须保留 PRISM 元素供脱战再生");
        assertApprox(helper, prismComp.shieldAmount(), 0.0f, 0.01f, "刚打空时护盾值应为 0");

        long futureTick = bossSim.level().getGameTime() + 400L;
        for (int i = 0; i < 6; i++) {
            MonsterShieldService.tickPrismRegen(bossSim, futureTick + i);
        }
        assertTrue(helper, prismComp.shieldAmount() > 0.0f, "棱镜盾脱战超过延迟周期后应自动回复护盾量");

        MonsterShieldService.Result prismShatter = MonsterShieldService.resolveAttack(bossSim, Elements.PRISM, 20.0f, null, null);
        assertTrue(helper, prismShatter.broken(), "棱镜攻击应击破回复中的棱镜盾");
        assertTrue(helper, prismComp.shieldElement() == null, "棱镜攻击击破棱镜盾后应永久粉碎不再回复");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lightDamageCurveScaling(GameTestHelper helper) {
        assertApprox(helper, LightDamageCurve.getDealtMultiplier(50, 50), 1.0f, 0.001f, "同光等输出倍率应为 1.0");
        assertApprox(helper, LightDamageCurve.getDealtMultiplier(70, 50), 1.20f, 0.001f, "高 20 光等输出倍率应为 1.20");
        assertApprox(helper, LightDamageCurve.getDealtMultiplier(200, 50), 1.20f, 0.001f, "超出上限的高光等输出倍率应封顶 1.20");
        assertApprox(helper, LightDamageCurve.getDealtMultiplier(30, 50), 0.60f, 0.001f, "低 20 光等输出倍率应压制为 0.60");
        assertApprox(helper, LightDamageCurve.getDealtMultiplier(1, 200), 0.02f, 0.001f, "极低光等输出倍率应保底 0.02");

        assertApprox(helper, LightDamageCurve.getTakenMultiplier(50, 50), 1.0f, 0.001f, "同光等承伤倍率应为 1.0");
        assertApprox(helper, LightDamageCurve.getTakenMultiplier(100, 50), 2.0f, 0.001f, "怪物大幅高于玩家护甲光等时承伤封顶 2.0");
        assertApprox(helper, LightDamageCurve.getTakenMultiplier(20, 60), 0.80f, 0.001f, "玩家护甲光等高于怪物时承伤保底 0.80");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void chordAnalyzerArchetypesAndMultipliers(GameTestHelper helper) {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();

        // 1. 同素叠唱 MONOCHROME_ARIA (D = 1)
        ChordDescriptor mono = ChordAnalyzer.analyze(List.of(
                ChainNote.solo(Elements.SOLAR, NoteSource.OPENING, 10L),
                ChainNote.solo(Elements.SOLAR, NoteSource.CONCERTO, 20L),
                ChainNote.solo(Elements.SOLAR, NoteSource.CONCERTO, 30L)
        ), false);
        assertTrue(helper, mono != null && mono.archetype() == ChordArchetype.MONOCHROME_ARIA,
                "同色三连音应判定为 MONOCHROME_ARIA");
        assertTrue(helper, mono.stage() == 3, "3 枚音符档位应为 3");

        // 2. 双色交响回旋 DUAL_DUET (A-B-A-B 交替奖励 ×1.20 + 华彩 ×1.25)
        ChordDescriptor duet = ChordAnalyzer.analyze(List.of(
                new ChainNote(Elements.SOLAR, NoteSource.OPENING, 10L, u1, "A"),
                new ChainNote(Elements.TIDE, NoteSource.SWAP, 20L, u1, "A"),
                new ChainNote(Elements.SOLAR, NoteSource.SWAP, 30L, u1, "A"),
                new ChainNote(Elements.TIDE, NoteSource.SWAP, 40L, u1, "A")
        ), true);
        assertTrue(helper, duet != null && duet.archetype() == ChordArchetype.DUAL_DUET,
                "烈日+水双色应判定为 DUAL_DUET");
        assertTrue(helper, duet.alternatingDuet(), "A-B-A-B 序列应激活交替回旋奖励");
        assertTrue(helper, duet.cadenzaActive(), "满 4 槽华彩窗口应生效");
        assertTrue(helper, duet.totalMultiplier() > 3.5f, "4 槽回旋+3高光+华彩倍率应显著放大");

        // 3. 光暗混成 TWILIGHT_ECLIPSE (光 + 暗 或 含棱镜)
        ChordDescriptor twilight = ChordAnalyzer.analyze(List.of(
                ChainNote.solo(Elements.ARC, NoteSource.OPENING, 10L),
                ChainNote.solo(Elements.STASIS, NoteSource.SWAP, 20L)
        ), false);
        assertTrue(helper, twilight != null && twilight.archetype() == ChordArchetype.TWILIGHT_ECLIPSE,
                "电能(光)+冰影(暗)应判定为 TWILIGHT_ECLIPSE");

        // 4. 三彩协奏 TRIAD_SYMPHONY (D = 3)
        ChordDescriptor triad = ChordAnalyzer.analyze(List.of(
                ChainNote.solo(Elements.SOLAR, NoteSource.OPENING, 10L),
                ChainNote.solo(Elements.TIDE, NoteSource.SWAP, 20L),
                ChainNote.solo(Elements.ARC, NoteSource.REACTION, 30L)
        ), false);
        assertTrue(helper, triad != null && triad.archetype() == ChordArchetype.TRIAD_SYMPHONY,
                "三异色应判定为 TRIAD_SYMPHONY");

        // 5. 万象终章 OMNI_FINALE (D = 4 + 多人合奏乘区)
        ChordDescriptor omni = ChordAnalyzer.analyze(List.of(
                new ChainNote(Elements.SOLAR, NoteSource.OPENING, 10L, u1, "P1"),
                new ChainNote(Elements.TIDE, NoteSource.COOP_RELAY, 20L, u2, "P2"),
                new ChainNote(Elements.ARC, NoteSource.COOP_RELAY, 30L, u1, "P1"),
                new ChainNote(Elements.STASIS, NoteSource.COOP_SUPPORT, 40L, u2, "P2")
        ), true);
        assertTrue(helper, omni != null && omni.archetype() == ChordArchetype.OMNI_FINALE,
                "四异色应判定为 OMNI_FINALE");
        assertTrue(helper, omni.distinctContributors() == 2 && omni.coopMultiplier() > 1.0f,
                "双人交错接力应享受多人合奏乘区加成");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void soloSymphonyWeavingReleaseAndFinisher(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer soloPlayer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "SoloVirtuoso"));
        soloPlayer.moveTo(helper.absolutePos(TEST_POS), 0.0f, 0.0f);

        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(soloPlayer);
        assertTrue(helper, profile != null, "ServerPlayer 必须挂载 PlayerCombatCapability");
        profile.clearAllChains();
        ChainService.setModePreference(soloPlayer, ChainModePreference.SOLO_ONLY);

        Zombie target = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        ElementalEntityAccess.of(target).setShield(null, 0.0f);
        float hpBefore = target.getHealth();

        // 1. 起手首击直铸第 I 槽 (OPENING)
        ChainService.onElementAction(soloPlayer, Elements.SOLAR, ElementActionType.MELEE, target);
        assertTrue(helper, profile.soloNotes().size() == 1, "单人空谱首击应立即点亮第 I 槽音符");
        assertTrue(helper, profile.soloNotes().get(0).source() == NoteSource.OPENING, "首音来源应为 OPENING");
        assertTrue(helper, profile.isSwapWindowActive(level.getGameTime()), "起手后应打开 3 秒切武变奏窗");

        // 2. 变奏窗内切换异色攻击触发切武变奏冲击 (SWAP)
        ChainService.onElementAction(soloPlayer, Elements.TIDE, ElementActionType.MELEE, target);
        assertTrue(helper, profile.soloNotes().size() == 2, "切武变奏应立即凝结第 II 槽音符");
        assertTrue(helper, profile.soloNotes().get(1).source() == NoteSource.SWAP, "异色切武来源应为高光 SWAP");

        // 3. 元素反应逆向吸音 (REACTION)
        ChainService.onReactionCompleted(soloPlayer, target, Elements.MISTFLOW, Elements.TIDE);
        assertTrue(helper, profile.soloNotes().size() == 3, "触发反应应自动吸纳异色光环入第 III 槽");
        assertTrue(helper, Elements.MISTFLOW.equals(profile.soloNotes().get(2).element()), "反应吸音应优先拾取异色 MISTFLOW");

        // 4. 破盾剥离入第 IV 槽 (SHIELD_BREAK) -> 开启 4/4 华彩窗口
        ChainService.onMonsterShieldBroken(soloPlayer, target, Elements.STASIS, Elements.SOLAR);
        assertTrue(helper, profile.soloNotes().size() == 4, "破盾剥离应补满第 IV 槽音符");
        assertTrue(helper, profile.isSoloCadenzaActive(level.getGameTime()), "凑齐 4/4 槽应开启黄金华彩窗口");

        // 5. 按下智能单键 C 释放万象终章
        profile.setLastChainRequestTick(PlayerCombatProfile.NEVER_TICK);
        boolean released = ChainService.handleSmartAction(soloPlayer, target.getId());
        assertTrue(helper, released, "单人 4/4 谱面按 C 应成功释放万象终章");
        assertTrue(helper, profile.soloNotes().isEmpty(), "奏响和弦后单人谱面应清空");
        assertTrue(helper, profile.finaleArchetype() == ChordArchetype.OMNI_FINALE && profile.finaleTicks() > 0,
                "奏响后应赋予万象终章连携余韵增益");
        assertTrue(helper, ChainFinaleBuffService.getBonusMastery(soloPlayer) >= 80,
                "万象终章余韵应提供至少 +80 元素精通");
        assertTrue(helper, target.getHealth() < hpBefore || !target.isAlive(), "万象终章应对周围敌人造成爆发伤害");

        // 6. 单人破绽命定终结回流闭环：半冷却 + 50% 协奏 + 1 枚破绽回响起手音符
        Zombie brokenMob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        EntityElementalComponent brokenComp = ElementalEntityAccess.of(brokenMob);
        brokenComp.setShield(null, 0.0f);
        brokenComp.addImbalance(120.0f, Elements.VOID, 80);
        assertTrue(helper, brokenComp.isBroken(), "120 点失衡值应使目标进入破绽态");

        profile.setChainCooldown(0);
        profile.setLastChainRequestTick(PlayerCombatProfile.NEVER_TICK);
        ChainService.forcePushNote(soloPlayer, Elements.SOLAR);

        boolean finished = ChainService.handleSmartAction(soloPlayer, brokenMob.getId());
        assertTrue(helper, finished, "瞄准破绽目标按 C 应优先触发命定终结");
        assertTrue(helper, !brokenComp.isBroken(), "命定终结后目标破绽态应重置结算");
        assertTrue(helper, profile.chainCooldown() == 40, "单人命定终结应享受半数冷却（40t）回流");
        assertApprox(helper, profile.soloConcerto(), 50.0f, 0.01f, "单人命定终结应回流 50 点协奏值");
        assertTrue(helper, profile.soloNotes().size() == 1
                        && profile.soloNotes().get(0).source() == NoteSource.FINISHER_ECHO
                        && Elements.VOID.equals(profile.soloNotes().get(0).element()),
                "单人命定终结后应自动留存 1 枚破绽元素回响音符衔接下一乐章");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void coopEnsembleRelaySupportAndSharedFinale(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LevelCombatWorld world = LevelCombatCapability.get(level).orElseThrow();
        world.mutableCoopSessions().clear();

        ServerPlayer playerA = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "LeadGuard"));
        ServerPlayer playerB = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "SupportGuard"));
        playerA.moveTo(helper.absolutePos(TEST_POS), 0.0f, 0.0f);
        playerB.moveTo(helper.absolutePos(TEST_POS.offset(1, 0, 0)), 0.0f, 0.0f);

        PlayerCombatProfile profA = PlayerCombatCapability.getOrNull(playerA);
        PlayerCombatProfile profB = PlayerCombatCapability.getOrNull(playerB);
        assertTrue(helper, profA != null && profB != null, "双人 FakePlayer 均须具备 PlayerCombatProfile");
        profA.clearAllChains();
        profB.clearAllChains();
        profA.setPrimaryAffinity(Elements.SOLAR);
        profB.setPrimaryAffinity(Elements.STASIS);
        ElementEnergyService.setEnergy(playerA, 0.0f);
        ElementEnergyService.setEnergy(playerB, 0.0f);
        float xpBeforeB = ElementMasteryTreeService.getXp(playerB, Elements.SOLAR);

        Zombie boss = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, TEST_POS);
        ElementalEntityAccess.of(boss).setShield(null, 0.0f);

        // 建立双人战团合奏会话
        long now = level.getGameTime();
        CoopEnsembleSession session = new CoopEnsembleSession(boss.position(), now);
        session.addParticipant(playerA);
        session.addParticipant(playerB);
        world.addCoopSession(session);
        profA.setActiveCoopSessionId(session.sessionId());
        profB.setActiveCoopSessionId(session.sessionId());

        // 1. 队友 A 起手打入第 I 槽 (SOLAR)
        ChainService.onElementAction(playerA, Elements.SOLAR, ElementActionType.MELEE, boss);
        assertTrue(helper, session.notes().size() == 1, "队友 A 首击应点亮合奏第 I 槽");

        // 2. 未满 4 槽时队友 B 按 C：防抢爆保护生效，非但不清空谱面，反而降下远程协奏支援光束填入第 II 槽 (STASIS)！
        profB.setLastChainRequestTick(PlayerCombatProfile.NEVER_TICK);
        boolean supported = ChainService.handleSmartAction(playerB, boss.getId());
        assertTrue(helper, supported, "异名队友 B 在未满谱时按 C 应触发远程协奏支援射线");
        assertTrue(helper, session.notes().size() == 2, "协奏支援应补入第 II 槽而非提前泄放合奏链");
        assertTrue(helper, session.notes().get(1).source() == NoteSource.COOP_SUPPORT, "第 II 槽来源应为 COOP_SUPPORT");

        // 3. 同一队友 B 再次按 C：因自己是上一棒贡献者且未满 4 槽，绝不误触泄放
        profB.setLastChainRequestTick(PlayerCombatProfile.NEVER_TICK);
        assertTrue(helper, !ChainService.handleSmartAction(playerB, boss.getId()),
                "上一棒同人未满 4 槽按 C 应受防误触保护拒绝提前泄放");
        assertTrue(helper, session.notes().size() == 2, "防误触后合奏谱仍完好保留 2 枚音符");

        // 4. 队友 A 异名近战接力第 III 槽 (ARC, COOP_RELAY)，队友 B 异名接力第 IV 槽 (TIDE, COOP_RELAY) -> 4/4 满谱华彩！
        ChainService.onElementAction(playerA, Elements.ARC, ElementActionType.MELEE, boss);
        ChainService.onElementAction(playerB, Elements.TIDE, ElementActionType.MELEE, boss);
        assertTrue(helper, session.isFull() && session.isCadenzaActive(level.getGameTime()),
                "双人交错接力满 4/4 槽后应开启战团华彩窗口");

        // 5. 队友 A 按 C 奏响战团终章：A 与 B 全员同时获得 12 秒 (240t) 万象终章余韵、爆发能量与各系精通经验！
        profA.setLastChainRequestTick(PlayerCombatProfile.NEVER_TICK);
        boolean finaleTriggered = ChainService.handleSmartAction(playerA, boss.getId());
        assertTrue(helper, finaleTriggered, "4/4 满谱按 C 应成功引爆战团合奏终章");
        assertTrue(helper, profA.finaleArchetype() == ChordArchetype.OMNI_FINALE && profA.finaleTicks() == 240,
                "主奏玩家 A 应获得 240t 合奏终章余韵");
        assertTrue(helper, profB.finaleArchetype() == ChordArchetype.OMNI_FINALE && profB.finaleTicks() == 240,
                "助攻队友 B 同样应全额共享 240t 合奏终章余韵");
        assertTrue(helper, ElementEnergyService.getEnergy(playerB) >= 20.0f,
                "合奏终章应为全体参战队友回复元素爆发能量");
        assertTrue(helper, ElementMasteryTreeService.getXp(playerB, Elements.SOLAR) > xpBeforeB,
                "队友 B 应跨元素共享队友 A 所贡献烈日元素的精通树经验");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void playerCombatProfilePersistenceAndClone(GameTestHelper helper) {
        PlayerCombatProfile original = new PlayerCombatProfile();
        UUID focusUuid = UUID.randomUUID();

        original.setOvershield(18.5f, 20.0f);
        original.setElementEnergy(75.0f);
        original.setBaseRechargeEfficiency(1.35f);
        original.setLastElementId("solar");
        original.setTransLight(60.0f);
        original.setTransDark(45.0f);
        original.setPrimaryAffinity(Elements.SOLAR);
        original.setSecondaryAffinities(List.of(Elements.STASIS, Elements.STRAND));
        original.setBaseMastery(140);
        original.setMasteryXp(Elements.SOLAR, 88.0f);
        original.addUnlockedNode(Elements.SOLAR, "solar_burn_1");
        original.setChainModePreference(ChainModePreference.SOLO_ONLY);
        original.tryAppendSoloNote(ChainNote.solo(Elements.SOLAR, NoteSource.OPENING, 500L), 500L, 80);
        original.tryAppendSoloNote(ChainNote.solo(Elements.STASIS, NoteSource.SWAP, 510L), 510L, 80);
        original.setSoloConcerto(65.0f);
        original.applyFinaleBuff(ChordArchetype.TWILIGHT_ECLIPSE, Elements.SOLAR, Elements.STASIS, 2, 160);
        original.setFocusTarget(42, focusUuid);
        original.setLastChainRequestTick(512L);
        original.disableReaction("solar+tide");

        // 1. NBT 序列化 -> 反序列化无损往返
        CompoundTag nbt = original.serializeNBT();
        PlayerCombatProfile restored = new PlayerCombatProfile();
        restored.deserializeNBT(nbt);

        assertApprox(helper, restored.overshield(), 18.5f, 0.001f, "Overshield NBT 往返一致");
        assertApprox(helper, restored.elementEnergy(), 75.0f, 0.001f, "ElementEnergy NBT 往返一致");
        assertTrue(helper, Elements.SOLAR.equals(restored.primaryAffinity()), "主亲和 NBT 往返一致");
        assertTrue(helper, restored.secondaryAffinities().equals(List.of(Elements.STASIS, Elements.STRAND)), "副亲和 NBT 往返一致");
        assertTrue(helper, restored.baseMastery() == 140, "标量精通 NBT 往返一致");
        assertApprox(helper, restored.getMasteryXp(Elements.SOLAR), 88.0f, 0.001f, "元素精通经验 NBT 往返一致");
        assertTrue(helper, restored.getUnlockedNodes(Elements.SOLAR).contains("solar_burn_1"), "已解锁精通节点 NBT 往返一致");
        assertTrue(helper, restored.chainModePreference() == ChainModePreference.SOLO_ONLY, "连携模式偏好 NBT 往返一致");
        assertTrue(helper, restored.soloNotes().size() == 2 && restored.soloNotes().get(1).source() == NoteSource.SWAP,
                "单人交响谱音符与来源 NBT 往返一致");
        assertApprox(helper, restored.soloConcerto(), 65.0f, 0.01f, "单人协奏值 NBT 往返一致");
        assertTrue(helper, restored.finaleArchetype() == ChordArchetype.TWILIGHT_ECLIPSE && restored.finaleTicks() == 160,
                "连携余韵增益 NBT 往返一致");
        assertTrue(helper, focusUuid.equals(restored.focusTargetUuid()), "焦点目标 UUID NBT 往返一致");
        assertTrue(helper, restored.lastChainRequestTick() == 512L, "连携请求节流时间戳 NBT 往返一致");
        assertTrue(helper, !restored.isReactionEnabled("solar+tide"), "禁用反应集合 NBT 往返一致");

        // 2. 跨维度克隆（wasDeath = false）：保留瞬时资源、独奏谱与余韵，清空旧维度焦点目标与合奏绑定
        PlayerCombatProfile dimClone = new PlayerCombatProfile();
        dimClone.copyFrom(restored, false);
        assertApprox(helper, dimClone.elementEnergy(), 75.0f, 0.001f, "跨维度克隆应保留元素能量");
        assertTrue(helper, dimClone.soloNotes().size() == 2, "跨维度克隆应保留单人音符谱");
        assertTrue(helper, dimClone.finaleArchetype() == ChordArchetype.TWILIGHT_ECLIPSE, "跨维度克隆应保留连携余韵");
        assertTrue(helper, dimClone.focusTargetUuid() == null, "跨维度克隆应清空旧维度焦点目标");

        // 3. 死亡重生克隆（wasDeath = true）：保留永久成长与模式偏好，重置瞬态战斗资源与谱面
        PlayerCombatProfile deathClone = new PlayerCombatProfile();
        deathClone.copyFrom(restored, true);
        assertTrue(helper, Elements.SOLAR.equals(deathClone.primaryAffinity()), "死亡重生应保留主亲和");
        assertTrue(helper, deathClone.getUnlockedNodes(Elements.SOLAR).contains("solar_burn_1"), "死亡重生应保留精通树节点");
        assertTrue(helper, deathClone.chainModePreference() == ChainModePreference.SOLO_ONLY, "死亡重生应保留玩家连携模式偏好");
        assertTrue(helper, !deathClone.isReactionEnabled("solar+tide"), "死亡重生应保留反应开关偏好");
        assertApprox(helper, deathClone.overshield(), 0.0f, 0.001f, "死亡重生应清零瞬态过载护盾");
        assertApprox(helper, deathClone.elementEnergy(), 0.0f, 0.001f, "死亡重生应清零瞬态元素能量");
        assertTrue(helper, deathClone.soloNotes().isEmpty(), "死亡重生应清空单人连携音符谱");
        assertTrue(helper, deathClone.finaleArchetype() == null && deathClone.finaleTicks() == 0, "死亡重生应清空瞬态连携余韵");

        helper.succeed();
    }

    private static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
    }

    private static void assertApprox(GameTestHelper helper, float actual, float expected, float eps, String message) {
        if (Math.abs(actual - expected) > eps) {
            helper.fail(message + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }
}
