# 机器「能量不足」提示（GTCEM 风格）

> 参考风格：`somemods/gtcem/GregTech-master` 的 `RecipeFailureCode`、`RecipeFailure`、
> `RecipeLogicInfoProvider`、`MultiblockUIFactory`、`TextColor` 与中英语言文件。
> 配置开关：`enableLowPowerHints`（默认 `true`）。

---

## 1. 覆盖范围

通过 Mixin `AbstractRecipeLogic` 覆盖**全部 GTCEu 配方机器**：单方块电动机器、多方块配方控制器、
本模组新增的电动碾磨机/强化土高炉，以及第三方基于 GTCEu 的配方机器。

- 蒸汽机与燃料炉（`consumesEnergy() == false`）不参与，避免误报；
- 玩家主动关闭工作开关（`workingEnabled == false`）不提示；
- 无线能量传输塔不是配方机器，沿用其原有的 `主方块电量已耗尽` 黄字提示。

---

## 2. 状态区分

| 等级 | 原因码 | 触发条件 | 颜色 / 展示 |
| --- | --- | --- | --- |
| L0 | `NONE` | 供能充足 | 无提示 |
| L1 | `DERATED` | 电压达标但输入功率 < 配方 EU/t，靠缓存维持运行 | 黄字 warning |
| L2 | `NOT_ENOUGH_POWER` | `hasNotEnoughEnergy`，且此前未曾正常运行 | 红字 error |
| L2 | `VOLTAGE_TOO_LOW` | 能源仓最大电压 < 配方 EU/t，加安培也带不动 | 红字 error |
| L3 | `POWER_INTERRUPTED` | 曾正常运行，因断电/拔能源仓导致进度停滞 | 红字 error + 开 GUI 时一次性聊天提醒 |

**迟滞**：升到 L1/L2/L3 需连续 10 tick，回到 L0 需连续 20 tick，避免电网波动时红黄闪烁。

---

## 3. 提示内容与展示方式

主消息采用 GTCEM 的统一前缀 `配方失败原因：%s`，配 `当前值 / 需求值` 详情（潜行或悬停展开）：

| 原因码 | 主消息（zh_cn） | 详情（zh_cn） |
| --- | --- | --- |
| `DERATED` | 电力受限，已降载运行 | 已降载至 %1$s / %2$s 并行 |
| `NOT_ENOUGH_POWER` | 电力不足，无法满足当前配方的运行需求 | 当前供电 %1$s EU/t，配方需求 %2$s EU/t |
| `VOLTAGE_TOO_LOW` | 能源仓电压低于配方需求，无法满足当前配方的运行需求 | 能源仓电压 %1$s EU/t，低于配方需求 %2$s EU/t |
| `POWER_INTERRUPTED` | 供电中断，配方已暂停（进度保留） | 当前供电 %1$s EU/t，配方需求 %2$s EU/t |

- **多方块 GUI**：写入 `addErrorText` / `addWarningText`，复用 GT 2.8.10 原生
  `IndicatorImageWidget` 三态指示器（暗色 / 黄闪 / 红闪）与悬停 tooltip；仅结构成型后显示。
- **单方块 GUI 与所有机器**：玩家右键打开界面时，服务端在 L2/L3 发一次带数值详情的聊天消息；
  平时不主动刷屏。
- **The One Probe**：通过 `CAPABILITY_RECIPE_LOGIC` 覆盖所有配方机器，主消息红/黄字直显，
  潜行追加数值详情（TOP 1.12 仅支持无参 `{*key*}` 本地化，故详情以「本地化标签 + 数值」呈现）。

---

## 4. 同步与优先级

GT 2.8.10 的 `hasNotEnoughEnergy` 是服务端私有字段、不同步到客户端，因此 Mixin 用固定自定义包
ID `250` 同步精简状态快照（原因码 1 byte + 4 个数值），初始同步与增量同步都覆盖。

状态优先级：结构未成型 > 维护问题 > 输出阻塞 > 能量不足；能量不足内部
「电压不足 > 供电中断 > 功率不足 > 降载」。恢复供电后静默回落，不弹「已恢复」提示。

---

## 5. 游戏内验证清单

1. 单方块 LV 研磨机不接电、放入矿石 → GUI 指示器红闪、TOP 显示 `配方失败原因：电力不足...`，
   潜行看 `当前供电 / 配方需求`；右键开 GUI 时聊天栏出现一次带数值的红色提示。
2. 给 LV 机器接上电网 → 提示消失，不弹「已恢复」。
3. 把 HV 能源仓接到 LV 机器（电压不匹配）→ 报 `能源仓电压低于配方需求`；改用 LV 1A 能源仓供电
   但功率不足 → 报 `电力受限，已降载运行`（黄字）。
4. 运行中拔掉能源仓 → 报 `供电中断，配方已暂停（进度保留）`。
5. 蒸汽研磨机 / 土高炉（非耗电）→ 不出现任何能量不足提示。
6. 切换 `en_us` / `zh_cn` → 主消息、详情、TOP 标签与聊天栏消息均正确本地化。
