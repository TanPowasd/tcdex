#!/usr/bin/env python3
"""TCDEX 静态回归检查。

本脚本断言的是<b>架构不变量</b>——那些一旦被回退就会重新引入已修复缺陷的代码事实。
每一条检查都对应一个具体的历史缺陷，注释里说明「破坏它会发生什么」。

用法：
    python tools/regression_check.py            # 全部检查 + 编译
    python tools/regression_check.py --no-build # 只做静态检查
"""
from __future__ import annotations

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
PKG = MAIN / "org/tp/tcdex"
GENERATED = ROOT / "src/generated/resources"

REQUIRED_JDK = 17
FAILED: list[str] = []


# ===== 基础设施 =====

def check(name: str, ok: bool, detail: str = "") -> None:
    print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f" -- {detail}" if detail else ""))
    if not ok:
        FAILED.append(name)


def read(rel: str) -> str:
    """读取 org/tp/tcdex 下的源文件；不存在返回空串（由调用方判定）。"""
    path = PKG / rel
    return path.read_text(encoding="utf-8", errors="ignore") if path.is_file() else ""


_BLOCK_COMMENT = re.compile(r"/\*.*?\*/", re.DOTALL)
_LINE_COMMENT = re.compile(r"//[^\n]*")


def code(rel: str) -> str:
    """读取源文件并去掉注释——用于「某写法不应出现」类断言。

    注释里引用旧写法（说明修复了什么）不应让检查失败。
    """
    text = read(rel)
    return _LINE_COMMENT.sub("", _BLOCK_COMMENT.sub("", text))


def exists(rel: str) -> bool:
    return (PKG / rel).is_file()


def all_java() -> list[Path]:
    return list(MAIN.rglob("*.java"))


def files_matching(pattern: str, exclude: set[str] = frozenset()) -> list[str]:
    """返回内容匹配正则的源文件相对路径（排除指定文件名）。"""
    regex = re.compile(pattern)
    hits = []
    for path in all_java():
        if path.name in exclude:
            continue
        if regex.search(path.read_text(encoding="utf-8", errors="ignore")):
            hits.append(str(path.relative_to(ROOT)))
    return hits


# ===== 检查组 =====

def check_dead_code_removed() -> None:
    """已删除的死代码不应回归。"""
    # ElementType：曾是零引用的废弃枚举兼容层
    check("废弃 ElementType 枚举已删除", not exists("element/ElementType.java"))
    # ElementCodec：从未被任何包使用，元素 id 编解码各包自行手写
    check("未使用的 ElementCodec 已删除", not exists("network/ElementCodec.java"))
    # TcdexF：4 个方法中 3 个零引用，射线检测比较器违反 Comparator 契约
    check("TcdexF 已被 util.PlayerTargeting 取代",
          not exists("TcdexF.java") and exists("util/PlayerTargeting.java"))
    # 三个按键类各自重复注册样板
    check("按键类已合并为 client.TcdexKeybinds",
          exists("client/TcdexKeybinds.java")
          and not exists("chain/ChainKeybind.java")
          and not exists("energy/ElementBurstKeybind.java")
          and not exists("transcendence/TranscendenceKeybind.java"))
    # 两个近乎逐行相同的掉落物事件类
    check("资源球事件已合并为 ResourceOrbEvents",
          exists("energy/ResourceOrbEvents.java")
          and not exists("energy/EnergyOrbEvents.java")
          and not exists("energy/LightOrbEvents.java"))


