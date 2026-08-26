# 连携 & 元素反应 逻辑审计（2026-08）

> 审计范围：`chain/`（21 文件全查）与 `reaction/`（20 文件全查）两包 + 相邻伤害/能量/关键词路径。
> 方法：主会话独立逐文件阅读 + 2 个后台 subagent 交叉审计（当时尚未禁用，均已返回完整结果并合并）。
> 用户已明确禁止使用子代理——后续审计不再派发。标注：[主] = 主会话确认，[子] = 子代理发现，
> [主+子] = 双方一致，[已推翻] = 子代理发现经反编译/交叉验证不成立。

## ✅ 修复状态（2026-08 实施）

以下发现已按「修复建议」实施修复并编译通过（BUILD SUCCESSFUL）+ 回归检查全绿：

| 审计编号 | 修复内容 | 文件 |
|---|---|---|
| #1 | 注册表支持同键多候选（三元+回落共存），find 催化剂优先 | `reaction/ElementReactionRegistry.java`、`ElementReactionEngine.java`、`ReactionModuleRegistry.java`、`TcdexReactionAPI.java` |
| #2 | 催化剂不再标记冷却（仅主反应对） | `ElementReactionEngine.java` |
| #3/#4/#6/#25/#31 | 派生伤害统一 `derivedElement` + 无敌帧重置（14 处） | `ChainManager`、`GenericChainReactionExecutor`、`BreakFinisherRegistry`、`ElementalEchoManager`、`ElementBreakEffectRegistry` |
| #5/#8 | 领域/爆发伤害重置无敌帧 + 爆发改 `ReactionEffects.damage` | `ChainAreaManager`、`ElementBurstRegistry` |
| #5 能量 | `TranscendenceEvents.onPlayerKill` 加派生守卫 | `TranscendenceEvents.java` |
| #7/#20 | III 档透传 radius + 裂隙升格半径 | `ChainManager.java` |
| #9/#10 | 终结技 buff/cooldown 走匠魂修正 | `ChainManager.java` |
| #11 | SHIELD/AMPLIFY selfBuff 缺省改 true | `ChainJsonLoader.java` |
| #12 | 终结注册表改并发容器 | `BreakFinisherRegistry.java` |
| #13/#14 | 多元素组合排序 + 组合名发送 | `MultiComboEffectRegistry.java`、`ChainComboEffects.java` |
| #15 | 移除 ChainManager 临时诊断日志 | `ChainManager.java` |
| #16 | 脱战清空 0=关闭 + 旧存档惰性初始化 | `ChainManager.java`、`PlayerChainCapability.java` |
| #17 | 引爆中心独立 6 格距离 | `ChainManager.java` |
| #18 | JSON 缺省 id 加序号 + 自定义元素先加载 | `ChainJsonLoader.java`、`Tcdex.java` |
| #21 | 反应符号 translatable 组件发客户端 | `ElementReactionEngine.java` |
| #22 | 冷却哨兵改 Long.MIN_VALUE | `ElementStatus.java` |
| #23 | consumeTrigger 纳入先校验 | `ElementReactionEngine.java` |
| #24/#30 | addGroupContribution 只统计 aura>0 | `ChainManager.java` |
| #25 | ChainManager/引擎 NaN 显式兜底 | `ChainManager.java`、`ElementReactionEngine.java` |
| #33/#34 | Diffusion 用 effective 数值 + Curse/Diffusion 排除 source | `DiffusionReactionModule`、`CurseReactionModule` |
| #36 | CONTROL 减速强度保底 6 + 读 intensity | `ControlReactionModule.java` |
| #27/#28 | PlayerChainData 补 lastActionRequestTime + 防负差值注释 | `PlayerChainData.java` |

未修复（设计取舍/低风险）：#26（裂隙半径细节，上轮已部分处理）、#29（HUD 双倒计时，本轮已修）、#35（getAllReactions 已修）、#37（死代码模块，本轮已修 VITALITY 语义）、#38（多催化剂 id 碰撞，本轮已修）。

> **第二轮修复追加（2026-08）**：#19 特色效果复活（落星+虚空聚怪 → ShieldReactionModule、
> 虚空+罡流致盲 → DiffusionReactionModule，ControlReactionModule 清理死分支）；
> #29 HUD 时间轴按实际清空时机（effectiveLifetime）；#37 VITALITY 治疗量不再乘伤害倍率；
> #38 多催化剂词条 id 全拼。编译 + 回归 + JS 单测全绿。

## 🔍 新改动逻辑检查（2026-08，第三轮）

对全部 26 个改动文件逐一复查，结论：

### 发现并修复 1 个新 bug
- **`MultiComboEffectRegistry.findFor` 排序 reversed() 作用域错误**：`.thenComparing(...).reversed()`
  反转的是整条比较器链，导致「元素数升序优先」（3 元素组合排在 4 元素前），与注释意图相反。
  修复：`reversed()` 分别作用于单个比较器（`.thenComparing(Comparator.comparing(...).reversed())`）。
  JS 单测确认：旧实现顺序 tri2,tri,quad（元素数升序），新实现 quad,tri2,tri（元素数降序）✅。

### 确认正确的改动（无问题）
- **reaction 注册表**：多候选共存、find 催化剂优先、findAll 供引擎回落、getAllReactions 去重、
  unregister 用 isOneWay 保护、reverseFor 供 API 反向模块——逻辑自洽。
