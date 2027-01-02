# 配置文件（Config）

> Susy Plus Plus 使用 Forge 1.12.2 的注解式配置。
> 对应的类：[`SuConfig.java`](../src/main/java/com/susy/plusplus/config/SuConfig.java)

---

## 1. 文件位置

```
.minecraft/config/susyplusplus.cfg
```

首次启动时由 Forge 自动生成。

> ⚠ 这些都是**加载期开关**（物品 / 方块 / 机器的注册无法运行时热插拔）。
> 改完之后**必须重启游戏**才会生效。

---

## 2. 选项一览

| 选项 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `vanillaGtCompat` | boolean | `false` | **适配原版 GT（非 SUSY）总开关**（位于最上方；见下方小节） |
| `enableWaterproofSprayCan` | boolean | `true` | 防水喷漆物品，以及灌装机 / 搅拌机的相关配方 |
| `enableBatteryCase` | boolean | `true` | 电池盒物品，以及其组装机配方 |
| `batteryCaseSlots` | int | `4` | 电池盒槽位数：2 / 4 / 8 / 16（填其它值会取最接近的一档） |
| `batteryCaseNesting` | boolean | `false` | 允许把电池盒放进另一个电池盒（套娃）；盒中的电池盒会被当作一块电池参与充放电 |
| `enableIndustrialRenewalFluidTankTweaks` | boolean | `true` | 解除工业复兴 Fluid Tank 的 1000 mB/t 输出限速并添加 GTCEu 风格储罐界面；`vanillaGtCompat` 开启时自动关闭；**没装 Industrial Renewal 时完全不生效**（见 [`industrialrenewal_fluid_tank.md`](industrialrenewal_fluid_tank.md)） |
| `enableTapedCrateTools` | boolean | `true` | GT 胶带打包板条箱的手持工具：右键空气开箱 UI、潜行右键空气打开拾取设置（拾取到板条箱 / 拾取销毁开关，按箱保存，默认关）；详见 [taped_crate_tools.md](taped_crate_tools.md) |
| `enableReinforcedPbf` | boolean | `true` | 强化土高炉多方块机器，以及其工作台配方（强化耐火砖方块始终可用） |
| `reinforcedPbfParallel` | int (1~64) | `4` | 强化土高炉的并行数 |
| `enableElectricGrinder` | boolean | `true` | **电动碾磨机**（LV 电动矿石粗碎多方块，并行固定 32；见 [`electric_grinder.md`](electric_grinder.md)） |
| `enableWirelessEnergyTower` | boolean | `true` | 无线能量传输塔多方块机器（见 [`wireless_energy_tower.md`](wireless_energy_tower.md)） |
| `enableConfigurator` | boolean | `true` | 配置器物品（Shift+V 打开界面；见 [`configurator.md`](configurator.md)） |
| `enableTrolley` | boolean | `true` | 手推车物品（Shift+右键搬起机器 / 右键放下；见 [`trolley.md`](trolley.md)） |
| `enableStorageScanner` | boolean | `true` | 存储检测器机器（MV 扫描周围容器并聚合暴露库存；见 [`storage_scanner.md`](storage_scanner.md)） |
| `enableRedstoneValves` | boolean | `true` | 红石控制阀门：流体阀 / 物流阀 / IR 流体阀（见 [`redstone_valves.md`](redstone_valves.md)） |
| `enableSteamPump` | boolean | `true` | **蒸汽泵覆盖板**（1024 L/t、只过蒸汽、不耗电、无缓存；见 [`steam_pump_and_pipes.md`](steam_pump_and_pipes.md)） |
| `enableMultiblockStorage` | boolean | `true` | 多方块存储升级：板条箱 / 物品阀门（储罐已移除，改用 Susy-Core 自带的；见 [`multiblock_crate_and_tank_upgrades.md`](multiblock_crate_and_tank_upgrades.md)） |
| `enableFluidSamplesStorage` | boolean | `true` | 流体样品存储 MV / HV / EV（32 格 × 32,000 / 64,000 / 128,000 L、不耗电；见 [`fluid_samples_storage.md`](fluid_samples_storage.md)） |
| `enableThirdPartyPatches` | boolean | `true` | 第三方补丁总开关：XNet 硬编码文字本地化 + HoloInventory 显示 GT 机器名（见 [`third_party_patches.md`](third_party_patches.md)；**没装对应 mod 时完全不生效**） |
| `enableIndustrialRenewalStorageFix` | boolean | `true` | 修复工业复兴 Storage 多方块：拆掉堆叠的最底层时只掉落本层容量（4096），其余转移到新的链底单元；**没装 Industrial Renewal 时完全不生效**（见 [`industrialrenewal_storage_fix.md`](industrialrenewal_storage_fix.md)） |
| `enableEnhancedCraftingStation` | boolean | `true` | **增强版合成站**（相邻容器列表 + 合成区 + 18 工具槽 + 18 条合成记录 + JEI 动态手动制作按钮；见 [`enhanced_crafting_station.md`](enhanced_crafting_station.md)） |
| `enableLowPowerHints` | boolean | `true` | 所有 GT 配方机器的 GTCEM 风格「能量不足」提示（L1 降载 / L2 电力不足或电压过低 / L3 供电中断；GUI 指示器、TOP、开 GUI 时一次性聊天提醒；见 [`low_power_hints.md`](low_power_hints.md)） |
| `enableRubberPipeTweaks` | boolean | `false` | 橡胶管道修改（见 §3） |
| `enablePyrotechRecipeTweaks` | boolean | `true` | 火种科技(Pyrotech) 相关配方（见 §4） |

