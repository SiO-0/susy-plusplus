# 打包（胶带）板条箱手持工具

> 对应功能：GTCEu **被胶带打包的板条箱**（`MetaTileEntityCrate` + 胶带）的手持交互增强。
>
> 相关代码：[`crate/`](../src/main/java/com/susy/plusplus/crate)、
> [`MetaTileEntityCrateMixin`](../src/main/java/com/susy/plusplus/mixin/MetaTileEntityCrateMixin.java)
>
> 开关：`enableTapedCrateTools`（默认开，加载期开关）。

---

## 1. 背景：GT 的打包板条箱是怎么工作的

GT 的板条箱支持「胶带打包」：手持胶带对板条箱 **潜行 + 右键**，板条箱被打上
`isTaped` 标记。此时拆掉它，掉落的物品形态里带着：

- 物品根标签 **`Taped=true`**；
- 根标签 **`Inventory`**（GT `ItemStackHandler` 序列化：`Size` + `Items`）。

即"一个随身携带、内容物原样保留的箱子"。GT 的 tooltip 也写着
`gregtech.crate.tooltip.taped_movement`。

## 2. 本模组新增的手持交互

### 2.1 右键空气 → 打开板条箱 UI

- 手持打包板条箱 **对空气右键**（不潜行）：直接打开板条箱 UI。
- 布局与 GT 放置后的板条箱 UI **完全一致**
  （`MetaTileEntityCrate#createUI` 反编译照抄：标题 + 槽位网格 + 玩家背包，
  超过 8 行时自动加宽为每行 18 格的 `factor=18` 布局）。
- 槽位直接绑定到物品 NBT 的 `Inventory`，放进/取出的物品即时写回 NBT。
- 潜行右键**方块**仍然是正常的放置行为（`RightClickBlock` 路径，本功能不拦截）。

### 2.2 潜行右键空气 → 拾取设置 UI

两个 **默认关闭** 的开关按钮（`ToggleButtonWidget`，18×18，带 tooltip 与状态文字）：

| 开关 | 图标 | 行为 |
| --- | --- | --- |
| **拾取到板条箱** | `BUTTON_ITEM_OUTPUT` | 开启后，玩家拾取的物品自动放入当前手持的打包板条箱（主手优先，其次副手） |
| **拾取销毁开关** | `BUTTON_ITEM_VOID` | 开启后，板条箱已满、无法继续放入的拾取物品被直接删除（仅拾取开启时生效） |

开关按**板条箱**存放在物品根标签 `SuPPCratePickup` / `SuPPCrateVoid` 上，在
"放置 → 重新打包 → 再拆下"往返中经 `MetaTileEntityCrateMixin` 持久化（见 §4）。

### 2.3 自动拾取的行为细节（参考 Dank Storage）

- 挂在 Forge 的 `EntityItemPickupEvent` 上（Dank Storage
  `DankEventHandler#handleEntityItemPickup` / `DankBlock#onItemPickup` 同款思路），
  仅**服务端**处理；
- 用 `ItemHandlerHelper.insertItemStacked` 整组插入：先叠到已有同类堆叠，再进空槽；
- 全部装下 → 清空物品实体并取消事件（空 stack 的 `EntityItem` 会被 vanilla 自然移除）；
- 装不下 + 销毁开启 → 装得下的部分进箱，剩余直接删除（取消事件）；
- 装不下 + 销毁关闭 → 剩余部分留在物品实体里由 vanilla 正常拾取；
- 插入了东西时播放 vanilla 的拾取音效；
- 任何 GUI 打开时（`openContainer != inventoryContainer`）暂停自动拾取；
- 防套娃：**打包板条箱本身**（含它自己）不能被拾取进板条箱（与电池盒同一理由，
  避免自引用 NBT 无限递归），`TapedCrateInventory#isItemValid` 与
  `#insertItem` 双重把关。

## 3. 实现要点（为什么这么写）

### 3.1 为什么不用 GT 的 `PlayerInventoryHolder.openHandItemUI`

那条路径要求物品实现 `ItemUIFactory`（电池盒物品可以，GT 的板条箱物品是
`MachineItemBlock`，第三方没法给它挂接口），且 `PlayerInventoryHolder` 的
`hand` 字段与 `createUI` 都是包私有。因此本模组照抄
`PlayerInventoryUIFactory` 注册了自己的两个 `UIFactory`：

| 实例 | 注册 id | 名称 |
| --- | --- | --- |
| `TapedCrateUIFactory.CRATE_UI` | 3 | `susyplusplus:taped_crate_ui` |
| `TapedCrateUIFactory.CONFIG_UI` | 4 | `susyplusplus:taped_crate_config_ui` |

（GT 的 `GregTechAPI.UI_FACTORY_REGISTRY` 已占用 0 / 1 / 2。）持有类是
[`TapedCrateHolder`](../src/main/java/com/susy/plusplus/crate/TapedCrateHolder.java)，
与 `PlayerInventoryHolder` 同构（`isValid` 校验"手中物品仍是打开 UI 时的那个"）。

服务端事件里直接调 `factory.openUI(holder, (EntityPlayerMP) player)` ——
`UIFactory#openUI` 是 public final，负责整个"关旧容器 → 发 `PacketUIOpen` →
客户端重建 UI"流程，**不需要任何自定义网络包**。

