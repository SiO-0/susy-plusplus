package com.susy.plusplus.crate;

import gregtech.api.GregTechAPI;
import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.UIFactory;
import gregtech.api.gui.widgets.DynamicLabelWidget;
import gregtech.api.gui.widgets.ToggleButtonWidget;
import gregtech.api.util.GTUtility;
import gregtech.api.util.LocalizationUtils;
import gregtech.common.metatileentities.storage.MetaTileEntityCrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.IOException;

/**
 * 打包板条箱手持 UI 的 {@link UIFactory}（GT MUI1 体系）。
 *
 * <h2>为什么不能走 GT 的 {@code PlayerInventoryHolder.openHandItemUI}</h2>
 *
 * <p>
 * 那条路径要求物品本身实现 {@code gregtech.api.items.gui.ItemUIFactory}
 * （电池盒就是这么做的）；GT 的板条箱物品是 {@code MachineItemBlock}，
 * 我们无法给第三方类挂接口。而且 {@code PlayerInventoryHolder} 的
 * {@code hand} 字段与 {@code createUI} 都是包私有，第三方只能另起炉灶。
 * 因此这里仿照 {@code PlayerInventoryUIFactory} 自己注册两个工厂，
 * 持有类用 {@link TapedCrateHolder}（与 {@code PlayerInventoryHolder} 同构）。
 * {@link UIFactory#openUI(IUIHolder, EntityPlayerMP)} 是 public final 方法，
 * 服务端调用即可完成整套"开容器 + 同步 + 客户端重建 UI"流程。
 * </p>
 *
 * <h2>两个工厂实例</h2>
 *
 * <ul>
 * <li>{@link #CRATE_UI}（id 3）：普通右键空气 —— 打开打包板条箱 UI，布局与 GT
 * 放置后的板条箱 UI（{@code MetaTileEntityCrate#createUI}，运行版 2.8.10 反编译）
 * 完全一致，槽位绑定到物品 NBT 的 {@code Inventory}；</li>
 * <li>{@link #CONFIG_UI}（id 4）：潜行右键空气 —— 打开设置界面，
 * 两个开关（拾取到板条箱 / 拾取销毁开关）默认关闭，改动经
 * {@link TapedCrateHolder#markAsDirty()} 直接写回手持物品的 NBT。</li>
 * </ul>
 *
 * <p>
 * 注册 id：GT 的 {@code GregTechAPI.UI_FACTORY_REGISTRY} 已占用 0 / 1 / 2
 * （MTE / 玩家背包物品 / 覆盖板），这里用 3 / 4。
 * </p>
 */
public final class TapedCrateUIFactory extends UIFactory<TapedCrateHolder> {

    /** 打包板条箱本体 UI（普通右键空气）。 */
    public static final TapedCrateUIFactory CRATE_UI = new TapedCrateUIFactory(true);

    /** 打包板条箱设置 UI（潜行右键空气）。 */
    public static final TapedCrateUIFactory CONFIG_UI = new TapedCrateUIFactory(false);

    private final boolean crateMode;

    private TapedCrateUIFactory(boolean crateMode) {
        this.crateMode = crateMode;
    }

    /** 在 preInit（两端都要）调用：把两个工厂注册进 GT 的 UI 工厂注册表。 */
    public static void init() {
        GregTechAPI.UI_FACTORY_REGISTRY.register(3,
                GTUtility.gregtechId("taped_crate_ui"), CRATE_UI);
        GregTechAPI.UI_FACTORY_REGISTRY.register(4,
                GTUtility.gregtechId("taped_crate_config_ui"), CONFIG_UI);
    }

    @Override
    protected ModularUI createUITemplate(TapedCrateHolder holder, EntityPlayer entityPlayer) {
        ItemStack stack = holder.getCurrentItem();
        if (!TapedCrateHelper.isTapedCrate(stack)) {
            // 物品在打开过程中被换掉 / 不再是打包板条箱：openUI 对 null 模板会静默返回
            return null;
        }
        return crateMode ? buildCrateUI(holder, entityPlayer, stack) : buildConfigUI(holder, entityPlayer, stack);
    }