def check_single_implementations() -> None:
    """同一机制只能有一份实现。"""
    # 护盾结算此前有三份副本（玩家路径 / 棱镜路径 / 外部路径），常量与除零保护各不相同
    pipeline = read("shield/ShieldPipeline.java")
    check("护盾结算集中在 ShieldPipeline",
          "public static Result resolve(" in pipeline and "PRISM_MATCH_EFFICIENCY" in pipeline)
    check("外部护盾入口委托 ShieldPipeline",
          "ShieldPipeline.resolve(" in read("shield/ElementalShieldHelper.java"))
    check("玩家伤害路径委托 ShieldPipeline",
          "ShieldPipeline.resolve(" in read("event/ElementalDamageEvents.java"))

    # 元素赋能表此前在爆发灌注与破盾赋能中各写一份 40 行 if/else
    empower = read("shield/ElementEmpowerment.java")
    check("元素赋能表集中在 ElementEmpowerment",
          "applyBurst" in empower and "applyShieldBreak" in empower)
    check("爆发灌注使用赋能表",
          "ElementEmpowerment.applyBurst" in read("energy/ElementEnergyManager.java"))
    check("破盾赋能使用赋能表", "ElementEmpowerment.applyShieldBreak" in pipeline)

    # 攻击元素解析此前有三份（伤害/超越/爆发），对动能与五项之力的判定不一致
    attack = read("weapon/PlayerAttackElement.java")
    check("攻击元素解析集中在 PlayerAttackElement",
          "static Resolved resolve(" in attack and "fiveForces" in attack)
    for name, rel in [("伤害系统", "event/ElementalDamageEvents.java"),
                      ("超越系统", "transcendence/TranscendenceEvents.java"),
                      ("元素能量", "energy/ElementEnergyManager.java")]:
        check(f"{name}使用统一攻击元素解析", "PlayerAttackElement" in read(rel))

    # 匠魂工具遍历样板此前散落 7+ 处
    tools = read("api/TcdexTools.java")
    check("匠魂桥接与派发集中在 api.TcdexTools",
          "foldHeldFloat" in tools and "dispatchHeld" in tools and "allEquipped" in tools)
    check("核心不再依赖 integration.tinkers.TinkersBridgeHolder",
          not files_matching(r"TinkersBridgeHolder"))


def check_damage_semantics() -> None:
    """伤害语义：派生伤害与无敌帧。"""
    sources = read("damage/ModDamageSources.java")
    # 派生伤害标记：反应/关键词/连携伤害不得再触发新反应，否则一次攻击会连锁清空全部附着
    check("存在派生伤害源工厂与判定",
          "derivedElement(" in sources and "isDerivedDamage(" in sources)
    check("反应事件跳过派生伤害",
          "isDerivedDamage" in read("reaction/ElementReactionEvents.java"))
    check("关键词结算跳过派生伤害",
          "isDerivedDamage" in read("event/ElementalStateEvents.java"))
    check("元素适应跳过派生伤害",
          "isDerivedDamage" in read("difficulty/ElementalAdaptationEvents.java"))
    # 超越击杀计能：派生伤害（连携/残响/反应）击杀不得充能，否则一次 AOE 击杀
    # 多只怪让双槽瞬间充满（第 5 遍逻辑检查修复的作弊向量）
    check("超越击杀跳过派生伤害",
          "isDerivedDamage" in read("transcendence/TranscendenceEvents.java"))

    # 无敌帧：AOE 结算后必须释放，否则一次 AOE 让整片敌人免疫一秒内的所有其他伤害
    effects = read("reaction/ReactionEffects.java")
    check("反应伤害工具会释放无敌帧",
          "invulnerableTime = 0" in effects and "damageAround(" in effects)
    check("玩家护盾不再屏蔽全部 TCDEX 伤害",
          "isDerivedDamage" in code("shield/PlayerShieldEvents.java")
          and "isTcdexDamage" not in code("shield/PlayerShieldEvents.java"))

    # 元素崩解：混合爆发必须经 ReactionEffects.damageAround（内部使用派生伤害源）。
    # 破坏它会发生什么：崩解伤害带一手元素身份 → 再次触发元素反应 → 连锁消耗全部附着
    mixin = read("mixin/LivingEntityElementalMixin.java")
    check("元素崩解使用派生伤害源",
          "tcdex$tryElementalDisintegration" in mixin
          and "ReactionEffects.damageAround" in mixin)

    # pure 伤害的 tag：文档承诺真伤，缺 tag 会被护甲与保护附魔削减
    tags = GENERATED / "data/minecraft/tags/damage_type"
    for tag in ("bypasses_armor", "bypasses_invulnerability", "bypasses_effects", "bypasses_enchantments"):
        path = tags / f"{tag}.json"
        check(f"纯粹伤害在 {tag} tag 中",
              path.is_file() and "tcdex:pure" in path.read_text(encoding="utf-8", errors="ignore"))

    # III 档崩解范围必须保底 CATACLYSM_RADIUS：若直接用玩家 radius（引爆半径 4+加成）
    # 会让 6 元素崩解范围缩水到 4-6 格（第 11 遍逻辑检查修复的回归）
    chain = read("chain/ChainManager.java")
    check("崩解范围保底基础半径",
          "effectiveRadius = Math.max(CATACLYSM_RADIUS, radius)" in chain)

    # 原神式增幅：只允许乘算普攻结算链中的当前伤害，绝不能自建伤害源重发 hurt——
    # 一手伤害会立即再触发反应表项，把目标附着连锁清空，增幅反而让反应系统失效
    amplify = read("reaction/GenshinAmplify.java")
    check("增幅规则存在且不重发伤害",
          "tryAmplify(" in amplify and ".hurt(" not in amplify)
    check("增幅挂载于普攻结算链",
          "GenshinAmplify.tryAmplify" in read("event/ElementalDamageEvents.java"))

    # 冻结递增衰减：连续冻结必须逐次缩短且脱冻缓释——否则冰影满层流可无限定身目标
    check("冻结存在递增衰减",
          "TCDEX_FREEZE_FATIGUE_STEP" in mixin and "tcdex$freezeFatigue" in mixin)


