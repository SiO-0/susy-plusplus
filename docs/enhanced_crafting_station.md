# 增强版合成站（Enhanced Crafting Station）

> 模组：**Susy Plus Plus**（`susyplusplus`）  
> 机器注册名：`susyplusplus:enhanced_crafting_station`（MTE ID 32104）  
> 配置开关：`enableEnhancedCraftingStation`（默认 `true`）

---

## 1. 功能概览

参考 GTCEu 原版工作台（`MetaTileEntityWorkbench`）与 **AE 合成终端** 的界面组织方式，
重做一个更大、分区更明确的单方块合成站：

| 区域 | 数量 / 形式 | 说明 |
| --- | --- | --- |
| 相邻容器物品列表 | 8 列 × 4 行（可滚动） | 读取自身与 6 面相邻容器的物品，点击即可取出 / 存入（AE 合成终端风格） |
| 合成区域 | 3×3 合成格 + 输出槽 + 清空按钮 | 复用 GT 原版工作台的合成站控件（`CraftingStationInputWidgetGroup`） |
| 合成记录 | **18 条**（2 行 × 9 列） | 记录最近做过的配方，点击可回填合成格；原版为 9 条 |
| 工具槽 | **18 个**（2 行 × 9 列） | 只接受工具（GT 工具 / 带 `craftingTool*` oreDict 的物品）；原版为 9 个 |
| 材料槽 | 1 格 | 放入一个**锭**后，下方按 JEI 工作台配方动态生成手动制作按钮 |
| 手动制作按钮 | 9 列 × 3 行（最多 27 个） | 每个按钮以对应部件物品图标作为 overlay；随材料变化动态刷新 |
| 内部库存 | 18 格（2 行 × 9 列） | 制作产物优先进入这里；满则掉落在机器旁 |
| 玩家背包 | 9×3 + 快捷栏 | 标准布局 |

方块外观：本模组自带的 16×16 六面贴图（参考原版 GT 工作台的木质 + 蓝色 3×3 合成格，
增强版加入金属包边、青色（AE 风格）合成格与正面小屏幕 / 工具挂板），
位于 `assets/susyplusplus/textures/blocks/station/crafting_station/{top,bottom,front,back,left,right}.png`。

---

## 2. 手动制作按钮（核心规则）

### 2.1 数据来源：只取 JEI 工作台（crafting）配方

- 仅在**客户端**通过 JEI（`IJeiRuntime#getRecipeRegistry`）查询；
  插件类：`StationJeiPlugin`（`@JEIPlugin` + `IModPlugin#onRuntimeAvailable`），只保存运行时引用。
- 手动制作不使用机器、不消耗工具，因此只扫描 JEI 的 `minecraft.crafting` 类别
  （`VanillaRecipeCategoryUid.CRAFTING`）—— 即 GTCEu 的**工作台手工配方**。
- 工作台配方是**有损**的：例如板是 2 锭 → 1 板（`"h","I","I"`），杆是 1 锭 → 1 杆，
  而弯板机 / 挤压机 / 线材轧机等机器配方（1 锭 → 1 板、1 锭 → 2 杆、1 锭 → 2 线）**不参与**。
- 采用**焦点广度优先展开**：从锭出发，用 `IFocus(INPUT, 当前物品)` 取该物品参与的工作台配方，
  解析出新的部件后再把它们加入队列继续展开（锭 → 板 → 导线 / 管道、锭 → 杆 → 螺栓 → 螺丝…）。
- 解析结果按「锭物品 + meta」缓存；材料不变不重复扫描。

### 2.2 配方筛选

1. 输入槽：除工具 / 模具（全部候选都是催化剂时整槽忽略）外，所有输入必须是**该锭材料**的锭
   或同材料部件（`UnificationEntry` 材料一致、前缀在部件白名单内）；含其它材料则跳过该配方；
2. 工具 / 模具判断：`Item#getToolClasses` 非空、`MetaItems.SHAPE_MOLDS` / `SHAPE_EXTRUDERS`、
   或 oreDict 名以 `craftingTool` / `tool` 开头、含 `shape` / `mold` 的物品视为**不消耗**；
3. 输出必须**全部**为同材料部件（见 `ManualCraftRecipe#isPartPrefix`），有其它输出或多种输出则跳过；
4. **部件白名单**：plate / plateDouble / plateDense / stick / stickLong / bolt / screw / ring /
   spring / springSmall / round / foil / wireFine / gear / gearSmall / rotor / frameGt / lens /
   turbineBlade / toolHead*，以及**导线**（wireGtSingle…Hex）、**线缆**（cableGtSingle…Hex）、
   **流体 / 物品 / 限制性管道**（pipeTinyFluid … pipeHugeRestrictive）以及**框架**（frameGt，工作台 8 杆 + 扳手 → 2 框架，折算 4 锭 → 1 框架）。

