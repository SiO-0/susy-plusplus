package com.susy.plusplus.config;

import com.susy.plusplus.Tags;

import net.minecraftforge.common.config.Config;

/**
 * Susy Plus Plus 的配置文件。
 *
 * <p>
 * 使用 Forge 1.12.2 的注解式配置（{@link Config}）。Forge 的 {@code ConfigManager}
 * 会在模组构造阶段自动读取/生成配置文件：
 * </p>
 *
 * <pre>
 * .minecraft/config/susyplusplus.cfg
 * </pre>
 *
 * <p>
 * 这些都是<b>加载期开关</b>：改动后需要<b>重启游戏</b>才会生效
 * （物品/方块/机器的注册无法在运行时热插拔）。
 * </p>
 *
 * <p>
 * 注意：即使对应物品被关闭，其依赖的材料/纹理也不会出错 ——
 * 只是不再注册物品、机器与相关配方。
 * </p>
 */
@Config(modid = Tags.MOD_ID)
public class SuConfig {

        @Config.Comment({
                        "Adapt to VANILLA GregTech instead of SUSY (适配原版 GT 而不是 SUSY).",
                        "When ON:",
                        "  1) the 'Waterproof Paint' fluid material is NOT registered;",
                        "  2) the Waterproof Spray Can is instead made in the CANNER from",
                        "     Empty Spray Can + Liquid Silicone Rubber 576 mB (no mixer recipe);",
                        "  3) the Wireless Energy Transmission Tower is NOT registered;",
                        "  4) the rubber fluid-pipe tweaks are skipped;",
                        "  5) the Pyrotech recipe tweaks are skipped;",
                        "  6) the Fluid Sample Storage machines (MV / HV / EV) are NOT registered;",
                        "  7) the Industrial Renewal Fluid Tank tweaks (unlimited output + GTCEu-style GUI) are skipped.",
                        "启用后：不再注册「防水漆液」流体材料；防水喷漆改为在灌装机里用",
                        "「空喷漆罐 + 液态硅橡胶 576 mB」合成（不再有搅拌机配方）；",
                        "同时不注册无线能量传输塔与流体样品存储、跳过橡胶管道修改与火种科技配方，",
                        "并关闭工业复兴 Fluid Tank 补丁（解除输出限速 + GTCEu 风格界面）。",
                        "Default: false"
        })
        public static boolean vanillaGtCompat = false;

        @Config.Comment({
                        "Enable the Waterproof Spray Can item (and its canner/mixer recipes).",
                        "启用防水喷漆物品（以及灌装机/搅拌机的相关配方）。",
                        "Default: true"
        })
        public static boolean enableWaterproofSprayCan = true;

        @Config.Comment({
                        "Enable the Battery Case item (and its assembler recipe).",
                        "启用电池盒物品（以及其组装机配方）。",
                        "Default: true"
        })
        public static boolean enableBatteryCase = true;

        @Config.Comment({
                        "Item slots of the Battery Case: 2, 4, 8 or 16. Other values snap to the nearest one.",
                        "Note: the slot count is stored in each case's own NBT, so changing this only affects",
                        "cases that are created (or loaded with fewer slots) afterwards; an existing case never",
                        "loses its batteries.",
                        "电池盒的物品槽位数：2 / 4 / 8 / 16（填其它值会取最接近的一档）。",
                        "注意：槽位数记在每个电池盒自己的 NBT 里，所以改动只影响之后创建的电池盒",
                        "（或读档时槽位更少的那些）；已存在的电池盒不会因此丢电池。",
                        "Default: 4"
        })
        @Config.RangeInt(min = 2, max = 16)
        public static int batteryCaseSlots = 4;

        @Config.Comment({
                        "Allow putting a Battery Case inside another Battery Case (nesting).",
                        "A nested case counts as a battery (its whole charge is aggregated), and a case can",
                        "never be put inside itself.",
                        "允许把电池盒放进另一个电池盒（套娃）。",
                        "盒中的电池盒会被当作一块电池参与充放电（电量会计入总量），但电池盒不能装它自己。",
                        "Default: false"
        })
        public static boolean batteryCaseNesting = false;