### 3.2 右键事件为什么客户端不能取消

反编译核实（`PlayerControllerMP#processRightClick`）：客户端的
`CPacketPlayerTryUseItem` 在触发 `RightClickItem` 事件**之前**就已发出。
若客户端取消事件，服务端将收不到包、UI 永远打不开。所以：

- 客户端：取消事件（抑制本地 `useItemRightClick` 的默认动作，ItemBlock 对空气是
  PASS，本无副作用）；
- 服务端：取消事件（抑制其它处理）并打开 UI。

只认主手（`MAIN_HAND`）：主手拿其它物品、副手拿板条箱时不触发，避免
"吃东西时弹出箱子界面"之类的意外。

### 3.3 库存为什么直接放物品根标签（不放 ForgeCaps）

与电池盒同一结论：1.12.2 的 `Item.getNBTShareTag` 只返回普通 tag，
ForgeCaps 在 share tag 同步路径下会丢。GT 打包板条箱自己的 `Taped` /
`Inventory` 也在根标签上，我们跟随同一位置（详见
[`TapedCrateInventory`](../src/main/java/com/susy/plusplus/crate/TapedCrateInventory.java)
的类注释）。

## 4. `MetaTileEntityCrateMixin`：开关的持久化

GT 2.8.10 的 `MetaTileEntityCrate#initFromItemStackData`（javap 核实）会
**移除 `Taped` 并置 `isTaped=false`** —— 打包板条箱放到世界后，"打包"状态本身
不保留（内容物转移进方块实体），物品根标签随之消失。因此两个开关需要在
方块实体 NBT 里往返一次：

| 注入点 | 时机 | 行为 |
| --- | --- | --- |
| `initFromItemStackData` RETURN | 放置 | 从物品数据读入开关（GT 只清它自己的键） |
| `readFromNBT` RETURN | 读档 | 从方块存档读入 |
| `writeToNBT` RETURN | 存档 | 非默认值才写入（不污染未开开关的板条箱） |
| `writeItemStackData` RETURN | 拆下 | 仅当 GT 写了 `Taped=true`（拆下的是打包状态）才写开关 —— 与 GT 的注释同理，保证未打包的空板条箱可以在背包里堆叠 |

另外在 `addInformation` TAIL 给**已打包**的板条箱物品追加两条 tooltip
（右键空气开箱 / 潜行右键空气开设置）。

## 5. 语言键

```
susyplusplus.gui.taped_crate.title          打包板条箱设置
susyplusplus.gui.taped_crate.pickup         拾取到板条箱
susyplusplus.gui.taped_crate.void           拾取销毁开关
susyplusplus.gui.taped_crate.*.tooltip.enabled/disable
                                            两个开关的悬停说明（GT 的 ToggleButtonWidget
                                            会自动给键追加 ".enabled" / ".disabled" 后缀，
                                            必须按后缀提供两条）
susyplusplus.gui.taped_crate.state.on/off   已开启 / 已关闭
susyplusplus.gui.taped_crate.hint           设置保存在这个打包板条箱自身
susyplusplus.tooltip.taped_crate.open       对空气右键可直接打开该板条箱
susyplusplus.tooltip.taped_crate.config     潜行对空气右键可打开拾取设置
```

## 6. 本地化与状态同步的两个坑（1.1.4 修复）

- **标题未本地化**：GT 的 `MetaTileEntity#getMetaName()` 返回的是**语言键**
  （`命名空间.machine.路径`），`getMetaFullName()` 才带 `.name` 后缀；
  `LabelWidget` 渲染时自己会 `I18n.format(text)`，所以标题必须原样传
  `getMetaFullName()` 这个**键**（1.1.4 之前传了不带后缀的 `getMetaName()`，
  键不存在 → 显示原文）。
- **按钮 tooltip 未本地化**：`ToggleButtonWidget` 的 tooltip 键会被自动追加
  `".enabled"` / `".disabled"` 后缀（`LocalizationUtils.formatLines(tooltipText + postfix)`），
  必须为每个开关提供两条带后缀的语言键。
- **「已开启 / 已关闭」状态不同步**：服务端写完手上物品的 NBT 后，客户端手里那份
  堆叠不会自动更新 —— 打开设置 UI 时 `openContainer` 是界面容器，
  `markAsDirty()` 刷的也是它，手持物品所在槽位不在同步列表里。
  修复：写完后对 `inventoryContainer` 发一次 `sendContainerToPlayer`
  （`SPacketWindowItems`），客户端堆叠立刻变新。

## 7. 游戏内验证清单

1. 胶带打包一个装有东西的板条箱并拆下；
2. 手持它对空气右键 → 打开箱 UI，里面物品与打包前一致；取出/放入即时生效；
3. 潜行对空气右键 → 打开设置 UI，两个开关默认关闭；
4. 开「拾取到板条箱」→ 扔物品在地上走过去 → 物品进箱（不进背包），有拾取音效；
5. 箱子塞满后再拾取同类：销毁关 → 拾不下的留在地上/进背包；销毁开 → 拾不下的直接消失；
6. 开关关闭 → 拾取行为与原版一致；
7. 放置 → 重新胶带打包 → 拆下 → 开关设置应保留；
8. 未打包的板条箱物品仍可堆叠（右键/拾取功能均不触发）。
