#!/usr/bin/env python3
"""
TCDEX v2 架构边界与全量机制回归自检脚本

运行方式：
    python tools/regression_check.py            # 静态架构/不变量检查 + gradlew compileJava --offline
    python tools/regression_check.py --no-build # 仅执行毫秒级静态架构/数据不变量检查

退出码：
    0 = 全部通过
    1 = 至少一项架构边界或机制不变量不满足
"""
from __future__ import annotations

import itertools
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

ROOT = Path(__file__).resolve().parent.parent
SRC_JAVA = ROOT / "src" / "main" / "java"
PKG_ROOT = SRC_JAVA / "org" / "tp" / "tcdex"
SRC_RES = ROOT / "src" / "main" / "resources"
GEN_RES = ROOT / "src" / "generated" / "resources"

FORBIDDEN_MOD_PREFIXES = (
    "slimeknights.",
    "top.theillusivec4.",
    "com.github.alexthe666.",
    "io.redspace.ironsspellbooks.",
    "mezz.jei.",
)

FORBIDDEN_CLIENT_PREFIXES = (
    "net.minecraft.client.",
    "com.mojang.blaze3d.",
)

REACTION_ELEMENTS = [
    "SOLAR", "ARC", "VOID", "STASIS", "STRAND",
    "MOON", "SINKSTAR", "MISTFLOW", "TIDE", "PRISM",
]

ALL_DAMAGE_TYPES = [
    "pure", "kinetic", "scorch",
    "solar", "arc", "void", "stasis", "strand",
    "moon", "sinkstar", "mistflow", "tide", "prism",
]

failures: list[str] = []
passes = 0


def check(condition: bool, name: str, detail: str = "") -> None:
    global passes
    if condition:
        passes += 1
        print(f"  [PASS] {name}")
    else:
        msg = f"{name}" + (f" -> {detail}" if detail else "")
        failures.append(msg)
        print(f"  [FAIL] {msg}")


def read(rel: str) -> str:
    path = ROOT / rel
    if not path.exists():
        failures.append(f"文件不存在: {rel}")
        return ""
    return path.read_text(encoding="utf-8")


def strip_comments(java_src: str) -> str:
    no_block = re.sub(r"/\*.*?\*/", "", java_src, flags=re.S)
    return re.sub(r"//[^\n]*", "", no_block)


def all_java_files() -> list[Path]:
    return sorted(SRC_JAVA.rglob("*.java"))


