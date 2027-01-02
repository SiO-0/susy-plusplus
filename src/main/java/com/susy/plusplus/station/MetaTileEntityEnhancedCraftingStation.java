package com.susy.plusplus.station;

import com.susy.plusplus.client.SuStationTextures;
import com.susy.plusplus.config.SuConfig;

import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.widgets.ClickButtonWidget;
import gregtech.api.gui.widgets.CraftingStationInputWidgetGroup;
import gregtech.api.gui.widgets.ImageWidget;
import gregtech.api.gui.widgets.SlotWidget;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.storage.ICraftingStorage;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.LocalizationUtils;
import gregtech.api.util.Position;
import gregtech.common.gui.widget.craftingstation.CraftingSlotWidget;
import gregtech.common.gui.widget.craftingstation.ItemListGridWidget;
import gregtech.common.gui.widget.craftingstation.MemorizedRecipeWidget;
import gregtech.common.inventory.handlers.SingleItemStackHandler;
import gregtech.common.inventory.handlers.ToolItemStackHandler;
import gregtech.common.inventory.itemsource.ItemSources;
import gregtech.common.inventory.itemsource.sources.InventoryItemSource;
import gregtech.common.metatileentities.storage.CraftingRecipeLogic;
import gregtech.common.metatileentities.storage.CraftingRecipeMemory;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.lang3.tuple.Pair;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 增强版 GTCEu Crafting Station（工作台 / 合成站）。
 *
 * <p>
 * 在原版 {@code MetaTileEntityWorkbench} 的基础上扩展：
 * </p>
 * <ul>
 * <li>相邻容器物品读取与访问区域（AE 合成终端风格物品列表）；</li>
 * <li>3×3 合成区域 + 输出槽 + 清空按钮；</li>
 * <li><b>18 个工具槽</b>（原版 9 个）；</li>
 * <li><b>18 条合成记录</b>（原版 9 条）；</li>
 * <li>1 个「材料槽」+ 按 JEI 配方动态生成的<b>手动制作按钮</b>（9×3）：</li>
 * <li>18 格内部库存（可被相邻容器列表与手动制作共用）。</li>
 * </ul>
 *
 * <p>
 * 手动制作逻辑：客户端解析 JEI 中「该锭材料 → 同材料部件」的配方，按最小整数比
 * 计算需要消耗的锭数与产出的部件数；点击按钮后把该条配方数据发给服务端，
 * 服务端校验后从可访问库存（工具槽 / 内部库存 / 材料槽 / 相邻容器）中扣除锭，
 * 产出部件放入内部库存，放不下则掉落在机器旁。
 * </p>
 */
public class MetaTileEntityEnhancedCraftingStation extends MetaTileEntity implements ICraftingStorage {

    /** 工具槽数量。 */
    public static final int TOOL_SLOTS = 18;
    /** 合成记录数量。 */
    public static final int RECIPE_MEMORY_SLOTS = 18;
    /** 内部库存格数。 */
    public static final int INTERNAL_SLOTS = 18;

    private static final int GUI_WIDTH = 344;
    private static final int GUI_HEIGHT = 238;
    private static final int RX = 176;

    private final ItemStackHandler craftingGrid = new SingleItemStackHandler(9);
    private final ItemStackHandler internalInventory = new GTItemStackHandler(this, INTERNAL_SLOTS);
    private final ItemStackHandler toolInventory = new ToolItemStackHandler(TOOL_SLOTS);
    private final ItemStackHandler materialSlot = new GTItemStackHandler(this, 1);
    private final CraftingRecipeMemory recipeMemory = new CraftingRecipeMemory(RECIPE_MEMORY_SLOTS);

    private CraftingRecipeLogic recipeLogic;
    private boolean sourcesAdded = false;
    private int itemsCrafted;

    public MetaTileEntityEnhancedCraftingStation(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityEnhancedCraftingStation(metaTileEntityId);
    }

    // ------------------------------------------------------------------ ICraftingStorage

    @Override
    public World getWorld() {
        return super.getWorld();
    }

    @Override
    public ItemStackHandler getCraftingGrid() {
        return craftingGrid;
    }

    @Override
    public CraftingRecipeMemory getRecipeMemory() {
        return recipeMemory;
    }

    // ------------------------------------------------------------------ 库存访问

    public ItemStackHandler getMaterialSlot() {
        return materialSlot;
    }

    public ItemStack getMaterialSlotStack() {
        return materialSlot.getStackInSlot(0);
    }

    public ItemStackHandler getInternalInventory() {
        return internalInventory;
    }

    public ItemStackHandler getToolInventory() {
        return toolInventory;
    }