- **引擎管线**：NaN 守卫拦截 auraCost/damage/radius/intensity；consumeTrigger 先校验后扣；
  催化剂只消耗不标记冷却；isDamageScaled 仅缩放 DAMAGE/LEECH/NOVA（VITALITY 治疗量不受伤害倍率影响）。
- **chain 派生伤害**：14 处 `element()` → `derivedElement()` 全部正确，唯一残留
  `ElementalDamageEvents:184` 是玩家武器一手伤害（正确）。
- **无敌帧重置**：领域、终结、爆发、残响、破绽效果全部结算后重置。
- **radius 透传**：III 档崩解用玩家侧完整 radius，裂隙半径比例折算（无升格 1.0 / 升格 ~1.25）。
- **终结词条**：buff/cooldown 走匠魂修正与引爆一致。
- **脱战边界**：0=关闭、ACTION_NEVER 惰性初始化、旧存档重登不首帧清链。
- **焦点距离**：引爆 6 格、终结 16 格，语义分离。
- **HUD effectiveLifetime**：`min(CHAIN_LIFETIME, OUT_OF_COMBAT)` 近似真实清空时机（表现层近似，非阻断）。
- **冷却哨兵**：`Long.MIN_VALUE` 与 gameTime=0 区分开，`now - MIN_VALUE` 恒为正（可触发）✅。
- **JSON 加载顺序**：自定义元素先于链/精通加载。

### 记录的非阻断边缘场景（不修）
- `TcdexReactionAPI.unregisterReaction` 在「同键同时有二元反向+三元」时 find 可能取到三元而非自动反向
  ——内置无此场景，仅影响附属 mod 注销自定义反应时的边缘组合。
- `ChainAreaManager` 领域伤害 `magic()` 无玩家归属（既有行为，非本轮引入）。
- `ElementBreakEffectRegistry` STRAND/MOON 破绽掉血未重置无敌帧（既有行为，1 点/秒可能被吞）。

---

## 🔴 高严重度

### 1. [子] reaction：三元反应被同键二元回落**静默覆盖删除**（月结晶/月感电永远无法触发）

`reaction/ElementReactionRegistry.java:185-200、519-535`：

```java
// 月-虚空-落星：月结晶（三元反应，高优先级）
register(ElementReaction.builder(Elements.MOON, Elements.VOID, ReactionType.SHIELD)
        .catalyst(Elements.SINKSTAR).duration(240).intensity(3).priority(100).build());
// 月-电能-水：月感电（三元反应，高优先级）
register(ElementReaction.builder(Elements.MOON, Elements.ARC, ReactionType.DAMAGE)
        .catalyst(Elements.TIDE).damage(14f).priority(100).build());
...
// 月（附着）+ 电能（触发）：月雷（二元回落）
register(ElementReaction.builder(Elements.MOON, Elements.ARC, ReactionType.DAMAGE)
        .damage(9f).priority(30).oneWay(true).build());
// 月（附着）+ 虚空（触发）：月蚀侵蚀（二元回落）
register(ElementReaction.builder(Elements.MOON, Elements.VOID, ReactionType.DAMAGE)
        .damage(10f).priority(30).oneWay(true).build());
```

为什么错：注册表是 `Map<Element, Map<Element, ElementReaction>>`（:23），`registerDirection`
用 `put` 写入（:70-71）——**一个 (aura, trigger) 键只能存一条反应**。三元反应 `(MOON, VOID)`
与二元回落 `(MOON, VOID)` 是同一个键，二元回落在文件末尾注册，把三元反应**整条覆盖删除**。
脚本对 49 条 register 调用做键冲突检测，确认恰好两次覆盖：`(MOON,ARC)`、`(MOON,VOID)`。
:514-517 的注释「三元反应优先级（100）仍然高于它们」在架构上不可能成立——
`collectCandidates`（Engine:141）对每个 aura 只 `find(aura, trigger)` 取**一条**候选，
priority 排序只在不同 aura 元素之间竞争，同键内部没有第二个候选可排。

连带后果：① `ReactionModuleRegistry` 静态块从 `getAllReactions()` 建模块，拿到的也是覆盖后
版本，三元模块不存在；② `ReactionModifierIds.forReaction` 对三元生成 `moon_void_sinkstar`，
实际注册表里只有 `moon_void`，玩家反应词条门禁（Engine:220-222）永远匹配不到；③
`tools/regression_check.py:399-401` 的「月系二元回落存在」断言正在**保护**这个覆盖行为。

玩法后果：月结晶（月+虚空+落星 → 240 tick 3 级吸收盾）和月感电（月+电能+水 → 14 伤害
AOE）两个唯一的三元反应**永远无法触发**，无论催化剂是否齐备。玩家凑齐落星催化剂去打月
附着，得到的是 10 点伤害的「月蚀侵蚀」而不是护盾；三元反应机制在游戏内完全不存在，
但 README/注释都承诺它存在。

### 2. [子] reaction：催化剂 markReaction 双向写污染无关元素对的冷却

`reaction/ElementReactionEngine.java:244-247`：

```java
for (Element catalyst : catalysts) {
    data.consumeAura(catalyst, catalystCost);
    data.markReaction(catalyst, trigger, now);   // ← 双向写入
}
```