        @Config.Comment({
                        "Handheld tools for GT's TAPE-PACKED crates (susyplusplus 1.1.4):",
                        "  1) right-click AIR with a packed crate in hand -> opens the crate UI",
                        "     (same layout as opening the placed crate);",
                        "  2) sneak + right-click AIR -> settings UI with two toggles:",
                        "     'Pickup into crate' (auto-collect picked-up items into the held packed",
                        "     crate) and 'Void pickup' (destroy picked-up items that no longer fit).",
                        "Both toggles are stored per-crate in the item NBT and default to OFF.",
                        "GTCEu 打包（胶带）板条箱的手持工具（susyplusplus 1.1.4）：",
                        "  1) 手持打包板条箱对空气右键 -> 直接打开板条箱 UI（与放置后打开完全一致）；",
                        "  2) 潜行对空气右键 -> 设置界面，含两个默认关闭的开关：",
                        "     「拾取到板条箱」（自动把拾取的物品放进手持打包板条箱）与",
                        "     「拾取销毁开关」（板条箱已满无法放入时直接删除该次拾取的物品）。",
                        "两个开关都按板条箱存在物品 NBT 里，默认关闭。",
                        "Default: true"
        })
        public static boolean enableTapedCrateTools = true;

        @Config.Comment({
                        "Enable the Reinforced PBF multiblock machine (and its crafting recipe).",
                        "强化土高炉多方块机器（以及其工作台配方）。",
                        "Note: the Reinforced Firebrick block is always available.",
                        "注意：强化耐火砖方块始终可用。",
                        "Default: true"
        })
        public static boolean enableReinforcedPbf = true;

        @Config.Comment({
                        "Parallel count of the Reinforced PBF.",
                        "强化土高炉的并行数。",
                        "Range: 1 ~ 64, Default: 4"
        })
        @Config.RangeInt(min = 1, max = 64)
        public static int reinforcedPbfParallel = 4;

        @Config.Comment({
                        "Enable the Wireless Energy Transmission Tower multiblock machine.",
                        "启用无线能量传输塔多方块机器。",
                        "Note: it needs a Susy-Core cargo drone (renamed with an anvil to \"x y z\")",
                        "      and GT batteries in the input bus.",
                        "注意：需要 Susy-Core 的货运无人机（用铁砧改名为「x y z」）与输入总线里的 GT 电池。",
                        "Default: true"
        })
        public static boolean enableWirelessEnergyTower = true;

        @Config.Comment({
                        "Enable the Configurator item (Shift+V opens its UI).",
                        "启用配置器物品（Shift+V 打开界面）。",
                        "Default: true"
        })
        public static boolean enableConfigurator = true;

        @Config.Comment({
                        "Enable the Trolley item: Shift+right-click a GT machine to pick it up (no drops),",
                        "right-click to put it back down (full NBT is kept, including caches and covers).",
                        "Multiblock controllers / multiblock parts cannot be picked up.",
                        "启用手推车物品：Shift+右键 GT 机器搬起（零掉落），右键放下",
                        "（完整保留 NBT，含缓存与封面）。多方块控制器 / 多方块部件不可搬起。",
                        "Default: true"
        })
        public static boolean enableTrolley = true;

        @Config.Comment({
                        "Enable the Storage Scanner machine (MV).",
                        "It scans nearby block entities that expose an item inventory (chests, furnaces,",
                        "GT machines, other mods' containers - including non player placed ones) and",
                        "exposes them as ONE aggregate inventory, so hoppers can pull items out of it.",
                        "启用存储检测器机器（MV）：扫描周围带物品库存的方块实体（箱子/熔炉/GT 机器/",
                        "其它 mod 容器，含非玩家放置的），并聚合成一个库存对外暴露，漏斗可直接抽取。",
                        "Default: true"
        })
        public static boolean enableStorageScanner = true;

        @Config.Comment({
                        "Enable the Steam Pump cover (susyplusplus:steam_pump).",
                        "Acts exactly like GT's LV Electric Pump cover but is limited to STEAM",
                        "(gregtech:steam and susy:dense_steam) at a fixed 1024 L/t; no EU, no internal buffer.",
                        "启用「蒸汽泵」覆盖板：与 GT 的 LV 电动泵覆盖板行为一致，但只允许通过蒸汽",
                        "（gregtech:steam / susy:dense_steam），固定 1024 L/t、不耗电、无内部缓存。",
                        "Default: true"
        })
        public static boolean enableSteamPump = true;