def check_reaction_engine() -> None:
    """反应引擎的关键不变量。"""
    engine = read("reaction/ElementReactionEngine.java")
    # 冷却按元素对计：共享单一时间戳会让一条反应锁住同附着元素上的所有其他反应
    check("反应冷却按元素对计时",
          "data.getReactionTime(aura, trigger)" in engine and "markReaction(aura, trigger, now)" in engine)
    status = read("modifier/elemental/ElementStatus.java")
    check("ElementStatus 存储元素对冷却",
          "reactionCooldowns" in status and "getReactionTime(String" in status)
    # chainDepth 必须是递减计数，否则任何 chainDepth>0 都会链到全局上限
    check("chainDepth 逐级递减",
          "remainingDepth" in engine and "Math.min(effective.getChainDepth(), remainingDepth - 1)" in engine)
    # 催化剂先校验后扣除：边扣边校验会在中途失败时白吃资源
    check("催化剂先全量校验后扣除",
          "catalystStatus.aura < catalystCost" in engine
          and engine.index("catalystStatus.aura < catalystCost") < engine.index("data.consumeAura(catalyst, catalystCost)"))
    # 反向反应必须保留增强字段
    registry = read("reaction/ElementReactionRegistry.java")
    check("反向反应保留全部增强字段",
          "reverseOf(" in registry and "reaction.getMinAura()" in registry
          and "reaction.isRequirePlayerSource()" in registry)
    # consumeTrigger 语义是「消耗」而非「要求」：硬校验会让雷月汲取（trigger 为
    # 攻击元素，目标身上通常无附着）永远无法触发（第 2 遍逻辑检查修复的回归）
    check("consumeTrigger 尽力消耗不硬校验",
          "triggerCost = effective.isConsumeTrigger()" in engine
          and "isConsumeTrigger()" in engine
          and "triggerStatus == null || triggerStatus.aura < triggerCost) {" not in engine)
    # CHAIN_CHANGE 触发节流：triggerReactions: true 配置下无节流会形成
    # 攻击→CHAIN_CHANGE→反应→上报→再CHAIN_CHANGE 的无深度计数回路（第 5 遍修复）
    chain = read("chain/ChainManager.java")
    check("CHAIN_CHANGE 触发有节流",
          "CHAIN_CHANGE_THROTTLE" in chain and "last != now" in chain)
    # unregisterReaction 反向清理必须用 reverseFor 构造反向本身，不能用 find()——
    # find 返回催化剂优先的三元，用其 type 卸载会误删三元模块（第 29 遍修复）
    api = read("api/TcdexReactionAPI.java")
    check("unregisterReaction 反向清理不误删三元模块",
          "ElementReactionRegistry.reverseFor(removed)" in api
          and "ElementReactionRegistry.find(reverse.getAuraElement(), reverse.getTriggerElement()) != null" in api)