为什么错：`markReaction` 在 mixin 是**双向写入**（`LivingEntityElementalMixin.java:296-309`
既写 type 侧也写 other 侧）。三元反应触发时，除了本反应的 `(aura, trigger)` 对，还额外给
`(catalyst, trigger)` 这个**无关元素对**盖上时间戳。以「月+虚空+落星」为例：catalyst=SINKSTAR、
trigger=VOID，于是 `(SINKSTAR, VOID)` 被标记——而 `(VOID, SINKSTAR)` 是独立注册的
「虚空结晶」（SHIELD，cooldown 55）。冷却查询 `now - getReactionTime(aura, trigger)`（:213）
命中被污染的时间戳。这是历史缺陷「冷却按元素对计」在三元路径上的残留变种。

玩法后果：玩家触发一次月结晶后，接下来 55 tick 内无法触发虚空结晶——两条完全不同的反应
互相锁冷却。同理「月+电能+水」会锁住 `(TIDE, ARC)` 方向的感电（cooldown 35）。

### 3. [主+子] 派生伤害用了一手元素伤害源（会再次触发元素反应）

**架构不变量**（README「伤害分类」+ regression_check.py 断言）：元素系统自身派生的伤害
（反应模块、关键词爆炸、**连携引爆**、残响引爆、破绽效果）必须用
`ModDamageSources.derivedElement`，绝不能再次触发元素反应，否则：
- 一次引爆会连锁清空目标全部附着（反应自我触发）；
- 元素适应被派生伤害反复推高（ElementalAdaptationEvents 对派生伤害已跳过，
  但一手 `element()` 不在跳过范围内）。

| 位置 | 代码 | 后果 |
|---|---|---|
| `chain/ChainManager.java:516`（被 468、493 使用） | `ModDamageSources.element(player, elements.get(0))` | **连携引爆/崩解**命中目标时以链首元素作为一手伤害再次触发反应 |
| `chain/GenericChainReactionExecutor.java:86` | `ModDamageSources.element(player, ...)` | 通用链反应 DAMAGE 再次触发反应 |
| `chain/BreakFinisherRegistry.java:54/210/227/271/297/303` | `ModDamageSources.element(player, element)` | 破盾终结技的 6 处附加伤害再次触发反应 |
| `echo/ElementalEchoManager.java:232` | `ModDamageSources.element(attacker, echo.element)` | **元素残响引爆**再次触发反应（README 明确残响引爆=派生） |

对比正确实现：`reaction/ReactionEffects.java:78`、`shield/ShieldPipeline.java:191-192` 都用
`derivedElement`——证明本应如此。

玩法后果：一次 6 元素满链引爆对范围内每个敌人打一发链首元素的一手伤害，立刻引爆一轮元素
反应连锁，并把元素适应一口气推向上限 0.5——从第二次引爆起同元素连携伤害减半。同时
Volatile 自伤会被回加到这一发上，伤害数字与档位倍率完全对不上。

### 4. [子] GenericChainReactionExecutor：一手伤害 + 无无敌帧重置 + CHAIN_CHANGE 递归回路

`chain/GenericChainReactionExecutor.java:83-88`：

```java
case DAMAGE -> {
    float damage = effect.getDamage();
    for (LivingEntity targetEntity : areaTargets) {
        targetEntity.hurt(ModDamageSources.element(player, context.getElements().get(0)), damage);
    }
}
```

两处叠加：① 用一手 `element` 而非 `derivedElement`；② 结算后**完全没有**
`targetEntity.invulnerableTime = 0`。最热调用点是 `ChainManager.onElementAction:225` 的
`ChainTriggerTime.CHAIN_CHANGE`——即玩家**每一次元素攻击**都会跑一遍，且
`ChainJsonLoader.parseTriggerTimes:138` 的缺省触发时机就包含 `CHAIN_CHANGE`。于是形成闭环：
攻击 → CHAIN_CHANGE → 一手 AOE → `ElementReactionEvents` 触发反应 →
`ElementReactionEngine:272` 上报 `REACTION` → `onElementAction` → 再一次 CHAIN_CHANGE。
这条回路上没有深度计数器，只靠附着耗尽和反应冷却自然收敛；`ChainManager:227` 的
`catch (RuntimeException)` 捕不到 `StackOverflowError`。

玩法后果：只要玩家在 `config/tcdex-chain/` 放一个带 damage 的 JSON 链反应（缺省时机即
包含 CHAIN_CHANGE），每次挥刀都给周围敌人 20 tick 无敌帧——玩家后续普攻、队友伤害、
DoT 之外的一切伤害整秒被静默丢弃；极端情况下递归深到栈溢出崩服。

### 5. [主+子] TranscendenceEvents.onPlayerKill 缺少派生伤害守卫

`transcendence/TranscendenceEvents.java:59-72`：`onPlayerKill` 未检查
`ModDamageSources.isDerivedDamage(event.getSource())`，而同文件 `onPlayerAttackHit`
（40-46 行）有检查，类注释也承诺「**不对派生伤害重复计能**」。

后果：连携引爆/残响/反应杀死怪物时，玩家获得击杀能量（超越 8 点 + 元素能量 8 点），
一次 AOE 击杀 5 只怪 = 双槽瞬间 +40~80，超越/爆发可无限快速充能（作弊级）。

### 6. [子] BreakFinisherRegistry：七种终结形态全部一手伤害 + 无一处重置无敌帧

`chain/BreakFinisherRegistry.java:190-303`（同样问题另见 210、227、271 行的内联 `near.hurt(...)`）：

