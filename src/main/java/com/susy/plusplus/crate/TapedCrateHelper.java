package com.susy.plusplus.crate;

import gregtech.api.util.GTUtility;
import gregtech.common.metatileentities.storage.MetaTileEntityCrate;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * 「被胶带打包的板条箱」手持工具的公共工具类。
 *
 * <h2>GT 的打包板条箱是什么</h2>
 *
 * <p>
 * GT 的 {@link MetaTileEntityCrate} 支持「胶带打包」：手持胶带对板条箱潜行+右键后，
 * 板条箱被打上 {@code isTaped} 标记；此时拆掉它，掉落的物品形态里会带着
 * <b>根标签 {@code Taped=true}</b> 与 <b>{@code Inventory}</b>（GT 的
 * {@code ItemStackHandler} 序列化，含 {@code Size} 与 {@code Items}），
 * 即一个"随身携带的箱子里面的东西"。
 * </p>
 *
 * <h2>本模组的增强数据存哪</h2>
 *
 * <p>
 * 两个开关（{@linkplain #KEY_PICKUP 拾取到板条箱} / {@linkplain #KEY_VOID 拾取销毁开关}）
 * 都直接存在<b>物品根标签</b>上（与 GT 存 {@code Taped} 的位置同级）。这样：
 * </p>
 * <ul>
 * <li>物品在背包 / 掉落物 / 合成等所有路径下都带着开关（与 GT 的 share tag 行为一致）；</li>
 * <li>放到世界后再重新打包，开关经由 {@code MetaTileEntityCrateMixin} 在方块实体 NBT
 * 里往返持久化（见该 Mixin 的类注释）。</li>
 * </ul>
 *
 * <p>
 * 这些键名在 GT 的 {@code initFromItemStackData} / {@code writeItemStackData} 中
 * 不会被清除（GT 只清理它自己的 {@code Taped} 与 {@code PaintingColor}），
 * 不会与 GT 的存取逻辑冲突。
 * </p>
 */
public final class TapedCrateHelper {

    /** GT 用来标记"已打包"的物品根标签键（GT 里是私有常量 {@code TAPED_NBT}）。 */
    public static final String KEY_TAPED = "Taped";

    /** GT 用来序列化板条箱库存的物品根标签键（{@code ItemStackHandler} 格式）。 */
    public static final String KEY_INVENTORY = "Inventory";

    /** 本模组开关：拾取到板条箱（物品根标签键）。 */
    public static final String KEY_PICKUP = "SuPPCratePickup";

    /** 本模组开关：拾取销毁开关（物品根标签键）。 */
    public static final String KEY_VOID = "SuPPCrateVoid";

    /**
     * 拿不到库存 NBT 时的兜底槽位数。
     * GT 的板条箱槽位数只存在 {@code Inventory->Size} 里；已打包的物品必然带这个键，
     * 兜底值取 GT 木质板条箱的 54。
     */
    private static final int FALLBACK_SIZE = 54;

    private TapedCrateHelper() {
    }

    /**
     * 是否为「被胶带打包的板条箱」物品。
     *
     * <p>
     * 判定 = 物品根标签 {@code Taped=true} 且该物品对应的 MetaTileEntity 是
     * {@link MetaTileEntityCrate}（经 {@link GTUtility#getMetaTileEntity(ItemStack)}，
     * 与 GT 自己的 {@code MachineItemBlock} 判定同一套）。
     * </p>
     */
    public static boolean isTapedCrate(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.getBoolean(KEY_TAPED)) {
            return false;
        }
        return getCrateMte(stack) != null;
    }

    /** 取物品对应的 GT 板条箱 MetaTileEntity（注册表里的样本实例）；非板条箱返回 {@code null}。 */
    public static MetaTileEntityCrate getCrateMte(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return GTUtility.getMetaTileEntity(stack) instanceof MetaTileEntityCrate
                ? (MetaTileEntityCrate) GTUtility.getMetaTileEntity(stack)
                : null;
    }

    /** 读取库存 NBT 的 {@code Size}；读不到时回退 {@value #FALLBACK_SIZE}。 */
    public static int getInventorySize(ItemStack stack) {
        NBTTagCompound tag = stack == null ? null : stack.getTagCompound();
        if (tag == null || !tag.hasKey(KEY_INVENTORY, 10)) {
            return FALLBACK_SIZE;
        }
        NBTTagCompound inv = tag.getCompoundTag(KEY_INVENTORY);
        if (inv.hasKey("Size", 3)) {
            int size = inv.getInteger("Size");
            if (size > 0) {
                return size;
            }
        }
        return FALLBACK_SIZE;
    }

    /** 开关「拾取到板条箱」是否已开启。 */
    public static boolean isPickupEnabled(ItemStack stack) {
        NBTTagCompound tag = stack == null ? null : stack.getTagCompound();
        return tag != null && tag.getBoolean(KEY_PICKUP);
    }

    /** 开关「拾取销毁」是否已开启。 */
    public static boolean isVoidEnabled(ItemStack stack) {
        NBTTagCompound tag = stack == null ? null : stack.getTagCompound();
        return tag != null && tag.getBoolean(KEY_VOID);
    }

    public static void setPickupEnabled(ItemStack stack, boolean enabled) {
        setFlag(stack, KEY_PICKUP, enabled);
    }

    public static void setVoidEnabled(ItemStack stack, boolean enabled) {
        setFlag(stack, KEY_VOID, enabled);
    }

    /**
     * 写开关。注意：不在 tag 变空时清掉整个 tag ——
     * {@code Taped} / {@code Inventory} 也在同一个 tag 里。
     */
    private static void setFlag(ItemStack stack, String key, boolean enabled) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            if (!enabled) {
                return;
            }
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setBoolean(key, enabled);
    }

    /** 创建一个绑定到该物品 NBT 的板条箱库存（读 {@code Inventory}，改动写回同一键）。 */
    public static TapedCrateInventory getInventory(ItemStack stack) {
        return new TapedCrateInventory(stack);
    }
}