# ==============================================================================
# 1. Clean Architecture & Layer Isolation
# ==============================================================================
def check_architecture_boundaries() -> None:
    print("\n== 1. Clean Architecture 分层与软依赖隔离检查 ==")
    java_files = all_java_files()

    leaked_mod_imports: list[str] = []
    leaked_client_imports: list[str] = []
    subscriber_annotations: list[str] = []
    leaked_persistent_data: list[str] = []
    hurt_subscribers: list[str] = []
    damage_subscribers: list[str] = []
    death_subscribers: list[str] = []

    for path in java_files:
        rel = path.relative_to(SRC_JAVA).as_posix()
        raw = path.read_text(encoding="utf-8")
        code = strip_comments(raw)
        imports = re.findall(r"^\s*import\s+([\w\.]+)\s*;", code, flags=re.M)

        for imp in imports:
            if imp.startswith(FORBIDDEN_MOD_PREFIXES) and not rel.startswith("org/tp/tcdex/integration/"):
                leaked_mod_imports.append(f"{rel}: {imp}")
            if imp.startswith(FORBIDDEN_CLIENT_PREFIXES) and not rel.startswith("org/tp/tcdex/client/"):
                leaked_client_imports.append(f"{rel}: {imp}")

        if re.search(r"@(?:Mod\.)?EventBusSubscriber\b", code):
            subscriber_annotations.append(rel)

        if ".getPersistentData(" in code and not rel.startswith("org/tp/tcdex/integration/tinkers/"):
            leaked_persistent_data.append(rel)

        is_event_listener = "addListener(" in code or "@SubscribeEvent" in code
        if is_event_listener and "LivingHurtEvent" in code:
            hurt_subscribers.append(rel)
        if is_event_listener and "LivingDamageEvent" in code:
            damage_subscribers.append(rel)
        if is_event_listener and "LivingDeathEvent" in code:
            death_subscribers.append(rel)

    check(
        not leaked_mod_imports,
        "零外部模组类泄漏（Tinkers/Curios/JEI/冰火/铁魔法 严格封装在 integration/**）",
        "; ".join(leaked_mod_imports),
    )
    check(
        not leaked_client_imports,
        "零客户端渲染类泄漏（net.minecraft.client / blaze3d 严格封装在 client/**）",
        "; ".join(leaked_client_imports),
    )
    check(
        not subscriber_annotations,
        "全工程零隐式 @EventBusSubscriber 注解（所有事件在入口显式注册）",
        ", ".join(subscriber_annotations),
    )
    check(
        not leaked_persistent_data,
        "全工程零裸 Entity#getPersistentData() 调用（仅匠魂词条内允许 IToolStackView.getPersistentData）",
        ", ".join(leaked_persistent_data),
    )
    check(
        hurt_subscribers == ["org/tp/tcdex/combat/CombatPipelineOrchestrator.java"]
        and damage_subscribers == ["org/tp/tcdex/combat/CombatPipelineOrchestrator.java"]
        and death_subscribers == ["org/tp/tcdex/combat/CombatPipelineOrchestrator.java"],
        "单一确定性战斗管线：仅 CombatPipelineOrchestrator 订阅 LivingHurt/Damage/DeathEvent",
        f"hurt={hurt_subscribers}, damage={damage_subscribers}, death={death_subscribers}",
    )

    mixin_src = read("src/main/java/org/tp/tcdex/mixin/LivingEntityHookMixin.java")
    mixin_lines = len(mixin_src.splitlines())
    check(
        0 < mixin_lines <= 60 and "ElementalEntityAccess" in mixin_src,
        f"LivingEntityHookMixin 极薄纯委托（当前 {mixin_lines} 行 <= 60 行）",
    )

    mods_toml = read("src/main/resources/META-INF/mods.toml")
    dep_blocks = mods_toml.split("[[dependencies.tcdex]]")[1:]
    mandatory_mods = []
    for block in dep_blocks:
        m_id = re.search(r'modId\s*=\s*"([^"]+)"', block)
        m_mand = re.search(r"mandatory\s*=\s*(true|false)", block)
        if m_id and m_mand and m_mand.group(1) == "true":
            mandatory_mods.append(m_id.group(1))
    check(
        sorted(mandatory_mods) == ["forge", "minecraft"],
        "mods.toml 仅 forge 与 minecraft 为硬依赖，Curios/TConstruct 等全部为可选软依赖",
        f"mandatory={mandatory_mods}",
    )


# ==============================================================================
# 2. Thread-Safe ConfigSnapshot & Registries
# ==============================================================================
def check_concurrency_and_config() -> None:
    print("\n== 2. 原子配置快照与并发注册表检查 ==")
    cfg = read("src/main/java/org/tp/tcdex/core/config/TcdexConfig.java")
    snap = read("src/main/java/org/tp/tcdex/core/config/ConfigSnapshot.java")
    check(
        "synchronized void onConfigEvent" in cfg
        and "ConfigSnapshot.replace(" in cfg
        and ".clear()" not in cfg,
        "TcdexConfig 同步整块构建并原子发布不可变 ConfigSnapshot（零共享集合 clear）",
    )
    check(
        "private static volatile ConfigSnapshot" in snap,
        "ConfigSnapshot 采用单引用 volatile 原子切换",
    )

    for rel in [
        "src/main/java/org/tp/tcdex/api/element/ElementRegistry.java",
        "src/main/java/org/tp/tcdex/domain/reaction/ReactionRegistry.java",
        "src/main/java/org/tp/tcdex/domain/chain/SignatureChordRegistry.java",
        "src/main/java/org/tp/tcdex/domain/chain/BreakFinisherRegistry.java",
        "src/main/java/org/tp/tcdex/domain/progression/ElementMasteryTreeRegistry.java",
        "src/main/java/org/tp/tcdex/domain/shield/MonsterShieldService.java",
        "src/main/java/org/tp/tcdex/domain/light/LightDamageCurve.java",
    ]:
        src = read(rel)
        check(
            "ConcurrentHashMap" in src or "CopyOnWriteArrayList" in src,
            f"{Path(rel).name} 使用并发安全容器",
        )