### 2.3 「最少整数锭」换算：逐级折算

对每个工作台配方 `输入（前缀 → 数量）→ 输出前缀 × 数量`，用有理数表示
「每 1 个该部件所需的锭数」，从 `ingot = 1/1` 开始做不动点迭代：

```
cost[output] = min over recipes( Σ (count_i × cost[input_i]) / outputCount )
```

迭代收敛后，对每个前缀取最简分数 `need / yield` 作为按钮：

- **无法整除**：有理数自动约分为最小整数比；例如 3 锭 → 2 个某部件记为 `3 : 2`，
  不会出现「半个锭」；1 杆 → 2 螺栓 记为 `1 : 2`；
- **锭 : 结果部件数 < 1**（`need < yield`）：按**部件数量优先**，一次制作消耗 `need` 个锭、
  获得 `yield` 个部件；
- 例：铁板（工作台 2 锭 → 1 板，`need=2`）；铁导线（1 板 → 1 导线，折算为 `2 锭 → 1 导线`）；
  小管道（1 板 → 2 小管道，折算为 `1 锭 → 1 管道`）；小齿轮（1 板 + 2 杆 → 1，`4 锭 → 1`）；
- **材料不足**：可访问锭总数 < `need` 时按钮置灰 + 半透明遮罩；tooltip 红字提示
  「材料不足：需要 X 个锭，当前可用 Y 个」；点击无效且不发包；
- **配方未知**：JEI 未找到该锭的可用工作台部件配方时，按钮区显示「未找到该材料的部件配方」；
  未放锭时显示「在材料槽放入锭」。

### 2.4 可访问库存与执行流程

**可访问库存**（服务端直接遍历，不依赖 GT `ItemSources` 的汇总缓存）：

1. 材料槽（`materialSlot`）
2. 内部库存（18 格）
3. 工具槽（18 格）
4. 机器 6 面相邻方块的 `IItemHandler`（每次统计 / 扣除时实时读取）

流程：

1. 客户端点击按钮 → `writeClientAction` 把该条 `ManualCraftRecipe`（锭、产物、need、yield）发给服务端；
2. 服务端（`performManualCraft`）：
   - 重新调用 `ManualCraftRecipe.isValid` 校验（锭必须是 `ingot` 前缀；输出必须是同材料部件）；
   - 用 `getAvailableIngotCount` 统计上述可访问库存中同材料锭的总数，不足则拒绝；
   - 依次从材料槽 → 内部库存 → 工具槽 → 相邻容器用 `IItemHandler#extractItem` 扣除 `need` 个锭；
   - 按 `yield` 分批（每批 ≤ 64）把产物放入内部库存，放不下则掉落在机器旁；
   - 更新已合成数量并播放按钮音效；
3. 可用锭总数由服务端在 `detectAndSendChanges` 中同步给客户端（`ManualCraftGridWidget#readUpdateInfo`）。

---

## 3. 实现文件

| 文件 | 作用 |
| --- | --- |
| `src/main/java/com/susy/plusplus/station/MetaTileEntityEnhancedCraftingStation.java` | 机器本体：库存 / 合成逻辑 / NBT / 界面构建 / 手动制作执行 |
| `src/main/java/com/susy/plusplus/station/ManualCraftRecipe.java` | 手动制作配方数据、序列化、部件前缀白名单与校验 |
| `src/main/java/com/susy/plusplus/station/ClientManualCraftResolver.java` | 客户端 JEI 工作台配方广度优先展开与成本折算（`@SideOnly(CLIENT)`） |
| `src/main/java/com/susy/plusplus/station/ManualCraftGridWidget.java` | 9×3 按钮网格控件（绘制 / tooltip / 点击 / 同步） |
| `src/main/java/com/susy/plusplus/station/StationJeiPlugin.java` | JEI 插件，保存 `IJeiRuntime` |
| `src/main/java/com/susy/plusplus/client/SuStationTextures.java` | 客户端贴图登记（`SimpleOrientedCubeRenderer("susyplusplus:station/crafting_station")`） |
| `src/main/resources/assets/susyplusplus/textures/blocks/station/crafting_station/*.png` | 6 张 16×16 贴图（top / bottom / front / back / left / right） |
| `src/main/java/com/susy/plusplus/multiblock/SuMetaTileEntities.java` | 注册机器（ID 32104） |
| `src/main/java/com/susy/plusplus/config/SuConfig.java` | `enableEnhancedCraftingStation` 开关 |
| `src/main/java/com/susy/plusplus/recipe/SuRecipes.java` | 组装机配方 |

