# TCDEX 项目勘察笔记（2026 学习会话）

> 本文档是代码勘察的速查索引，不是设计文档。用于后续会话快速恢复上下文。
> 生成方式：README + build 配置 + 核心源码阅读。

## 1. 项目身份

| 项 | 值 |
|---|---|
| 名称 | TCDEX（原命 / 原命2） |
| 定位 | 原神 × 命运2 融合附属 Mod，逐步加入原创机制 |
| 环境 | Forge 1.20.1 (47.4.21) + Parchment 2023.09.03-1.20.1 |
| JDK | 17（build.gradle toolchain 固定） |
| 包根 | `org.tp.tcdex` |
| modid | `tcdex`（mods.toml 与 Tcdex.java 一致） |
| 版本 | 0.0.0（gradle.properties，未发布） |

## 2. 依赖与软联动（build.gradle）

- 编译期依赖：TConstruct 3.11.2.166、Mantle 1.11.104、JEI、Ice and Fire、Iron's Spellbooks 及其前置（citadel/geckolib/curios/irons-lib）。
- mods.toml：`tconstruct`/`mantle`/`jei`/`iceandfire`/`irons_spellbooks` 等全部 `mandatory=false`；
  **`curios` 仍为 `mandatory=true`（README FAQ 明确：要软依赖必须拆 `ArtifactItem implements ICurioItem` 并走 ModList 判定）**。
- 联动生命周期：`ITcdexIntegration` + `TcdexIntegrationRegistry` + `TcdexIntegrationBuilder`，
  `IntegrationManager`（静态注册 3 个内置 Add 包，init → commonSetup → serverStarting → serverStopping 派发）。

## 3. 包结构地图（231 个 Java 文件）

| 包 | 职责 |
|---|---|
| `api` | 对外 API：TcdexAPI/TcdexElementAPI/TcdexReactionAPI/TcdexChainAPI/TcdexMasteryAPI/TcdexAffinityAPI/TcdexChainRegistry、TcdexTools（匠魂桥接唯一入口）、集成注册表 |
| `element` | 动态元素身份体系：Element（id 字符串）、Elements（11 内置常量）、ElementRegistry（并发表、O(1) 解析）、ElementDefinition/Behavior/Keyword/Break/Burst 注册表、ElementManager（充能权重）、ElementShieldManager、ElementMonsterAttackManager、环境元素、CustomElementJsonLoader |
| `reaction` | 元素反应引擎：ElementReaction（Builder）、ElementReactionEngine（候选→优先级→数值管线→校验→消耗→执行）、Registry、11 类 module（Damage/Control/Amplify/Shield/Diffusion/Curse/Leech/Buff/Nova/Purify/Vitality）、ReactionEffects（AOE 伤害唯一工具）、ReactionModifierIds |
| `chain` | 原命连携：ChainManager（核心，873 行）、PlayerChainData/Capability、Momentum（风险回报曲线）、ComboEffect/MultiComboEffect 注册表、ChainJsonLoader（config/tcdex-chain JSON）、GenericChainReactionExecutor、BreakFinisherRegistry |
| `shield` | ShieldPipeline（护盾结算唯一实现）、ElementEmpowerment（元素→短时增益唯一映射）、PlayerShieldManager/Events/Hud、PrismShieldConfig、ElementalShieldHelper |
| `light` | 光等系统：LightLevelManager（世界光等场/维度/群系/距离/时间压力）、LightLevelEvents/ClientEvents |
| `energy` | 元素能量：ElementEnergyManager（充能/爆发/冷却）、ResourceOrbEvents |
| `transcendence` | 超越系统：光暗双能量、TranscendenceManager/Events |
| `mastery` | 元素精通树：ElementMasteryManager（解锁扣经验）、TreeRegistry/Node、MasteryJsonLoader、ElementalMasteryManager |
| `affinity` | 元素亲和/共鸣：ElementAffinityManager、AffinityResonanceManager、PlayerAffinityCapability |
| `resonance` | 元素共鸣事件 |
| `artifact` | 原神圣遗物：ArtifactItem（实现 ICurioItem）、ArtifactSlot/Stat/Manager（tick 缓存 StatSnapshot） |
| `echo` | 元素残响：ElementalEchoManager（tick 原地递减防 CME）、ElementalEchoEvents |
| `difficulty` | 精英词缀（只 roll 一次）、元素适应、怪物协同 |
| `hud` | 全部 HUD：护盾条/元素附着名标签/破绽/能量/连携时间轴/弹字/世界浮动文字（有队列上限） |
| `network` | SimpleChannel 10 个包 + PacketHandler 方向校验门（handleOnClient/Server） |
| `command` | `/tcdex` 指令树，查询类开放、改写类 requires(op()) |
| `mixin` | LivingEntityElementalMixin（950 行，注入 IElementalEntity 状态存储与 tick 结算） |
| `integration.*` | tinkers（词条/Hook/催化剂/事件）、iceandfire、irons_spellbooks、jei |
| `damage` | ModDamageSources（element/derivedElement/kinetic/pure/scorch 工厂）、ElementDamageTypeRegistry |
| `effect` | 自定义药水效果：吞噬/战争旗帜/增幅 |
| `event` | 全局事件：世界级静态状态清理（TcdexWorldStateEvents）、伤害/状态/失衡/增幅/吞噬 |
| `client` | TcdexKeybinds（全部按键集中注册） |
| `datagen` | 物品模型/语言/伤害类型/tag 生成器 |
| `modifier.elemental` | IElementalEntity/ElementStatus（含元素对冷却表）/ElementStateHolder 等 |