# ==============================================================================
# 3. Combat, Damage & Reaction Engine Invariants
# ==============================================================================
def check_combat_and_reactions() -> None:
    print("\n== 3. 伤害语义、无敌帧与元素反应引擎不变量检查 ==")
    dmg_sources = read("src/main/java/org/tp/tcdex/domain/damage/TcdexDamageSources.java")
    dmg_helper = read("src/main/java/org/tp/tcdex/domain/damage/DamageHelper.java")
    orchestrator = read("src/main/java/org/tp/tcdex/combat/CombatPipelineOrchestrator.java")
    genshin = read("src/main/java/org/tp/tcdex/domain/reaction/GenshinAmplify.java")
    chord_exec = read("src/main/java/org/tp/tcdex/domain/chain/ChordSkillExecutor.java")
    solo_engine = read("src/main/java/org/tp/tcdex/domain/chain/SoloChainEngine.java")
    coop_engine = read("src/main/java/org/tp/tcdex/domain/chain/CoopChainEngine.java")
    mode_resolver = read("src/main/java/org/tp/tcdex/domain/chain/ChainModeResolver.java")
    finisher_reg = read("src/main/java/org/tp/tcdex/domain/chain/BreakFinisherRegistry.java")
    keybinds_src = read("src/main/java/org/tp/tcdex/client/key/TcdexKeybinds.java")

    check(
        "derivedElement(" in dmg_sources and "isDerivedDamage(" in dmg_sources,
        "TcdexDamageSources 区分一手元素攻击与派生元素伤害（阻断递归重入）",
    )
    check(
        "isDerivedDamage(source)" in orchestrator,
        "CombatPipelineOrchestrator 对派生伤害短路跳过二次词条/叠层/反应重入",
    )
    check(
        "target.invulnerableTime = 0;" in dmg_helper and "hurtAndResetIFrames(" in dmg_helper,
        "DamageHelper 统一收敛 AOE/派生伤害并释放目标无敌帧",
    )
    check(
        ".hurt(" not in strip_comments(genshin),
        "GenshinAmplify 仅通过事件倍率增幅一手攻击，绝不制造二次伪伤害",
    )
    check(
        "Math.max(CATACLYSM_RADIUS," in chord_exec,
        "ChordSkillExecutor 万象终章（原命崩解）保留 CATACLYSM_RADIUS (8 格) 范围下限",
    )
    check(
        "NoteSource.SWAP" in solo_engine
        and "NoteSource.REACTION" in solo_engine
        and "NoteSource.COOP_RELAY" in coop_engine
        and "NoteSource.COOP_SUPPORT" in coop_engine
        and "resolveSessionForAction(" in mode_resolver
        and "resolveSessionForSmartKey(" in mode_resolver,
        "原命连携 v3 双轨引擎（单人独奏套 SoloChainEngine × 多人战团合奏套 CoopChainEngine）完整就绪",
    )
    all_finisher_elements = REACTION_ELEMENTS + ["KINETIC"]
    missing_finishers = [
        el for el in all_finisher_elements if f"register(Elements.{el}," not in finisher_reg
    ]
    check(
        not missing_finishers,
        "BreakFinisherRegistry 覆盖全部 11 种内置元素的专属命定终结技",
        f"missing={missing_finishers}",
    )
    check(
        'key.tcdex.chain_action' in keybinds_src
        and "CHAIN_DETONATE" not in keybinds_src
        and "CHAIN_FINISHER" not in keybinds_src,
        "TcdexKeybinds 收敛为唯一智能连携单键 C（key.tcdex.chain_action）",
    )

    status_src = read("src/main/java/org/tp/tcdex/state/entity/ElementStatus.java")
    engine_src = read("src/main/java/org/tp/tcdex/domain/reaction/ReactionEngine.java")
    reg_src = read("src/main/java/org/tp/tcdex/domain/reaction/ReactionRegistry.java")

    check(
        "NEVER_REACTED = Long.MIN_VALUE" in status_src
        and "Map<String, Long>" in status_src,
        "ElementStatus 按元素对独立记录反应冷却且初值为 Long.MIN_VALUE",
    )
    check(
        "comp.getReactionTime(aura, trigger)" in engine_src
        and "lastReaction != ElementStatus.NEVER_REACTED" in engine_src
        and "Math.min(effective.chainDepth(), remainingDepth - 1)" in engine_src
        and "effective.consumeTrigger()" in engine_src,
        "ReactionEngine 具备防溢出元素对冷却、单调递减连锁深度与非阻塞 consumeTrigger",
    )
    precheck_idx = engine_src.find("catStatus.aura() < catalystCost")
    consume_idx = engine_src.find("comp.consumeAura(catalyst, catalystCost)")
    check(
        0 <= precheck_idx < consume_idx,
        "ReactionEngine 催化剂执行原子预检（全部充足后才统一扣除）",
    )

    builder_calls = re.findall(
        r"ElementReaction\.builder\(Elements\.([A-Z_]+),\s*Elements\.([A-Z_]+),\s*ReactionType\.([A-Z_]+)\)"
        r"((?:\s*\.[a-zA-Z]+\([^)]*\))*)",
        reg_src,
    )
    unordered_binary: set[frozenset[str]] = set()
    directed_pairs: set[tuple[str, str]] = set()
    ternary_count = 0
    for aura, trigger, _rtype, chain in builder_calls:
        if ".addCatalyst(" in chain:
            ternary_count += 1
        elif ".oneWay(true)" in chain:
            directed_pairs.add((aura, trigger))
        else:
            unordered_binary.add(frozenset((aura, trigger)))
            directed_pairs.add((aura, trigger))
            directed_pairs.add((trigger, aura))

    expected_pairs = {
        frozenset((a, b)) for a, b in itertools.combinations(REACTION_ELEMENTS, 2)
    }
    covered_unordered = unordered_binary | {
        frozenset((a, b))
        for a, b in itertools.combinations(REACTION_ELEMENTS, 2)
        if (a, b) in directed_pairs and (b, a) in directed_pairs
    }
    missing_pairs = expected_pairs - covered_unordered
    check(
        not missing_pairs and len(expected_pairs) == 45,
        "10 种反应元素的全部 45 个无序二元组合 100% 全覆盖（正反向均可触发）",
        f"缺失={missing_pairs}",
    )
    check(
        ternary_count == 2,
        "月结晶（月+虚空+落星）与月感电（月+电能+水）2 条三元催化反应已注册",
        f"ternary_count={ternary_count}",
    )


