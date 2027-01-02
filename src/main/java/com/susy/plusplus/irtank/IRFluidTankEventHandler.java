package com.susy.plusplus.irtank;

import com.susy.plusplus.SusyPlusPlus;
import com.susy.plusplus.config.SuConfig;
import com.susy.plusplus.util.PlayerHeld;

import cassiokf.industrialrenewal.tileentity.TEFluidTank;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 右键 Industrial Renewal 的 Fluid Tank 打开 GTCEu 多方块储罐风格界面的事件入口。
 *
 * <p>
 * 只在<b>服务端</b>拦截并打开 UI：客户端的
 * {@code CPacketPlayerTryUseItemOnBlock} 在 {@code RightClickBlock} 事件之前就已发出，
 * 客户端取消事件会导致服务端收不到交互包。潜行右键不拦截，保留原版交互
 * （放置 / 扳手等）。
 * </p>
 *
 * <p>
 * 注意：本类直接引用了 {@link TEFluidTank}，只能在确认已安装 Industrial Renewal
 * 且开关生效时才由 {@code SusyPlusPlus#preInit} 加载，否则会 NoClassDefFoundError。
 * </p>
 */
public final class IRFluidTankEventHandler {

    private IRFluidTankEventHandler() {
    }

    /** 由 {@code SusyPlusPlus#preInit} 在条件满足时调用。 */
    public static void init() {
        MinecraftForge.EVENT_BUS.register(IRFluidTankEventHandler.class);
        IRFluidTankUIFactory.init();
        SusyPlusPlus.LOGGER.info("[SusyPlusPlus] Industrial Renewal Fluid Tank tweaks registered (UI factory + rate limit mixin).");
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!SuConfig.enableIndustrialRenewalFluidTankTweaks || SuConfig.vanillaGtCompat) {
            return;
        }
        if (event.getHand() != EnumHand.MAIN_HAND) {
            return;
        }
        World world = event.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        EntityPlayer player = event.getEntityPlayer();
        if (!(player instanceof EntityPlayerMP) || PlayerHeld.sneaking(player)) {
            return;
        }
        TileEntity te = world.getTileEntity(event.getPos());
        if (!(te instanceof TEFluidTank)) {
            return;
        }
        IRFluidTankUIFactory.INSTANCE.openFor((TEFluidTank) te, (EntityPlayerMP) player);
        event.setCanceled(true);
    }
}