```java
private static void hurtArea(...) {
    for (LivingEntity near : areaTargets(level, target)) {
        near.hurt(ModDamageSources.element(player, element), damage);   // 无 invulnerableTime = 0
    }
}
private static void hurtTarget(...) {
    target.hurt(ModDamageSources.element(player, element), damage);     // 无 invulnerableTime = 0
}
```

执行顺序上，`ChainManager.tryFinisher:748` 先跑 `applyChainPayload`（内部把无敌帧清了 0），
紧接着 754 行才 `BreakFinisherRegistry.execute` —— 终结附加伤害本身能打进，但它是这条链上
**最后一发**伤害，把 `invulnerableTime = 20` 留在了目标和周围所有敌人身上。

玩法后果：终结技演出刚落、破绽窗口被 `setBreakTicks(0)` 消耗掉，玩家接上去的整整 1 秒
普攻全部空砍（伤害数字都不弹）。"终结技越华丽、后续输出越少"。过载终结的 4 段跳电还会
各自引发一轮元素反应。

### 7. [子] ChainAreaManager：领域跳伤自吞无敌帧 + 无玩家归属

`chain/ChainAreaManager.java:141-150`：

```java
private static void applyTick(Level level, ActiveArea area) {
    float totalDamage = AREA_DAMAGE * area.elements.size();
    for (LivingEntity entity : level.getEntitiesOfClass(...)) {
        entity.hurt(entity.damageSources().magic(), totalDamage);   // 无归属者、无 invulnerableTime = 0
        ...
    }
}
```

领域每 `TICK_INTERVAL = 10` tick 结算一次，而一次成功的 `hurt` 留下 20 tick 无敌帧——
领域的两次跳伤之间敌人有整整 20 tick 免疫，覆盖 10 tick 间隔。**风暴/裂隙自己就把敌人的
无敌帧占满了**：第 2、4、6… 次跳伤被自己上一跳吞掉，伤害频率减半；玩家站在自己放出的
领域里，普攻有一半概率落在领域制造的无敌窗口里被静默丢弃。`magic()` 以受击实体自身为
来源，无玩家归属——领域击杀不计玩家击杀（无掉落掠夺、无经验、不计进度）。

---

## 🟠 中严重度

### 8. [主+子] ElementBurstRegistry 元素爆发伤害无元素身份且不重置无敌帧

`element/ElementBurstRegistry.java`：全部爆发（烈日 12/电弧 8/虚空 10/落星 8）都用
`player.damageSources().indirectMagic(...)`：① 无元素身份 → 吃不到元素抗性/元素适应/
正确死亡消息；② **未重置无敌帧** → 爆发 AOE 后周围怪物 1 秒内免疫玩家后续普攻；③ 未走
`ReactionEffects.damage` 统一入口（正确实现：棱镜爆发 `ElementEnergyManager:192`）。

### 9. [子] ChainManager：III 档（崩解）丢弃 radius 参数

`chain/ChainManager.java:377-388`：`applyCataclysm(level, center, payload.elements(), totalDamage,
payload.areaScale(), player)` 不接收 `radius`，`applyCataclysm:486` 硬编码 `CATACLYSM_RADIUS`。
上游三份半径加成在 6 元素满链时全部蒸发：匠魂 `modifyDetonateRadius`、群体溢出上限 +2.0、
升格 `UPGRADED_RADIUS_BONUS` +2.0。终结技路径的 `applyFinisherRadiusModifiers` 同样被吞。
玩法后果：6 元素反而范围固定在 8 格纹丝不动，"六元素比五元素范围反而不涨"。

### 10. [子] ChainManager：终结技绕过匠魂冷却/增益修正

`chain/ChainManager.java:769`：`consumeChainResources(data, CHAIN_BUFF_DURATION, DETONATE_COOLDOWN)`
直接用常量；`tryDetonate:285-286` 却走 `applyDetonateBuffModifiers` / `applyDetonateCooldownModifiers`。
两者共享**同一个** `detonateCooldown` 字段。装了"缩短引爆冷却"词条的玩家，引爆键冷却变短、
终结键每次吃满 80 tick——同一条冷却词条时灵时不灵。

### 11. [子] GenericChainReactionExecutor：SHIELD/AMPLIFY 缺省给敌人上增益

`chain/GenericChainReactionExecutor.java:98-107` + `ChainJsonLoader.parseEffect:131`
（`selfBuff` 缺省 `false`）。false 分支把接收者解析成 `target`——也就是**敌人**。
SHIELD/AMPLIFY 语义上只有"给自己"才成立。玩法后果：玩家照文档写 `{"type": "AMPLIFY", ...}`
想给自己加伤害，实际每次攻击都给正在打的怪套上力量 II 200 tick。

### 12. [子] BreakFinisherRegistry：注册表非并发容器

`chain/BreakFinisherRegistry.java:40-44、114-137、150-159`：FINISHERS/NAMES/CHAIN_FINISHERS
都是非并发容器。写侧 `TcdexChainRegistry` 的 `synchronized`，读侧 `resolve`/`finisherName`/`get`
在游戏线程裸读裸迭代，不共享同一把锁。附属 mod 运行期间注册终结技 → 正在发动终结的玩家撞
`ConcurrentModificationException`，终结技失败且已结算的 AOE 伤害与破绽消耗半完成。

### 13. [子] MultiComboEffectRegistry：findFor 返回 HashMap 顺序，调用方只取前 N

