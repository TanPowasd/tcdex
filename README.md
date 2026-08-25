# TCDEX（原命）

> **Forge 1.20.1** 模组  
> 定位：**原神 × 命运2 融合**，并逐步加入属于“原命”自己的原创机制。

TCDEX 以原神式元素反应为战斗核心，以命运2 式光等、护盾、武器构筑为成长框架，同时接入 Tinkers Construct、冰与火、铁魔法等外部 Mod 的软联动。

---

## 目录

- [核心系统](#核心系统)
- [元素体系](#元素体系)
- [元素反应](#元素反应)
- [光等与成长](#光等与成长)
- [玩家机制](#玩家机制)
- [软依赖 / Add 包架构](#软依赖--add-包架构)
- [开发者 API](#开发者-api)
- [配置总览](#配置总览)
- [架构约定](#架构约定)
- [开发与构建](#开发与构建)
- [常见问题](#常见问题)
- [后续自创机制方向](#后续自创机制方向)

---

## 核心系统

| 系统 | 来源参考 | 说明 |
|---|---|---|
| 元素附着 / 元素反应 | 原神 | 目标身上有元素附着，使用另一种元素触发反应 |
| 元素关键词 | 命运2 | 灼烧、冻结、Volatile、Jolt、Sever、Refract 等状态效果 |
| 元素护盾 | 命运2 | 怪物携带元素护盾，破盾效率与攻击元素相关 |
| 光等系统 | 命运2 | 世界光等场、维度/群系偏移、时间压力、伤害修正 |
| 玩家护盾 | 命运2 | 脱战自动回复的蓝色护盾层 |
| 元素能量 / 爆发 | 原神 | 攻击/击杀/受击充能，满能量释放元素爆发 |
| 超越系统 | 原神 × 命运2 | 光暗双能量，接近原创“子职业”机制 |
| 失衡 / 破绽 | 原创 | 积累失衡值，破绽后进入处决/易伤窗口 |
| 元素残响 | 原创 | 元素攻击留下残响，可被后续攻击引爆 |
| 元素适应 | 原创 | 怪物会逐渐适应当前常用元素 |
| 圣遗物 | 原神 | Curios 槽位 + 属性加成 |
| Tinkers 词条 | 命运2 × 匠魂 | 武器元素化、光等、催化、元素精通等 |

---

## 软依赖 / Add 包架构

TCDEX 核心不强制依赖任何外部 Mod。当前除 Curios（圣遗物槽位）外，其余外部联动均为可选 Add 包。

| 外部 Mod | Add 包 | 状态 |
|---|---|---|
| Tinkers Construct | `integration.tinkers` | 已实现，`tconstruct` / `mantle` 为可选 |
| Ice and Fire | `integration.iceandfire` | 已实现，可选 |
| Iron's Spellbooks | `integration.irons_spellbooks` | 已实现，可选 |
| JEI | `integration.jei` | 计划中 |
| Curios | `integration.curios` | 当前仍为强制依赖，后续可改软 |

未安装对应 Mod 时，对应 Add 包不会初始化，不会影响 TCDEX 核心功能。

### 统一 Add 包生命周期

所有外部联动通过统一接口注册：

- `ITcdexIntegration`
- `TcdexIntegrationRegistry`
- `TcdexIntegrationBuilder`

```java
TcdexIntegrationBuilder.builder("mymod")
        .displayName("My Mod")
        .shouldLoad(() -> ModList.get().isLoaded("mymod"))
        .onInit(bus -> { /* 注册事件、桥接 */ })
        .onCommonSetup(event -> { /* 跨 Mod 初始化 */ })
        .onServerStarting(event -> { /* 服务端启动 */ })
        .register();
```

查询当前活跃联动：

```java
List<ITcdexIntegration> active = TcdexIntegrationRegistry.getActive();
boolean hasTinkers = TcdexIntegrationRegistry.isModIntegrated("tconstruct");
```

---

## 元素体系

### 元素类型

TCDEX 当前包含以下元素：

| 元素 | 英文 ID | 定位 |
|---|---|---|
| 烈日 | `solar` | 灼烧 DoT、引爆、高伤害 |
| 电能 | `arc` | 连锁闪电、致盲、增幅 |
| 虚空 | `void` | Volatile 爆炸、Weaken、Devour |
| 冰影 | `stasis` | 减速、冻结、Shatter |
| 缚丝 | `strand` | 削弱、悬挂、织甲 |
| 月 | `moon` | 月蚀标记、暗影伤害、特殊反应 |
| 罡流 | `mistflow` | 扩散、位移、聚怪 |
| 水 | `tide` | 潮湿、反应媒介 |
| 落星 | `sinkstar` | 重力、聚怪、结晶护盾 |
| 棱镜 | `prism` | Boss 专属特殊元素，强化反应 |

### 元素关键词

元素状态不只用于反应，也会触发命运2 风格关键词：

| 关键词 | 效果 |
|---|---|
| 灼烧 | 持续 DoT，满层引爆 |
| 冻结 | 减速至冻结，冻结中受击 Shatter 增伤 |
| Volatile | 虚空标记受击爆炸 |
| Jolt | 电弧连锁闪电并致盲 |
| Sever | 带缚丝标记的敌人造成伤害降低 |
| Weaken | 带虚空标记目标受到的伤害提高 |
| Refract | 棱镜标记受击折射溅射 |
| 月蚀 | 月标记持续暗影伤害，可被光能净化 |

---

## 元素反应

### 反应模型

TCDEX 使用原神式“附着量 / 消耗 / 冷却”模型：

1. 元素攻击会给目标叠加元素附着量。
2. 当目标已有元素 A，再次受到元素 B 攻击时，尝试查找 A+B 反应。
3. 如果满足附着量、冷却、催化剂等条件，则消耗附着并触发反应。
4. 反应由 `ElementReactionModule` 执行，支持伤害、控制、增幅、护盾、扩散、诅咒、汲取、增益、新星、净化、生机十一类。

### 反应类型

| 类型 | 说明 |
|---|---|
| `DAMAGE` | 造成额外伤害，可带小范围 AOE |
| `CONTROL` | 减速、虚弱、停止寻路、击退/聚怪等 |
| `AMPLIFY` | 给攻击者提供伤害增益 |
| `SHIELD` | 给攻击者/目标提供临时吸收盾 |
| `DIFFUSION` | 把元素扩散到周围敌人 |
| `CURSE` | 给目标施加虚弱/缓慢/中毒等负面状态 |
| `LEECH` | 对目标造成伤害并治疗/强化来源 |
| `BUFF` | 给来源或友方施加正面状态 |
| `NOVA` | 小范围爆发，带伤害与向外击退 |
| `PURIFY` | 清除常见负面状态并短暂提供伤害抗性 |
| `VITALITY` | 治疗来源/目标并附加再生 |

### 默认反应覆盖

默认反应表已覆盖全部 **45 个无序元素组合**，并包含两个高优先级三元反应：

- 月 + 虚空 + 落星 → 月结晶（护盾）
- 月 + 电能 + 水 → 月感电（伤害）

所有二元反应会自动注册反向，因此任意顺序触发都能生效。自定义反应可通过 `TcdexReactionAPI.registerReaction(...)` 动态注册。

### 反应优先级

- 每个反应都可设置 `priority`。
- 同一目标身上有多种可反应元素时，引擎按优先级从高到低选择。
- 优先级相同时，选择附着量更高的元素。
- 三元反应和棱镜强化反应默认拥有较高优先级。

### 增强触发规则

`ElementReaction.Builder` 新增以下触发控制：

```java
ElementReaction.builder(aura, trigger, ReactionType.CURSE)
        .minAura(0.5f)          // 目标附着量达到该值才触发
        .consumeTrigger(true)   // 触发时同时消耗触发元素的附着
        .requirePlayerSource(true) // 仅玩家来源可触发
        .oneWay(true)           // 只注册当前方向，不自动注册反向
        .build();
```

- `oneWay` 适合在已有反应表占满时补充单向反应，避免覆盖现有双向/三元反应。

### 催化剂增强

`ElementReaction.Builder` 现在支持多催化剂与自定义催化剂消耗：

```java
ElementReaction.builder(aura, trigger, ReactionType.NOVA)
        .addCatalyst(Elements.SINKSTAR)
        .addCatalyst(Elements.MOON)
        .addCatalyst(Elements.MOON)
        .catalystCost(0.75f) // 每个催化剂消耗量；0 = 自动按 auraCost * 0.5
        .chainDepth(2)        // 反应成功后，用施加的元素继续连锁触发最多 2 次
        .build();
```

- 目标必须同时拥有全部催化剂附着才会触发；
- 每个催化剂会按 `catalystCost`（或默认值）分别消耗并进入反应冷却；
- `chainDepth` 控制反应链：当反应触发了 `applyElement` 时，会尝试用该元素继续触发后续反应，最大深度防递归。

### 反应数值调整

反应触发后会经过一套完整的数值修正管线：

```text
基础反应数值
  → Tinkers REACTION Hook
  → 武器催化
  → 元素精通
  → 模块 modifyDamage / modifyDuration / modifyRadius
  → 实际生效数值
```

因此元素精通、匠魂词条和武器催化都会真实影响反应强度。

---

## 光等与成长

### 光等系统

命运2 风格光等，用于修正玩家与怪物之间的伤害倍率。

- 每个匠魂工具/盔甲会根据材料阶级、强化等级和灌注计算光等。
- 普通武器有统一的基础光等。
- 怪物有基础光等，并按世界光等场、维度、群系、距离、时间压力动态调整。
- 光等差距会修正：
  - 玩家对怪物造成的伤害；
  - 怪物对玩家造成的伤害。

### 成长路线

- 光等：提升装备、灌注“光之精华”、探索高光等区域。
- 元素精通：提升元素反应伤害、范围、持续，并降低冷却和附着消耗。
- 圣遗物：提供属性、光等、元素精通、充能效率、护盾加成。
- 元素能量：通过攻击、击杀、受击充能，满能量释放元素爆发。

---

## 玩家机制

| 机制 | 说明 |
|---|---|
| 玩家护盾 | 脱离战斗后自动快速回复，可被元素状态削弱回复速度 |
| 元素能量 | 单一通用能量条，满 100 后释放当前武器元素爆发；爆发后获得对应元素灌注增益 |
| 超越 | 光/暗双能量，激活后临时增强攻击，并可配合元素爆发触发棱镜融合爆发 |
| 失衡 / 破绽 | 战斗中积累失衡值，满值进入破绽窗口 |
| 元素残响 | 元素攻击留下残响，可引爆造成额外伤害 |
| 元素适应 | 怪物会逐渐抵抗频繁使用的元素 |
| HUD | 玩家护盾条、Buff 列表、元素能量条、怪物护盾/元素附着显示 |

### 元素爆发灌注

释放元素爆发后，玩家会获得短时“元素灌注”增益：

- 烈日：伤害提升 + 火焰抗性
- 电能：移速 + 伤害提升
- 虚空：伤害提升 + 吸收盾
- 冰影：伤害抗性 + 短暂减速（冰影护体）
- 缚丝：移速 + 伤害提升
- 落星：跳跃 + 伤害抗性
- 罡流：移速 + 缓降
- 月：夜视 + 伤害提升
- 水：水下呼吸 + 伤害抗性
- 棱镜：伤害提升 + 吸收盾
- 动能/动态元素：通用伤害/移速提升


### 破盾者赋能

玩家打破怪物元素护盾时，会获得基于护盾元素的短时增益：

- 烈日护盾：伤害提升 + 火焰抗性
- 电能护盾：移速 + 伤害提升
- 虚空护盾：伤害提升 + 吸收盾
- 冰影护盾：伤害抗性 + 冰影护体
- 缚丝护盾：移速 + 伤害提升
- 落星护盾：跳跃 + 伤害抗性
- 罡流护盾：移速 + 缓降
- 月护盾：夜视 + 伤害提升
- 水护盾：水下呼吸 + 伤害抗性
- 棱镜护盾：伤害提升 + 吸收盾
- 动能/动态元素护盾：通用伤害/移速提升


### 元素共鸣（基于元素亲和）

玩家设置主/副亲和后，会根据元素分类自动激活元素共鸣：

| 共鸣 | 条件 | 效果 |
|---|---|---|
| 光能共鸣 | 主/副亲和均为 LIGHT | 反应伤害 +8% |
| 暗影共鸣 | 主/副亲和均为 DARK | 元素状态时长 +15% |
| 中性共鸣 | 主/副亲和均为 NEUTRAL | 能量获取 +10% |
| 特殊共鸣 | 主/副亲和均为 SPECIAL | 破盾效率 +10% |
| 光暗共鸣 | 同时拥有 LIGHT 与 DARK | 反应伤害 +12% |
| 棱镜回响 | 亲和中包含棱镜 | 破盾效率 +10% |
| 月之回响 | 亲和中包含月 | 反应伤害 +5%，连携贡献 +10% |
| 原命共鸣 | 主亲和 + 至少两个副亲和 | 反应伤害 +5%，能量获取 +5%，连携贡献 +10% |

查看当前共鸣：

```text
/tcdex affinity show
```

激活的元素共鸣会显示在 **Buff HUD** 左侧（紫色“共鸣·xxx”条目）。

附属 Mod API：

```java
List<AffinityResonanceManager.ActiveResonance> list =
        TcdexAffinityAPI.getActiveResonances(player);
```


### 元素精通树

每个元素拥有可成长的精通树（命令/API 第一版）：

- 通过攻击 / 反应 / 击杀 / 爆发 / 破盾获得该元素经验
- 经验足够后解锁节点
- 节点提供：反应伤害、状态时长、能量获取、连携贡献、破盾效率、爆发灌注时长加成
- 11 个内置元素拥有专属精通树，节点名称与定位各不相同
- 动态元素未注册专属树时使用通用树

命令：

```text
/tcdex mastery show <element>       查看元素精通树与当前解锁
/tcdex mastery addxp <element> <n>  增加元素精通经验
/tcdex mastery unlock <element> <node>  解锁节点
```

API：

```java
TcdexMasteryAPI.getXp(player, element);
TcdexMasteryAPI.addXp(player, element, 10);
TcdexMasteryAPI.unlockNode(player, element, "solar_offense_1");
TcdexMasteryAPI.getTree(element);
```

经验来源：

| 行为 | 经验 |
|---|---|
| 攻击 | 3 |
| 触发反应 | 4（两个参与元素） |
| 连携行为 | 2 |
| 击杀 | 10 |
| 释放爆发 | 15 |
| 打破护盾 | 12 |


### 精通树 JSON 自定义

将 JSON 放入 `config/tcdex-mastery/*.json`：

```json
{
  "element": "solar",
  "nodes": [
    {
      "id": "solar_custom_1",
      "branch": "OFFENSE",
      "tier": 1,
      "name": "自定义烈日精通",
      "description": "烈日反应伤害 +8%",
      "bonus": "REACTION_DAMAGE",
      "value": 0.08,
      "xpCost": 50
    }
  ]
}
```

JSON 加载后会用 `nodes` 覆盖该元素当前精通树，适合附属 Mod / 整合包定制。

### 调试指令

TCDEX 指令树按权限分层：**查询类所有人可用**，**改写世界/角色状态的需要 OP（权限等级 2）**。

所有人可用：

```text
/tcdex getlight                     查询自身光等与准星目标光等
/tcdex element                      查看准星目标护盾、元素附着与状态
/tcdex chain show                   查看连携链（含档位、时机阶段、溢出、冷却）
/tcdex affinity show                查看元素亲和与已激活共鸣
/tcdex mastery show <element>       查看元素精通树与解锁进度
/tcdex mastery unlock <element> <node>   消耗自身经验解锁精通节点
```

需要 OP：

```text
/tcdex setlight <value>             设置主手匠魂装备光等
/tcdex setlooklight <value>         设置准星目标怪物光等
/tcdex setelement <element>         设置主手元素充能武器元素
/tcdex debug light|element|reaction on|off   调试输出开关
/tcdex chain detonate|finisher|clear         主动引爆/终结/清空
/tcdex chain age <ticks>            快进链龄（调试时机倍率）
/tcdex chain overflow <0-30>        设置群体溢出（30 = 满槽升格）
/tcdex mastery addxp <element> <n>  增加元素精通经验
/tcdex affinity primary|secondary   设置元素亲和
```

> 权限分层是必要的：未受限的 `setlooklight` 可以把怪物光等设成 10000 使其近乎不可击杀，
> `mastery addxp` 与 `chain overflow` 则是直接的数值作弊入口。

开启 `reaction` 调试后，每次触发反应会在相关玩家聊天中显示类似：

```text
[TCDEX反应] solar+tide -> DAMAGE | 目标: Zombie
[TCDEX反应] moon+void+sinkstar -> SHIELD | 目标: Ender Dragon
```

---

## 开发者 API

TCDEX 提供面向附属 Mod 的公开 API，核心 API 不依赖 Tinkers Construct。

### 作为依赖引入

```groovy
repositories {
    flatDir { dir 'libs' }
}

dependencies {
    implementation fg.deobf("org.tp:tcdex:${tcdex_version}")
}
```

```toml
[[dependencies.yourmodid]]
modId = "tcdex"
mandatory = false
versionRange = "[1.0.0,)"
ordering = "NONE"
side = "BOTH"
```

如果使用 Tinkers 词条/Hook，再额外声明：

```toml
[[dependencies.yourmodid]]
modId = "tconstruct"
mandatory = false
versionRange = "[3.11.2.166,)"
ordering = "NONE"
side = "BOTH"

[[dependencies.yourmodid]]
modId = "mantle"
mandatory = false
versionRange = "[1.11.104,)"
ordering = "NONE"
side = "BOTH"
```

### 元素 API

入口：`org.tp.tcdex.api.TcdexElementAPI`

常用功能：

```java
// 注册自定义护盾提供器
TcdexElementAPI.registerShieldProvider(entity -> Elements.ARC);

// 护盾黑名单
TcdexElementAPI.addShieldBlacklist("minecraft:slime");

// 权重
TcdexElementAPI.setShieldWeight(Elements.SOLAR, 3);
TcdexElementAPI.setElementWeight(Elements.VOID, 2);

// 读取实体元素数据
IElementalEntity data = TcdexElementAPI.getEntityElementData(entity);
data.addElementState(Elements.SOLAR, 25, 100);

// 查询/注册抗性
TcdexElementAPI.getResistance(entity, Elements.VOID);
TcdexElementAPI.registerResistance("iceandfire:fire_dragon", Elements.SOLAR, 0.3f);

// 元素伤害
DamageSource solar = ModDamageSources.element(attacker, Elements.SOLAR);
```

### 动态元素体系（Element / Elements）

当前已完成全项目从 Java 枚举到动态身份注册表的迁移：

```java
Element element = Elements.SOLAR;
Element custom = ElementRegistry.getElement("solar");
```

- `Element`：动态元素身份，基于字符串 id；
- `Elements`：内置元素常量；
- `ElementRegistry`：动态元素身份注册表；
- `ElementType`：已废弃的兼容层，仅保留给旧 API / 外部附属 Mod；项目内部已全部迁移到 `Element`/`Elements`。

当前可用的元素注册表：

| 注册表 | 作用 |
|---|---|
| `ElementRegistry` | 元素身份 + ElementDefinition |
| `ElementBehaviorRegistry` | 元素行为包 |
| `ElementKeywordRegistry` | 关键词处理器 |
| `ElementBreakEffectRegistry` | 破绽类型效果 |
| `ElementBurstRegistry` | 元素爆发效果 |
| `ElementDamageTypeRegistry` | 元素伤害类型 |

对外 API：

```java
TcdexElementAPI.registerElementIdentity(Element element);
TcdexElementAPI.registerNewElement("mymod:fire", ElementCategory.LIGHT); // 创建并注册全新动态元素
TcdexElementAPI.getElement(String id);
TcdexElementAPI.registerElementBehavior(type, behavior);
TcdexElementAPI.registerElementKeywordHandler(type, handler);
TcdexElementAPI.registerElementBreakEffect(type, effect);
TcdexElementAPI.registerElementBurst(type, effect);
TcdexElementAPI.registerElementDamageType(type, damageType);
```

---

### 完整自定义元素 API

附属 Mod 可以一次注册完整战斗链：元素定义 + 行为 + 处理器 + 关键词 + 破绽 + 爆发 + 伤害类型：

```java
TcdexElementAPI.registerCustomElement(
        CustomElement.builder(Elements.SOLAR, "solar", ElementCategory.LIGHT)
                .displayName("自定义烈日")
                .color(0xFFFFAA00)
                .particle(ParticleTypes.FLAME)
                .stacksPerHit(20f)
                .stateDuration(120)
                .doTPerStack(0.02f)
                .auraPerHit(1.2f)
                .counter(Elements.ARC)
                .addKeyword("ignite")
                .behavior(new MySolarBehavior())
                .processor(new MySolarProcessor())
                .keywordHandler(context -> context.getAmount())
                .breakEffect(new MyBreakEffect())
                .burstEffect((level, player, targets, element) -> {})
                .damageType(ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("tcdex", "solar")))
                .build());
```

单次调用会注册：

- 元素外观与战斗数值
- 元素分类 / 充能资格 / 护盾权重
- 克制关系
- 关键词列表
- `ElementBehavior`
- `ElementEffectProcessor`
- `ElementKeywordHandler`
- `ElementBreakEffect`
- `ElementBurstEffect`
- `ElementDamageTypeRegistry`

也可以分别注册：

```java
TcdexElementAPI.registerElement(definition);
TcdexElementAPI.registerElementBehavior(type, behavior);
TcdexElementAPI.registerElementEffect(type, processor);
TcdexElementAPI.registerElementKeywordHandler(type, handler);
TcdexElementAPI.registerElementBreakEffect(type, effect);
TcdexElementAPI.registerElementBurst(type, effect);
TcdexElementAPI.registerElementDamageType(type, damageType);
```

### JSON 自定义元素

将 JSON 放入：

```text
config/tcdex-elements/*.json
```

示例：

```json
{
  "type": "solar",
  "displayName": "自定义烈日",
  "color": 16744192,
  "particle": "flame",
  "stacksPerHit": 20.0,
  "stateDuration": 120,
  "doTPerStack": 0.02,
  "auraPerHit": 1.2,
  "chargeable": true,
  "shieldWeight": 1,
  "counter": "arc",
  "keywords": ["ignite", "burn"],
  "environment": "fire",
  "keyword": "void",
  "break": "solar",
  "burst": "solar"
}
```

模板字段：

| 字段 | 说明 |
|---|---|
| `type` | 要定制/覆盖的现有元素 id |
| `environment` | `fire` / `slow` / `wet` / `weak` / `arc` / `pull` |
| `keyword` | 关键词模板：`solar` / `void` / `arc` / `stasis` / `strand` / `prism` |
| `break` | 破绽模板：`solar` / `arc` / `void` / `stasis` / `strand` / `moon` / `tide` / `kinetic` |
| `burst` | 爆发模板：`solar` / `arc` / `void` / `stasis` / `strand` / `sinkstar` / `mistflow` |

---

### 元素反应 API

入口：`org.tp.tcdex.api.TcdexReactionAPI`

```java
// 注册自定义反应（自动双向）
TcdexReactionAPI.registerReaction(
        ElementReaction.builder(Elements.SOLAR, Elements.ARC, ReactionType.DAMAGE)
                .damage(10f)
                .radius(2f)
                .cooldown(40)
                .priority(50)
                .oneWay(false)
                .build());

// 查询 / 注销
ElementReaction reaction = TcdexReactionAPI.findReaction(Elements.SOLAR, Elements.ARC);
TcdexReactionAPI.unregisterReaction(Elements.SOLAR, Elements.ARC);

// 手动触发
TcdexReactionAPI.triggerReaction(target, Elements.SOLAR, Elements.ARC, player);

// 附着量
TcdexReactionAPI.addAura(target, Elements.SOLAR, 1.0f, 100);
float aura = TcdexReactionAPI.getAura(target, Elements.SOLAR);
TcdexReactionAPI.consumeAura(target, Elements.SOLAR, 1.0f);
```

### 原命连携 API

入口：`org.tp.tcdex.api.TcdexChainAPI`

```java
// 上报元素行为（可用于自定义技能/装备联动）
TcdexChainAPI.reportElementAction(player, Elements.SOLAR, ElementActionType.SKILL);
TcdexChainAPI.reportElementAction(player, Elements.SOLAR, ElementActionType.SKILL, target);

// 读取连携状态
List<ChainEntry> main = TcdexChainAPI.getMainChain(player);
List<ChainEntry> focus = TcdexChainAPI.getFocusChain(player);
int distinct = TcdexChainAPI.getDistinctElementCount(player);
float group = TcdexChainAPI.getGroupOverflow(player);
int cooldown = TcdexChainAPI.getDetonateCooldown(player);
int buff = TcdexChainAPI.getChainBuffTicks(player);

// 手动触发连携引爆 / 终结技
boolean detonated = TcdexChainAPI.tryDetonate(player);
boolean finished = TcdexChainAPI.tryFinisher(player, target);

// 清空连携
TcdexChainAPI.clearChain(player);

// v2 风险回报模型查询
int tier = TcdexChainAPI.getChainTier(player);          // 0=空链 1=引爆 2=风暴 3=崩解
float momentum = TcdexChainAPI.getMomentumMultiplier(player); // 时机倍率 0.7~1.3
boolean charged = TcdexChainAPI.isOverflowCharged(player);    // 溢出满槽（升格就绪）
float charge = TcdexChainAPI.getOverflowCharge(player);       // 溢出充能进度 0~1
```

行为类型：

| 类型 | 说明 |
|---|---|
| `MELEE` | 元素武器普攻 |
| `SKILL` | 元素技能/法术 |
| `BURST` | 元素爆发 |
| `REACTION` | 触发元素反应 |
| `ECHO` | 元素残响引爆 |
| `SHIELD_BREAK` | 元素护盾破碎 |

### 通用元素链注册 API（TcdexChainRegistry）

附属 Mod 可以注册自定义通用元素链反应和自定义元素行为来源。

#### 注册通用元素链反应

```java
TcdexChainRegistry.registerGenericReaction(
        GenericChainReaction.builder("mymod:void_storm")
                // 自定义匹配条件：例如链中包含虚空和罡流，元素数不少于 3
                .matches(ctx -> ctx.getElements().contains(Elements.VOID)
                        && ctx.getElements().contains(Elements.MISTFLOW)
                        && ctx.getElements().size() >= 3)
                // 触发时机：链变化、引爆、终结都触发
                .triggers(ChainTriggerTime.CHAIN_CHANGE,
                          ChainTriggerTime.DETONATE,
                          ChainTriggerTime.FINISHER)
                // 内置效果：范围伤害 + 触发元素反应
                .effect(new GenericChainEffect(
                        ReactionType.DAMAGE,
                        12.0f,   // damage
                        3.0f,    // radius
                        0,       // duration
                        1.0f,    // intensity
                        false,   // selfBuff
                        true))   // triggerReactions
                // 也可以自定义回调
                .callback(ctx -> {
                    // 附属 Mod 自己的效果逻辑
                })
                .priority(50)
                .build());
```

常用效果类型：

| 类型 | 说明 |
|---|---|
| `DAMAGE` | 范围内伤害 |
| `CONTROL` | 减速/虚弱/自身加速 |
| `SHIELD` | 自身或目标吸收盾 |
| `AMPLIFY` | 自身或目标伤害提升 |
| `DIFFUSION` | 把链上元素扩散到附近敌人 |

高级选项：

- `selfBuff = true`：护盾/增幅/加速作用于玩家自身。
- `triggerReactions = true`：对范围内敌人尝试触发常规元素反应。

触发时机：

- `CHAIN_CHANGE`：链路变化时实时触发。
- `DETONATE`：连携引爆时触发。
- `FINISHER`：命定终结时触发。

#### 注册自定义元素行为来源

让自定义物品/技能自动计入连携链：

```java
TcdexChainRegistry.registerElementActionSource(new ElementActionSource() {
    @Override
    public boolean matches(Player player, ItemStack stack,
                           @Nullable LivingEntity target, Element element) {
        return stack.is(MyItems.MY_ELEMENT_WAND.get());
    }

    @Override
    public ElementActionType getActionType() {
        return ElementActionType.SKILL;
    }
});
```

#### 注册破绽类型化终结技（v2）

目标进入破绽时固化的来源元素（`IElementalEntity#getBreakSource()`）决定命定终结技形态。
附属可注册自定义形态或覆盖内置：

```java
TcdexChainRegistry.registerBreakFinisher(Elements.SOLAR, new BreakFinisher() {
    @Override
    public void execute(ServerLevel level, Player player, LivingEntity target,
                        List<Element> chainElements) {
        target.setSecondsOnFire(5); // 例如：烈日破绽 → 燃尽终结
    }

    @Override
    public String displayName() {
        return "燃尽终结"; // 弹字显示名（null 时使用注册表默认）
    }
});

// 键为 null 时表示「无来源元素」的回落形态；注销并恢复内置：
TcdexChainRegistry.unregisterBreakFinisher(Elements.SOLAR);
```

内置形态：烈日=燃尽、电能=过载、虚空=湮灭、冰影=碎裂、缚丝=绞断、月=月蚀、动能=防御崩坏。

#### 链组合终结技（v2 扩展）

除按破绽来源分派外，还可以按“连携链包含哪些元素”注册终结技：

```java
TcdexChainRegistry.registerChainFinisher(
        List.of(Elements.SOLAR, Elements.VOID),  // 连携链必须包含的元素
        new BreakFinisher() {
            @Override
            public void execute(ServerLevel level, Player player, LivingEntity target,
                                List<Element> chainElements) {
                // 自定义链组合终结效果
            }
        },
        "日湮终结",   // 弹字显示名
        80            // 优先级：数值越大越优先
);

// 自定义/动态元素没有专属终结时，可设置通用回落：
TcdexChainRegistry.setFallbackFinisher(new BreakFinisher() {
    @Override
    public void execute(ServerLevel level, Player player, LivingEntity target,
                        List<Element> chainElements) {
        // 默认会按第一个链元素造成伤害并播放元素粒子
    }
});
```

---

### JSON 简易元素链支持

将 JSON 放入：

```text
config/tcdex-chain/*.json
```

示例 `config/tcdex-chain/example.json`：

```json
{
  "id": "example_void_storm",
  "triggerTimes": ["CHAIN_CHANGE", "DETONATE", "FINISHER"],
  "minElements": 3,
  "maxElements": 6,
  "contains": ["void", "mistflow"],
  "exclude": ["prism"],
  "priority": 50,
  "effect": {
    "type": "DAMAGE",
    "damage": 12.0,
    "radius": 3.0,
    "duration": 0,
    "intensity": 1.0,
    "selfBuff": false,
    "triggerReactions": true
  }
}
```

字段说明：

| 字段 | 说明 |
|---|---|
| `id` | 反应唯一 ID |
| `triggerTimes` | `CHAIN_CHANGE` / `DETONATE` / `FINISHER` |
| `minElements` | 最少不同元素数量 |
| `maxElements` | 最多不同元素数量，0 表示不限 |
| `contains` | 链中必须包含的元素 |
| `exclude` | 链中不能包含的元素 |
| `priority` | 优先级，越大越先触发 |
| `effect.type` | `DAMAGE` / `CONTROL` / `SHIELD` / `AMPLIFY` / `DIFFUSION` |
| `effect.damage` | 伤害 |
| `effect.radius` | 范围 |
| `effect.duration` | 持续 tick |
| `effect.intensity` | 强度/等级 |
| `effect.selfBuff` | 是否作用于玩家自身 |
| `effect.triggerReactions` | 是否触发附近常规元素反应 |

也支持一个文件包含数组，或多个反应：

```json
{
  "reactions": [
    { ... },
    { ... }
  ]
}
```

---

### 光等 API

入口：`org.tp.tcdex.api.TcdexAPI`

```java
int light = TcdexAPI.getItemLightLevel(stack);
TcdexAPI.setItemLightLevel(stack, 60);

int entityLight = TcdexAPI.getEntityLightLevel(entity);
TcdexAPI.setEntityLightLevel(entity, 40);

int attack = TcdexAPI.getPlayerAttackLightLevel(player);
```

附属 Mod 也可以注册自定义光等提供器：

```java
TcdexAPI.registerItemLightLevelProvider(new IItemLightLevelProvider() {
    @Override public boolean canProvide(ItemStack stack) { return true; }
    @Override public int getLightLevel(ItemStack stack) { return 30; }
    @Override public void setLightLevel(ItemStack stack, int value) { }
});
```

### 实体元素状态

所有 `LivingEntity` 都通过 Mixin 注入 `IElementalEntity`：

```java
IElementalEntity data = IElementalEntity.of(entity);

float stacks = data.getElementStacks(Elements.SOLAR);
int duration = data.getElementDuration(Elements.SOLAR);
data.addElementState(Elements.SOLAR, 25, 100);
data.clearElementState(Elements.SOLAR);

Element shield = data.getShieldElement();
float shieldAmount = data.getShieldAmount();
float overflow = data.consumeShield(damage);
```

### 元素反应模块扩展

`ElementReactionModule` 提供完整扩展点：

```java
public class MyReactionModule implements ElementReactionModule {
    @Override
    public ElementReaction getReaction() { return myReaction; }

    @Override
    public boolean canTrigger(ReactionContext context) { return true; }

    @Override
    public void onTrigger(ReactionContext context) {
        ElementReaction effective = context.getReaction();
        // 使用 effective 获取调整后的数值
    }

    @Override
    public float modifyDamage(ReactionContext context, float damage) { return damage * 1.2f; }
    @Override
    public int modifyDuration(ReactionContext context, int duration) { return duration; }
    @Override
    public float modifyRadius(ReactionContext context, float radius) { return radius; }
    @Override
    public float modifyIntensity(ReactionContext context, float intensity) { return intensity; }
    @Override
    public int modifyCooldown(ReactionContext context, int cooldown) { return cooldown; }
    @Override
    public float modifyAuraCost(ReactionContext context, float auraCost) { return auraCost; }
}
```

注册自定义模块：

```java
TcdexReactionAPI.registerReactionModule(new MyReactionModule());
```

---

### Tinkers Construct 词条 / Hook

Tinkers 联动位于 `org.tp.tcdex.integration.tinkers`。

#### TcdexBaseModifier

`TcdexBaseModifier` 一次性实现匠魂 3.11 大量原生 Hook 以及 TCDEX 自定义 Hook。附属 Mod 可以继承它并直接覆写 `modifierXxx()` 方法：

```java
public class MyModifier extends TcdexBaseModifier {

    @Override
    protected float modifierMeleeDamage(IToolStackView tool, ModifierEntry modifier,
                                        ToolAttackContext context, float baseDamage, float damage) {
        return damage * 1.5f;
    }

    @Override
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier,
                                         ToolAttackContext context, float damageDealt) {
        LivingEntity target = context.getLivingTarget();
        if (target != null) {
            IElementalEntity.of(target).addElementState(Elements.SOLAR, 25, 100);
        }
    }
}
```

#### TCDEX 自定义 Hook

| Hook | 用途 |
|---|---|
| `KILLING_HOOK` | 工具击杀回调 |
| `ELEMENTAL_ATTACK` | 调整元素伤害与破盾效率 |
| `SHIELD_BREAK` | 怪物护盾破碎回调/爆炸 |
| `PLAYER_SHIELD` | 调整玩家护盾吸收与回复 |
| `PLAYER_SHIELD_BREAK` | 玩家护盾破碎溢出 |
| `ELEMENTAL_STATE_APPLY` | 调整元素状态层数/时长 |
| `ELEMENTAL_KEYWORD` | 调整关键词伤害/倍率/半径 |
| `KINETIC_ATTACK` | 动能伤害与动能破盾 |
| `REACTION` | 调整元素反应全部参数并回调 |
| `CHAIN` | 调整原命连携积累/引爆/终结技并回调 |

#### 原命连携 Hook（CHAIN_HOOK）

`TcdexBaseModifier` 已自动注册 `TcdexHooks.CHAIN`，子类直接覆写 `modifierXxx`：

```java
public class ChainModifier extends TcdexBaseModifier {

    // 元素行为连携贡献 ×1.5
    @Override
    protected float modifierModifyChainContribution(IToolStackView tool, ModifierEntry modifier,
                                                    Element element, ElementActionType actionType,
                                                    float contribution) {
        return contribution * 1.5f;
    }

    // 连携引爆伤害 +20%
    @Override
    protected float modifierModifyDetonateDamage(IToolStackView tool, ModifierEntry modifier, float damage) {
        return damage * 1.2f;
    }

    // 连携引爆范围 +1
    @Override
    protected float modifierModifyDetonateRadius(IToolStackView tool, ModifierEntry modifier, float radius) {
        return radius + 1.0f;
    }

    // 终结技伤害强化
    @Override
    protected float modifierModifyFinisherDamage(IToolStackView tool, ModifierEntry modifier, float damage) {
        return damage * 1.5f;
    }

    // 引爆后回调：触发自定义联动
    @Override
    protected void modifierOnChainDetonate(IToolStackView tool, ModifierEntry modifier,
                                           LivingEntity player, List<Element> elements,
                                           @Nullable LivingEntity center) {
        // 例如给周围敌人施加自定义效果
    }
}
```

不继承 `TcdexBaseModifier` 时，也可以手动实现 `ChainModifierHook` 并注册：

```java
public class MyChainModifier extends Modifier implements ChainModifierHook {
    @Override
    protected void registerHooks(ModuleHookMap.Builder hookBuilder) {
        super.registerHooks(hookBuilder);
        hookBuilder.addHook(this, TcdexHooks.CHAIN);
    }
}
```

#### 自定义 ModuleHook

附属 Mod 可注册完全自定义的匠魂 Hook：

```java
public interface MyHook {
    default void onMyEvent(IToolStackView tool, ModifierEntry modifier, LivingEntity holder) {}
    record AllMerger(Collection<MyHook> modules) implements MyHook {
        @Override public void onMyEvent(IToolStackView tool, ModifierEntry modifier, LivingEntity holder) {
            modules.forEach(m -> m.onMyEvent(tool, modifier, holder));
        }
    }
}

public final class MyHooks {
    public static final ModuleHook<MyHook> MY_HOOK = ModifierHooks.register(
            new ResourceLocation("yourmodid", "my_hook"),
            MyHook.class, MyHook.AllMerger::new, new MyHook() {});
}
```

#### 词条互斥与依赖

- `ModifierExclusivity`：注册词条互斥。
- `ModifierHelper`：判断前置词条/元素充能。

---

## 配置总览

主要配置文件：`config/tcdex-common.toml`

### 元素与反应

| 配置项 | 说明 |
|---|---|
| `elementReactionsEnabled` | 元素反应总开关 |
| `auraDecayPerTick` | 元素附着自然衰减速度 |
| `monsterElementResistances` | 元素抗性/弱点表 |
| `monsterElementalAttacks` / `monsterElementalAttackChance` | 怪物元素攻击开关与概率 |
| `elementWeight*` | 元素充能随机权重（月/水/棱镜硬排除） |

### 护盾

| 配置项 | 说明 |
|---|---|
| `shieldWeight*` | 各元素护盾生成权重 |
| `shieldBlacklist` | 绝对无护盾（也无元素攻击）的生物 |
| `shieldElementEfficiencies` | 护盾破盾效率表 |
| `prismShield*` | 棱镜盾磨损效率/减免/回复参数 |
| `playerShield*` | 玩家护盾上限比例、脱战延迟、回复速率、元素干扰系数 |

### 光等场

| 配置项 | 说明 |
|---|---|
| `monsterBaseLights` / `defaultMonsterLight` | 怪物光等表与默认值 |
| `worldBaseLight` / `netherLightOffset` / `endLightOffset` / `dimensionLightOffsets` | 世界基线与维度偏移 |
| `biomeBaseLights` / `biomeLightGradients` | 群系基础光等与梯度 |
| `distanceGradientStep` / `distanceGradientCap` | 距离梯度 |
| `daysPerTimeBonus` / `maxTimeBonus` / `timeSpreadStart` / `timeSpreadEnd` | 时间压力 |
| `dealt*` / `taken*` | 光等差伤害修正曲线 |

### 原命连携（风险回报模型）

| 配置项 | 说明 |
|---|---|
| `chainContributionCap` | 单元素贡献上限（防止同元素刷伤害） |
| `chainMomentumGrowthEnd` / `chainMomentumMaturityEnd` | 时机阶段分界（自动钳制在链寿命内） |
| `chainMomentumGrowthMult` / `chainMomentumPeakMult` / `chainMomentumDecayMinMult` | 成长/峰值/衰退倍率 |
| `chainTier2Mult` / `chainTier3Mult` | II/III 档伤害倍率 |
| `chainUpgradedDamageMult` / `chainUpgradedRadiusBonus` / `chainUpgradedAreaScale` | 升格（溢出满槽）强化 |
| `chainOutOfCombatClearTicks` | 脱战自动溃散时间 |
| `chainGroupScanInterval` | 群体溢出扫描节流间隔 |

### HUD

| 配置项 | 说明 |
|---|---|
| `playerShieldHud` / `playerBuffHud` / `playerBuffHudImmersive` | 玩家护盾条与 Buff 列表 |
| `monsterShieldHud` / `monsterAuraHud` / `monsterBreakHud` | 怪物护盾/附着/破绽显示 |
| `elementEnergyHud` | 元素能量条 |
| `chainTimelineHud` / `chainTitleHud` / `chainWorldTextHud` / `chainHudMinimal` / `chainHudYOffset` | 连携时间轴、弹字、世界文字与极简模式 |
| `showLightHud` / `debugLightDamage` | 光等 HUD 与调试输出 |

---

## 架构约定

以下约定是重构后的**硬性不变量**，由 `tools/regression_check.py` 静态断言。
改动这些区域前请先读脚本里对应检查项的注释——每一条都对应一个已修复的真实缺陷。

### 单一实现

| 机制 | 唯一实现处 |
|---|---|
| 怪物元素护盾结算 | `shield.ShieldPipeline` |
| 元素 → 短时增益映射 | `shield.ElementEmpowerment` |
| 玩家攻击元素解析 | `weapon.PlayerAttackElement` |
| 匠魂桥接与词条派发 | `api.TcdexTools` |
| 反应伤害与范围效果 | `reaction.ReactionEffects` |
| 命运2 关键词结算 | `element.ElementKeywordRegistry` |

### 伤害分类

| 工厂方法 | 语义 |
|---|---|
| `ModDamageSources.element` | 一手元素攻击，**会**触发元素反应、计入元素适应 |
| `ModDamageSources.derivedElement` | 元素系统自身派生（反应/关键词/连携/残响），带元素身份但**不再**触发反应 |
| `ModDamageSources.kinetic` | 无元素词条的动能攻击 |
| `ModDamageSources.pure` | 真伤：无视护甲/无敌帧/效果/附魔 |
| `ModDamageSources.scorch` | DoT 专用：无视无敌帧，不参与关键词与反应结算 |

任何 AOE 伤害在结算后都必须 `target.invulnerableTime = 0`，否则一次 AOE 会
让范围内所有敌人在一秒内免疫其他全部伤害（包括玩家普攻）。

### 服务端权威

- 客户端按键只发送请求包，全部条件（能量/冷却/链状态/目标合法性）在服务端校验；
- S2C 包统一走 `PacketHandler.handleOnClient`（方向校验 + `DistExecutor`），
  C2S 走 `handleOnServer`；
- 集合长度用 varInt 并在解码侧受上限约束。

### 世界级静态状态

连携领域、元素残响、元素痕迹、各 UUID 缓存都是服务端全局静态表，
必须在 `event.TcdexWorldStateEvents` 中登记清理时机（维度卸载 / 服务端停止 / 玩家登出）。

---

## 开发与构建

### 构建

```bash
./gradlew build
./gradlew compileJava
```

需要 **JDK 17**（`build.gradle` 中 toolchain 已固定）。

### 回归检查

```bash
python tools/regression_check.py            # 静态检查 + 编译
python tools/regression_check.py --no-build # 只做静态检查
```

脚本按 10 组断言项目的架构不变量：死代码清理、单一实现、伤害语义、反应引擎、
状态持久化、网络层、安全与权限、性能、配置与数据、反应覆盖度。
每一项都对应一个已修复的真实缺陷，注释里写明「破坏它会发生什么」——
提交前跑一次即可拦住绝大多数回退。

### 数据生成

```bash
./gradlew runData
```

生成结果输出到 `src/generated/resources`（随构建打包，需一并提交）。

### 纹理生成器

项目提供独立纹理生成工具：

```bash
java tools/texturegen/TextureGenerator.java --fluid molten_prism A78BFA
java tools/texturegen/TextureGenerator.java --item prism_ingot A78BFA ingot
```

---

## 常见问题

**Q：TCDEX 未安装时我的 Mod 会崩溃吗？**  
声明 `mandatory = false` 依赖并在调用前判断 `ModList.get().isLoaded("tcdex")` 即可。

**Q：Tinkers 未安装时 TCDEX 会崩溃吗？**  
不会。Tinkers Add 包不会初始化，核心元素反应、光等、护盾等功能不受影响。

**Q：元素状态会存档吗？**  
不会。元素状态是运行时战斗数据，随实体消失；护盾在生成时重新分配。

**Q：我能给玩家施加元素状态吗？**  
可以。玩家也是 `LivingEntity`，`IElementalEntity.of(player)` 可用。

**Q：元素反应数值能自己改吗？**  
可以。通过 `TcdexReactionAPI.registerReaction` 注册或覆盖默认反应，并设置 `priority` / `damage` / `duration` / `radius` / `intensity` / `cooldown`。

**Q：为什么我的反应/引爆伤害「打不出来」？**  
先确认伤害源类型。`LivingEntity#hurt` 会给目标 20 tick 无敌帧，期间所有不带
`bypasses_invulnerability` 的伤害被**静默丢弃**。TCDEX 内部所有 AOE 都在结算后
重置无敌帧；自定义效果若忘了这一步，就会出现「AOE 之后一整秒打不动怪」。

**Q：Curios 是硬依赖还是软依赖？**  
当前是**硬依赖**（`mods.toml` 中 `mandatory = true`），因为 `ArtifactItem` 直接实现
`ICurioItem` 且无条件注册。要改成软依赖必须同时拆分该类并让注册走 `ModList` 判定。

---

## 后续自创机制方向

当前已有不少原创基础（失衡/破绽、元素残响、元素适应、连携风险回报模型）。
候选方向与实现难度评估见对话记录；优先级较高的是：

1. **原命星盘 / 元素回路**：玩家通过元素反应点亮星盘，激活专属共鸣。
2. **元素崩解**：目标同时有 3 种以上元素附着时触发多元素混合爆发。
3. **命定词缀**：怪物根据元素命定改变死亡/击杀策略。
4. **元素方碑 / 世界试炼**：把元素反应扩展到探索和解谜。
5. **圣遗物套装效果**：增强 Build 深度。

---

## 许可证

MIT，见 [LICENSE](LICENSE)。