        @Config.Comment({
                        "Enable the redstone-controlled valves added by this mod:",
                        "  - Fluid Valve  (susyplusplus:fluid_valve)     : no buffer, does NOT pull by itself",
                        "  - Logistics Valve (susyplusplus:logistics_valve): no buffer, does NOT pull by itself",
                        "  - IR Fluid Valve (susyplusplus:ir_fluid_valve) : no buffer, actively pulls (unlimited rate)",
                        "Behaviour: open with no redstone signal, CLOSED while powered. Wrench = set input face,",
                        "Shift+Wrench = set output face. While closed the pipes stay connected; only the flow stops.",
                        "启用本模组添加的红石控制阀门（流体阀 / 物流阀 / IR 流体阀）：",
                        "无信号导通、有信号断开；扳手设输入面、Shift+扳手设输出面；",
                        "关闭时管道仍保持连接，只是流体/物品无法通过。",
                        "Default: true"
        })
        public static boolean enableRedstoneValves = true;

        @Config.Comment({
                        "Storage Scanner: de-duplicate containers that share ONE inventory.",
                        "Multiblock storages (e.g. Industrial Renewal's storage rank) return the SAME",
                        "inventory from every block entity, which would make the scanned items count",
                        "N times (N = number of blocks). Enable to count such shared inventories once.",
                        "存储检测器：对“共享同一份库存”的容器去重。",
                        "多方块存储（例如工业复兴 storage rank）的每个方块实体都返回同一份库存，",
                        "不去重会把扫到的物品按方块数重复计算 N 倍。",
                        "Default: true"
        })
        public static boolean storageScannerDedupeMultiblockStorage = true;

        @Config.Comment({
                        "Rubber pipe tweaks:",
                        "  1) make the Rubber fluid pipe's throughput equal to Steel's;",
                        "  2) add Alloy Smelter recipes for rubber fluid pipes",
                        "     (rubber rods + matching STEEL extruder shape, 7 EU/t, shape NOT consumed).",
                        "橡胶管道修改：",
                        "  1) 把橡胶流体管道的速率改成与钢一致；",
                        "  2) 添加合金炉配方（橡胶条 + 对应【钢】模头（不消耗），7 EU/t）产出各尺寸橡胶流体管道。",
                        "Default: false"
        })
        public static boolean enableRubberPipeTweaks = false;

        @Config.Comment({
                        "Pyrotech (火种科技) recipe tweaks: the Dryer / Extractor / Forge Hammer recipes added by this mod.",
                        "本模组添加的火种科技(Pyrotech)相关配方（干燥机 / 提取机 / 锻造锤）。",
                        "Default: true"
        })
        public static boolean enablePyrotechRecipeTweaks = true;

        @Config.Comment({
                        "Enable the multiblock crates added by this mod:",
                        "  - Steel Multiblock Crate (4,000,000 items) + Steel Item Valve",
                        "  - Clean Stainless Steel Multiblock Crate (64,000,000 items) + Item Valve",
                        "  - Reinforced Titanium Multiblock Crate (128,000,000 items) + Item Valve",
                        "Multiblock tanks are NOT part of this mod (Susy-Core provides its own).",
                        "启用本模组添加的多方块板条箱（含对应物品阀门，详见 docs/multiblock_crate_and_tank_upgrades.md）。",
                        "多方块储罐不在本模组（Susy-Core 自带）。",
                        "Default: true"
        })
        public static boolean enableMultiblockStorage = true;

        @Config.Comment({
                        "Enable the Fluid Sample Storage machines (MV / HV / EV) added by this mod:",
                        "32 independent fluid tanks each, no items, no recipe processing, NO energy usage.",
                        "Per-tank capacity: MV = 32,000 L, HV = 64,000 L, EV = 128,000 L.",
                        "启用本模组添加的流体样品存储（MV / HV / EV）：各 32 个独立储罐、无物品槽、不处理配方、不耗电。",
                        "每格容量：MV = 32,000 L，HV = 64,000 L，EV = 128,000 L。",
                        "Default: true"
        })
        public static boolean enableFluidSamplesStorage = true;

        @Config.Comment({
                        "Enable the Electric Grinder multiblock (LV electric macerator, 32 parallels).",
                        "启用电动碾磨机多方块（LV 电动研磨机，32 并行）。",
                        "Default: true"
        })
        public static boolean enableElectricGrinder = true;