# ==============================================================================
# 4. State Persistence, Network & Security Invariants
# ==============================================================================
def check_state_network_security() -> None:
    print("\n== 4. 统一状态持久化、双端网络边界与指令权限检查 ==")
    profile_src = read("src/main/java/org/tp/tcdex/state/player/PlayerCombatProfile.java")
    entity_comp = read("src/main/java/org/tp/tcdex/state/entity/EntityElementalComponent.java")
    net_src = read("src/main/java/org/tp/tcdex/network/TcdexNetwork.java")
    cmd_src = read("src/main/java/org/tp/tcdex/command/TcdexCommands.java")
    eager_src = read("src/main/java/org/tp/tcdex/integration/tinkers/modifier/melee/EagerEdgeModifier.java")
    cache_src = read("src/main/java/org/tp/tcdex/state/client/ClientCombatStateCache.java")

    check(
        '"FocusUuid"' in profile_src
        and '"LastChainReq"' in profile_src
        and '"DisabledReactions"' in profile_src
        and '"MasteryXp"' in profile_src
        and '"UnlockedNodes"' in profile_src
        and "copyFrom(PlayerCombatProfile source, boolean wasDeath)" in profile_src,
        "PlayerCombatProfile 完整覆盖全部玩家状态 NBT 往返与死亡/跨维差异化克隆",
    )
    check(
        '"SpawnLight"' in entity_comp and '"EliteRolled"' in entity_comp,
        "EntityElementalComponent 持久化怪物生成光等与精英词缀 roll 幂等标记",
    )
    check(
        'PROTOCOL_VERSION = "8"' in net_src
        and "DistExecutor.unsafeRunWhenOn(Dist.CLIENT" in net_src
        and "NetworkDirection.PLAY_TO_CLIENT" in net_src
        and "NetworkDirection.PLAY_TO_SERVER" in net_src
        and "readBoundedSize(" in net_src,
        "TcdexNetwork 锁定协议版本 8，强制校验包方向、DistExecutor 客户端隔离与有界集合解码",
    )

    for op_literal in ["setlight", "setlooklight", "setelement", "debug", "addxp"]:
        pattern = rf'Commands\.literal\("{op_literal}"\)\.requires\(op\(\)\)'
        check(
            re.search(pattern, cmd_src) is not None,
            f"/tcdex {op_literal} 受 2 级 OP 权限门禁保护",
        )
    check(
        "LEVEL_OP = 2" in cmd_src and "source.hasPermission(LEVEL_OP)" in cmd_src,
        "TcdexCommands op() 谓词严格要求权限等级 >= 2",
    )
    check(
        "hasClearLineOfSight(" in eager_src,
        "EagerEdgeModifier 突进前执行视线无遮挡校验，防止穿墙卡方块",
    )
    check(
        "MAX_ENTITY_CACHE_SIZE" in cache_src
        and "MAX_FLOATING_TEXTS" in cache_src
        and "MAX_TITLE_QUEUE" in cache_src,
        "ClientCombatStateCache 具备实体缓存 LRU 淘汰与浮动文字/标题队列容量上限",
    )


