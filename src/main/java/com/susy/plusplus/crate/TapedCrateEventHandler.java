package com.susy.plusplus.crate;

import com.susy.plusplus.SusyPlusPlus;
import com.susy.plusplus.config.SuConfig;
import com.susy.plusplus.util.PlayerHeld;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * 打包板条箱手持交互 + 自动拾取的事件入口。
 *
 * <h2>右键空气打开 UI（为什么挂在 {@code RightClickItem} 上）</h2>
 *
 * <p>
 * 1.12.2 的右键流程（反编译核实）：
 * </p>
 * <ul>
 * <li>准星指向<b>方块</b> → {@code RightClickBlock}（打包板条箱会正常放置）；</li>
 * <li>准星指向<b>空气</b> → {@code PlayerInteractEvent.RightClickItem}。
 * 关键：客户端的 {@code PlayerControllerMP#processRightClick} 在触发该事件
 * <b>之前</b>就已经把 {@code CPacketPlayerTryUseItem} 发给了服务端
 * （Forge 的 Forge patch 位于发包之后），所以<b>客户端侧绝不能取消事件</b>，
 * 否则服务端收不到包、UI 永远打不开。</li>
 * </ul>
 *
 * <p>
 * 因此本处理器只做两件事：客户端什么都不做（默认动作对 ItemBlock 是 PASS，
 * 不会有任何副作用）；服务端收到事件后取消默认行为并打开 UI：
 * </p>
 * <ul>
 * <li>普通右键空气 → 板条箱本体 UI（布局与放置后一致）；</li>
 * <li>潜行右键空气 → 设置 UI（拾取到板条箱 / 拾取销毁开关）。</li>
 * </ul>
 *
 * <p>
 * 只认主手（{@code MAIN_HAND}）：副手持有板条箱而主手持有其它物品时不触发，
 * 避免"吃东西时弹出箱子界面"之类的意外。
 * </p>
 *
 * <h2>自动拾取（参考 Dank Storage 的 {@code EntityItemPickupEvent} 实现）</h2>
 *
 * <p>
 * 手持<b>已开启"拾取到板条箱"</b>的打包板条箱时：
 * </p>
 * <ol>
 * <li>把 {@link EntityItemPickupEvent} 里的物品实体整组插入板条箱库存
 * （{@code ItemHandlerHelper.insertItemStacked}，先按已有同类堆叠、再进空槽）；</li>
 * <li>全部插入成功 → 清空物品实体并取消事件（物品实体的 stack 为空后会被
 * vanilla 的 {@code EntityItem#onUpdate} 自然移除）；</li>
 * <li>装不下且<b>拾取销毁开关</b>开启 → 装得下的部分进箱，剩余部分直接删除
 * （同样取消事件）；销毁开关关闭 → 剩余部分留在物品实体里由 vanilla 正常拾取；</li>
 * <li>打开任意 GUI（容器 != 玩家背包容器）时暂停自动拾取，避免与手动整理互相干扰
 * （与 Dank Storage 跳过"便携 Dank 容器打开中"的思路一致）。</li>
 * </ol>
 *
 * <p>
 * 事件只在<b>服务端</b>处理（客户端预测由服务端取消后自然回滚， Dank 两侧都改，
 * 这里保守一些避免客户端 NBT 与服务端竞争写）。
 * </p>
 */
public final class TapedCrateEventHandler {

    private TapedCrateEventHandler() {
    }

    /** 由 {@code SusyPlusPlus#preInit} 调用（显式注册，不依赖注解扫描）。 */
    public static void init() {
        MinecraftForge.EVENT_BUS.register(TapedCrateEventHandler.class);
        TapedCrateUIFactory.init();
        SusyPlusPlus.LOGGER.info("[SusyPlusPlus] Taped crate handheld tools registered (UI factories + events).");
    }

    // ------------------------------------------------------------------ 右键空气

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!SuConfig.enableTapedCrateTools) {
            return;
        }
        if (event.getHand() != EnumHand.MAIN_HAND) {
            return;
        }
        EntityPlayer player = event.getEntityPlayer();
        ItemStack held = PlayerHeld.main(player);
        if (!TapedCrateHelper.isTapedCrate(held)) {
            return;
        }
        World world = event.getWorld();
        if (world.isRemote) {
            // 客户端：CPacketPlayerTryUseItem 已经发出（见类注释），默认动作对
            // ItemBlock 是 PASS。这里取消掉本地的 useItemRightClick 调用即可。
            event.setCanceled(true);
            return;
        }
        // 服务端：取消默认行为，打开 UI
        event.setCanceled(true);
        EnumHand hand = event.getHand();
        TapedCrateHolder holder = new TapedCrateHolder(player, hand);
        if (PlayerHeld.sneaking(player)) {
            TapedCrateUIFactory.CONFIG_UI.openUI(holder, (EntityPlayerMP) player);
        } else {
            TapedCrateUIFactory.CRATE_UI.openUI(holder, (EntityPlayerMP) player);
        }
    }

    // ------------------------------------------------------------------ 自动拾取

    @SubscribeEvent
    public static void onItemPickup(EntityItemPickupEvent event) {
        if (!SuConfig.enableTapedCrateTools) {
            return;
        }
        EntityPlayer player = event.getEntityPlayer();
        if (((net.minecraft.entity.Entity) player).getEntityWorld().isRemote) {
            return;
        }
        // 有其它 GUI 打开时不自动拾取
        if (player.openContainer != player.inventoryContainer) {
            return;
        }
        // 主手优先，其次副手
        ItemStack crate = PlayerHeld.main(player);
        if (!isPickupCrate(crate)) {
            crate = PlayerHeld.off(player);
            if (!isPickupCrate(crate)) {
                return;
            }
        }

        EntityItem entityItem = event.getItem();
        ItemStack picked = entityItem.getItem();
        if (picked.isEmpty()) {
            return;
        }
        // 防止把打包板条箱塞进打包板条箱（自引用会撑爆 NBT）
        if (TapedCrateHelper.isTapedCrate(picked)) {
            return;
        }

        int before = picked.getCount();
        TapedCrateInventory inventory = TapedCrateHelper.getInventory(crate);
        ItemStack remainder = ItemHandlerHelper.insertItemStacked(inventory, picked.copy(), false);

        if (remainder.getCount() != before) {
            playPickupSound(player);
        }

        if (remainder.isEmpty()) {
            // 全部进箱：取消拾取，物品实体因 stack 为空而被 vanilla 移除
            picked.setCount(0);
            event.setCanceled(true);
        } else if (TapedCrateHelper.isVoidEnabled(crate)) {
            // 装不下且开启销毁：剩余部分直接删除
            picked.setCount(0);
            event.setCanceled(true);
        } else {
            // 不销毁：剩余部分留在实体里，vanilla 继续正常拾取
            picked.setCount(remainder.getCount());
        }
    }

    private static boolean isPickupCrate(ItemStack stack) {
        return TapedCrateHelper.isTapedCrate(stack) && TapedCrateHelper.isPickupEnabled(stack);
    }

    private static void playPickupSound(EntityPlayer player) {
        // posX/posY/posZ、world 声明在 Entity 上，getRNG() 声明在 EntityLivingBase 上 ——
        // 统一转成声明类型访问，避免 RFG reobf 不沿继承链映射（与 ConfiguratorRenameUI 同一套路）。
        net.minecraft.entity.Entity entity = player;
        net.minecraft.entity.EntityLivingBase living = player;
        entity.world.playSound(null, entity.posX, entity.posY, entity.posZ,
                SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.2F,
                (living.getRNG().nextFloat() - living.getRNG().nextFloat()) * 0.7F + 1.0F);
    }
}
