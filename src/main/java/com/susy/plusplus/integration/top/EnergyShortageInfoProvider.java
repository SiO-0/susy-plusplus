package com.susy.plusplus.integration.top;

import com.susy.plusplus.Tags;
import com.susy.plusplus.config.SuConfig;
import com.susy.plusplus.energy.ILowPowerAware;
import com.susy.plusplus.energy.LowPowerCode;
import com.susy.plusplus.energy.LowPowerState;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.integration.theoneprobe.provider.CapabilityInfoProvider;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.capabilities.Capability;

import org.jetbrains.annotations.NotNull;

/**
 * 所有 GT 配方机器的「能量不足」The One Probe 显示。
 *
 * <p>
 * 通过 {@code CAPABILITY_RECIPE_LOGIC} 覆盖单方块机器、多方块控制器以及本模组
 * 新增的所有配方机器。主消息红/黄字直接显示，数值详情仅在潜行时追加，
 * 对齐 GTCEM 的 {@code RecipeLogicInfoProvider} 分层策略。
 * </p>
 *
 * <p>
 * TOP 1.12 的 {@code text(String)} 只支持无参 {@code {*key*}} 本地化，
 * 因此详情行采用「本地化标签 + 数值」形式，避免服务端硬编码整句语言。
 * </p>
 */
public class EnergyShortageInfoProvider extends CapabilityInfoProvider<AbstractRecipeLogic> {

    @Override
    public String getID() {
        return Tags.MOD_ID + ":low_power";
    }

    @NotNull
    @Override
    protected Capability<AbstractRecipeLogic> getCapability() {
        return GregtechTileCapabilities.CAPABILITY_RECIPE_LOGIC;
    }

    @Override
    protected void addProbeInfo(@NotNull AbstractRecipeLogic logic, @NotNull IProbeInfo probeInfo,
                                @NotNull EntityPlayer player, @NotNull TileEntity tileEntity,
                                @NotNull IProbeHitData data) {
        if (!SuConfig.enableLowPowerHints || !(logic instanceof ILowPowerAware)) {
            return;
        }
        LowPowerState state = ((ILowPowerAware) logic).susy$getLowPowerState();
        if (state.isNone()) {
            return;
        }
        LowPowerCode code = state.getCode();
        TextFormatting color = code.isWarning() ? TextFormatting.YELLOW : TextFormatting.RED;
        probeInfo.text(color + localize("susyplusplus.top.low_power.failure")
                + localize(code.getTranslationKey()));

        EntityLivingBase living = player;
        if (!living.isSneaking()) {
            return;
        }

        String gray = TextFormatting.GRAY.toString();
        switch (code) {
            case DERATED:
                probeInfo.text(gray + localize("susyplusplus.top.low_power.parallel")
                        + state.getParallelPerformed());
                probeInfo.text(gray + localize("susyplusplus.top.low_power.limit")
                        + state.getParallelLimit());
                break;
            case VOLTAGE_TOO_LOW:
                probeInfo.text(gray + localize("susyplusplus.top.low_power.voltage")
                        + format(state.getMaxVoltage()) + " EU/t");
                probeInfo.text(gray + localize("susyplusplus.top.low_power.required")
                        + format(state.getRequiredPower()) + " EU/t");
                break;
            default:
                probeInfo.text(gray + localize("susyplusplus.top.low_power.current")
                        + format(state.getCurrentPower()) + " EU/t");
                probeInfo.text(gray + localize("susyplusplus.top.low_power.required")
                        + format(state.getRequiredPower()) + " EU/t");
                break;
        }
    }

    /** 用 TOP 的 {@code {*key*}} 语法交给客户端本地化。 */
    private static String localize(String key) {
        return IProbeInfo.STARTLOC + key + IProbeInfo.ENDLOC;
    }

    private static String format(long value) {
        return String.format("%,d", value);
    }
}