# ==============================================================================
# 5. Generated Resources & Asset Completeness
# ==============================================================================
def check_generated_resources() -> None:
    print("\n== 5. DataGen 产物、伤害标签、模型、配方与双语本地化完整性检查 ==")
    for tag_name in [
        "bypasses_armor",
        "bypasses_effects",
        "bypasses_enchantments",
        "bypasses_invulnerability",
    ]:
        tag_path = GEN_RES / "data" / "minecraft" / "tags" / "damage_type" / f"{tag_name}.json"
        values = json.loads(tag_path.read_text(encoding="utf-8")).get("values", []) if tag_path.exists() else []
        check("tcdex:pure" in values, f"damage_type tag {tag_name} 包含 tcdex:pure", f"values={values}")

    invuln_values = json.loads(
        (GEN_RES / "data" / "minecraft" / "tags" / "damage_type" / "bypasses_invulnerability.json")
        .read_text(encoding="utf-8")
    ).get("values", [])
    check("tcdex:scorch" in invuln_values, "bypasses_invulnerability 包含 tcdex:scorch")

    en_lang = json.loads((GEN_RES / "assets" / "tcdex" / "lang" / "en_us.json").read_text(encoding="utf-8"))
    zh_lang = json.loads((GEN_RES / "assets" / "tcdex" / "lang" / "zh_cn.json").read_text(encoding="utf-8"))

    missing_dmg_files = [
        dt for dt in ALL_DAMAGE_TYPES
        if not (GEN_RES / "data" / "tcdex" / "damage_type" / f"{dt}.json").exists()
    ]
    missing_death_lang = [
        dt for dt in ALL_DAMAGE_TYPES
        if f"death.attack.tcdex.{dt}" not in en_lang or f"death.attack.tcdex.{dt}" not in zh_lang
    ]
    check(not missing_dmg_files, "全部 13 种数据驱动伤害类型 JSON 齐全", f"missing={missing_dmg_files}")
    check(not missing_death_lang, "全部 13 种伤害类型中英死亡提示齐全", f"missing={missing_death_lang}")

    items_src = read("src/main/java/org/tp/tcdex/core/registry/TcdexItems.java")
    item_ids = re.findall(r'ITEMS\.register\("([a-z0-9_]+)"', items_src)
    missing_models = [
        iid for iid in item_ids
        if not (GEN_RES / "assets" / "tcdex" / "models" / "item" / f"{iid}.json").exists()
    ]
    missing_item_lang = [
        iid for iid in item_ids
        if f"item.tcdex.{iid}" not in en_lang or f"item.tcdex.{iid}" not in zh_lang
    ]
    check(len(item_ids) == 10 and not missing_models, "全部 10 个注册物品均有 Item Model", f"missing={missing_models}")
    check(not missing_item_lang, "全部 10 个注册物品均有中英本地化名称", f"missing={missing_item_lang}")

    chain_lang_keys = [
        "key.tcdex.chain_action",
        "chord.tcdex.monochrome_aria",
        "chord.tcdex.dual_duet",
        "chord.tcdex.twilight_eclipse",
        "chord.tcdex.triad_symphony",
        "chord.tcdex.omni_finale",
        "finale.tcdex.monochrome_aria",
        "finale.tcdex.dual_duet",
        "finale.tcdex.twilight_eclipse",
        "finale.tcdex.triad_symphony",
        "finale.tcdex.omni_finale",
    ]
    missing_chain_lang = [
        k for k in chain_lang_keys if k not in en_lang or k not in zh_lang
    ]
    check(not missing_chain_lang, "原命连携 v3 五大和弦与余韵中英双语本地化齐全", f"missing={missing_chain_lang}")

    for rel_recipe in [
        "data/tcdex/recipes/tools/modifiers/upgrade/eager_edge.json",
        "data/tcdex/recipes/tools/modifiers/salvage/upgrade/eager_edge.json",
        "data/tcdex/recipes/tools/modifiers/upgrade/elemental_mastery.json",
        "data/tcdex/recipes/tools/modifiers/salvage/upgrade/elemental_mastery.json",
    ]:
        rp = GEN_RES / rel_recipe
        data = json.loads(rp.read_text(encoding="utf-8")) if rp.exists() else {}
        conds = data.get("conditions", [])
        check(
            any(c.get("type") == "forge:mod_loaded" and c.get("modid") == "tconstruct" for c in conds),
            f"配方 {Path(rel_recipe).name} 携带 forge:mod_loaded(tconstruct) 软依赖条件",
        )


