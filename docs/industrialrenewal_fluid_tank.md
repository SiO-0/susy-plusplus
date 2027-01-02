# 工业复兴 Fluid Tank 补丁（1.1.5）

针对 **Industrial Renewal**（modid `industrialrenewal`，0.21.8 核实）的 Fluid Tank 多方块储罐补丁，默认开启，`vanillaGtCompat = true` 时自动关闭；未安装 Industrial Renewal 时完全不执行。

配置项：`enableIndustrialRenewalFluidTankTweaks`（默认 `true`，加载期开关，改完需重启）。

## 1. 解除输出速率限制

IR 0.21.8 的 `TEFluidTank#onTick()` 中，最底层 master 每 tick 主动向输出口推流时把单次排液量硬编码为 **1000 mB（1 B/t）**：

```java
tank.drainInternal(handler.fill(tank.drainInternal(1000, false), true), true);
```

而储罐通过 `getCapability` 暴露给管道/机器的流体库存本身并不限速，所以这 `1000` 是唯一瓶颈。

[`TEFluidTankMixin`](../src/main/java/com/susy/plusplus/mixin/industrialrenewal/TEFluidTankMixin.java) 用 `@ModifyConstant` 将这一常量改为 `Integer.MAX_VALUE`：每 tick 的输出量完全由下游 `IFluidHandler#fill` 实际接收量决定（`FluidTank#drainInternal` 内部会与当前流体量取 min，不会溢出），不再有 1000 mB/t 上限。

## 2. GTCEu 多方块储罐风格界面

右键 IR Fluid Tank 任意方块（潜行右键不拦截，保留原版交互）打开与 GTCEu 2.8.10 `MetaTileEntityMultiblockTank#createUITemplate` 同布局的 MUI1 界面：

- 标题 `Fluid Tank` / `流体储罐`（`susyplusplus.gui.ir_fluid_tank.title`）；
- 72×61 的 `TankWidget`，通过 `FluidTankBridge` 绑定整条储罐链共享的底层 `master.getBottomTE().tank`，并开启 `setContainerClicking(true, true)` —— **手持流体桶点击槽位即可直接装入/取出**；
- 玩家背包与快捷栏。

### 为什么需要 `FluidTankBridge`（点击输入不吞流体）

IR 的 `TEFluidTank#tank` 覆写了 `canFill()` / `canDrain()` 并返回 `false`，只允许通过
`fillInternal` / `drainInternal`（即 `inTank#fill` 与 `onTick` 的输出路径）改内容物；
而 GT 2.8.10 的 `TankWidget#fillTankFromStack` 会**先**把手中容器排空得到空桶，
再调用 `fluidTank.fill(...)` 且**忽略返回值**。若把 `bottom.tank` 直接交给 `TankWidget`：
左键/右键装入时桶被清空、罐内流体却不增加（吞流体）；点击空桶取液时则会反向凭空造液。

`FluidTankBridge` 同时实现 `IFluidTank` 与 `IFluidHandler`，`canFill()` / `canDrain()` 返回
`true`，把 `fill` / `drain` 映射到 `bottom.tank.fillInternal` / `drainInternal`，与 IR 自己的
`inTank` 行为完全一致：左键整组输入、右键单桶输入（GT 原生确认方式），实际装入量 =
容器排空量，罐内流体由底层 `tank#onContentsChanged` 自动 `sync()`，无额外同步容器。

实现要点：

- [`IRFluidTankUIFactory`](../src/main/java/com/susy/plusplus/irtank/IRFluidTankUIFactory.java) 仿照 GT 的 `MetaTileEntityUIFactory`：只通过网络同步一个 `BlockPos`（注册在 `GregTechAPI.UI_FACTORY_REGISTRY` id 5，GT 占 0-2，打包板条箱占 3-4），两端各自从世界取回 TE，无需自定义网络包或额外同步容器；
- [`IRFluidTankEventHandler`](../src/main/java/com/susy/plusplus/irtank/IRFluidTankEventHandler.java) 只在服务端拦截 `RightClickBlock` 并打开 UI（`CPacketPlayerTryUseItemOnBlock` 在事件之前就已发出，客户端绝不能取消）；
- 两个类直接引用 `TEFluidTank`，因此只在 `SusyPlusPlus#preInit` 中确认已安装 IR 且开关生效后才加载，避免未装 IR 时 `NoClassDefFoundError`。

## 3. 游戏内验证

1. 放一个 IR Fluid Tank，接上输入/输出管线，确认输出不再被限制在 1000 mB/t；
2. 右键罐体任意方块 → 弹出 GTCEu 风格储罐界面，显示当前流体与容量；
3. 手持流体桶点击槽位 → 右键单桶 / 左键整组装入，空桶点击取出，罐内数量与容器内数量严格守恒，不吞流体；
4. 潜行右键 → 不弹界面，保留原版交互；
5. `vanillaGtCompat = true` 重启后 → 输出重新限速 1000 mB/t、右键不弹界面。