        @Config.Comment({
                        "Master switch for the two 'third-party patches' (both default ON, purely cosmetic):",
                        "  1) XNet: the UI strings that are HARDCODED in xnet's code (controller messages and",
                        "     the redstone-proxy tooltips) are replaced with localisable keys, so they follow",
                        "     the game language. NOTE: the plain XNet translation file",
                        "     (assets/xnet/lang/zh_cn.lang) shipped by this mod is NOT affected by this switch.",
                        "  2) HoloInventory: aiming at a GT machine now shows the machine's real name instead of",
                        "     nothing (HoloInventory asks the item handler for a name via its api, which GT",
                        "     predates - this patch supplies the name).",
                        "Set to false to restore the untouched third-party behaviour.",
                        "第三方补丁总开关（默认开，纯显示层面）：",
                        "  1) XNet：把 xnet 里【硬编码】的界面文字（控制器提示、红石代理方块 tooltip）",
                        "     换成可本地化的键，从而跟随游戏语言；",
                        "     ⚠ 本模组附带的 xnet 中文语言文件不受此开关影响。",
                        "  2) HoloInventory：对准 GT 机器时显示真正的机器名（原本因缺少名称接口而空白）。",
                        "设为 false 即恢复第三方 mod 的原始行为。",
                        "Default: true"
        })
        public static boolean enableThirdPartyPatches = true;

        @Config.Comment({
                        "Fix Industrial Renewal's 3x3x2 Storage multiblock (modid 'industrialrenewal').",
                        "Breaking the BOTTOM unit of a vertically stacked storage tower used to dump the WHOLE",
                        "tower's inventory as item entities, because the stack shares ONE inventory that lives",
                        "in the bottom unit. With this on, only the destroyed unit's capacity (4096 items) is",
                        "dropped and the remaining items are moved into the unit that becomes the new bottom.",
                        "修复工业复兴(Industrial Renewal)的 3×3×2 Storage 多方块：拆掉垂直堆叠中最下面一层时，",
                        "原本会把整叠的库存全部喷出（整叠共用最底层单元里的同一份库存）。",
                        "开启后只掉落被拆那一层的容量（4096 个），其余物品转移到新的最底层单元。",
                        "Requires Industrial Renewal to be installed; otherwise this option does nothing.",
                        "仅在安装了 Industrial Renewal 时生效。",
                        "Default: true"
        })
        public static boolean enableIndustrialRenewalStorageFix = true;

        @Config.Comment({
                        "Remove Industrial Renewal's Fluid Tank output rate limit (hardcoded 1000 mB/t)",
                        "and add a GTCEu multiblock-tank-style GUI on right-click (bucket fill/empty supported).",
                        "Default: true, but automatically disabled when vanillaGtCompat is ON.",
                        "解除工业复兴(Industrial Renewal) Fluid Tank 多方块储罐的输出速率限制",
                        "（原本硬编码 1000 mB/t），并新增类似 GTCEu 多方块储罐的右键界面",
                        "（支持手持桶直接装入/取出）。",
                        "默认开启；开启 vanillaGtCompat 时自动关闭。",
                        "Requires Industrial Renewal to be installed; otherwise this option does nothing.",
                        "仅在安装了 Industrial Renewal 时生效。",
                        "Default: true"
        })
        public static boolean enableIndustrialRenewalFluidTankTweaks = true;

        @Config.Comment({
                        "Show GTCEM-style low-power hints on all GregTech recipe machines.",
                        "States: L1 power-limited (yellow), L2 not enough power / voltage too low (red),",
                        "L3 power interrupted (red, one-shot chat notice when opening the machine GUI).",
                        "Displayed in the multiblock indicator tooltip, The One Probe, and on GUI open.",
                        "在所有 GT 配方机器上显示 GTCEM 风格的「能量不足」提示：",
                        "L1 电力受限（黄）/ L2 电力不足或电压过低（红）/ L3 供电中断（红，开 GUI 时一次性聊天提醒）。",
                        "展示位置：多方块指示器 tooltip、The One Probe、以及打开机器界面时的一次状态消息。",
                        "Default: true"
        })
        public static boolean enableLowPowerHints = true;

        @Config.Comment({
                        "Enhanced Crafting Station: a workbench-style machine with 18 tool slots, 18 recipe memory",
                        "slots, an adjacent-container item list (AE crafting-terminal style), a material slot and",
                        "JEI-driven manual crafting buttons (ingot -> same-material parts, minimal integer ingots).",
                        "增强版合成站：18 个工具槽、18 条合成记录、相邻容器物品列表（AE 合成终端风格）、材料槽，",
                        "以及按 JEI 配方动态生成的手动制作按钮（锭 → 同材料部件，按最少整数锭计算）。",
                        "Default: true"
        })
        public static boolean enableEnhancedCraftingStation = true;
}