    // ------------------------------------------------------------------ 板条箱 UI

    /**
     * 与 GT 放置后的板条箱 UI（运行版 {@code MetaTileEntityCrate#createUI} 反编译）
     * 同一布局：标题 + 按槽位数排布的网格 + 玩家背包。
     * {@code factor} 逻辑照抄 GT：超过 8 行时用双倍宽度（每行 18 格）。
     */
    private ModularUI buildCrateUI(TapedCrateHolder holder, EntityPlayer player, ItemStack stack) {
        int size = TapedCrateHelper.getInventorySize(stack);
        int factor = size / 9 > 8 ? 18 : 9;
        ModularUI.Builder builder = ModularUI
                .builder(GuiTextures.BACKGROUND, 176 + (factor == 18 ? 176 : 0), 8 + size / factor * 18 + 104)
                .label(5, 5, getCrateTitle(stack));
        TapedCrateInventory inventory = TapedCrateHelper.getInventory(stack);
        for (int i = 0; i < size; i++) {
            builder.slot(inventory, i,
                    7 * (factor == 18 ? 2 : 1) + i % factor * 18,
                    18 + i / factor * 18,
                    GuiTextures.SLOT);
        }
        builder.bindPlayerInventory(player.inventory, GuiTextures.SLOT,
                7 + (factor == 18 ? 88 : 0), 18 + size / factor * 18 + 11);
        return builder.build(holder, player);
    }

    /**
     * 标题：GT 自己的板条箱 UI 用 {@code getMetaFullName()}，而那是个<b>未本地化的
     * 语言键</b>（{@code getMetaName() = "命名空间.machine.路径"}，
     * {@code getMetaFullName() = getMetaName() + ".name"}）——
     * {@link gregtech.api.gui.widgets.LabelWidget} 在客户端渲染时会用
     * {@code I18n.format(text)} 做本地化，所以这里必须原样传<b>键</b>，
     * 不能传 {@code getMetaName()}（少了 ".name" 后缀，键不存在 → 直接显示原文），
     * 也不能预格式化。物品形态没有自定义名，无需拼接 CustomName。
     */
    private static String getCrateTitle(ItemStack stack) {
        MetaTileEntityCrate mte = TapedCrateHelper.getCrateMte(stack);
        return mte == null ? stack.getDisplayName() : mte.getMetaFullName();
    }

    // ------------------------------------------------------------------ 设置 UI

    private ModularUI buildConfigUI(TapedCrateHolder holder, EntityPlayer player, ItemStack stack) {
        ModularUI.Builder builder = ModularUI.builder(GuiTextures.BACKGROUND, 176, 112)
                .label(5, 5, LocalizationUtils.format("susyplusplus.gui.taped_crate.title"), 0x404040);

        // 开关 1：拾取到板条箱（默认关）
        builder.widget(new ToggleButtonWidget(7, 18, 18, 18,
                GuiTextures.BUTTON_ITEM_OUTPUT,
                () -> TapedCrateHelper.isPickupEnabled(holder.getCurrentItem()),
                enabled -> setPickupFlag(holder, enabled))
                .setTooltipText("susyplusplus.gui.taped_crate.pickup.tooltip")
                .shouldUseBaseBackground());
        builder.label(31, 24, LocalizationUtils.format("susyplusplus.gui.taped_crate.pickup"), 0x404040);
        builder.widget(new DynamicLabelWidget(31, 38,
                () -> LocalizationUtils.format(TapedCrateHelper.isPickupEnabled(holder.getCurrentItem())
                        ? "susyplusplus.gui.taped_crate.state.on"
                        : "susyplusplus.gui.taped_crate.state.off"),
                0x555555));

        // 开关 2：拾取销毁开关（默认关；仅在"拾取到板条箱"开启时生效）
        builder.widget(new ToggleButtonWidget(7, 50, 18, 18,
                GuiTextures.BUTTON_ITEM_VOID,
                () -> TapedCrateHelper.isVoidEnabled(holder.getCurrentItem()),
                enabled -> setVoidFlag(holder, enabled))
                .setTooltipText("susyplusplus.gui.taped_crate.void.tooltip")
                .shouldUseBaseBackground());
        builder.label(31, 56, LocalizationUtils.format("susyplusplus.gui.taped_crate.void"), 0x404040);
        builder.widget(new DynamicLabelWidget(31, 70,
                () -> LocalizationUtils.format(TapedCrateHelper.isVoidEnabled(holder.getCurrentItem())
                        ? "susyplusplus.gui.taped_crate.state.on"
                        : "susyplusplus.gui.taped_crate.state.off"),
                0x555555));

        // 生效范围提示
        builder.widget(new DynamicLabelWidget(7, 92,
                () -> LocalizationUtils.format("susyplusplus.gui.taped_crate.hint"),
                0x777777));
        return builder.build(holder, player);
    }

