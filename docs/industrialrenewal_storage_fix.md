# 工业复兴（Industrial Renewal）Storage 多方块：拆底层不再倒空整叠

> 目标 mod：**Industrial Renewal**（modid `industrialrenewal`，本整合包为 `0.21.8`）
> 开关：[`SuConfig.enableIndustrialRenewalStorageFix`](../src/main/java/com/susy/plusplus/config/SuConfig.java)（默认**开**）
> 代码：[`mixin/industrialrenewal/TEStorageMixin`](../src/main/java/com/susy/plusplus/mixin/industrialrenewal/TEStorageMixin.java)

---

## 1. 现象

工业复兴的 **Storage** 是一个 **3×3×2** 的多方块（放置后中心上方一格为 master），
可以像"机架"一样**垂直堆叠**，堆叠后容量按层数叠加（每层 4096 个）。

当玩家拆掉**最下面一层**时，原本应只掉出这一层的物品，
实际却把**整叠（上面所有层）的物品全部喷成掉落物**。

---

## 2. 原因（对 `IndustrialRenewal_1.12.2-0.21.8.jar` 反编译确认）

| 关键事实 | 证据 |
| --- | --- |
| 一个单元是 3×3×2，master 在放置位置上方一格 | `BlockStorage#getMachineBlockPosList` → `MachinesUtils.getBlocksIn3x3x2Centered`；`BlockMultiBlockBase#getMasterPosBasedOnPlace` → `pos.up()` |
| 相邻单元中心相差 3 格，串成一条链 | `TEMultiTankBase#reachTop / checkSize / passValueDown` 全部用 `pos.up(3)` / `pos.down(3)` |
| **整条链共用最底部单元的那一个 `MultiStackHandler`** | `TEStorage#getCapability` 返回 `getMaster().getBottomTE().inventory`；`TEStorage#setSize` 里 `slotLimit = 4096 * 层数` |
| 上方单元自己的 `inventory` 字段从不存东西 | 同上：数据只写在链底 TE 的字段里 |
| 拆任意一块都会走整单元的 `onMasterBreak` | `BlockMultiBlockBase#breakBlock` → `TileEntityMultiBlockBase#breakMultiBlocks`（非 master 会先找到 master） |
| **掉落与否只看"是不是链底"** | `TEStorage#onMasterBreak` = `super.onMasterBreak(); if (isBottom() && inventory.getCount() > 0) spawnItems(inventory.getCount());` |

因此拆掉最下面一层时：

1. 该单元确实是链底 → `isBottom()` 为真；
2. `inventory.getCount()` 是**整条链的总量**；
3. `spawnItems(...)` 把这**全部**喷出来。

此外还有一个隐藏的时序问题：`onMasterBreak()` 是在**方块被清除之前**调用的
（`breakMultiBlocks` 先 `onMasterBreak()`，再循环 `setBlockToAir`），
所以 `super.onMasterBreak()` 里的 `reachTop()/checkSize()` 仍然能看到"自己"这几个方块，
链底往往又被算回即将被删掉的那个 TE 上。

---

## 3. 修复方案（三个注入点）

### 3.1 `HEAD`：拆之前先"分家"

- 只在**被拆单元是链底**、且**总量超过单层 4096** 时才处理；
- 把 `总量 - 4096` 这部分搬进**紧邻的上方单元自己的 `MultiStackHandler`**
  （用反射读 `TEStorage#inventory` 私有字段，**不走 `getCapability`** ——
  那一刻 capability 指向的正是马上要被删除的旧链底）；
- 搬完旧链底只剩 `min(总量, 4096)`。

### 3.2 `Redirect`：只掉本层

拦截 `onMasterBreak` 里对 `MultiStackHandler#getCount()` 的读取，改返回
`min(count, 4096)`。于是：

- `if (isBottom() && count > 0)` 的判断结果不变；
- `spawnItems(count)` 只会喷出**一层容量**，`removeFromCount()` 也只扣这一层的量。

### 3.3 `TAIL`：拆完之后修链 + 兜底

- 把上方单元正式设为**新的链底**：`setBottom(true)`，并把链上每个单元的
  `bottomTE`（public 字段）都指向它，再按**剩余层数** `setSize(层数)` 重置容量、`sync()`。
  不修这一步的话，IR 会把链底留在**即将消失的旧方块实体**上，
  下一次拆上层时 `isBottom()` 仍为 `false`，迁移过去的物品就没机会掉落；
- 兜底：只要旧库存里还剩东西（上方没有合法单元 / 容量不足 / 结构异常），
  统一用 IR 自己的 `Utils.spawnItemStack` 掉到世界上（与正常破坏观感一致），
  **宁可多掉，也不吞物品**。

### 3.4 时序

