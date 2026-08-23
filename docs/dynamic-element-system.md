# 动态元素体系

> 本文档说明 TCDEX 元素模块从 Java 枚举迁移到动态注册表的架构与使用方式。

---

## 1. 为什么需要动态元素

原 `ElementType` 是 Java 枚举：

- 无法在运行时新增元素；
- 附属 Mod 不能注册自定义元素；
- 网络编码依赖 `ordinal`，扩展脆弱；
- 大量硬编码 `switch` 阻碍扩展。

动态元素体系的目标：**元素 = 注册表对象 + 字符串 id**。

---

## 2. 核心类

| 类 | 作用 |
|---|---|
| `Element` | 动态元素身份，基于字符串 id |
| `Elements` | 内置元素常量 |
| `ElementRegistry` | 动态身份注册表 + 原有定义注册表 |
| `ElementDefinition` | 元素数值/外观/分类/克制等数据 |
| `CustomElement` | 完整自定义元素包 |

示例：

```java
Element element = Elements.SOLAR;
Element custom = ElementRegistry.getElement("my_mod:fire");
Element newElement = TcdexElementAPI.registerNewElement("my_mod:ember", ElementCategory.LIGHT);
```

---

## 3. 注册表

### 3.1 元素行为
```java
TcdexElementAPI.registerElementBehavior(type, new ElementBehavior() {
    @Override public void onEnvironment(ServerLevel level, BlockPos pos, Element element) { }
});
```

### 3.2 元素关键词
```java
TcdexElementAPI.registerElementKeywordHandler(type, context -> context.getAmount());
```

### 3.3 破绽类型
```java
TcdexElementAPI.registerElementBreakEffect(type, new ElementBreakEffect() {
    @Override public void onBreakEnter(Level level, LivingEntity self, Element source) { }
});
```

### 3.4 元素爆发
```java
TcdexElementAPI.registerElementBurst(type, (level, player, targets, element) -> { });
```

### 3.5 元素伤害类型
```java
TcdexElementAPI.registerElementDamageType(type, damageTypeKey);

// 运行时新元素未注册 datapack DamageType 时，TCDEX 会自动创建独立动态 DamageType 实例。
DamageSource source = ModDamageSources.element(attacker, element);
Element parsed = ModDamageSources.getElement(source); // 可反查回动态元素
```

---

### 3.6 完整战斗链一条龙注册

```java
CustomElement custom = CustomElement.builder(element, id, category)
        .behavior(new MyBehavior())
        .processor(new MyProcessor())
        .keywordHandler(context -> context.getAmount())
        .breakEffect(new MyBreakEffect())
        .burstEffect((level, player, targets, element) -> {})
        .damageType(damageTypeKey)
        .build();
TcdexElementAPI.registerCustomElement(custom);
```

---

## 4. 网络编码

当前网络包已从 `ordinal` 改为字符串 id：

- `PlayerStateSyncPacket`
- `MonsterAuraSyncPacket`
- `MonsterShieldSyncPacket`
- `MonsterCombatSyncPacket`
- `ChainStateSyncPacket`

工具类：

```java
ElementCodec.writeElement(buf, element);
ElementCodec.readElement(buf);
```

---

## 5. JSON 自定义元素

目录：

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

全新元素示例（`type` 填新 id 时会自动创建身份）：

```json
{
  "type": "mymod:ember",
  "category": "LIGHT",
  "displayName": "余烬",
  "color": 16730624,
  "particle": "flame",
  "stacksPerHit": 10.0,
  "stateDuration": 80,
  "doTPerStack": 0.015,
  "auraPerHit": 1.0,
  "chargeable": true,
  "shieldWeight": 1,
  "counter": "arc",
  "keywords": ["ignite"],
  "environment": "fire",
  "keyword": "solar",
  "break": "solar",
  "burst": "solar"
}
```

---

## 6. 迁移阶段

| 阶段 | 内容 | 状态 |
|---|---|---|
| 阶段 0 | `Element` + `Elements` + 动态注册表 | ✅ |
| 阶段 1 | 网络包字符串 id | ✅ |
| 阶段 2 | 硬编码 switch 迁移到注册表 | ✅ |
| 阶段 3 | 完整自定义元素 JSON | ✅ |
| 阶段 4 | 全项目 `ElementType` → `Element` | ✅ |
| 阶段 5 | 真正支持运行时新增元素身份 | ✅ |

---

## 7. 当前限制 / 说明

阶段 4、阶段 5 均已完成：项目内部全面使用 `Element` / `Elements`，并支持 JSON 与 API 创建全新运行时元素身份。

- JSON 的 `type` 填写全新 id 时会自动创建 `Element` 并注册定义/行为/关键词/破绽/爆发；
- API 可通过 `TcdexElementAPI.registerNewElement(...)` 创建新身份；
- 每个新元素在未提供 datapack `DamageType` 时，会获得独立动态 `DamageType` 实例并通过 `ElementalDamageSource` 反向解析元素；
- 若需要正式 datapack 伤害类型（可被其它模组按 key 识别），仍需在数据包或 API 中注册 `ResourceKey<DamageType>`。

---

## 8. 测试重点

- 网络同步字符串 id；
- 关键词迁移后行为是否一致；
- 破绽类型/元素爆发/环境痕迹；
- 自定义元素 JSON 加载；
- 附属 Mod 注册覆盖是否生效。
