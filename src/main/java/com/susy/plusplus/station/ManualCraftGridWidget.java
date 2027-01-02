package com.susy.plusplus.station;

import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.IRenderContext;
import gregtech.api.gui.Widget;
import gregtech.api.util.LocalizationUtils;
import gregtech.api.util.Position;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.TextFormatting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 手动制作按钮区（9 列 × 3 行 = 27 个按钮位）。
 *
 * <p>
 * 服务端通过 {@code detectAndSendChanges} 把「材料槽当前物品 + 可访问锭总数」一起同步给客户端，
 * 客户端据此按 JEI 工作台配方解析出可制作的同材料部件列表，每个按钮以部件图标作为 overlay。
 * 不依赖客户端 TileEntity 的 materialSlot 字段（MUI1 的槽位内容只存在于 Container 中，
 * 不会写回客户端 TileEntity）。
 * </p>
 */
public class ManualCraftGridWidget extends Widget {

    public static final int COLUMNS = 9;
    public static final int ROWS = 3;
    public static final int CELL = 18;
    private static final int MAX_RECIPES = COLUMNS * ROWS;

    private static final int ACTION_CRAFT = 1;
    private static final int ACTION_REQUEST_SYNC = 2;
    private static final int SYNC_STATE = 1;
    private static final int REQUEST_SYNC_INTERVAL = 10;

    /** 绘制帧计数，用于周期性请求服务端同步。 */
    private int drawFrames;

    private final MetaTileEntityEnhancedCraftingStation machine;

    /** 客户端解析出的按钮列表（服务端不用）。 */
    private List<ManualCraftRecipe> recipes = Collections.emptyList();
    private ItemStack lastMaterial = ItemStack.EMPTY;
    private int hoveredIndex = -1;

    /** 服务端同步下来的材料槽物品与当前可用锭总数。 */
    private ItemStack syncedMaterial = ItemStack.EMPTY;
    private int syncedAvailable = 0;

    /** 服务端上次同步值，避免每 tick 重复发。 */
    private ItemStack lastSyncedMaterial = ItemStack.EMPTY;
    private int lastSyncedAvailable = -1;

    public ManualCraftGridWidget(int x, int y, MetaTileEntityEnhancedCraftingStation machine) {
        super(x, y, COLUMNS * CELL, ROWS * CELL);
        this.machine = machine;
    }

    public int getSyncedAvailable() {
        return syncedAvailable;
    }