构建依赖：`gradle/scripts/dependencies.gradle` 中用
`compileOnly fileTree(dir: 'run/mods', include: ['HadEnoughItems_*.jar', 'jei_*.jar'])`
引入 JEI API（仅编译期，不打包；运行期由整合包提供）。

---

## 4. 界面布局（344 × 238）

```
x: 7                    169  176                 338
   +-- 相邻容器物品列表(8×4) --+   +-- 合成区 3×3 + 输出 -- [材料槽] --+
   +-- 合成记录 18 (2×9) ------+   +-- 手动制作按钮 9×3 (27 格) ------+
   +-- 玩家背包 9×3 + 快捷栏 ---+   +-- 工具槽 18 (2×9) ---------------+
                                    +-- 内部库存 18 (2×9) ------------+
```

- 左列：物品列表（相邻容器，随玩家操作与容器内容同步）→ 18 条合成记录 → 玩家背包；
- 右列：合成区（含清空按钮）→ 材料槽 → 手动制作按钮网格 → 18 工具槽 → 18 内部库存；
- **合成格定位说明**：`CraftingStationInputWidgetGroup` 的子槽位 `selfPosition` 直接取自构造参数
  `(x, y)`，而其父位置又会叠加 group 自身的 `position`。因此必须用 `(0, 0)` 构造，
  再用 `setSelfPosition(new Position(RX, cy))` 把整个组放到右列，否则 9 格会偏移到界面外。

---

## 5. 游戏内验证清单

1. 放置机器（自定义六面贴图），右键打开界面：九宫格合成区应完整位于界面右上方方框内；
2. 在机器周围放箱子并放入铁锭 → 物品列表出现铁锭，点击可取出 / 放回；
3. 在**材料槽**放入铁锭 → 按钮区出现工作台可做的铁部件（铁板、铁杆、齿轮、导线、管道等）；
   鼠标悬停显示「消耗 X 个铁锭 / 产出 Y 个部件」「按工作台手工配方（有损）逐级折算」与当前可用量；
4. 点击按钮 → 铁锭可从材料槽、内部库存、工具槽、**相邻容器的箱子**中被扣除，产物进入内部库存；
   锭不足时按钮置灰并提示「材料不足」；
5. 点击铁板按钮应消耗 **2** 个锭（工作台 2 锭 → 1 板，有损）；不要出现 1 锭换 1 板；
   点击导线 / 管道按钮应出现并按「锭 → 板 → 导线/管道」折算后的锭数消耗；
6. 换成另一种锭（如铜锭）→ 按钮数量与部件种类随之刷新；无工作台配方时显示「未找到该材料的部件配方」；
7. 将工具放入 18 个工具槽、用合成格做手工配方 → 合成记录最多保存 18 条，点击可回填；
8. 拆掉机器 → 内部库存 / 工具槽 / 材料槽 / 合成格中的物品全部掉落。

---

## 6. 已知限制

- 手动制作配方依赖客户端 JEI 数据；未安装 JEI 时按钮区始终显示「未找到该材料的部件配方」。
- 仅使用**工作台（crafting）配方**：只存在于机器配方里的部件不会出现按钮；
  需要额外材料的工作台配方（例如需要橡胶绝缘层的部分线缆）不会出现按钮。
- 配方扫描结果缓存按锭物品 + meta 保存；JEI 重载配方后需重开界面才会重新解析。
- 材料槽物品与可访问锭数由服务端经 MUI1 的 `writeUpdateInfo` 同步给客户端按钮控件；客户端每 10 帧通过客户端动作请求一次权威状态，制作成功后服务端立即强制重推。GTCEu 2.8.10 的 `ModularUIGui` 不调用 `Widget#updateScreen()`，按钮刷新在 `drawInBackground()` 中触发，且不依赖客户端 TileEntity 的 `materialSlot` 字段（MUI1 槽位内容不会写回客户端 TE）。
- 按钮网格最多同时显示 27 个部件；若某材料超过 27 种可手工制作部件，仅显示排序后的前 27 个。
- 相邻容器在统计与扣除时实时读取（机器 6 面）；产物只放入 18 格内部库存，放不下时掉落在机器旁。