    private static void setPickupFlag(TapedCrateHolder holder, boolean enabled) {
        ItemStack stack = holder.getCurrentItem();
        if (!TapedCrateHelper.isTapedCrate(stack)) {
            return;
        }
        TapedCrateHelper.setPickupEnabled(stack, enabled);
        syncHeldStack(holder);
    }

    private static void setVoidFlag(TapedCrateHolder holder, boolean enabled) {
        ItemStack stack = holder.getCurrentItem();
        if (!TapedCrateHelper.isTapedCrate(stack)) {
            return;
        }
        TapedCrateHelper.setVoidEnabled(stack, enabled);
        syncHeldStack(holder);
    }

    /**
     * 把改动后的手持板条箱 NBT 立刻同步给客户端。
     *
     * <p>
     * 服务端把开关写进手上物品的 NBT 后，客户端手里那份堆叠<b>不会</b>自动更新：
     * vanilla 的库存同步走的是 {@code inventoryContainer.detectAndSendChanges()}
     * （玩家 tick 里跑），而打开设置 UI 时 {@code openContainer} 是我们的界面容器，
     * {@link TapedCrateHolder#markAsDirty()} 刷新的也只是它 —— 手持物品所在槽位
     * 根本不在同步列表里。于是设置界面的「已开启 / 已关闭」状态文字
     * （客户端 {@code DynamicLabelWidget} 直接读手上堆叠的 NBT）会一直停在旧值。
     * 这里主动对 {@code inventoryContainer} 发一次 {@code SPacketWindowItems}
     * （{@code sendContainerToPlayer}），客户端手里的堆叠立刻变新，文字随之刷新。
     * </p>
     */
    private static void syncHeldStack(TapedCrateHolder holder) {
        holder.markAsDirty();
        if (holder.player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) holder.player).sendContainerToPlayer(holder.player.inventoryContainer);
        }
    }

    // ------------------------------------------------------------------ 同步（照抄 PlayerInventoryUIFactory）

    @Override
    @SideOnly(Side.CLIENT)
    protected TapedCrateHolder readHolderFromSyncData(PacketBuffer syncData) {
        EnumHand hand = EnumHand.values()[syncData.readByte()];
        ItemStack itemStack;
        try {
            itemStack = syncData.readItemStack();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        return new TapedCrateHolder(player, hand, itemStack);
    }

    @Override
    protected void writeHolderToSyncData(PacketBuffer syncData, TapedCrateHolder holder) {
        syncData.writeByte(holder.hand.ordinal());
        ItemStack current = holder.getCurrentItem();
        syncData.writeItemStack(current == null ? ItemStack.EMPTY : current);
    }
}
