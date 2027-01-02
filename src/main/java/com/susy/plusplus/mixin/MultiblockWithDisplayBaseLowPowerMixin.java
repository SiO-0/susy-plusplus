package com.susy.plusplus.mixin;

import com.susy.plusplus.config.SuConfig;
import com.susy.plusplus.energy.LowPowerRuntime;
import com.susy.plusplus.energy.LowPowerState;

import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;

import net.minecraft.util.text.ITextComponent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 给所有多方块控制器注入「能量不足」GUI 提示。
 *
 * <p>
 * GT 2.8.10 的 {@code MultiblockWithDisplayBase} 原生带
 * {@code IndicatorImageWidget} 三态指示器（暗色 / 黄闪 / 红闪）与悬停 tooltip，
 * 因此这里只需把状态文本追加进 {@code addErrorText} / {@code addWarningText}，
 * 即可复用原生指示器，无需新增贴图或改动 GUI 布局。
 * </p>
 *
 * <p>
 * 与 GTCEM 的 {@code configureWarningText} 一致：仅在结构成型后才显示警告，
 * 避免搭机器过程中误报。
 * </p>
 */
@Mixin(value = MultiblockWithDisplayBase.class, remap = false)
public abstract class MultiblockWithDisplayBaseLowPowerMixin {

    @Inject(method = "addErrorText", at = @At("TAIL"))
    private void susy$addLowPowerError(List<ITextComponent> textList, CallbackInfo ci) {
        if (!SuConfig.enableLowPowerHints || !LowPowerRuntime.isStructureFormed(susy$self())) {
            return;
        }
        LowPowerState state = this.susy$findLowPowerState();
        if (state == null || !state.getCode().isError()) {
            return;
        }
        ITextComponent reason = state.toReasonComponent();
        if (reason != null) {
            textList.add(reason);
        }
    }

    @Inject(method = "addWarningText", at = @At("TAIL"))
    private void susy$addLowPowerWarning(List<ITextComponent> textList, CallbackInfo ci) {
        if (!SuConfig.enableLowPowerHints || !LowPowerRuntime.isStructureFormed(susy$self())) {
            return;
        }
        LowPowerState state = this.susy$findLowPowerState();
        if (state == null || !state.getCode().isWarning()) {
            return;
        }
        ITextComponent reason = state.toReasonComponent();
        if (reason != null) {
            textList.add(reason);
        }
    }

    @Unique
    private MetaTileEntity susy$self() {
        return (MetaTileEntity) (Object) this;
    }

    @Unique
    private LowPowerState susy$findLowPowerState() {
        AbstractRecipeLogic logic = LowPowerRuntime.findRecipeLogic(susy$self());
        if (logic instanceof com.susy.plusplus.energy.ILowPowerAware) {
            return ((com.susy.plusplus.energy.ILowPowerAware) logic).susy$getLowPowerState();
        }
        return null;
    }
}