    // ------------------------------------------------------------------ 同步

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (isClientSide()) {
            return;
        }
        sendStateToClient(false);
    }

    /** 服务端推送材料槽物品与权威锭数；force=true 时忽略去重。 */
    private void sendStateToClient(boolean force) {
        ItemStack material = machine.getMaterialSlotStack();
        int available = machine.getAvailableIngotCount(material);
        if (!force && available == lastSyncedAvailable
                && ItemStack.areItemsEqual(material, lastSyncedMaterial)) {
            return;
        }
        lastSyncedAvailable = available;
        lastSyncedMaterial = material.copy();
        final ItemStack synced = material.copy();
        final int value = available;
        writeUpdateInfo(SYNC_STATE, buffer -> {
            buffer.writeItemStack(synced);
            buffer.writeVarInt(value);
        });
    }

    @Override
    public void readUpdateInfo(int id, PacketBuffer buffer) {
        super.readUpdateInfo(id, buffer);
        if (id == SYNC_STATE) {
            try {
                syncedMaterial = buffer.readItemStack();
            } catch (Exception ignored) {
                syncedMaterial = ItemStack.EMPTY;
            }
            syncedAvailable = buffer.readVarInt();
        }
    }

    // ------------------------------------------------------------------ 客户端逻辑

    /**
     * GTCEu 2.8.10 的 {@code ModularUIGui} 只调用 {@code drawInBackground} 等绘制方法，
     * 不会调用 {@code Widget#updateScreen}，因此必须在这里触发按钮刷新。
     */
    private void refreshClientRecipes() {
        ItemStack material = syncedMaterial.isEmpty()
                ? machine.getMaterialSlotStack()
                : syncedMaterial;
        if (material.isEmpty()) {
            lastMaterial = ItemStack.EMPTY;
            recipes = Collections.emptyList();
            return;
        }
        boolean same = !lastMaterial.isEmpty()
                && lastMaterial.getItem() == material.getItem()
                && lastMaterial.getMetadata() == material.getMetadata();
        if (!same) {
            lastMaterial = new ItemStack(material.getItem(), 1, material.getMetadata());
            recipes = ClientManualCraftResolver.resolve(material);
        }
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    public void drawInBackground(int mouseX, int mouseY, float partialTicks, IRenderContext context) {
        super.drawInBackground(mouseX, mouseY, partialTicks, context);
        if (!isClientSide()) {
            return;
        }
        refreshClientRecipes();
        drawFrames++;
        if (drawFrames % REQUEST_SYNC_INTERVAL == 0) {
            writeClientAction(ACTION_REQUEST_SYNC, buffer -> {
            });
        }
        Position pos = getPosition();
        hoveredIndex = -1;
        for (int i = 0; i < MAX_RECIPES; i++) {
            int cx = pos.x + (i % COLUMNS) * CELL;
            int cy = pos.y + (i / COLUMNS) * CELL;
            if (i < recipes.size()) {
                ManualCraftRecipe recipe = recipes.get(i);
                boolean canCraft = syncedAvailable >= recipe.getNeedIngots();
                if (canCraft) {
                    GuiTextures.SLOT.draw(cx, cy, CELL, CELL);
                } else {
                    GuiTextures.SLOT_DARKENED.draw(cx, cy, CELL, CELL);
                }
                Widget.drawItemStack(previewStack(recipe), cx + 1, cy + 1, null);
                if (!canCraft) {
                    Widget.drawSolidRect(cx + 1, cy + 1, CELL - 2, CELL - 2, 0x88000000);
                }
                if (isMouseOver(cx, cy, CELL, CELL, mouseX, mouseY)) {
                    hoveredIndex = i;
                }
            } else {
                GuiTextures.SLOT_DARKENED.draw(cx, cy, CELL, CELL);
            }
        }
        if (recipes.isEmpty()) {
            String hint = I18n.format(syncedMaterial.isEmpty()
                    ? "susyplusplus.gui.station.manual.place_ingot"
                    : "susyplusplus.gui.station.manual.unknown");
            int textX = pos.x + Math.max(0, (COLUMNS * CELL - WidgetString.getWidth(hint)) / 2);
            int textY = pos.y + (ROWS * CELL) / 2 - 4;
            Widget.drawText(hint, textX, textY, 1.0f, 0xAAAAAA, true);
        }
    }

    @Override
    public void drawInForeground(int mouseX, int mouseY) {
        super.drawInForeground(mouseX, mouseY);
        if (!isClientSide() || hoveredIndex < 0 || hoveredIndex >= recipes.size()) {
            return;
        }
        ManualCraftRecipe recipe = recipes.get(hoveredIndex);
        List<String> tooltip = new ArrayList<>();
        tooltip.add(recipe.getOutput().getDisplayName());
        tooltip.add(TextFormatting.GRAY + LocalizationUtils.format(
                "susyplusplus.gui.station.manual.tooltip.consume",
                recipe.getNeedIngots(), recipe.getIngot().getDisplayName()));
        tooltip.add(TextFormatting.GRAY + LocalizationUtils.format(
                "susyplusplus.gui.station.manual.tooltip.yield",
                recipe.getYield(), recipe.getOutput().getDisplayName()));
        tooltip.add(TextFormatting.DARK_GRAY + LocalizationUtils.format(
                "susyplusplus.gui.station.manual.tooltip.workbench"));
        if (recipe.isPartCountFirst()) {
            tooltip.add(TextFormatting.DARK_AQUA + LocalizationUtils.format(
                    "susyplusplus.gui.station.manual.tooltip.part_first"));
        }
        if (syncedAvailable < recipe.getNeedIngots()) {
            tooltip.add(TextFormatting.RED + LocalizationUtils.format(
                    "susyplusplus.gui.station.manual.tooltip.not_enough",
                    recipe.getNeedIngots(), Math.max(0, syncedAvailable)));
        } else {
            tooltip.add(TextFormatting.DARK_GRAY + LocalizationUtils.format(
                    "susyplusplus.gui.station.manual.tooltip.available", syncedAvailable));
        }
        drawHoveringText(ItemStack.EMPTY, tooltip, 220, mouseX, mouseY);
    }

    private static ItemStack previewStack(ManualCraftRecipe recipe) {
        ItemStack stack = recipe.getOutput().copy();
        stack.setCount(Math.min(64, Math.max(1, recipe.getYield())));
        return stack;
    }

    // ------------------------------------------------------------------ 交互

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (!isClientSide() || !isMouseOverElement(mouseX, mouseY)) {
            return false;
        }
        Position pos = getPosition();
        int col = (mouseX - pos.x) / CELL;
        int row = (mouseY - pos.y) / CELL;
        int index = row * COLUMNS + col;
        if (col < 0 || col >= COLUMNS || index < 0 || index >= recipes.size()) {
            return false;
        }
        ManualCraftRecipe recipe = recipes.get(index);
        if (syncedAvailable < recipe.getNeedIngots()) {
            return false;
        }
        writeClientAction(ACTION_CRAFT, buffer -> recipe.writeToBuf(buffer));
        playButtonClickSound();
        return true;
    }

    @Override
    public void handleClientAction(int id, PacketBuffer buffer) {
        if (id == ACTION_CRAFT) {
            ManualCraftRecipe recipe = ManualCraftRecipe.readFromBuf(buffer);
            if (recipe != null) {
                machine.performManualCraft(recipe);
                sendStateToClient(true);
            }
        } else if (id == ACTION_REQUEST_SYNC) {
            sendStateToClient(false);
        }
    }

    /** 仅用于本地化字符串宽度测量，避免重复的 Minecraft 引用散落。 */
    private static final class WidgetString {
        private WidgetString() {
        }

        static int getWidth(String text) {
            return net.minecraft.client.Minecraft.getMinecraft().fontRenderer.getStringWidth(text);
        }
    }
}
