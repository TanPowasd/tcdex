# 阶段4/5 回归检查清单

## 自动检查

在项目根目录运行：

```bash
python tools/regression_check.py
```

脚本会静态检查：

- `ElementType` 是否仅保留在兼容枚举文件中
- 网络包是否全部使用字符串元素 id
- 协议版本是否为 `5`
- `ElementalDamageSource` 是否接入
- JSON / API 新建动态元素路径是否完整
- 反应 / 连携 / 共鸣 / 精通树是否接入战斗系统
- 动态元素是否刷新护盾/充能权重池
- `compileJava --offline` 是否通过

编译步骤需要 JDK 17（与 `build.gradle` 的 toolchain 一致）。脚本会自动探测：
先读 `TCDEX_JAVA_HOME` / `JAVA_HOME_17_X64` / `JAVA_HOME`，再扫描常见安装目录。
探测不到时会明确报错，此时手动指定即可：

```bash
TCDEX_JAVA_HOME="C:/Program Files/Java/jdk-17" python tools/regression_check.py
```

## 手动运行时检查

### 1. JSON 新建元素
1. 在 `config/tcdex-elements/` 新建一个 JSON，例如 `mymod_ember.json`。
2. `type` 填写全新 id，如 `mymod:ember`，并设置 `category`、颜色、粒子、数值。
3. 启动游戏进入世界，确认：
   - 控制台无解析异常；
   - 元素能通过 API/武器路径被识别；
   - 若配置了 `environment`，对应环境行为生效。

### 2. 伤害与反查
1. 让新元素成为武器/攻击元素。
2. 对怪物造成伤害，确认：
   - 伤害能够正常结算；
   - `ModDamageSources.getElement(DamageSource)` 能反查到该动态元素；
   - 元素抗性、关键词、护盾结算能读到该元素。

### 3. 网络同步
1. 开一个局域网/服务器，两个客户端进入同一世界。
2. 让服务器端怪物拥有新元素护盾/附着/攻击。
3. 客户端确认：
   - HUD 能显示新元素颜色/名称；
   - 护盾条、附着量、破绽来源、连携链中的元素不显示为 `null` 或错误；
   - 没有网络协议版本不匹配提示。

### 4. 权重池
1. 确认新元素按 `chargeable` 配置进入元素充能随机；
2. 确认新元素按 `shieldWeight` 进入怪物护盾随机（若允许）。

### 5. 兼容性
1. 确认旧内置元素（烈日/冰影/虚空等）在护盾、反应、HUD、网络中的行为无回退。
2. 确认 `ElementType` 兼容枚举仍可转换为 `Element`。
