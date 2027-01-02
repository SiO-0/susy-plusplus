package com.susy.plusplus.mixin;

import codechicken.lib.raytracer.CuboidRayTraceResult;

import com.susy.plusplus.energy.LowPowerRuntime;

import gregtech.api.metatileentity.MetaTileEntity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 玩家主动右键机器时，在服务端发送一次「能量不足」状态消息。
 *
 * <p>
 * 能量不足提示平时只在 GUI 指示器与 TOP 中持续展示，不主动往聊天栏刷屏；
 * 只有玩家主动打开机器界面时才给一次带数值详情的状态消息，符合方案一的交互约定。
 * </p>
 *
 * <p>
 * Vanilla 访问全部委托给 {@link LowPowerRuntime}，本 Mixin 对 GT 类使用
 * {@code remap = false}。
 * </p>
 */
@Mixin(value = MetaTileEntity.class, remap = false)
public abstract class MetaTileEntityLowPowerMixin {

    @Inject(method = "onRightClick", at = @At("TAIL"))
    private void susy$notifyLowPowerOnOpen(EntityPlayer player, EnumHand hand, EnumFacing side,
                                           CuboidRayTraceResult hitResult,
                                           CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) {
            return;
        }
        MetaTileEntity self = (MetaTileEntity) (Object) this;
        LowPowerRuntime.notifyOnOpen(player, LowPowerRuntime.findRecipeLogic(self));
    }
}