### 适配原版 GT（`vanillaGtCompat`，默认关）

这是**总开关**，用于把本模组适配到「纯 GTCEu（没有 SUSY / GroovyScript 附加内容）」的环境。
打开后：

| 项目 | 关闭（默认，SUSY 环境） | 打开（原版 GT 环境） |
| --- | --- | --- |
| 「防水漆液」流体材料 | 注册（`susyplusplus:waterproof_paint`） | **不注册** |
| 防水喷漆配方 | 灌装机：空喷漆罐 + 防水漆液 576 mB；搅拌机：自制防水漆液 | 灌装机：**空喷漆罐 + 液态硅橡胶 576 mB**（`Materials.SiliconeRubber`，GT 原生流体） |
| 无线能量传输塔 | 注册（受 `enableWirelessEnergyTower` 控制） | **不注册**（它依赖 Susy-Core 的货运无人机） |
| 流体样品存储（MV/HV/EV） | 注册（受 `enableFluidSamplesStorage` 控制） | **不注册**（沿用 Susy-Core 的 `fluid_samples_storage` 外观 / 配方，纯 GT 环境不保证可用） |
| 橡胶管道修改 | 受 `enableRubberPipeTweaks` 控制 | **强制跳过**（橡胶管道 / 橡胶锭是整合包用 GroovyScript 补的，原版 GT 没有） |
| 火种科技(Pyrotech) 配方 | 受 `enablePyrotechRecipeTweaks` 控制 | **强制跳过** |
| 工业复兴 Fluid Tank 补丁 | 受 `enableIndustrialRenewalFluidTankTweaks` 控制 | **强制跳过**（保持 IR 原版 1000 mB/t 输出限速且不弹界面） |

> 该开关**不会**影响 `enableWaterproofSprayCan` 等单项开关：防水喷漆物品本身照常注册，
> 只是换了配方来源（见 [`waterproof_spray_can.md`](waterproof_spray_can.md)）。

### 被关闭时会发生什么

- 对应物品/机器**不注册**，其静态字段保持 `null`，相关**配方也不再注册**；
- 依赖它的代码全部做了空判断，不会崩溃；
- 日志里会出现一条明确的 `... is DISABLED in config.` 提示；
- 客户端模型注册对"因配置而关闭"的物品**不再刷 WARN**（避免误导）。

---

## 3. 橡胶管道修改（`enableRubberPipeTweaks`）

包含两件事：

### 3.1 橡胶流体管道「速率」改成与钢一致

- 代码位置：`SuPipeTweaks#applyRubberFluidPipeThroughput`（由 `SusyPlusPlus#preInit` 调用）
- 只改**速率（throughput）**，温度 / 气密 / 耐酸 / 耐低温 / 等离子等其它参数**保持原样**
- 钢的速率是**运行时从 `Materials.Steel` 读出来的**，没有写死数字

```java
FluidPipeProperties rubber = Materials.Rubber.getProperty(PropertyKey.FLUID_PIPE);
rubber.setThroughput(Materials.Steel.getProperty(PropertyKey.FLUID_PIPE).getThroughput());
```

#### ❗ 为什么**不能**写在 `MaterialEvent` 里（实战踩坑记录）

最初把这段逻辑放在 `MaterialEvent`（甚至用了 `EventPriority.LOWEST`），**完全不生效**。
实际日志（`run/logs/latest.log`）给出了原因：

```
[SusyPlusPlus] Rubber fluid pipe tweak skipped: Rubber.hasFluidPipe=false, Steel.hasFluidPipe=true
[GroovyLog]: Registering new properties          <-- GroovyScript 紧接着才给橡胶补上 FLUID_PIPE
```

**GT 触发 `MaterialEvent` 时，`Materials.Rubber` 还没有 `FLUID_PIPE` 属性** ——
橡胶管道是本整合包用 GroovyScript 在**之后**补上的。
所以无论用什么事件优先级，只要还待在 `MaterialEvent` 里就永远拿不到它。

#### 正确做法：preInit 里改 + 重新写入管道方块