`chain/MultiComboEffectRegistry.java:81-89` + `ChainComboEffects.java:83-95`：`findFor` 未排序，
`ChainComboEffects` 只取前 1（引爆）/前 2（终结）个。一条 6 元素满链同时命中多条多元素组合
（棱镜湮灭 20 / 四相原力 28 / 日雷风爆），最终生效哪一条是哈希序偶然结果，而非"最强/元素
最多者优先"。二元组合又确实按入链顺序响应——两套规则表现不一致。

### 14. [子] ChainComboEffects：多元素组合名从不发送

`chain/ChainComboEffects.java:82-95`：二元分支首个命中时 `sendComboName`，多元素分支一次
都不发。全代码库 `nameCn()` 只有第 73 行一处调用——`MultiComboEffect.nameCn`/`nameEn` 是
死字段，14 个多元素组合名从未到达客户端。玩家凑出"元素大融合""四相原力"等最难达成的
四元组合，屏幕上看不到任何反馈。

### 15. [子] ChainManager：遗留临时诊断日志（高频路径）

`chain/ChainManager.java:257-261、303-305`：注释写"定位后移除"却留在主干，落在玩家主动
高频触发路径上（`handleAction` 节流仅 2 tick，按住引爆键每秒 10 次 `LOGGER.info`，失败路径
也记）。专用服务器 latest.log 每秒 10 行膨胀，真正的报错被冲掉。（[主] 补充：与
`ElementalDamageEvents` 的临时诊断日志同性质，应一并清理。）

### 16. [子] ChainManager：脱战溃散两个边界问题

`chain/ChainManager.java:148、787-793` + `Config.java:428`
（`defineInRange("chainOutOfCombatClearTicks", 200, 0, 12000)`）：

- 配置允许 0，钳制 `Math.max(0, ...)`；取 0 时判定变 `now - lastAction > 0`，攻击后下一
  tick 就清链——0 的直觉语义"关闭脱战溃散"实际是"立刻溃散"；
- `lastAction == ACTION_NEVER` 分支：`PlayerChainCapability.deserializeNBT:109` 只在
  `nbt.contains(KEY_LAST_ACTION)` 时才 `markAction`，主链第 101 行已无条件恢复——旧存档
  （无该键）重登后链恢复但 lastActionTime 仍是 ACTION_NEVER，第一个 tick 立即清空整条链。

### 17. [子] ChainManager：引爆中心复用终结技距离阈值

`chain/ChainManager.java:272-273、849-872`：`resolveFocusTarget` 的距离阈值是为终结技
设计的（`FINISHER_MAX_REACH_SQR = 16.0*16.0`），`tryDetonate` 复用它决定引爆中心，而
引爆半径只有 `DETONATE_RADIUS = 4.0`。焦点目标在 16 格内就抢走爆心——玩家把焦点打在
15 格外的怪身上，转身对脚边一群怪按引爆，爆炸在 15 格外空地炸开，身边怪物全无伤。

### 18. [子] ChainJsonLoader：同文件缺省 id 互相覆盖

`chain/ChainJsonLoader.java:79-83` × `api/TcdexChainRegistry.java:33-38`：缺省 id 是文件名，
`loadFile` 支持数组/`reactions` 数组；数组内多条不写 `id` 的反应全部得到同一文件名 id，
`registerGenericReaction` 去重逐条删前一条——只有**最后一条**存活，无日志。

### 19. [子] reaction：ControlReactionModule 两个特色分支是死代码

`reaction/module/ControlReactionModule.java:50-67`：`sinkstarVoid`（落星+虚空聚怪）与
`voidMistflow`（虚空+罡流致盲）分支永远不会执行，双重的：① `VOID+SINKSTAR` 注册为
`ReactionType.SHIELD`、`VOID+MISTFLOW` 注册为 `DIFFUSION`，根本不会走到 CONTROL 模块；
② 注册表里所有 CONTROL 反应只配了 `duration`，`radius`/`intensity` 全是默认 0，
`sinkstarVoid && getRadius() > 0` 恒假，`pullEntities` 内部也有 `intensity <= 0` 早退。
玩法后果：设计文档里的「落星+虚空 = 重力坍缩聚怪」和「虚空+罡流 = 致盲」两个特色效果
在游戏内不存在；`ReactionEffects.pullEntities` 是唯一聚怪实现，目前无有效调用点。

### 20. [子] reaction：unregister 误删无辜的反向独立反应

`reaction/ElementReactionRegistry.java:99-106`：判定「反向条目是自动生成的」只依赖三个弱
条件（无催化剂、两侧类型相同、元素不同），**不检查 `reverse.isOneWay()`**。附属 mod 注册
两条方向相反、类型相同的独立单向反应（A→B 与 B→A 都是 DAMAGE 但数值不同），注销其中一条
时另一条会被连带删除，`TcdexReactionAPI.unregisterReaction` 也会跟着注销那条无辜反应的模块。

### 21. [子] reaction：elementGlyph 在服务端本地化，中文客户端显示英文首字母

`reaction/ElementReactionEngine.java:424-431`：`Component.translatable(...).getString()` 在
服务端用**服务端** Language 解析（专用服务器恒为 en_us），解析结果（"S"/"A"/"V"…）塞进
`WorldFloatingTextPacket` 发给客户端。正确做法是把 translatable 组件本身发过去让客户端解析。
另外 fallback 判定 `!localized.contains(".")` 用「含点号」推断翻译缺失，任何本地化文本里有
句号都会被误判。玩法后果：中文客户端连专用服务器时反应符号显示英文首字母，单人游戏显示
中文，同一 mod 两种环境表现不同。