## 4. 硬性架构不变量（tools/regression_check.py，10 组断言）

提交前必须跑 `python tools/regression_check.py`（--no-build 只静态）。每条对应已修复缺陷：

1. **死代码清理**：废弃枚举/未用编解码器/重复按键类不回归。
2. **单一实现**：护盾结算=ShieldPipeline；赋能表=ElementEmpowerment；攻击元素解析=PlayerAttackElement；匠魂派发=api.TcdexTools。
3. **伤害语义**：一手元素伤害才触发反应；派生伤害（反应/关键词/连携/残响）必须 `isDerivedDamage` 跳过；**AOE 结算后必须 `target.invulnerableTime = 0`**；pure 伤害进 4 个 bypass tag。
4. **反应引擎**：冷却按元素对计（ElementStatus.reactionCooldowns）；chainDepth 递减；催化剂先全量校验后扣除；反向反应保留全部增强字段。
5. **状态持久化**：连携结构化 NBT + UUID 校验；世界级静态表在 TcdexWorldStateEvents 清理（维度卸载/服务端停止/玩家克隆）；精通解锁扣经验；精英词缀只 roll 一次；充能效率累加基于基础值。
6. **网络层**：S2C 全走 handleOnClient + DistExecutor；C2S 走 handleOnServer；集合长度 varInt + readBoundedSize；元素解析 O(1)。
7. **安全**：指令树 requires(op())；连携动作节流；爆发冷却；急切刀锋视线校验；浮动文字队列上限。
8. **性能**：残响 tick 原地递减；痕迹按维度分桶；附着脏标记批量发包；DoT 乘抗性；护盾 getter 无副作用；光等/圣遗物/旗帜 tick 缓存。
9. **配置线程安全**：Config.onLoad synchronized；HUD volatile；快照表 volatile 且重载不就地 clear；注册表并发容器；COW 列表。
10. **反应覆盖度**：10 个反应元素 45 个无序组合全覆盖 + 月系二元回落。

## 5. 数值速查（默认值）

- 元素：SOLAR/ARC/VOID/LIGHT；STASIS/STRAND/MOON/DARK；MISTFLOW/TIDE/SINKSTAR/NEUTRAL；PRISM/KINETIC/SPECIAL。
- 护盾：破盾爆炸 = 10% 最大生命、半径 1.5；护盾量 = 50% 最大生命；棱镜匹配效率 ×2。
- 连携：链寿命 300 tick；贡献上限 24；成长 80/成熟 200/衰退谷底 0.70，峰值 1.30；档位 I 1.0 / II 1.35 / III 1.8；引爆基础 5.0、半径 4.0。
- DoT 间隔 10 tick（0.5s）；冻结 60 tick、减速 amplifier 250；破绽窗口 60 tick；失衡衰减 100tick/5 点；适应上限 0.5、衰减 0.01/s。

## 6. 关键陷阱备忘

- **无敌帧**：hurt 会给 20 tick 无敌帧，AOE 后不重置 = 一秒打不动怪（FAQ + regression 双重强调）。
- **Mixin 引导**：build.gradle 中 `minecraft_classpath` lazyToken 是 bootstrap 修复，勿删；`--mixin` 参数会破坏引导。
- **refmap**：processResources 显式并入 tcdex.refmap.json，MixinGradle 0.7 不会自动复制。
- **配置线程**：Forge 配置监视线程与游戏线程并发，共享表必须快照换入、不得就地 clear。
- **数据生成**：`./gradlew runData` 输出到 src/generated/resources，需随构建提交。