    public CraftingRecipeLogic getCraftingRecipeLogic() {
        if (getWorld() == null) {
            return null;
        }
        if (this.recipeLogic == null) {
            this.recipeLogic = new CraftingRecipeLogic(this);
            this.recipeLogic.setItemsCraftedAmount(this.itemsCrafted);
        }
        return this.recipeLogic;
    }

    /** 服务端：首次打开界面时把本地库存与相邻容器注册进 ItemSources。 */
    private void createCraftingRecipeLogic(EntityPlayer player) {
        World world = getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        CraftingRecipeLogic logic = getCraftingRecipeLogic();
        if (logic == null) {
            return;
        }
        if (logic.getItemsCraftedAmount() != this.itemsCrafted) {
            logic.setItemsCraftedAmount(this.itemsCrafted);
        }
        ItemSources sources = logic.getItemSourceList();
        if (sources != null && !sourcesAdded) {
            sourcesAdded = true;
            sources.addItemHandler(new InventoryItemSource(world, materialSlot, -3));
            sources.addItemHandler(new InventoryItemSource(world, toolInventory, -2));
            sources.addItemHandler(new InventoryItemSource(world, internalInventory, -1));
            logic.checkNeighbourInventories(getPos());
        }
    }

    // ------------------------------------------------------------------ 手动制作

    /**
     * 收集手动制作可访问的库存：材料槽 → 内部库存 → 工具槽 → 6 面相邻容器。
     *
     * <p>
     * 不经过 GT 的 {@code ItemSources} 汇总，直接遍历真实库存，避免汇总缓存未刷新时
     * 读不到材料槽 / 相邻容器中的锭。
     * </p>
     */
    private List<IItemHandler> collectAccessibleHandlers() {
        List<IItemHandler> handlers = new ArrayList<>();
        handlers.add(materialSlot);
        handlers.add(internalInventory);
        handlers.add(toolInventory);
        World world = getWorld();
        if (world != null) {
            BlockPos pos = getPos();
            for (EnumFacing facing : EnumFacing.VALUES) {
                TileEntity te = world.getTileEntity(pos.offset(facing));
                if (te == null) {
                    continue;
                }
                try {
                    IItemHandler handler = te.getCapability(
                            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, facing.getOpposite());
                    if (handler != null) {
                        handlers.add(handler);
                        continue;
                    }
                } catch (Throwable ignored) {
                    // 某些相邻方块的 capability 可能抛异常，尝试下述兜底
                }
                // 兜底：直接实现 IItemHandler 或仅实现 IInventory 的老式容器
                if (te instanceof IItemHandler) {
                    handlers.add((IItemHandler) te);
                } else if (te instanceof net.minecraft.inventory.IInventory) {
                    handlers.add(new net.minecraftforge.items.wrapper.InvWrapper(
                            (net.minecraft.inventory.IInventory) te));
                }
            }
        }
        return handlers;
    }

    private static boolean isSameIngot(ItemStack stack, UnificationEntry ingotEntry) {
        if (stack == null || stack.isEmpty() || ingotEntry == null) {
            return false;
        }
        UnificationEntry entry = OreDictUnifier.getUnificationEntry(stack);
        return entry != null && entry.orePrefix == OrePrefix.ingot
                && entry.material == ingotEntry.material;
    }