def check_state_persistence() -> None:
    """状态持久化与生命周期。"""
    # 反应词条：存的是禁用列表，读回时必须重新禁用（旧实现读回时反而启用）
    cap = read("player/reaction/PlayerReactionModifiersCapability.java")
    check("反应词条 NBT 往返语义正确",
          "instance.removeModifier(list.getString(i))" in cap)
    # 连携链：结构化 NBT + 焦点链持久化 + UUID 身份校验
    chain_cap = read("chain/PlayerChainCapability.java")
    check("连携链使用结构化 NBT",
          "TAG_COMPOUND" in chain_cap and "KEY_FOCUS_CHAIN" in chain_cap)
    check("连携焦点目标记录 UUID",
          "putUUID" in chain_cap and "getFocusTargetUuid" in read("chain/IPlayerChainData.java"))
    check("焦点目标解析校验 UUID",
          "expected.equals(living.getUUID())" in read("chain/ChainManager.java"))
    # 世界级静态表必须在维度卸载/服务端停止时清理
    world_state = read("event/TcdexWorldStateEvents.java")
    check("世界级静态状态有生命周期管理",
          all(x in world_state for x in ["clearDimension", "clearAll", "ServerStoppedEvent", "PlayerEvent.Clone"]))
    # 精通节点解锁必须扣经验，否则过门槛后所有节点免费
    check("精通解锁扣除经验",
          "setXp(player, element, xp - node.xpCost())" in read("mastery/ElementMasteryManager.java"))
    # 精英词缀只 roll 一次，否则区块重载会重复叠加 onSpawn 效果
    check("精英词缀只 roll 一次",
          "ROLLED_TAG" in read("difficulty/EliteAffixEvents.java"))
    # 充能效率累加基于基础值，否则圣遗物加成会被永久烙进基础值
    check("充能效率累加基于基础值",
          "getBaseRechargeEfficiency(player) + amount" in read("energy/ElementEnergyManager.java"))
    # lastActionRequestTime（服务端按键节流）必须纳入 NBT 往返，否则重登后
    # 节流时间戳丢失、首个按键包放行（第 15 遍逻辑检查修复）
    check("按键节流时间戳纳入 NBT 往返",
          "KEY_LAST_ACTION_REQUEST" in chain_cap
          and "getLastActionRequestTime()" in chain_cap
          and "setLastActionRequestTime" in chain_cap)


def check_networking() -> None:
    """网络层：方向校验、Dist 守卫、长度上限。"""
    handler = read("network/PacketHandler.java")
    check("包处理有方向校验门",
          "handleOnClient" in handler and "handleOnServer" in handler
          and "NetworkDirection.PLAY_TO_CLIENT" in handler)
    check("S2C 处理经 DistExecutor 守卫", "DistExecutor.unsafeRunWhenOn(Dist.CLIENT" in handler)

    # 每个 S2C 包都必须走 handleOnClient，否则专用服务器会触碰客户端类而崩溃
    s2c = ["PlayerStateSyncPacket", "MonsterShieldSyncPacket", "MonsterAuraSyncPacket",
           "MonsterCombatSyncPacket", "ChainStateSyncPacket", "ChainFeedbackPacket",
           "WorldFloatingTextPacket"]
    for name in s2c:
        check(f"{name} 使用 handleOnClient",
              "PacketHandler.handleOnClient" in read(f"network/{name}.java"))
    c2s = ["ChainActionPacket", "ElementBurstActivatePacket", "TranscendenceActivatePacket"]
    for name in c2s:
        check(f"{name} 使用 handleOnServer",
              "PacketHandler.handleOnServer" in read(f"network/{name}.java"))

    # 集合长度用 varInt 且解码受上限约束（byte 长度在元素超过 255 时会静默错位）
    for name in ["PlayerStateSyncPacket", "ChainStateSyncPacket", "MonsterCombatSyncPacket"]:
        text = read(f"network/{name}.java")
        check(f"{name} 集合长度受限",
              "readBoundedSize" in text and "writeVarInt" in text)

    # 元素 id 解析必须是 O(1)：它在每个包解码路径上
    check("元素解析走注册表哈希索引",
          "ElementRegistry.getElement(id)" in read("element/ElementManager.java"))