改到**本模组的 preInit**（一定晚于 GT 的 preInit，此时属性与管道方块都已就绪），
并且除了改材料属性，还要把改好的属性**重新写回每个流体管道方块**：

```java
rubber.setThroughput(steel.getThroughput());

// 反射访问 MetaBlocks.FLUID_PIPES，逐个重新写入（覆盖式）
pipe.addPipeMaterial(Materials.Rubber, rubber);
```

为什么"重新写入"有效：`BlockMaterialPipe#addPipeMaterial` 本质上就是
`enabledMaterials.put(material, properties)` —— **幂等、可覆盖**；
而各尺寸的数值由 `FluidPipeType` 按 `capacityMultiplier` 现算
（`TINY=1, SMALL=2, NORMAL=6, LARGE=12, HUGE=24`，所以**微型管显示的就是材料基础速率**），
重新写入后所有尺寸立刻生效。

#### 为什么用反射

GT 的 `BlockPipe` 实现了 `team.chisel.ctm.api.IFacade`（Chisel CTM），
而 Chisel 不在本工程编译类路径上 —— 直接引用 `BlockFluidPipe` 会编译失败
（`无法访问 team.chisel.ctm.api.IFacade`）。
用反射访问 `MetaBlocks.FLUID_PIPES` 可完全避开该依赖，也不必为此再加 stub。

### 3.2 合金炉配方：橡胶锭 + 对应【钢】模头（不消耗）

用 GT 自己 `PipeRecipeHandler` 同款的 `notConsumable(SHAPE_EXTRUDER_PIPE_*)` 写法，
按需求把机器换成**合金炉**、`EUt(7)`：

| 产物 | 输入 | 模头（不消耗） |
| --- | --- | --- |
| 微型橡胶流体管道 `pipeTinyFluid` | 2x 橡胶锭 | `SHAPE_EXTRUDER_PIPE_TINY` |
| 小型橡胶流体管道 `pipeSmallFluid` | 1x 橡胶锭 | `SHAPE_EXTRUDER_PIPE_SMALL` |
| 普通橡胶流体管道 `pipeNormalFluid` | 3x 橡胶锭 | `SHAPE_EXTRUDER_PIPE_NORMAL` |
| 大型橡胶流体管道 `pipeLargeFluid` | 6x 橡胶锭 | `SHAPE_EXTRUDER_PIPE_LARGE` |
| 巨型橡胶流体管道 `pipeHugeFluid` | 12x 橡胶锭 | `SHAPE_EXTRUDER_PIPE_HUGE` |

- 机器：`RecipeMaps.ALLOY_SMELTER_RECIPES`
- `duration(100)`、`EUt(7)`
- 代码位置：`SuRecipes#registerRubberPipeRecipes`

### ⚠ 前置条件（重要）

**GTCEu 本体并没有给 `Materials.Rubber` 加 `ingot` / `FLUID_PIPE` 属性**
（本体只给了 `polymer/liquid` + `GENERATE_GEAR/RING/FOIL/BOLT_SCREW`）。
橡胶锭与橡胶流体管道是由**本整合包**（SUSY / GroovyScript）提供的。

因此上面的代码是**防御式**的：

- 若 `OrePrefix.ingot + Materials.Rubber`（橡胶锭）没有对应物品 → 只打一条 WARN 并跳过全部配方；
- 若某个尺寸的管道物品不存在 → 跳过那一条配方。

日志里的提示长这样：

```
[SusyPlusPlus] Skip rubber pipe recipes: no item for OrePrefix.stick + Materials.Rubber.
[SusyPlusPlus] Rubber fluid pipe tweak skipped: Rubber.hasFluidPipe=..., Steel.hasFluidPipe=...
```

看到这些 WARN 就说明：**要么整合包没有提供橡胶管道/橡胶条，要么它们的形态不是这里假设的**。
把实际物品名告诉我，改一行即可。

---

## 4. 火种科技(Pyrotech) 配方（`enablePyrotechRecipeTweaks`）

控制本模组添加的三条 Pyrotech 相关配方：

| 机器 | 输入 | 输出 |
| --- | --- | --- |
| 干燥机 `SuSyRecipeMaps.DRYER_RECIPES` | `pyrotech:material:13` | `pyrotech:material:12` |
| 提取机 `RecipeMaps.EXTRACTOR_RECIPES` | `cobblestone` | `pyrotech:rock` x8 |
| 锻造锤 `RecipeMaps.FORGE_HAMMER_RECIPES` | `minecraft:flint` | `pyrotech:material:10` x3 |

关闭 `enablePyrotechRecipeTweaks` 后这三条都不再注册（对整合包原有的 Pyrotech 内容无任何影响）。

---

## 5. 与其它模组的关系

- 配置只控制**本模组（susyplusplus）自己**添加/修改的内容；
- 关闭任一项**不会**影响 GT、SUSY、Pyrotech 等其它模组的原有内容；
- 不修改 `somemods` 下的任何源码。
