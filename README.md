# TCDEX（原命）v2 — Clean Architecture

> **Minecraft Forge 1.20.1 (`47.4.21`) · JDK 17 · Parchment Mappings**  
> **定位**：融合《原神》元素附着/反应/精通/爆发与《命运 2》光等压制/元素护盾/状态关键词/超越构筑的硬核动作战斗模组，并沉淀原创**原命交响连携（Chain v3 · 单人独奏套 × 多人战团合奏套双轨引擎）**、**失衡/破绽命定终结技**、**元素残响**与**怪物元素适应**体系。

TCDEX v2 在 **100% 保留原有全部玩法机制、数值曲线、注册 ID、配置文件、按键与指令树** 的前提下，完成了彻底的分层解耦重构：
- **零隐式事件竞态**：全工程 0 个 `@Mod.EventBusSubscriber`，唯一核心战斗管线 [`CombatPipelineOrchestrator`](src/main/java/org/tp/tcdex/combat/CombatPipelineOrchestrator.java) 以确定性顺序驱动伤害、护盾、反应、光等、连携与击杀结算。
- **零外部硬依赖**：`META-INF/mods.toml` 中除 `minecraft` 与 `forge` 外，**Curios、Tinkers Construct、JEI、Ice and Fire、Iron's Spells 'n Spellbooks 全部为 `mandatory = false` 可选软联动**，未安装任意联动模组均可独立启动与完整游玩。
- **极薄 Mixin 与统一状态**：[`LivingEntityHookMixin`](src/main/java/org/tp/tcdex/mixin/LivingEntityHookMixin.java) 压缩至 43 行纯委托；玩家全部状态收敛至单一 [`PlayerCombatProfile`](src/main/java/org/tp/tcdex/state/player/PlayerCombatProfile.java)，怪物状态收敛至 [`EntityElementalComponent`](src/main/java/org/tp/tcdex/state/entity/EntityElementalComponent.java)，全工程零裸 `Entity#getPersistentData()` 散落读写、零静态玩家 UUID 内存泄漏。
- **原子不可变配置快照**：[`TcdexConfig`](src/main/java/org/tp/tcdex/core/config/TcdexConfig.java) 同步解析并整块原子切换 [`ConfigSnapshot`](src/main/java/org/tp/tcdex/core/config/ConfigSnapshot.java)，彻底消除配置热重载并发竞态。

---

## 目录

