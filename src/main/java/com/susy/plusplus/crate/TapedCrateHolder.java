package com.susy.plusplus.crate;

import com.susy.plusplus.util.PlayerHeld;

import gregtech.api.gui.IUIHolder;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

import java.util.function.BooleanSupplier;

/**
 * 「玩家某一手持有的打包板条箱」这个 UI 上下文。
 *
 * <p>
 * 与 GT 的 {@code gregtech.api.items.gui.PlayerInventoryHolder} 完全同构
 * （implements {@link IUIHolder}，校验"手中的物品还是打开 UI 时的那个"），
 * 但不直接复用它：{@code PlayerInventoryHolder#hand} 与
 * {@code #createUI} 是包私有 / 只认 {@code ItemUIFactory}，第三方模组拿不到。
 * 我们需要自己实现 {@code UIFactory<TapedCrateHolder>}（见
 * {@link TapedCrateUIFactory}），所以这里做一个等价的持有类。
 * </p>
 *
 * <p>
 * {@link #getCurrentItem()} 返回手上的实时物品（仅当它与打开 UI 时的样本一致），
 * 设置界面的开关与板条箱槽位的写回都经由它落到物品 NBT 上，
 * 再通过 {@link #markAsDirty()} 让容器把新 NBT 同步给客户端。
 * </p>
 */
public final class TapedCrateHolder implements IUIHolder {

    public final EntityPlayer player;
    public final EnumHand hand;
    private ItemStack sampleItem;
    private final BooleanSupplier validityCheck;

    /** 服务端：以当前手上物品为样本。 */
    public TapedCrateHolder(EntityPlayer player, EnumHand hand) {
        this.player = player;
        this.hand = hand;
        this.sampleItem = PlayerHeld.get(player, hand);
        this.validityCheck = () -> ItemStack.areItemStacksEqual(sampleItem, PlayerHeld.get(player, hand));
    }

    /** 客户端：以网络同步来的样本物品构造（见 {@link TapedCrateUIFactory}）。 */
    public TapedCrateHolder(EntityPlayer player, EnumHand hand, ItemStack sampleItem) {
        this.player = player;
        this.hand = hand;
        this.sampleItem = sampleItem;
        this.validityCheck = () -> ItemStack.areItemStacksEqual(sampleItem, PlayerHeld.get(player, hand));
    }

    @Override
    public boolean isValid() {
        return this.validityCheck.getAsBoolean();
    }

    @Override
    public boolean isRemote() {
        // ⚠ world 字段声明在 Entity 上，RFG reobf 不沿继承链映射 ——
        // 转成 Entity 后调 getEntityWorld()（与 ConfiguratorRenameUI 同一套路）。
        return ((Entity) this.player).getEntityWorld().isRemote;
    }

    @Override
    public void markAsDirty() {
        // 与 PlayerInventoryHolder#markAsDirty 相同：标记背包脏 + 让当前容器立刻同步
        this.player.inventory.markDirty();
        if (this.player.openContainer != null) {
            this.player.openContainer.detectAndSendChanges();
        }
    }

    /** 手上的实时物品；若与打开 UI 时的样本不再一致则返回 {@code null}。 */
    public ItemStack getCurrentItem() {
        ItemStack held = PlayerHeld.get(player, hand);
        return ItemStack.areItemStacksEqual(sampleItem, held) ? held : null;
    }

    /** 替换手上的物品（把 UI 中改动后的板条箱写回玩家背包）。 */
    public void setCurrentItem(ItemStack item) {
        this.sampleItem = item;
        // setHeldItem 声明在 EntityLivingBase 上，接收者必须转成声明类型，
        // 否则 RFG reobf 不会映射（见 PlayerHeld 的说明）。
        ((EntityLivingBase) this.player).setHeldItem(this.hand, item);
    }
}
