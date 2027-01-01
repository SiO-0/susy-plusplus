package com.susy.plusplus.crate;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

/**
 * 绑定到「打包板条箱物品」NBT 的库存。
 *
 * <p>
 * 与 {@code com.susy.plusplus.item.battery.BatteryCaseInventory} 同一套思路：
 * 库存直接存在物品根标签（GT 打包板条箱自己的 {@code Inventory} 键，
 * {@code ItemStackHandler} 序列化格式）里，而不是 ForgeCaps ——
 * 1.12.2 的 share tag 不含 ForgeCaps，放那里会在同步时丢数据。
 * </p>
 *
 * <p>
 * 每次槽位变动都会写回物品 NBT（{@link #onContentsChanged(int)}）；
 * 服务端侧由 GT 的 MUI1 界面机制（{@code holder.markAsDirty()} →
 * {@code detectAndSendChanges}）把改动同步给客户端。
 * </p>
 */
public class TapedCrateInventory extends ItemStackHandler {

    /** 拥有本库存的板条箱 ItemStack；NBT 读写都经由它。 */
    private final ItemStack owner;

    public TapedCrateInventory(ItemStack owner) {
        super(TapedCrateHelper.getInventorySize(owner));
        this.owner = owner;
        load();
    }

    /**
     * 从物品 NBT 读回库存。
     *
     * <p>
     * 与电池盒相同：{@code ItemStackHandler#deserializeNBT} 会用 NBT 里的
     * {@code Size} 覆盖构造时的槽位数，因此先把槽位<b>只增不减</b>地撑到
     * NBT 记录的大小再读，避免旧存档/异常数据把槽位缩掉丢物品。
     * </p>
     */
    private void load() {
        NBTTagCompound tag = owner.getTagCompound();
        if (tag == null || !tag.hasKey(TapedCrateHelper.KEY_INVENTORY, 10)) {
            return;
        }
        NBTTagCompound stored = tag.getCompoundTag(TapedCrateHelper.KEY_INVENTORY);
        int storedSize = stored.hasKey("Size", 3) ? stored.getInteger("Size") : getSlots();
        if (storedSize > getSlots()) {
            setSize(storedSize);
        }
        super.deserializeNBT(stored);
    }

    /** 把库存写回物品 NBT（每次都重新取 tag，避免外部替换 NBTTagCompound 丢写）。 */
    public void save() {
        NBTTagCompound tag = owner.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            owner.setTagCompound(tag);
        }
        tag.setTag(TapedCrateHelper.KEY_INVENTORY, super.serializeNBT());
    }

    @Override
    protected void onContentsChanged(int slot) {
        save();
    }

    /**
     * 槽位准入：不允许把<b>另一个打包板条箱</b>（或它自己）放进去，
     * 防止自引用/嵌套导致序列化无限递归（与电池盒的防套娃同一理由）。
     */
    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (stack.isEmpty() || stack == owner) {
            return false;
        }
        return !TapedCrateHelper.isTapedCrate(stack);
    }

    /**
     * Forge 的 {@code ItemStackHandler#insertItem} 并不检查 {@link #isItemValid}，
     * 自动拾取用的又是 {@code ItemHandlerHelper.insertItemStacked}（直接走
     * {@code insertItem}），所以这里覆写补上准入检查。
     */
    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (!isItemValid(slot, stack)) {
            return stack;
        }
        return super.insertItem(slot, stack, simulate);
    }
}