# ==============================================================================
# 6. Offline Gradle Compilation
# ==============================================================================
def find_java17_home() -> str | None:
    env_home = os.environ.get("JAVA_HOME")
    candidates = [
        Path(env_home) if env_home else None,
        Path("C:/Program Files/Java/jdk-17"),
        Path("C:/Program Files/Eclipse Adoptium/jdk-17"),
    ]
    for base in [Path("C:/Program Files/Java"), Path("C:/Program Files/Eclipse Adoptium")]:
        if base.exists():
            candidates.extend(sorted(base.glob("jdk-17*"), reverse=True))
    for cand in candidates:
        if cand and (cand / "bin" / ("javac.exe" if os.name == "nt" else "javac")).exists():
            return str(cand)
    javac = shutil.which("javac")
    return str(Path(javac).resolve().parent.parent) if javac else None


def check_gradle_compile() -> None:
    print("\n== 6. Gradle compileJava 离线编译校验 ==")
    gradlew = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    env = os.environ.copy()
    java_home = find_java17_home()
    if java_home:
        env["JAVA_HOME"] = java_home
    proc = subprocess.run(
        [str(gradlew), "compileJava", "--offline", "--console=plain"],
        cwd=str(ROOT),
        env=env,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    tail = "\n".join((proc.stdout + "\n" + proc.stderr).splitlines()[-20:])
    check(proc.returncode == 0, "gradlew compileJava --offline 零错误通过", tail)


def main() -> int:
    skip_build = "--no-build" in sys.argv
    print("TCDEX v2 Clean Architecture & Gameplay Regression Check")
    print(f"工程根目录: {ROOT}")

    check_architecture_boundaries()
    check_concurrency_and_config()
    check_combat_and_reactions()
    check_state_network_security()
    check_generated_resources()
    if not skip_build:
        check_gradle_compile()

    print("\n" + "=" * 64)
    if failures:
        print(f"回归自检失败：{len(failures)} 项未通过（{passes} 项通过）：")
        for item in failures:
            print(f"  - {item}")
        return 1
    print(f"全部 {passes} 项架构边界与核心机制不变量自检通过！")
    return 0


if __name__ == "__main__":
    sys.exit(main())