    /** 当前可访问库存中某锭的总数量（服务端权威）。 */
    public int getAvailableIngotCount(ItemStack ingot) {
        if (ingot == null || ingot.isEmpty() || getWorld() == null) {
            return 0;
        }
        UnificationEntry ingotEntry = OreDictUnifier.getUnificationEntry(ingot);
        if (ingotEntry == null || ingotEntry.orePrefix != OrePrefix.ingot) {
            return 0;
        }
        int total = 0;
        for (IItemHandler handler : collectAccessibleHandlers()) {
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack stack = handler.getStackInSlot(i);
                if (isSameIngot(stack, ingotEntry)) {
                    total += stack.getCount();
                }
            }
        }
        return total;
    }

    /**
     * 服务端执行一次手动制作：扣除最少整数锭、产出对应数量部件。
     *
     * @return 是否成功
     */
    public boolean performManualCraft(ManualCraftRecipe recipe) {
        World world = getWorld();
        if (world == null || world.isRemote) {
            return false;
        }
        if (!SuConfig.enableEnhancedCraftingStation || !ManualCraftRecipe.isValid(recipe)) {
            return false;
        }
        CraftingRecipeLogic logic = getCraftingRecipeLogic();
        if (logic == null) {
            return false;
        }
        ItemStack ingot = recipe.getIngot();
        int need = recipe.getNeedIngots();
        UnificationEntry ingotEntry = OreDictUnifier.getUnificationEntry(ingot);
        if (ingotEntry == null || ingotEntry.orePrefix != OrePrefix.ingot) {
            return false;
        }
        if (getAvailableIngotCount(ingot) < need) {
            return false;
        }
        // 直接从真实库存扣除（材料槽 → 内部库存 → 工具槽 → 相邻容器）
        int remainingNeed = need;
        for (IItemHandler handler : collectAccessibleHandlers()) {
            if (remainingNeed <= 0) {
                break;
            }
            for (int i = 0; i < handler.getSlots() && remainingNeed > 0; i++) {
                ItemStack stack = handler.getStackInSlot(i);
                if (!isSameIngot(stack, ingotEntry)) {
                    continue;
                }
                try {
                    ItemStack extracted = handler.extractItem(i, remainingNeed, false);
                    if (extracted != null && !extracted.isEmpty()) {
                        remainingNeed -= extracted.getCount();
                    }
                } catch (Throwable ignored) {
                    // 只读或不支持抽取的库存跳过
                }
            }
        }
        if (remainingNeed > 0) {
            return false;
        }
        int remaining = recipe.getYield();
        while (remaining > 0) {
            int batch = Math.min(64, remaining);
            ItemStack out = recipe.getOutput().copy();
            out.setCount(batch);
            ItemStack rest = ItemHandlerHelper.insertItemStacked(internalInventory, out, false);
            if (!rest.isEmpty()) {
                BlockPos pos = getPos();
                EntityItem entity = new EntityItem(world,
                        pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, rest);
                world.spawnEntity(entity);
            }
            remaining -= batch;
        }
        this.itemsCrafted += recipe.getYield();
        logic.setItemsCraftedAmount(this.itemsCrafted);
        markDirty();
        BlockPos pos = getPos();
        world.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, SoundCategory.BLOCKS, 0.7f, 1.0f);
        return true;
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    public void update() {
        super.update();
        World world = getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        CraftingRecipeLogic logic = getCraftingRecipeLogic();
        if (logic != null) {
            logic.update();
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setTag("CraftingGridInventory", craftingGrid.serializeNBT());
        data.setTag("ToolInventory", toolInventory.serializeNBT());
        data.setTag("InternalInventory", internalInventory.serializeNBT());
        data.setTag("MaterialInventory", materialSlot.serializeNBT());
        data.setInteger("ItemsCrafted", this.itemsCrafted);
        data.setTag("RecipeMemory", recipeMemory.serializeNBT());
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        this.craftingGrid.deserializeNBT(data.getCompoundTag("CraftingGridInventory"));
        this.toolInventory.deserializeNBT(data.getCompoundTag("ToolInventory"));
        this.internalInventory.deserializeNBT(data.getCompoundTag("InternalInventory"));
        this.materialSlot.deserializeNBT(data.getCompoundTag("MaterialInventory"));
        this.itemsCrafted = data.getInteger("ItemsCrafted");
        this.recipeMemory.deserializeNBT(data.getCompoundTag("RecipeMemory"));
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeVarInt(this.itemsCrafted);
        for (int i = 0; i < craftingGrid.getSlots(); i++) {
            buf.writeItemStack(craftingGrid.getStackInSlot(i));
        }
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.itemsCrafted = buf.readVarInt();
        for (int i = 0; i < craftingGrid.getSlots(); i++) {
            try {
                craftingGrid.setStackInSlot(i, buf.readItemStack());
            } catch (IOException ignored) {
                // 同步数据异常时保持原槽位
            }
        }
    }

    @Override
    public void clearMachineInventory(NonNullList<ItemStack> itemBuffer) {
        super.clearMachineInventory(itemBuffer);
        clearHandler(itemBuffer, craftingGrid);
        clearHandler(itemBuffer, internalInventory);
        clearHandler(itemBuffer, toolInventory);
        clearHandler(itemBuffer, materialSlot);
    }

    private static void clearHandler(List<ItemStack> itemBuffer, IItemHandler handler) {
        if (!(handler instanceof ItemStackHandler)) {
            return;
        }
        ItemStackHandler stackHandler = (ItemStackHandler) handler;
        for (int i = 0; i < stackHandler.getSlots(); i++) {
            ItemStack stack = stackHandler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                itemBuffer.add(stack.copy());
                stackHandler.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    @Override
    public void addInformation(ItemStack stack, World world, List<String> tooltip, boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        tooltip.add(LocalizationUtils.format("susyplusplus.machine.enhanced_crafting_station.tooltip.line1"));
        tooltip.add(LocalizationUtils.format("susyplusplus.machine.enhanced_crafting_station.tooltip.line2"));
        tooltip.add(LocalizationUtils.format("susyplusplus.machine.enhanced_crafting_station.tooltip.line3"));
    }

    // ------------------------------------------------------------------ 渲染

    @Override
    @SideOnly(Side.CLIENT)
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(SuStationTextures.CRAFTING_STATION.getParticleSprite(), getDefaultPaintingColor());
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        SuStationTextures.CRAFTING_STATION.renderOriented(renderState, translation, pipeline, getFrontFacing());
    }

    // ------------------------------------------------------------------ 界面

    @Override
    protected ModularUI createUI(EntityPlayer player) {
        createCraftingRecipeLogic(player);
        CraftingRecipeLogic logic = getCraftingRecipeLogic();
        ModularUI.Builder builder = ModularUI.builder(GuiTextures.BACKGROUND, GUI_WIDTH, GUI_HEIGHT);
        builder.label(6, 5, getMetaFullName(), 0x404040);

        // ---------------- 左列：相邻容器物品列表 + 18 条合成记录 + 玩家背包
        builder.label(7, 12, "susyplusplus.gui.station.containers", 0x404040);
        if (logic != null) {
            builder.widget(new ItemListGridWidget(7, 20, 8, 4, logic.getItemSourceList()));
        }
        builder.label(7, 93, "susyplusplus.gui.station.history", 0x404040);
        for (int i = 0; i < RECIPE_MEMORY_SLOTS; i++) {
            builder.widget(new MemorizedRecipeWidget(recipeMemory, i, craftingGrid,
                    7 + (i % 9) * 18, 102 + (i / 9) * 18));
        }
        builder.bindPlayerInventory(player.inventory, GuiTextures.SLOT, 7, 144);

        // ---------------- 右列：合成区 + 材料槽 + 手动制作按钮 + 18 工具槽 + 内部库存
        if (logic != null) {
            // 与 GT 原版工作台 createWorkbenchTab 的组内偏移保持一致：
            // 原版组在 (4,7)，输出槽/背景/清空按钮/已合成文本的绝对坐标为
            // (79,35)/(75,30)/(65,16)/(88,63)，换算为组内偏移即下面的 +75/+28 等。
            int cy = 16;
            // CraftingStationInputWidgetGroup 的子槽位 selfPosition 直接取自构造参数 (x,y)，
            // 而其父位置又会叠加 group 自身的 position（position = parent + self）。
            // 直接用 (RX, cy) 构造会让九宫格偏移到双倍坐标、跑到界面方框外。
            // 因此先用 (0,0) 构造，再把 group 自身位置设为 (RX, cy)。
            CraftingStationInputWidgetGroup gridGroup =
                    new CraftingStationInputWidgetGroup(0, 0, craftingGrid, logic);
            gridGroup.setSelfPosition(new Position(RX, cy));
            builder.widget(gridGroup);
            builder.widget(new ImageWidget(RX + 71, cy + 23, 26, 26, GuiTextures.SLOT));
            builder.widget(new CraftingSlotWidget(logic, 0, RX + 75, cy + 28));
            builder.widget(new ClickButtonWidget(RX + 61, cy + 9, 8, 8, "",
                    data -> logic.clearCraftingGrid())
                    .setButtonTexture(GuiTextures.BUTTON_CLEAR_GRID)
                    .setTooltipText("susyplusplus.gui.station.clear"));
        }
        builder.label(RX + 102, 8, "susyplusplus.gui.station.material", 0x404040);
        builder.widget(new SlotWidget(materialSlot, 0, RX + 104, 18)
                .setBackgroundTexture(GuiTextures.SLOT)
                .setTooltipText("susyplusplus.gui.station.material.tooltip"));

        builder.label(RX, 82, "susyplusplus.gui.station.manual", 0x404040);
        builder.widget(new ManualCraftGridWidget(RX, 92, this));

        builder.label(RX, 148, "susyplusplus.gui.station.tools", 0x404040);
        for (int i = 0; i < TOOL_SLOTS; i++) {
            builder.widget(new SlotWidget(toolInventory, i,
                    RX + (i % 9) * 18, 156 + (i / 9) * 18)
                    .setBackgroundTexture(GuiTextures.SLOT, GuiTextures.TOOL_SLOT_OVERLAY));
        }
        for (int i = 0; i < INTERNAL_SLOTS; i++) {
            builder.widget(new SlotWidget(internalInventory, i,
                    RX + (i % 9) * 18, 196 + (i / 9) * 18)
                    .setBackgroundTexture(GuiTextures.SLOT));
        }
        return builder.build(getHolder(), player);
    }
}