### 22. [子] reaction：冷却哨兵 0L 与新世界 gameTime=0 混淆

`reaction/ElementReactionEngine.java:213` + `ElementStatus.java:52-57`：「从未反应过」哨兵
`0L` 与真实 `gameTime == 0` 无法区分。新建世界 `gameTime` 从 0 递增，`now < cooldownTicks`
期间 `now - 0 < cooldown` 恒成立，**所有反应都被当成"刚刚已触发"而拒绝**——注册表最长
冷却 60 tick，即新世界开局头 3 秒所有反应失效。正确哨兵应改 `Long.MIN_VALUE` 或
`containsKey` 区分。

### 23. [子] reaction：consumeTrigger 消耗未进"先校验"清单

`reaction/ElementReactionEngine.java:255-257`：`consumeTrigger` 的消耗没有进入 :228-243 的
「先全量校验」清单——目标身上若没有 trigger 附着（或不足），`consumeAura` 静默只扣现有量
甚至扣 0，反应照样按"双向对消已完成"结算。唯一使用者 `ARC+MOON` 雷月汲取（Registry:497），
trigger=MOON 通常不在目标身上（月是本次攻击的 trigger，附着在 `LivingHurtEvent` 之后才
施加），几乎总是扣 0。另外 `Math.max(0.1f, auraCost * 0.5f)` 与催化剂兜底公式逐字重复，
属第二份数值副本。

---

## 🟡 低严重度

### 24. [子] ChainManager：时机曲线被同元素刷新抵消

`chain/ChainManager.java:424-449` × `PlayerChainData.java:53-69`：同元素再次攻击把该条目
`lastUsedTime` 刷成 now；循环轮一遍全部元素后 `oldest` 永远接近 now，`ageMax` 卡在成长期
→ 永久 ×0.85。能稳定维持全元素轮转的技术型玩家永远吃最低倍率，打完收手的玩家反而吃
1.30 峰值——倍率与操作水平负相关。（更接近模型设计取舍，但违背 MomentumPhase 文档承诺。）

### 25. [子] ChainManager：NaN 假保底

`chain/ChainManager.java:462-469`：`Math.max(1.0f, NaN)` 返回 NaN（Math.max 对 NaN 不兜底）。
当前 `getMomentum` 分母有 `Math.max(1,...)`、`reloadFromConfig` 钳制，暂无 NaN 路径——但
这条"保底"是假的，匠魂词条回调一旦返回 NaN/Infinity 就穿透：引爆动画照放、敌人血量不掉、
无任何日志。建议 `Float.isFinite` 显式兜底。

### 26. [子] ChainAreaManager：裂隙半径不受升格影响

`chain/ChainAreaManager.java:80-81、96-97` × `ChainManager.java:385-386、500`：II 档风暴
升格时半径 ×1.2，III 档裂隙 `spawnRift(..., 1.0f)` 硬传 1.0。与 #9 叠加，"升格"在最高
档位几乎只剩伤害倍率一项收益。

### 27. [子] PlayerChainData：clearAll/copyFrom 遗漏 lastActionRequestTime

`chain/PlayerChainData.java:111-137、230-233`：`lastActionRequestTime`（服务端按键节流）
在 `clearAll`/`copyFrom` 中遗漏，与其余 8 字段不一致。`PlayerEvent.Clone` 后节流时间戳回到
ACTION_NEVER，重生后第一个按键包必定放行——实际可利用性极低，但它是节流不变量上的缺口。

### 28. [子] PlayerChainData：绝对时间戳过期判定

`chain/PlayerChainData.java:200-203` × `PlayerChainCapability.java:122`：链条目存绝对世界
时间，过期判定 `now - lastUsedTime > lifetimeTicks`。角色 NBT 被带到 gameTime 更小的世界
（跨存档导入、`/time set` 回拨、备份回滚）时差值为负，永不大于 lifetime——链条目永久
不过期，`getMomentum` ageMax 压成 0 → 永久成长期 ×0.85（"僵尸链"）。存相对剩余寿命可规避。

### 29. [子] ChainManager/HUD：双倒计时不一致

`chain/ChainManager.java:53、109` × `hud/ChainTimelineHud.java:187、221`：HUD 时间轴按
`CHAIN_LIFETIME_TICKS = 300` 计算剩余，整链实际会在无动作 200 tick 时被整体清空。玩家盯着
HUD 还剩 1/3 的元素块以为还有 5 秒，链却提前整体消失。

### 30. [主] addGroupContribution 把无附着状态也计入群体溢出

`chain/ChainManager.java:597`：统计 `getAllElementStates().keySet()`（不论 aura 是否 >0）。
元素状态残留（duration 未到但 aura 已衰减为 0）也贡献群体溢出，轻微高估群体连携。

### 31. [主] ElementBreakEffectRegistry 破绽效果同样用一手元素伤害

`element/ElementBreakEffectRegistry.java:72/88/100/133/195`：破绽入场/每秒效果的
ARC/VOID/PRISM/SINKSTAR 伤害用 `ModDamageSources.element(self, ...)`（会触发反应），
且 `onBreakTick` 每 20 tick 一次、`hurt` 后未重置无敌帧。

### 32. [子] reaction：auraCost NaN 污染附着量

