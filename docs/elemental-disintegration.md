# 元素崩解（Elemental Disintegration）

> 本文档记录 TCDEX 原创机制「元素崩解」的设计、实现与验证。
> 对应 README「后续自创机制方向」第 2 项（目标同时有 3 种以上元素附着时触发多元素混合爆发），实现难度 3。

---

## 1. 机制定位

元素崩解叠加在原神式「附着量 / 消耗 / 反应」模型之上，是一种**目标侧的混合爆发**机制：
当目标身上同时存在 **≥3 种元素的附着量**时，附着层过载，一次性消耗全部附着并造成混合元素爆发伤害。

- **不属于元素反应**：不走 `ElementReactionRegistry`，不占用反应冷却，不消耗玩家反应词条；
- **不属于连携**：不需要玩家积累连携链，是目标身上的被动结算；
- **玩法意义**：多元素持续输出（扩散 / 反应链 / 环境附着）的**自然奖励**——
  鼓励玩家交替使用不同元素攻击同一目标，也惩罚「无脑单元素刷怪」。

---

## 2. 触发条件

| 条件 | 值 | 说明 |
|---|---|---|
| 附着元素种类 | ≥ 3（`aura > 0`） | 核心触发条件 |
| 总附着量 | ≥ 2.0 | 防止 3 种元素各剩 0.01 的残留凑数触发（伤害 ≈ 0 却清空附着） |
| 冷却 | 40 tick（2 秒） | 防止持续攻击下每 tick 机关枪触发 |
| 目标 | **仅非玩家实体** | 玩家被围攻 / 环境附着凑满 3 种时不干扰自身的反应玩法 |

---

## 3. 结算流程

```text
实体 tick（服务端）
  ↓
tcdex$tickElementStates 循环结束（迭代器已安全，不在循环体内改集合）
  ↓
tcdex$tryElementalDisintegration(self, level)
  ├─ 前置：排除玩家 / 客户端 / 冷却中
  ├─ 统计：附着元素种类数、总附着量、附着量最高的元素（dominant）
  ├─ 判定：种类 ≥ 3 且 总附着 ≥ 2.0
  ├─ 消耗全部附着：逐元素 aura = 0 + tcdex$broadcastAuraClear（同步客户端 HUD）
  ├─ 混合爆发：ReactionEffects.damageAround(self, self, dominant, 总附着 × 4.0, 半径 3.0)
  └─ 演出：爆炸音效 + 每种被消耗元素的粒子喷发
```

---

## 4. 伤害结算（关键点：派生伤害源）

伤害公式：

```text
伤害 = Σ(各元素附着量) × 4.0
```

经 `ReactionEffects.damageAround` 结算，两件事由它保证：

1. **派生元素伤害源**（`ModDamageSources.derivedElement`）——带元素身份（吃抗性、正确死亡消息），但**不会再触发元素反应**。
   否则爆发本身会立刻引发新的反应，形成无法预期的连锁消耗——这与反应模块 / 关键词爆炸 / 连携引爆 / 残响引爆共用同一语义。
2. **无敌帧释放**——`damageAround` 结算后自动 `invulnerableTime = 0`，不会把周围目标的无敌帧「借走」一整秒导致玩家后续普攻被静默丢弃。

### 伤害身份 = 附着量最高的元素（dominant）

混合爆发是「一坨混合能量」，但伤害源只能带一个元素身份。取附着量最高的元素作为主色，由现场决定：

- 语义自然：崩解吃什么抗性取决于当前附着构成；
- 固有代价：若 dominant 元素的抗性高（如火元素怪崩解时 dominant 恰好是烈日），伤害会被相应削减——这是元素身份语义的一部分，当前接受。

### AOE 过滤

`damageAround` 自动排除 `center` 与 `source`（本实现二者都是崩解目标自身）以及范围内**所有玩家**——崩解不误伤玩家，与破盾爆炸等「命运2 语义」一致。

---

## 5. 数值参数

| 常量 | 值 | 说明 |
|---|---|---|
| `TCDEX_DISINTEGRATION_ELEMENT_COUNT` | 3 | 触发所需附着元素种类数 |
| `TCDEX_DISINTEGRATION_MIN_AURA` | 2.0 | 最小总附着量 |
| `TCDEX_DISINTEGRATION_DAMAGE_PER_AURA` | 4.0 | 每点附着量的伤害系数 |
| `TCDEX_DISINTEGRATION_RADIUS` | 3.0 | 混合爆发半径（格） |
| `TCDEX_DISINTEGRATION_COOLDOWN` | 40L | 冷却（tick，2 秒） |