1. [分层架构概览](#1-分层架构概览)
2. [核心战斗与成长体系](#2-核心战斗与成长体系)
3. [元素、关键词与 45+2 反应矩阵](#3-元素关键词与-452-反应矩阵)
4. [原命交响连携 v3（单人独奏 × 多人合奏）](#4-原命交响连携-v3单人独奏--多人合奏)
5. [可选软联动（Add 包）](#5-可选软联动add-包)
6. [按键与 `/tcdex` 指令](#6-按键与-tcdex-指令)
7. [配置与 JSON 热扩展](#7-配置与-json-热扩展)
8. [附属开发者 API 与 SPI](#8-附属开发者-api-与-spi)
9. [构建、DataGen、GameTest 与回归自检](#9-构建datagengametest-与回归自检)

---

## 1. 分层架构概览

```text
org.tp.tcdex
├── Tcdex.java                  # 唯一模组主入口，显式完成总线挂载、网络、Capability 与软联动引导
├── mixin/                      # 极薄字节码钩子（LivingEntityHookMixin 仅 43 行纯委托）
├── core/                       # 常量、注册表（10 物品 / 3 药水 / 创造栏）、原子配置快照 ConfigSnapshot、工具类
├── api/                        # 稳定对外门面（Elements / Reactions / Chain / Light / Progression）与 SPI 桥接契约
├── state/                      # 纯状态层：PlayerCombatProfile、EntityElementalComponent、LevelCombatCapability、ClientCombatStateCache
├── network/                    # SimpleChannel (PROTOCOL_VERSION="8")，严格校验包方向、DistExecutor 客户端隔离与有界解码
├── domain/                     # 纯领域服务（零外部模组类、零客户端渲染类）：
│   ├── damage/                 #   13 种数据驱动伤害类型、一手 vs 派生伤害区分、AOE 无敌帧统一释放 DamageHelper
│   ├── element/                #   11 种内置元素 + JSON 动态元素、关键词、抗性克制、爆发、环境交互与地面痕迹
│   ├── reaction/               #   45 二元正逆 + 2 月系三元催化反应引擎、11 类反应模块、原神式蒸发/融化增幅
│   ├── shield/                 #   怪物护盾/使徒多层盾/Boss 棱镜再生盾、玩家命运2脱战护盾
│   ├── light/                  #   装备/圣遗物光等评估、世界光等场、光之精华注光、光等差伤害修正曲线
│   ├── chain/                  #   原命交响连携 v3（单人独奏 SoloChainEngine × 多人战团合奏 CoopChainEngine、五大和弦、签名曲目、11 系终结技）
│   ├── difficulty/             #   怪物失衡/破绽窗口、元素适应、6 种精英词缀
│   ├── progression/            #   主/副亲和、个人与队伍共鸣、标量精通、元素精通树、元素能量、光暗超越、双微粒球
│   └── artifact/               #   五部位圣遗物词条与品质随机生成、背包回退/Curios 桥接属性汇总
├── combat/                     # 唯一确定性战斗管线 CombatPipelineOrchestrator 与统一实体 Tick 协调器
├── integration/                # 纯可选软联动层（Tinkers Construct 14 词条+10 Hook+催化、Curios、JEI、冰与火、铁魔法）
├── client/                     # 纯客户端渲染层：3 精简快捷键、命运2《终焉之形》全套 7 组几何 HUD Overlay（DestinyHudStyle）、世界浮动字
├── command/                    # /tcdex 指令树（0 级查询/自身成长 vs 2 级 OP 状态修改/调试）
├── datagen/                    # Forge DataGen（伤害类型、穿透标签、物品模型、条件配方、中英双语本地化）
└── gametest/                   # 服务端自动化 GameTest 套件（TcdexGameTests）
```

**强架构约束（由 `tools/regression_check.py` 自动门禁守护）**：
- `integration/**` 之外 **严禁出现任何第三方模组 import**（`slimeknights.*`、`top.theillusivec4.*`、`mezz.jei.*`、`com.github.alexthe666.*`、`io.redspace.ironsspellbooks.*`）。
- `client/**` 之外 **严禁出现任何客户端渲染类 import**（`net.minecraft.client.*`、`com.mojang.blaze3d.*`）。
- 全工程仅有 `CombatPipelineOrchestrator` 订阅 `LivingHurtEvent` / `LivingDamageEvent` / `LivingDeathEvent`。

---

## 2. 核心战斗与成长体系

| 子系统 | 设计来源 | 核心机制说明 |
|---|---|---|
| **元素附着与反应** | 原神 | 命中叠加附着量，异种元素触发 **45 组二元双向反应 + 2 组月系三元催化反应**，并内置高附着蒸发/融化一手乘区增幅 |
| **元素状态关键词** | 命运 2 | 灼烧引爆（Scorch/Ignite）、减速冻结粉碎（Freeze/Shatter）、虚空易伤爆裂与吞噬（Volatile/Weaken/Devour）、电弧连锁致盲增幅（Jolt/Blind/Amplified）、缚丝切断悬挂织甲（Sever/Suspend/Woven Mail）、棱镜折射与月蚀净化 |
| **怪物元素护盾** | 命运 2 | 同元素 `×0.5`、克制元素 `×3.0`、逆克制 `×0.25`、棱镜 `×2.0`；支持元素使徒多层护盾与 Boss 棱镜脱战再生护盾 |
| **光等压制系统** | 命运 2 | 融合武器/护甲/圣遗物光等与世界光等场（维度、群系、距离梯度、天数压力），双向修正输出与承伤 |
| **玩家脱战护盾** | 命运 2 | 脱战自动充能的外层能量护盾，受自身元素负面状态与词条修正 |
| **元素能量与爆发** | 原神 | 单一 100 点能量池，攻击/反应/击杀/拾取能量球充能，释放当前武器元素专属 AOE 爆发并获得元素灌注增益 |
| **光暗超越** | 命运 2 | 独立积累光能与暗影双槽（各 100），双满激活超越增伤减伤；超越期间释放元素爆发升级为**棱镜融合爆发** |
| **失衡与破绽** | 原创 | 攻击与破盾累积怪物失衡值，满值打入破绽易伤窗口并开放**命定终结技**处决 |
| **怪物适应与精英** | 原创 | 怪物对高频承受的元素逐步产生短期适应抗性；高光等区域自然生成携带 6 类词缀的精英怪 |
| **亲和、共鸣与精通树** | 原创 × 原神 | 1 主亲和 + 2 副亲和触发 8 种个人共鸣及队伍共鸣；标量精通 + 每元素三分支精通树深度定制构筑 |
| **圣遗物系统** | 原神 | 花/羽/沙/杯/冠五部位，自动适配 Curios 饰品栏或主背包携带生效 |

---

## 3. 元素、关键词与 45+2 反应矩阵

### 内置元素一览

| 元素 | ID | 阵营分类 | 可随机充能 | 核心关键词与克制对象 |
|---|---|---|---|---|
| **烈日** | `solar` | `LIGHT` | 是 | 灼烧 DoT、满层引爆（克制 `stasis`） |
| **电能** | `arc` | `LIGHT` | 是 | 连锁闪电、致盲、击杀增幅（克制 `void`） |
| **虚空** | `void` | `LIGHT` | 是 | 虚空爆裂、易伤、击杀吞噬回血（克制 `prism` 以外常规循环） |
| **冰影** | `stasis` | `DARK` | 是 | 渐进减速、冻结定身、受击粉碎（克制 `strand`） |
| **缚丝** | `strand` | `DARK` | 是 | 削弱敌方攻击、满层悬挂、击杀织甲（克制 `sinkstar`） |
| **月** | `moon` | `DARK` | 专属来源 | 月蚀持续暗影伤害、光能净化、三元反应核心 |
| **罡流** | `mistflow` | `NEUTRAL` | 是 | 元素扩散、气流牵引与击退（克制 `solar`） |
| **水** | `tide` | `NEUTRAL` | 专属/环境 | 潮湿媒介、蒸发/冻结/感电/月感电核心 |
| **落星** | `sinkstar` | `NEUTRAL` | 是 | 重力牵引、结晶吸收盾（克制 `mistflow`） |
| **棱镜** | `prism` | `SPECIAL` | 专属词条 | Boss 再生护盾、全元素高优强化反应与折射溅射 |
| **动能** | `kinetic` | `KINETIC` | 伪元素 | 动能震颤、动能虹吸、对动能护盾三倍破盾效率 |

### 反应体系要点
- **全量二元覆盖**：10 种参与反应元素（除 `kinetic` 外）之间的全部 $\binom{10}{2} = 45$ 个无序组合均已内置，且自动注册完整保留字段的反向反应，任意先后挂元素顺序均可触发。
- **高优三元催化反应**：
  - **月结晶**（`moon` + `void` + 催化剂 `sinkstar`，优先级 `100`）：赋予高额多层吸收护盾；
  - **月感电**（`moon` + `arc` + 催化剂 `tide`，优先级 `100`）：大范围高伤连锁雷暴；
  - 当目标缺少对应催化剂时，引擎在预检阶段无损跳过三元候选，自动平滑回落至 `moon + void` / `moon + arc` 二元反应，绝不吞附着或卡冷却。
- **11 类模块化效果**：`DAMAGE`、`CONTROL`、`AMPLIFY`、`SHIELD`、`DIFFUSION`、`CURSE`、`LEECH`、`BUFF`、`NOVA`、`PURIFY`、`VITALITY`。

---

## 4. 原命交响连携 v3（单人独奏 × 多人合奏）

连携系统重构为共享同一「**四槽有序音符谱（Stage I → IV） + 五大正交和弦范式**」乐理、但在操作流转与分工体验上完全独立的**双轨引擎**：

1. **动态战场感知切换（`ChainModeResolver`）**：
   - 默认 `AUTO` 模式下，16 格内仅有自己参战时运行**单人独奏套（`SoloChainEngine`）**（挂机队友绝不阻塞单人连携）；一旦 ≥2 名友方玩家共同交战或队友按 `C` 主动响应，无缝升格并迁移已有音符进入**多人战团合奏套（`CoopChainEngine`）**。
   - 玩家也可随时通过 `/tcdex chain mode <auto|solo|coop>` 切换偏好或锁定纯单人独奏。
2. **五大正交和弦范式（`ChordArchetype`）**：
   - **同素叠唱 · 纯粹咏叹（`MONOCHROME_ARIA`, `D = 1`）**：单色纯化贯通枪与高额失衡削韧，余韵提升同系一手伤害与削韧效率；
   - **双色交响 · 协奏回旋（`DUAL_DUET`, `D = 2` 非光暗）**：领奏铺底 + 收尾强触发反应（`A-B-A-B` 序列额外 `×1.20` 交替加成），余韵附带收尾元素协奏追击；
   - **光暗混成 · 暮光蚀刻（`TWILIGHT_ECLIPSE`, `D = 2` 光+暗或含棱镜）**：引力坍缩聚怪、全元素护盾高效磨损并回复双极超越能量；
   - **三彩协奏 · 元素风暴（`TRIAD_SYMPHONY`, `D = 3`）**：三色螺旋风暴领域与高额元素精通余韵；
   - **万象终章 · 原命崩解（`OMNI_FINALE`, `D = 4` 四异色）**：保底 `8` 格原命裂隙轰炸、引爆全场残响并赋予万象君临全乘区余韵。
   - 凑满 `4/4` 槽开启 `4s` **黄金华彩窗口（Cadenza `×1.25`）**，仅设正向时机奖励，彻底废除旧版蓄势惩罚与衰变负反馈。
3. **单人独奏套 vs 多人战团合奏套**：
   - **单人独奏套**：空谱首击直铸首音、`3s` 切武变奏冲击（`SWAP` 高光音符）、触发元素反应逆向吸纳异色基底光环（`REACTION`）、破盾剥离（`SHIELD_BREAK`）、雨水/残响环境汲取，≥2 槽随时按 `C` 自由奏响；单人处决破绽目标返还半数冷却、`50%` 协奏值与 `1` 枚破绽回响起手音符。
   - **多人战团合奏套**：异名队友攻击自动触发合击接力（`COOP_RELAY`）；未满 `4` 槽时按 `C` **绝不抢引爆浪费**，而是降下远程「协奏支援光束（`COOP_SUPPORT`）」跨场补音；满 `4/4` 槽或目标破绽时引爆战团终章，**全体参战队友同步共享 `12s` 余韵增益、`+25%` 过载护盾、元素爆发能量与各系精通树经验**。

---

## 5. 可选软联动（Add 包）

所有联动模块均位于 `org.tp.tcdex.integration.*`，通过 [`TcdexIntegration`](src/main/java/org/tp/tcdex/api/spi/TcdexIntegration.java) 按需挂载：

| 联动模组 | Mod ID | 联动内容 |
|---|---|---|
| **Tinkers Construct 3** | `tconstruct` | 14 个匠魂词条（`elemental`、`five_forces`、`prism_resonance`、`eager_edge`、`burning_fists`、`syntho`、`kinetic_tremors`、`kinetic_siphon`、`arc_amplifier`、`burst_barrier`、`combat_echo`、`war_banner`、`all_permitted`、`elemental_mastery`）、10 个自定义 `ModuleHook`、武器催化系统与材料阶级光等 |
| **Curios API** | `curios` | 注册五部位圣遗物饰品槽位；未安装 Curios 时圣遗物自动回退至玩家背包槽位统计 |
| **Just Enough Items (JEI)** | `jei` | 为 TCDEX 核心物品、圣遗物与强化道具提供用法说明页 |
| **Ice and Fire: Dragons** | `iceandfire` | 火龙/冰龙/电龙吐息与龙钢武器自动映射为 `solar` / `stasis` / `arc` 元素伤害与对应元素护盾 |
| **Iron's Spells 'n Spellbooks** | `irons_spellbooks` | 法术流派（火/冰/雷/末影/自然/神圣/鲜血/唤魔）自动映射至 TCDEX 元素附着、反应与连携上报 |

---

## 6. 按键与 `/tcdex` 指令

### 默认快捷键（可在控制设置 `TCDEX` 分类下修改）

| 默认键位 | 功能 | 说明 |
|---|---|---|
| `V` | 激活超越 | 光能与暗影双槽满 `100` 时开启超越状态 |
| `X` | 释放元素爆发 | 元素能量满 `100` 时释放当前武器元素爆发 |
| `C` | 原命交响连携（智能单键） | 目标破绽时优先发动命定终结技；多人未满 4 槽时发射协奏支援光束；否则奏响当前和弦终章 |

### `/tcdex` 指令树

- **普通玩家可用（权限等级 `0`）**：
  - `/tcdex getlight`：查询主手物品、护甲、武器、综合攻击光等与准星目标生物光等
  - `/tcdex element`：查询准星目标生物的护盾、元素附着、失衡/破绽与适应度详情
  - `/tcdex chain show`：查询当前连携模式偏好、活跃引擎（独奏/合奏）、4 槽音符谱面、和弦预览与连携余韵
  - `/tcdex chain mode <auto|solo|coop>`：切换连携动态感知、强制单人独奏或多人合奏偏好
  - `/tcdex affinity show`：查看当前主/副元素亲和与已激活的个人元素共鸣
  - `/tcdex mastery show <element>` / `/tcdex mastery unlock <element> <node>`：查看与消耗经验解锁元素精通树节点
- **管理员限定（权限等级 `2` OP）**：
  - `/tcdex setlight <level>`：设置主手装备光等
  - `/tcdex setlooklight <level>`：设置准星目标生物光等
  - `/tcdex setelement <element>`：修改主手匠魂「元素充能」武器锁定的元素
  - `/tcdex affinity set <primary>` / `add <secondary>` / `secondaries <e1> <e2>` / `clear`：管理亲和配置
  - `/tcdex mastery addxp <element> <amount>`：发放指定元素精通经验
  - `/tcdex debug [light|element|reaction]`：切换光等、元素或反应实时调试日志

---

## 7. 配置与 JSON 热扩展

1. **主配置文件 `config/tcdex-common.toml`**：涵盖怪物基础光等表、维度/群系光等偏移、时间压力、光等压制斜率与上下限、怪物护盾权重/黑名单/棱镜盾再生参数、元素抗性表、玩家护盾恢复参数、连携时机曲线与全部命运2 HUD 开关（含 `destinyTakeoverVanillaHealth` 原版血条接管开关）及坐标偏移。
2. **数据驱动 JSON 扩展目录**（服务端启动自动扫描加载，缺失时自动生成示例模板）：
   - `config/tcdex-elements/*.json`：零代码新增自定义元素及其颜色、粒子、每击叠层、持续时间、DoT 与克制关系；
   - `config/tcdex-chain/*.json`：定义自定义多元素连携组合反应（触发时机、冷却、伤害/治疗/药水效果）；
   - `config/tcdex-mastery/*.json`：为任意内置或自定义元素挂载专属精通树节点。

---

## 8. 附属开发者 API 与 SPI

附属模组仅需依赖 `org.tp.tcdex.api.**` 包即可完成全部扩展：

- [`TcdexElementsApi`](src/main/java/org/tp/tcdex/api/TcdexElementsApi.java)：动态注册新元素、关键词处理器、破盾效果、元素爆发、环境交互、护盾提供器与元素抗性。
- [`TcdexReactionsApi`](src/main/java/org/tp/tcdex/api/TcdexReactionsApi.java)：注册二元/多元催化反应、自定义 `ReactionModule`、玩家反应开关控制与附着量读写。
- [`TcdexChainApi`](src/main/java/org/tp/tcdex/api/TcdexChainApi.java)：上报外部技能元素行为、注册通用元素链反应与专属破绽终结技。
- [`TcdexLightApi`](src/main/java/org/tp/tcdex/api/TcdexLightApi.java)：查询/修改物品与实体光等、注册外部装备光等提供器与光等曲线修正器。
- [`TcdexProgressionApi`](src/main/java/org/tp/tcdex/api/TcdexProgressionApi.java)：读写玩家元素亲和、共鸣、标量精通、精通树、元素能量、超越能量与外层护盾。
- **SPI 桥接接口**（`org.tp.tcdex.api.spi.*`）：[`TcdexIntegration`](src/main/java/org/tp/tcdex/api/spi/TcdexIntegration.java)、[`ToolBridge`](src/main/java/org/tp/tcdex/api/spi/ToolBridge.java)、[`ArtifactSlotBridge`](src/main/java/org/tp/tcdex/api/spi/ArtifactSlotBridge.java)、[`ExternalAttackResolver`](src/main/java/org/tp/tcdex/api/spi/ExternalAttackResolver.java)。

---

## 9. 构建、DataGen、GameTest 与回归自检

请确保本地已安装 **JDK 17**（Windows PowerShell 示例）：

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"

# 1. 编译 Java 源码与生成 Mixin refmap
.\gradlew.bat compileJava

# 2. 运行 Forge DataGen 生成伤害类型、标签、模型、条件配方与中英双语语言文件
.\gradlew.bat runData

# 3. 运行服务端自动化 GameTest 套件（验证反应、护盾、光等、连携与状态持久化）
.\gradlew.bat runGameTestServer

# 4. 运行架构边界与 49 项核心不变量静态回归门禁（含离线编译检查）
python tools/regression_check.py

# 5. 构建可发布重混淆模组 JAR（产物位于 build/libs/）
.\gradlew.bat build
```