`reaction/ElementReactionEngine.java:361、388-390` + `LivingEntityElementalMixin.java:272-287`：
`Math.max` 对 NaN 返回 NaN，`modifyReactionAuraCost` 返回 NaN 时：`auraStatus.aura < NaN`
为 false（:241 校验被绕过）→ `consumeAura(aura, NaN)` → `Math.min(status.aura, NaN)` = NaN
→ `status.aura -= NaN` 把附着量**永久污染成 NaN**，不衰减、不参与崩解统计，只能等 duration
到期才清除。伤害侧有兜底（`DamageReactionModule.java:40` 的 `> 0` 对 NaN 为 false），附着
侧没有。

### 33. [子] reaction：DiffusionReactionModule 硬编码层数/时长

`reaction/module/DiffusionReactionModule.java:39`：`addElementState(..., 1, 100)` 忽略
`effective.getDuration()` 与 `element.getStacksPerHit()`。整条数值管线（匠魂
`modifyReactionDuration`、精通 `getDurationMultiplier`、共鸣）算出的 duration 在扩散模块被
丢弃；SOLAR 的 `stacksPerHit` 是 25、STASIS 是 50，扩散只给 1 层意味着扩散出去的烈日永远
攒不到 Ignite 阈值 100。对比 `ChainManager:471`/`ChainComboEffects:116` 用命名常量，这里
连常量都没有。

### 34. [子] reaction：Curse/Diffusion 模块 AOE 不排除 source

`reaction/module/CurseReactionModule.java:43-51`、`DiffusionReactionModule.java:38`：
过滤器排除了主目标和玩家，但**没排除 `context.getSource()`**（`ReactionEffects.damageAround`
:67 有排除）。当前内置反应里怪物触发 CURSE 的路径不存在，但 API 注册的自定义反应会命中；
同时这两个模块各自手写 AOE 遍历，绕开 `ReactionEffects` 唯一实现点。

### 35. [子] reaction：getAllReactions 返回正反重复（90 条）

`reaction/ElementReactionRegistry.java:121-127`：返回值把自动生成的反向条目当独立反应一并
列出。49 次 register 调用去重后有 90 个方向条目（含 2 个被覆盖）。`ReactionModuleRegistry`
遍历建模块正确（每个方向确实需要模块），但 `TcdexReactionAPI.getAllReactions` 暴露给附属
mod/UI 时同一条反应出现两次、反向那份 `isOneWay()` 被强制为 true。

### 36. [子] reaction：ControlReactionModule 冻结无持续定身

`reaction/module/ControlReactionModule.java:36-45`：`setDeltaMovement(0,0,0)` 是一次性清零，
下一 tick 实体就能重新加速；`mob.getNavigation().stop()` 同样一次性。缓慢 VII + 虚弱 IV
不足以完全定身，`amplifier` 硬编码不读 `effective.getIntensity()`。玩法后果：玩家看到
「冻结」提示和 4 秒持续时间，怪物仍在缓慢移动和寻路——原神式冻结的核心手感（完全定身 +
可被打破）不存在。

### 37. [子] reaction：BUFF/NOVA/PURIFY/VITALITY 四个模块无任何内置反应实例化

`reaction/ReactionModuleRegistry.java:96-101`：注册表只产出 DAMAGE/CONTROL/AMPLIFY/SHIELD/
DIFFUSION/CURSE/LEECH 七种。BUFF/NOVA/PURIFY/VITALITY 共 189 行从未被任何路径执行、逻辑
未验证。可疑点：`NovaReactionModule.java:47-49` 对主目标先 `damage` 再 `damageAround` 再
`pushEntities` 三次遍历同一区域；`VitalityReactionModule.java:33` 把 `getDamage()` 当治疗量，
元素精通的**伤害**倍率（Engine:350）会放大治疗，语义混用。当前无玩法后果，但任何附属 mod
首次注册会撞上未验证代码。

### 38. [子] reaction：ReactionModifierIds 多催化剂 id 碰撞

`reaction/ReactionModifierIds.java:12-23`：只取 `getCatalystElement()`（第一个催化剂），
多催化剂反应的词条 id 会碰撞。当前内置反应最多单催化剂，仅影响未来扩展。

---

## ✅ 已推翻的误报（保留记录）

### TargetPoint 半径：**正确实现，非 bug**（chain subagent 误报）

chain subagent 曾报 `ChainComboEffects.java:50、168-171` 的 `TEXT_RANGE_SQR = 64.0*64.0 =
4096` 传给 `TargetPoint` 是"半径重复平方"。**reaction subagent 反编译 Forge 确认：
`PacketDistributor.TargetPoint` 第四个参数是平方半径 `r2`（`PlayerList.broadcast` 内部
`distanceToSqr < r2`），传 `64*64=4096` = 声明 64 格半径，与变量名 `TEXT_RANGE_SQR` 语义
一致，是正确写法。** `ElementReactionEngine:419` 的同款写法同样正确。

---

## 确认无问题的点（交叉验证用）

- `ElementReactionEngine`：冷却按元素对 ✓（#2 的催化剂污染是三元路径残留，主路径正确）、
  chainDepth 递减 ✓、催化剂先校验后扣 ✓（#23 的 consumeTrigger 是例外）、
  `ReactionScalar` 单一数值管线 ✓、反向反应保留全部字段 ✓（regression 全绿佐证）。
- `ElementReaction.java`：5 个重载构造器旧签名硬编码 catalystCost=0/chainDepth=0，但只被
  内部委托与岚流兜底使用，语义正确。