**典型伤害**：3 元素 × 各 1.0 → 12；持续叠到总附着 6 → 24。

量级对标：二元反应直伤（融化 / 蒸发 14）偏上，低于连携引爆 AOE（半径 4）——消耗 3 种附着资源的回报介于二者之间。

当前为常量实现（与 Mixin 其他 `TCDEX_*` 状态机参数一致，不读 Config）；需要平衡时再抽配置。

---

## 6. 与既有系统的边界

| 系统 | 关系 |
|---|---|
| 元素反应 | 崩解**不消耗反应词条、不占反应冷却**；且崩解伤害是派生源，**不会**触发新反应 |
| 元素关键词（Volatile / Jolt / Sever 等） | 崩解**只清 aura**，保留 `stacks / duration`——关键词标记可继续工作；「附着层过载」≠「元素状态耗竭」 |
| 连携系统 | 崩解是目标侧被动结算，不向玩家连携链上报（与残响引爆等主动行为区分） |
| 元素适应 | 崩解为派生伤害，**不计入元素适应**（与反应 / 关键词 / 连携一致，见 `ElementalAdaptationEvents` 跳过派生伤害） |
| 环境附着 | 水中（水）+ 着火（烈日）+ 元素攻击 = 自然凑满 3 种，怪物可被动崩解 |

---

## 7. 技术实现

- 文件：`src/main/java/org/tp/tcdex/mixin/LivingEntityElementalMixin.java`
- 方法：`tcdex$tryElementalDisintegration`（`@Unique`，仅服务端执行）
- 字段：`tcdex$lastDisintegrationTime`（`long`——世界 `gameTime` 是 long，存 int 约 24.8 天后溢出，冷却会静默失效）
- 调用点：`tcdex$tickElementStates` 的 `while` 循环**结束后**调用
  - 原因：循环体内正在 `Iterator` 遍历 `entrySet`，若在体内清附着 / 删条目会抛 `ConcurrentModificationException`；
  - 崩解自身遍历 `entrySet` 并逐元素清零 `aura`（不改动 Map 结构，只改值），安全。

### 客户端同步坑（实现时发现）

`tcdex$flushAuraSync` 只发送 `aura > 0` 的元素包；若崩解只置脏标记而不发清除包，**客户端 HUD 会残留已清空的附着显示**。
因此清空时对每个被清元素显式调用 `tcdex$broadcastAuraClear(type)`（发送 0 值清除包）——3~5 个元素即 3~5 包，一次性爆发可接受。

### 回归断言

`tools/regression_check.py`「伤害语义」组新增：

```
[PASS] 元素崩解使用派生伤害源
```

断言 Mixin 中存在 `tcdex$tryElementalDisintegration` 且调用 `ReactionEffects.damageAround`。
破坏它会发生什么：崩解伤害带一手元素身份 → 再次触发元素反应 → 连锁消耗全部附着。

---

## 8. 测试重点

1. 给怪物挂 3 种元素附着（交替使用不同元素武器攻击）→ 触发崩解，观察爆炸与粒子；
2. 开启 `/tcdex debug reaction on` 确认崩解伤害**不会**再引发新反应（无 `[TCDEX反应]` 输出）；
3. 3 种元素各剩微量（总附着 < 2.0）→ 不触发；
4. 触发后 2 秒内再次凑满 3 种 → 不触发（冷却生效）；
5. 玩家凑满 3 种附着 → 不触发（仅怪物）；
6. 触发后客户端附着 HUD 立即清除（无残留旧值）；
7. 崩解 AOE 不伤害玩家。

---

## 9. 后续方向

- 数值抽到 `config/tcdex-common.toml`（含总开关）；
- 崩解弹字 / 屏幕反馈（复用 `ChainFeedbackPacket` 或 `WorldFloatingTextPacket`）；
- 按 dominant 元素附加小特效（如烈日主色崩解附带点燃）；
- 与「元素方碑 / 世界试炼」结合：环境刻印 3 种元素触发崩解解谜。