def check_security() -> None:
    """作弊/破坏向量。"""
    commands = read("command/TcdexCommands.java")
    check("指令树存在权限判定", "hasPermission(LEVEL_OP)" in commands)
    for cmd in ["setlight", "setlooklight", "setelement", "addxp", "overflow", "age"]:
        # 命令构造后紧跟 requires(op())，缺失即任何玩家可用
        pattern = rf'literal\("{cmd}"\)\s*\.requires\(op\(\)\)'
        check(f"/tcdex …{cmd} 需要 OP", re.search(pattern, commands) is not None)
    check("连携动作包有服务端节流",
          "ACTION_REQUEST_MIN_INTERVAL" in read("chain/ChainManager.java"))
    check("元素爆发有服务端冷却",
          "BURST_COOLDOWN_TICKS" in read("energy/ElementEnergyManager.java"))
    check("急切刀锋突进校验视线",
          "hasClearLineOfSight" in read("integration/tinkers/modifier/melee/EagerEdgeModifier.java"))
    # 客户端队列上限：抵御异常服务端的浮动文字洪泛
    check("世界浮动文字队列有上限",
          "MAX_ENTRIES" in read("hud/FloatingWorldTextHud.java"))


def check_performance() -> None:
    """性能不变量（都对应实测过的热路径）。"""
    # 残响/痕迹：曾用 record + 先删后加重建，两个以上条目直接 CME 崩服
    echo = code("echo/ElementalEchoManager.java")
    check("残响 tick 原地递减不重建列表",
          "--echo.remainingTicks" in echo and "list.add(updated)" not in echo)
    trace = code("element/ElementTraceManager.java")
    check("痕迹按维度分桶且不持有 Level",
          "Map<ResourceKey<Level>, List<Trace>>" in trace and "indexOf" not in trace)
    # 附着广播：曾在每次 add/consume 时对每个元素各发一包
    mixin = read("mixin/LivingEntityElementalMixin.java")
    check("元素附着同步用脏标记批量发包",
          "tcdex$auraDirty" in mixin and "tcdex$flushAuraSync" in mixin)
    check("护盾 getter 不在客户端 roll",
          "tcdex$ensureShield" in mixin and "level().isClientSide" in mixin)
    # DoT 必须吃抗性（旧实现算出 resistance 却丢弃）
    check("DoT 结算乘元素抗性",
          "status.stacks * perStack * TCDEX_DOT_INTERVAL * resistance" in mixin)
    # 光等 HUD：曾每帧对每件匠魂装备做完整 NBT 反序列化
    check("光等 HUD 按 tick 缓存",
          "cachedAttackLight" in read("light/LightLevelClientEvents.java"))
    # 圣遗物属性：曾在每次伤害/每帧各做一次 Curios 能力查询
    check("圣遗物属性按 tick 缓存",
          "StatSnapshot" in read("artifact/ArtifactManager.java"))
    # 词条 NBT：曾每 tick updateStack（完整 NBT 拷贝 + 客户端重同步）
    for name in ["BurningFistsModifier", "KineticTremorsModifier"]:
        text = read(f"integration/tinkers/modifier/melee/{name}.java")
        check(f"{name} 仅在状态变化时写回 NBT", "// 仅计时" in text)
    # 战争旗帜：曾每次伤害事件做一次 8 格玩家扫描
    check("战争旗帜层数按 tick 缓存",
          "STACK_CACHE" in read("integration/tinkers/event/WarBannerEvents.java"))
    # 名字标签：曾在循环里反复 copy 整棵组件树（O(n²)）
    check("附着名字标签线性构建",
          "MutableComponent suffix" in read("hud/ElementAuraHud.java"))