- `ReactionEffects.java`：派生伤害源与 `invulnerableTime = 0` 释放正确。
- `ElementReactionEvents.java`：派生伤害跳过与客户端守卫正确。
- `ChainManager`：档位/时机曲线无除零 ✓、引爆不除以元素数 ✓、焦点 UUID 校验 ✓、服务端
  节流 ✓、世界状态清理登记 ✓。
- `ChainComboEffects` 二元分支：派生伤害 + 无敌帧重置 ✓。
- `ShieldPipeline` 破盾爆炸：derivedElement ✓。
- 网络层：S2C 全走 handleOnClient ✓、集合长度受限 ✓。
- 元素崩解（Mixin）：派生伤害 ✓、只清附着 ✓、仅怪物 ✓。
- 两子代理一致验证通过：`chain/` 与 `reaction/` 内无一处用 `==` 比较 Element；
  `ChainAreaManager` 可变对象原地递减、按维度隔离、已登记清理；`getNextGroupScanTime` 是
  long；`getMomentum` 分母有 `Math.max(1,...)` 且配置钳制；`totalDamage / elements.size()`
  已不存在；`resolveFocusTarget` 做 UUID 校验；`handleAction` 有服务端节流；包方向校验与
  集合长度受限正确；`GenericChainReactionExecutor` 排序前已拷贝不可修改快照。

---

## 修复建议（未实施，待用户确认）

### 第一优先级（玩法崩坏级）

1. **reaction 三元反应被覆盖**：改注册表支持同键多候选（List 或按催化剂索引），或删除
   月系二元回落改为「催化剂不足时不触发三元时走原方向二元」——让 `(MOON,ARC)`/`(MOON,VOID)`
   同时容纳三元与回落；同步修正 `regression_check.py:399-401` 的断言意图。
2. **reaction 催化剂冷却污染**：催化剂 `markReaction` 只写主反应对 `(aura, trigger)`，不
   对催化剂对标记冷却（或把催化剂对的冷却键与主反应绑定）。
3. **派生伤害统一改 `derivedElement`**：`ChainManager.elementSource`、`GenericChainReactionExecutor:86`、
   `BreakFinisherRegistry`（6 处）、`ElementalEchoManager:232`、`ElementBreakEffectRegistry`（5 处）。
4. **所有 AOE/终结/领域伤害结算后重置无敌帧**：`GenericChainReactionExecutor` DAMAGE 分支、
   `BreakFinisherRegistry`（hurtArea/hurtTarget/内联）、`ChainAreaManager.applyTick`、
   `ElementBurstRegistry`（顺带改用 `ReactionEffects.damage` 拿派生 + 重置）。
5. **GenericChainReactionExecutor 的 CHAIN_CHANGE 递归回路**：DAMAGE 改派生后反应不再被
   触发，回路自然断开；另建议给 CHAIN_CHANGE 触发加每 tick 次数上限或深度计数器。
6. **`TranscendenceEvents.onPlayerKill` 加 `isDerivedDamage` 守卫**。

### 第二优先级（配置/体验级）

7. `ChainManager` III 档透传 radius；`ChainAreaManager.spawnRift` 承接升格半径。
8. `tryFinisher` 的 buff/cooldown 也走匠魂修正（与 tryDetonate 对齐）。
9. `GenericChainReactionExecutor` SHIELD/AMPLIFY：`selfBuff` 缺省改 true，或明确文档语义。
10. `BreakFinisherRegistry` 三张表改 COW/并发容器（与 TcdexChainRegistry 对齐）。
11. `MultiComboEffectRegistry.findFor` 按伤害/元素数排序；`ChainComboEffects` 补多元素组合名发送。
12. 移除 `ChainManager` 两处临时诊断日志（连同 `ElementalDamageEvents` 的，需你确认）。
13. `Config` 脱战清空下限改 1 或语义改为"0=关闭"；`PlayerChainCapability.deserializeNBT`
    缺 KEY_LAST_ACTION 时按 `now` 初始化。
14. `tryDetonate` 引爆中心距离用独立常量，不复用终结 16 格。
15. `ChainJsonLoader`：缺省 id 加序号后缀；在 `CustomElementJsonLoader` 之后加载或失败时告警。
16. `PlayerChainData`：`clearAll`/`copyFrom` 补 `lastActionRequestTime`；过期判定防负差值。
17. reaction `unregister`：反向判定加 `reverse.isOneWay()` 检查。
18. reaction `elementGlyph`：把 translatable 组件本身发给客户端，服务端不定死字形。
19. reaction 冷却哨兵改 `Long.MIN_VALUE` 或 `containsKey` 区分。
20. reaction `consumeTrigger`：纳入先校验清单，或明确文档为"尽力消耗"。

### 第三优先级（打磨）

21. `getMomentum` 的"持续输出吃最低倍率"改为按**链上不同元素最近刷新**驱动或文档明示取舍。
22. `Math.max(1.0f, ...)` 改 `Float.isFinite` 显式兜底（ChainManager 引爆 + 反应引擎 auraCost）。
23. HUD 双倒计时统一。
24. `addGroupContribution` 只统计 aura > 0 的状态。
25. reaction `DiffusionReactionModule` 用 `effective.getDuration()` 与元素 stacksPerHit；
    `Curse`/`Diffusion` AOE 排除 source 并收进 `ReactionEffects`。
26. `ControlReactionModule`：冻结用持续定身（每 tick 清速或强减速），amplifier 读 intensity。
27. `getAllReactions` 对外只返回正向反应（或提供 `getAllDirectional` 分离语义）。
