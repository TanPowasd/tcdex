#!/usr/bin/env python3
"""TCDEX 阶段4/5 静态回归检查脚本。

覆盖：
- ElementType 是否只剩兼容枚举本身
- 网络包是否全部使用字符串元素 id
- 动态元素伤害源（ElementalDamageSource）是否接入
- JSON/API 新建动态元素路径是否完整
- 编译是否通过
"""
import os
import re
import subprocess
import sys
from pathlib import Path

# 检查项名称含中文，Windows 控制台默认 GBK 会乱码，统一按 UTF-8 输出
for _stream in (sys.stdout, sys.stderr):
    if hasattr(_stream, "reconfigure"):
        _stream.reconfigure(encoding="utf-8", errors="replace")

ROOT = Path(__file__).resolve().parent.parent
MAIN = ROOT / "src/main/java"
FAILED = []

# 构建要求 JDK 17（build.gradle: toolchain.languageVersion = 17）
REQUIRED_JDK = 17


def _jdk_version(home: Path) -> int | None:
    """读取 JDK 的 release 文件，返回主版本号；不是有效 JDK 时返回 None。"""
    if not (home / "bin" / "javac").exists() and not (home / "bin" / "javac.exe").exists():
        return None
    release = home / "release"
    if not release.is_file():
        return None
    match = re.search(r'JAVA_VERSION="(\d+)', release.read_text(encoding="utf-8", errors="ignore"))
    return int(match.group(1)) if match else None


def find_jdk() -> Path | None:
    """按优先级探测 JDK 17：环境变量 → 常见安装目录。找不到返回 None。"""
    candidates: list[Path] = []

    # 1. 显式环境变量（JAVA_HOME 可能指向 bin，一并回退到父目录）
    for var in ("TCDEX_JAVA_HOME", "JAVA_HOME_17_X64", "JAVA_HOME"):
        value = os.environ.get(var)
        if value:
            home = Path(value)
            candidates += [home, home.parent]

    # 2. 常见安装根目录下的所有 JDK
    roots = [
        Path(r"C:\Program Files\Java"),
        Path(r"C:\Program Files\Eclipse Adoptium"),
        Path(r"C:\Program Files\Microsoft"),
        Path(r"C:\Program Files\Zulu"),
        Path(r"C:\Program Files\Amazon Corretto"),
        Path("/usr/lib/jvm"),
        Path("/Library/Java/JavaVirtualMachines"),
        Path.home() / ".gradle" / "jdks",
    ]
    for root in roots:
        if root.is_dir():
            candidates += sorted(root.iterdir())

    for home in candidates:
        try:
            if home.is_dir() and _jdk_version(home) == REQUIRED_JDK:
                return home
        except OSError:
            continue
    return None


def check(name: str, ok: bool, detail: str = ""):
    status = "PASS" if ok else "FAIL"
    print(f"[{status}] {name}" + (f" -- {detail}" if detail else ""))
    if not ok:
        FAILED.append(name)


def grep(pattern: str, root: Path) -> list[str]:
    return [str(p) for p in root.rglob("*.java") if re.search(pattern, p.read_text(encoding="utf-8", errors="ignore"))]