def check_config_and_data() -> None:
    """配置钳制与数据文件完整性。"""
    # ===== 配置重载的线程安全 =====
    # 破坏它会发生什么：Forge 为每个配置文件挂了一个 night-config FileWatcher 线程
    # （ConfigFileTypeHandler$ConfigWatcher），保存 toml 时它直接 fireEvent；
    # 加载阶段 ConfigTracker.loadConfigs 也是「先 fireEvent 再 save()」，save 又命中监视。
    # 于是 Config.onLoad 与游戏线程并发。若 Manager 在共享 HashMap 上 clear() 后重填，
    # 另一线程的 computeIfAbsent/迭代立刻抛 ConcurrentModificationException
    # （实测崩在 ElementResistanceManager.reload，卡在 mod 加载界面进不去游戏），
    # 侥幸不崩时读到半空的表 —— 全部抗性/光等/权重静默塌回默认值。
    config = read("Config.java")
    check("Config.onLoad 串行化", "static synchronized void onLoad(" in config)
    check("HUD 配置字段 volatile", "public static volatile boolean playerShieldHud" in config)

    for name, rel, field in [
        ("元素抗性表", "element/ElementResistanceManager.java", "volatile Map<String, Map<Element, Float>> resistances"),
        ("破盾效率表", "element/ElementShieldManager.java", "volatile Map<String, Map<String, Float>> shieldEfficiencyTable"),
        ("护盾权重表", "element/ElementShieldManager.java", "volatile Map<Element, Integer> shieldWeights"),
        ("充能权重表", "element/ElementManager.java", "volatile Map<Element, Integer> elementWeights"),
        ("怪物光等表", "light/LightLevelManager.java", "volatile Map<String, Integer> monsterBaseLights"),
    ]:
        text = code(rel)
        check(f"{name}为 volatile 快照", field in text)

    # 快照换入的判据：重载路径里不允许出现「共享表 clear()」
    for name, rel in [("元素抗性", "element/ElementResistanceManager.java"),
                      ("元素护盾", "element/ElementShieldManager.java"),
                      ("元素充能", "element/ElementManager.java"),
                      ("光等", "light/LightLevelManager.java")]:
        text = code(rel)
        check(f"{name}重载不就地 clear 共享表", ".clear()" not in text)

    # 元素注册表：注册发生在 Forge 并行 mod 初始化阶段，与读侧遍历并发
    registry = code("element/ElementRegistry.java")
    check("元素注册表用并发容器",
          "new ConcurrentHashMap<>()" in registry and "new HashMap<>()" not in registry)
    # 提供器列表：附属 mod 注册 × 游戏线程迭代
    for name, rel in [("光等提供器", "light/LightLevelManager.java"),
                      ("护盾提供器", "element/ElementShieldManager.java")]:
        check(f"{name}列表用 COW 容器", "CopyOnWriteArrayList" in code(rel))

    # maturityEnd 越过链寿命会让衰退期分母 ≤ 0 → NaN 倍率（伤害被静默丢弃）
    chain = read("chain/ChainManager.java")
    check("时机阶段配置受链寿命钳制",
          "CHAIN_LIFETIME_TICKS - 20" in chain and "Math.max(1, CHAIN_LIFETIME_TICKS - MOMENTUM_MATURITY_END)" in chain)
    # 连携数值由配置线程写、游戏线程读
    check("连携配置数值 volatile",
          "public static volatile int MOMENTUM_GROWTH_END" in chain
          and "public static volatile float TIER_2_MULT" in chain)
    # 引爆伤害不得再被元素数量除（与档位倍率设计意图相反）
    check("引爆伤害不再被元素数量除",
          "totalDamage / elements.size()" not in code("chain/ChainManager.java"))
    # 多元素组合 findFor 必须确定性排序：旧实现返回 HashMap 哈希序，调用方只取前 N
    # 导致「同一条链触发哪个组合」随机（第 1 遍逻辑检查修复）
    multi = read("chain/MultiComboEffectRegistry.java")
    check("多元素组合确定性排序",
          "elements().size()).reversed()" in multi
          and "Comparator.comparing(MultiComboEffect::damage).reversed()" in multi
          and "thenComparing(e -> key(e.elements()))" in multi)
    # 扫描节流时间戳必须是 long（int 在约 24.8 天后溢出使节流失效）
    check("群体扫描节流时间为 long",
          "long getNextGroupScanTime()" in read("chain/IPlayerChainData.java"))

    # 所有注册物品都要有模型与双语条目
    items = re.findall(r'ITEMS\.register\("([a-z_]+)"', read("ModItems.java"))
    check("存在注册物品", bool(items))
    models = GENERATED / "assets/tcdex/models/item"
    missing_models = [i for i in items if not (models / f"{i}.json").is_file()]
    check("所有物品有模型", not missing_models, ", ".join(missing_models))
    for locale in ("en_us", "zh_cn"):
        lang_path = GENERATED / f"assets/tcdex/lang/{locale}.json"
        lang = lang_path.read_text(encoding="utf-8", errors="ignore") if lang_path.is_file() else ""
        missing = [i for i in items if f'"item.tcdex.{i}"' not in lang]
        check(f"所有物品有 {locale} 名称", not missing, ", ".join(missing))
        # 每个元素伤害类型都要有死亡消息，否则玩家看到原始 key
        damage_types = [p.stem for p in (GENERATED / "data/tcdex/damage_type").glob("*.json")]
        missing_deaths = [d for d in damage_types if f'"death.attack.tcdex.{d}"' not in lang]
        check(f"所有伤害类型有 {locale} 死亡消息", not missing_deaths, ", ".join(missing_deaths))