```
玩家拆掉最底层的任意一块
  └─ BlockMultiBlockBase#breakBlock
       └─ TileEntityMultiBlockBase#breakMultiBlocks (master)
            ├─ [HEAD ]  把 总量-4096 搬进上方单元的 inventory
            ├─ onMasterBreak() 本体
            │    ├─ super.onMasterBreak()       ← IR 重建链（此时方块还在）
            │    └─ spawnItems(min(count,4096)) ← 只掉一层（Redirect）
            ├─ [TAIL ]  修正链底 = 上方单元；剩余物品兜底掉出
            └─ 清除本单元 3×3×2 的方块
```

---

## 4. 行为对照

| 场景 | 原版 IR | 打补丁后 |
| --- | --- | --- |
| 单层，2000 个 | 掉 2000 | 掉 2000（不变） |
| 两层共 6000 个，拆底层 | **掉 6000** | 掉 4096，上方单元保留 1904（容量 4096） |
| 三层共 10000 个，拆底层 | **掉 10000** | 掉 4096，上方两层保留 5904（容量 8192） |
| 拆中间 / 顶层 | 不掉落，数据保留在链底 | 不变（本补丁不介入） |
| 上方单元结构残缺 | **掉整叠** | 掉整叠（无法迁移时的保底，不丢物品） |
| `enableIndustrialRenewalStorageFix = false` | 原版行为 | 原版行为（两个注入点直接返回） |

---

## 5. 开关与兼容性

- 开关：`enableIndustrialRenewalStorageFix`（`config/susyplusplus.cfg`，默认 `true`，改动后需重启）；
- **没装 Industrial Renewal 时完全不执行**：
  [`SuMixinPlugin`](../src/main/java/com/susy/plusplus/mixin/SuMixinPlugin.java) 的
  `shouldApplyMixin()` 会对 `com.susy.plusplus.mixin.industrialrenewal.*` 检查
  `Loader.isModLoaded("industrialrenewal")`，没装就跳过，不会触发 `"required": true` 的崩溃；
- 编译期依赖：`gradle/scripts/dependencies.gradle` 里的
  `compileOnly fileTree(dir: 'run/mods', include: ['IndustrialRenewal*.jar'])`
  （仅用于引用 `TEStorage` / `MultiStackHandler` 类型，不会打进 jar）；
- IR 自身的方法名与字段名**没有混淆**（`javap` 确认 `onMasterBreak` / `inventory` /
  `bottomTE` / `setBottom` / `setSize` 等），所以 mixin 使用 `remap = false`，
  方法体里的 Minecraft 调用仍由 RFG 的 reobf 映射（已对成品 jar 反汇编核对，无 MCP 残留）。

---

## 6. 手动验证步骤

1. 放置一个 Storage 多方块（3×3×2），再在它正上方叠一个（间隔正好贴合）；
2. 用同类物品把两层都塞满（或塞到总量 > 4096）；
3. **拆掉最下面一层的任意一块**：
   - 掉落物总数应为 **4096**（而不是整叠）；
   - 打开上方那一层，里面应仍有 `总量 - 4096` 个物品；
4. 再拆掉现在的底层：应再掉 4096（若剩余不足 4096 则掉剩余全部）；
5. 把 `enableIndustrialRenewalStorageFix` 设为 `false` 重启，重复第 3 步：应恢复"整叠全掉"的原版行为。


---

## 1.1.4 重写：转移改为"按容量直接转记计数"

1.1.2 / 1.1.3 的旧实现是在 `onMasterBreak` HEAD 把 surplus `insertItem` 进上方单元，
但 `MultiStackHandler#insertItem` 受该单元自身 `maxStack = 4096` 限制 ——
**三层以上的塔 surplus 最多可达 4096×(层数-1)，必然迁移不完**，
迁不完的部分被兜底逻辑全部掉落，实际观感就是"修复不生效"。

1.1.4 起改为：

1. `@Redirect` 仍然只把 `spawnItems` 的入参压到 `min(count, 4096)`（只掉一层）；
2. TAIL 时 vanilla 已掉出 ≤4096，旧库存剩下的 `leftover` 必然 ≤ 4096 × 剩余层数，
   也就是新链底容量上限之内：修链（`bottomTE` 指向 `pos.up(3)` 的新链底、
   `setSize(剩余层数)`）后，直接对新链底的 `MultiStackHandler` 做
   `addToCount(leftover)` 并 `sync()` —— 不再受任何 insert 限制，任意层数完整转移；
3. 上方没有合法单元 / 结构异常时仍走兜底掉落，绝不吞物品；
4. `MultiStackHandler` 是单槽聚合库存（`count` + 模板堆叠），链内只能存一种物品，
   "直接加计数"不会混型。

运行日志中 `[SusyIR]` 行（HEAD/TAIL/转移/掉落）可用于现场定位问题。