def main():
    print("=== TCDEX 回归检查 ===")

    # 1. ElementType 只剩兼容枚举
    refs = []
    for p in MAIN.rglob("*.java"):
        text = p.read_text(encoding="utf-8", errors="ignore")
        if "ElementType" in text and p.name != "ElementType.java":
            refs.append(str(p.relative_to(ROOT)))
    check("ElementType 仅保留在 ElementType.java", not refs, ", ".join(refs) if refs else "ok")

    # 2. EnumMap 不应残留
    enum_maps = [str(p.relative_to(ROOT)) for p in MAIN.rglob("*.java") if "EnumMap" in p.read_text(encoding="utf-8", errors="ignore")]
    check("源码无 EnumMap 残留", not enum_maps, ", ".join(enum_maps) if enum_maps else "ok")

    # 3. 网络包字符串元素 id
    packets = [
        "PlayerStateSyncPacket.java",
        "MonsterAuraSyncPacket.java",
        "MonsterShieldSyncPacket.java",
        "MonsterCombatSyncPacket.java",
        "ChainStateSyncPacket.java",
    ]
    net_dir = MAIN / "org/tp/tcdex/network"
    for pname in packets:
        text = (net_dir / pname).read_text(encoding="utf-8", errors="ignore")
        has_string = ("writeUtf" in text and "readUtf" in text) or ("elementId" in text and "writeUtf" in text)
        check(f"网络包 {pname} 使用字符串 id", has_string)

    ordinal_element = []
    for p in net_dir.rglob("*.java"):
        text = p.read_text(encoding="utf-8", errors="ignore")
        # 只检查元素相关的 ordinal，避免误伤 MomentumPhase 等
        if re.search(r"(element|aura|shield|chain).*ordinal|ordinal.*(element|aura|shield|chain)", text, re.IGNORECASE):
            ordinal_element.append(p.name)
    check("网络包无元素 ordinal 编码", not ordinal_element)

    proto = (net_dir / "PacketHandler.java").read_text(encoding="utf-8", errors="ignore")
    check("协议版本为 5", 'PROTOCOL_VERSION = "5"' in proto)

    # 4. ElementalDamageSource 接入
    eds = MAIN / "org/tp/tcdex/damage/ElementalDamageSource.java"
    check("ElementalDamageSource 存在", eds.exists())
    eds_text = eds.read_text(encoding="utf-8", errors="ignore") if eds.exists() else ""
    check("ElementalDamageSource 携带 Element", "private final Element element" in eds_text)

    mod = (MAIN / "org/tp/tcdex/damage/ModDamageSources.java").read_text(encoding="utf-8", errors="ignore")
    check("ModDamageSources.element 创建 ElementalDamageSource", "new ElementalDamageSource(holder, attacker, element)" in mod)
    check("ModDamageSources.getElement 支持 ElementalDamageSource", "source instanceof ElementalDamageSource" in mod)
    check("ModDamageSources.isElementDamage 支持 ElementalDamageSource", "source instanceof ElementalDamageSource" in mod)

    # 5. 动态元素创建路径
    loader = (MAIN / "org/tp/tcdex/element/CustomElementJsonLoader.java").read_text(encoding="utf-8", errors="ignore")
    check("JSON 可创建全新 Element", "new Element(typeId, category)" in loader and "ElementRegistry.register(type)" in loader)

    api = (MAIN / "org/tp/tcdex/api/TcdexElementAPI.java").read_text(encoding="utf-8", errors="ignore")
    check("API 提供 registerNewElement", "public static Element registerNewElement" in api)


    # 5.5 CustomElement 完整战斗链
    custom = (MAIN / "org/tp/tcdex/element/CustomElement.java").read_text(encoding="utf-8", errors="ignore")
    check("CustomElement 含关键词/破绽/爆发/伤害类型",
          all(x in custom for x in ["keywordHandler", "breakEffect", "burstEffect", "damageType"]))
    check("registerCustomElement 注册完整链",
          all(x in api for x in ["getKeywordHandler()", "getBreakEffect()", "getBurstEffect()", "getDamageType()"]))
    # 5.7 反应系统扩展
    reaction_type = (MAIN / "org/tp/tcdex/reaction/ReactionType.java").read_text(encoding="utf-8", errors="ignore")
    check("反应类型含 CURSE/LEECH/BUFF/NOVA/PURIFY/VITALITY",
          all(x in reaction_type for x in ["CURSE", "LEECH", "BUFF", "NOVA", "PURIFY", "VITALITY"]))
    reaction_mod_reg = (MAIN / "org/tp/tcdex/reaction/ReactionModuleRegistry.java").read_text(encoding="utf-8", errors="ignore")
    check("反应模块注册含新类型",
          all(x in reaction_mod_reg for x in ["CurseReactionModule", "LeechReactionModule", "BuffReactionModule",
                                               "NovaReactionModule", "PurifyReactionModule", "VitalityReactionModule"]))
    reaction_def = (MAIN / "org/tp/tcdex/reaction/ElementReaction.java").read_text(encoding="utf-8", errors="ignore")
    check("ElementReaction 含增强触发规则",
          all(x in reaction_def for x in ["getMinAura", "isConsumeTrigger", "isRequirePlayerSource", "isOneWay",
                                           "getCatalystElements", "getCatalystCost", "getChainDepth",
                                           "addCatalyst", "catalystCost", "chainDepth"]))
    engine = (MAIN / "org/tp/tcdex/reaction/ElementReactionEngine.java").read_text(encoding="utf-8", errors="ignore")
    check("反应引擎执行多催化剂循环", "for (Element catalyst : effective.getCatalystElements())" in engine
          and "effective.getCatalystCost()" in engine)
    engine = (MAIN / "org/tp/tcdex/reaction/ElementReactionEngine.java").read_text(encoding="utf-8", errors="ignore")
    check("反应引擎执行增强触发规则",
          "effective.getMinAura()" in engine and "effective.isConsumeTrigger()" in engine and "effective.isRequirePlayerSource()" in engine)
    check("反应引擎执行多催化剂与消耗", "for (Element catalyst : effective.getCatalystElements())" in engine
          and "effective.getCatalystCost()" in engine)
    check("反应引擎支持反应链", "getChainDepth()" in engine and "MAX_CHAIN_DEPTH" in engine
          and "tryTriggerReaction(target, effective.getApplyElement(), source)" in engine)

    # 5.8 原命连携终结技扩展
    bfr = (MAIN / "org/tp/tcdex/chain/BreakFinisherRegistry.java").read_text(encoding="utf-8", errors="ignore")
    check("连携终结技支持链组合/回落",
          all(x in bfr for x in ["registerChainFinisher", "setFallback", "ChainFinisherEntry",
                                 "finisherName(@Nullable Element breakSource, List<Element> elements)"]))
    chain_reg = (MAIN / "org/tp/tcdex/api/TcdexChainRegistry.java").read_text(encoding="utf-8", errors="ignore")
    check("链终结技 API 暴露", "registerChainFinisher" in chain_reg and "setFallbackFinisher" in chain_reg)

    # 5.9 元素能量与爆发
    energy = (MAIN / "org/tp/tcdex/energy/ElementEnergyManager.java").read_text(encoding="utf-8", errors="ignore")
    check("元素爆发灌注已接入", "applyBurstEmpowerment" in energy
          and "ElementBurstRegistry.execute" in energy and "Elements.PRISM" in energy)

    # 5.10 护盾破盾者赋能
    shield_dmg = (MAIN / "org/tp/tcdex/event/ElementalDamageEvents.java").read_text(encoding="utf-8", errors="ignore")
    check("破盾者赋能已接入", "applyShieldBreakEmpowerment" in shield_dmg
          and "shieldBreak(LivingEntity target, Element shieldElement, float baseDamage," in shield_dmg
          and "@Nullable Player breaker" in shield_dmg)

    # 5.11 元素共鸣
    resonance = (MAIN / "org/tp/tcdex/affinity/AffinityResonanceManager.java").read_text(encoding="utf-8", errors="ignore")
    check("元素共鸣核心已实现",
          all(x in resonance for x in ["ActiveResonance", "getReactionDamageMultiplier", "getEnergyGainMultiplier",
                                       "getChainContributionMultiplier", "getShieldEfficiencyMultiplier", "register"]))
    check("元素共鸣已接入反应/能量/连携/护盾",
          "AffinityResonanceManager.getReactionDamageMultiplier(player)" in (MAIN / "org/tp/tcdex/reaction/ElementReactionEngine.java").read_text(encoding="utf-8", errors="ignore")
          and "AffinityResonanceManager.getEnergyGainMultiplier(player)" in (MAIN / "org/tp/tcdex/energy/ElementEnergyManager.java").read_text(encoding="utf-8", errors="ignore")
          and "AffinityResonanceManager.getChainContributionMultiplier(player)" in (MAIN / "org/tp/tcdex/chain/ChainManager.java").read_text(encoding="utf-8", errors="ignore")
          and "AffinityResonanceManager.getShieldEfficiencyMultiplier(player)" in (MAIN / "org/tp/tcdex/event/ElementalDamageEvents.java").read_text(encoding="utf-8", errors="ignore"))
    affinity_api = (MAIN / "org/tp/tcdex/api/TcdexAffinityAPI.java").read_text(encoding="utf-8", errors="ignore")
    check("元素共鸣 API 已暴露", "getActiveResonances" in affinity_api and "getActiveResonanceIds" in affinity_api)
    check("共鸣/精通表现已接入", "playActivationEffect" in resonance
          and "playUnlockEffect" in (MAIN / "org/tp/tcdex/mastery/ElementMasteryManager.java").read_text(encoding="utf-8", errors="ignore"))
    mastery_json = (MAIN / "org/tp/tcdex/mastery/MasteryJsonLoader.java").read_text(encoding="utf-8", errors="ignore")
    check("精通树 JSON 自定义已实现", "MasteryJsonLoader" in mastery_json
          and "registerTree" in mastery_json and "MasteryBonusType.valueOf" in mastery_json)

    # 5.12 元素精通树
    mastery_dir = MAIN / "org/tp/tcdex/mastery"
    mastery = (mastery_dir / "ElementMasteryManager.java").read_text(encoding="utf-8", errors="ignore")
    tree = (mastery_dir / "ElementMasteryTreeRegistry.java").read_text(encoding="utf-8", errors="ignore")
    node = (mastery_dir / "ElementMasteryNode.java").read_text(encoding="utf-8", errors="ignore")
    check("元素精通树核心已实现",
          all(x in mastery for x in ["addXp", "unlockNode", "getReactionDamageMultiplier", "getEnergyGainMultiplier",
                                     "getChainContributionMultiplier", "getShieldEfficiencyMultiplier", "getBurstDurationMultiplier"])
          and "registerTree" in tree and "getTree" in tree and "record ElementMasteryNode" in node
          and "DEDICATED_NAMES" in tree and "createDedicatedTree" in tree)
    api_mastery = (MAIN / "org/tp/tcdex/api/TcdexMasteryAPI.java").read_text(encoding="utf-8", errors="ignore")
    check("元素精通树 API 已暴露", "TcdexMasteryAPI" in api_mastery and "unlockNode" in api_mastery and "getTree" in api_mastery)
    check("元素精通树已接入战斗系统",
          "ElementMasteryManager.getReactionDamageMultiplier(player" in (MAIN / "org/tp/tcdex/reaction/ElementReactionEngine.java").read_text(encoding="utf-8", errors="ignore")
          and "ElementMasteryManager.getEnergyGainMultiplier(player" in (MAIN / "org/tp/tcdex/energy/ElementEnergyManager.java").read_text(encoding="utf-8", errors="ignore")
          and "ElementMasteryManager.getChainContributionMultiplier(player" in (MAIN / "org/tp/tcdex/chain/ChainManager.java").read_text(encoding="utf-8", errors="ignore")
          and "ElementMasteryManager.getShieldEfficiencyMultiplier(player" in (MAIN / "org/tp/tcdex/event/ElementalDamageEvents.java").read_text(encoding="utf-8", errors="ignore"))

    # 5.13 共鸣 HUD
    packet = (MAIN / "org/tp/tcdex/network/PlayerStateSyncPacket.java").read_text(encoding="utf-8", errors="ignore")
    buff_hud = (MAIN / "org/tp/tcdex/hud/TcdexBuffHud.java").read_text(encoding="utf-8", errors="ignore")
    shield_events = (MAIN / "org/tp/tcdex/shield/PlayerShieldEvents.java").read_text(encoding="utf-8", errors="ignore")
    check("共鸣 HUD 同步已接入",
          "resonanceNames" in packet and "syncResonances" in buff_hud and "AffinityResonanceManager.getActive(player)" in shield_events)

    # 6. 新元素权重池刷新
    em = (MAIN / "org/tp/tcdex/element/ElementManager.java").read_text(encoding="utf-8", errors="ignore")
    esm = (MAIN / "org/tp/tcdex/element/ElementShieldManager.java").read_text(encoding="utf-8", errors="ignore")
    check("ElementManager 刷新动态池", "refreshDynamicElementPools" in em)
    check("ElementShieldManager 刷新动态池", "refreshDynamicElementPools" in esm)
    check("JSON 加载后刷新动态池", "ElementManager.refreshDynamicElementPools()" in loader and "ElementShieldManager.refreshDynamicElementPools()" in loader)

    # 7. 编译
    java_home = find_jdk()
    if java_home is None:
        check(f"找到 JDK {REQUIRED_JDK}", False,
              f"未探测到 JDK {REQUIRED_JDK}；请设置 TCDEX_JAVA_HOME 或 JAVA_HOME 指向 JDK {REQUIRED_JDK} 安装目录")
        check("compileJava --offline 通过", False, f"缺少 JDK {REQUIRED_JDK}，跳过编译")
    else:
        check(f"找到 JDK {REQUIRED_JDK}", True, str(java_home))
        env = dict(os.environ)
        env["JAVA_HOME"] = str(java_home)
        gradlew = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
        proc = subprocess.run(
            [str(gradlew), "compileJava", "--offline"],
            cwd=ROOT, env=env, capture_output=True, text=True, errors="replace", timeout=300
        )
        compile_ok = proc.returncode == 0
        check("compileJava --offline 通过", compile_ok, "" if compile_ok else proc.stdout[-1000:] + proc.stderr[-1000:])

    print()
    if FAILED:
        print(f"共 {len(FAILED)} 项失败: {', '.join(FAILED)}")
        return 1
    print("全部回归检查通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())