def check_reaction_coverage() -> None:
    """反应表覆盖度：10 个参与反应的元素 = 45 个无序组合。"""
    registry = read("reaction/ElementReactionRegistry.java")
    elements = ["SOLAR", "ARC", "VOID", "STASIS", "STRAND", "MOON", "MISTFLOW", "TIDE", "SINKSTAR", "PRISM"]
    pattern = re.compile(r"ElementReaction\.builder\(Elements\.(\w+),\s*Elements\.(\w+),")
    pairs = {frozenset((a, b)) for a, b in pattern.findall(registry)}
    expected = {frozenset((elements[i], elements[j]))
                for i in range(len(elements)) for j in range(i + 1, len(elements))}
    missing = expected - pairs
    check("45 个无序元素组合全覆盖", not missing,
          ", ".join("+".join(sorted(p)) for p in sorted(missing, key=lambda s: sorted(s))))
    # 月系反向：三元反应需要催化剂，缺二元回落时「先挂月再打电/虚空」找不到任何反应。
    # 同时必须验证三元（含催化剂）与回落<b>共存</b>——旧 bug 是二元回落把三元整条
    # 覆盖删除（同一 (aura, trigger) 键 put 覆盖），月结晶/月感电永远无法触发。
    # 修复后注册表支持同键多候选，两者应同时存在。
    check("月系三元与二元回落共存",
          "Elements.MOON, Elements.ARC, ReactionType.DAMAGE" in registry
          and "Elements.MOON, Elements.VOID, ReactionType.DAMAGE" in registry
          and "catalyst(Elements.TIDE)" in registry
          and "catalyst(Elements.SINKSTAR)" in registry)


# ===== 编译 =====

def jdk_version(home: Path) -> int | None:
    if not any((home / "bin" / n).exists() for n in ("javac", "javac.exe")):
        return None
    release = home / "release"
    if not release.is_file():
        return None
    match = re.search(r'JAVA_VERSION="(\d+)', release.read_text(encoding="utf-8", errors="ignore"))
    return int(match.group(1)) if match else None


def find_jdk() -> Path | None:
    candidates: list[Path] = []
    for var in ("TCDEX_JAVA_HOME", "JAVA_HOME_17_X64", "JAVA_HOME"):
        value = os.environ.get(var)
        if value:
            home = Path(value)
            candidates += [home, home.parent]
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
            if home.is_dir() and jdk_version(home) == REQUIRED_JDK:
                return home
        except OSError:
            continue
    return None


def check_build() -> None:
    java_home = find_jdk()
    if java_home is None:
        check(f"找到 JDK {REQUIRED_JDK}", False,
              f"未探测到 JDK {REQUIRED_JDK}；设置 TCDEX_JAVA_HOME 或 JAVA_HOME")
        return
    check(f"找到 JDK {REQUIRED_JDK}", True, str(java_home))
    env = dict(os.environ, JAVA_HOME=str(java_home))
    gradlew = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    proc = subprocess.run([str(gradlew), "compileJava", "--offline"],
                          cwd=ROOT, env=env, capture_output=True, text=True,
                          errors="replace", timeout=600)
    ok = proc.returncode == 0
    check("compileJava --offline 通过", ok, "" if ok else (proc.stdout[-1500:] + proc.stderr[-1500:]))


def main() -> int:
    print("=== TCDEX 回归检查 ===\n")
    groups = [
        ("死代码清理", check_dead_code_removed),
        ("单一实现", check_single_implementations),
        ("伤害语义", check_damage_semantics),
        ("反应引擎", check_reaction_engine),
        ("状态持久化", check_state_persistence),
        ("网络层", check_networking),
        ("安全与权限", check_security),
        ("性能", check_performance),
        ("配置与数据", check_config_and_data),
        ("反应覆盖度", check_reaction_coverage),
    ]
    for title, fn in groups:
        print(f"--- {title} ---")
        fn()
        print()

    if "--no-build" not in sys.argv:
        print("--- 编译 ---")
        check_build()
        print()

    if FAILED:
        print(f"共 {len(FAILED)} 项失败:")
        for name in FAILED:
            print(f"  - {name}")
        return 1
    print("全部回归检查通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())
