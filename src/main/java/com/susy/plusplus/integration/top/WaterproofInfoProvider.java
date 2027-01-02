package com.susy.plusplus.integration.top;

import com.susy.plusplus.waterproof.IWaterproofMachine;
import com.susy.plusplus.waterproof.WaterproofHelper;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.TieredMetaTileEntity;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.IProbeInfoProvider;
import mcjty.theoneprobe.api.ProbeMode;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/**
 * 在 The One Probe 中显示「会参与遇水 / 地形爆炸判定」的机器的防水状态。
 *
 * <p>
 * 显示方式参考 GT 的 {@code MaintenanceInfoProvider}：使用
 * {@code IProbeInfo.STARTLOC/ENDLOC} 做客户端本地化，并用 {@link TextFormatting} 上色。
 * </p>
 *
 * <h3>显示规则</h3>
 * <ol>
 * <li>只有真正调用 {@code MetaTileEntity#checkWeatherOrTerrainExplosion} 的机器
 * （见 {@link #isExplosionRelevant}）才显示防水提示；其余机器一律不显示，
 * 即使它们被防水喷漆刷过或天生覆写了 {@code getIsWeatherOrTerrainResistant()}。</li>
 * <li>在上述机器中：天生防水或已刷漆 → 绿色"防水"；否则 → 红色"不防水"。</li>
 * </ol>
 *
 * <p>
 * 蒸汽机器、大锅炉、桶 / 板条箱 / 超级箱 / 超级缸 / 大型储罐、普通多方块部件等
 * 不会因水 / 降雨 / 岩浆爆炸，因此不需要防水 TOP 提示。
 * </p>
 */
public class WaterproofInfoProvider implements IProbeInfoProvider {

    private static final String KEY_WATERPROOF = "info.susyplusplus.waterproof";
    private static final String KEY_NOT_WATERPROOF = "info.susyplusplus.not_waterproof";

    @Override
    public String getID() {
        return "susyplusplus:waterproof";
    }

    @Override
    public void addProbeInfo(ProbeMode mode, IProbeInfo probeInfo, EntityPlayer player, World world,
            IBlockState blockState, IProbeHitData data) {
        MetaTileEntity mte = WaterproofHelper.getMachine(world, data.getPos());
        if (!(mte instanceof IWaterproofMachine) || !isExplosionRelevant(mte)) {
            return;
        }

        if (mte.getIsWeatherOrTerrainResistant() || ((IWaterproofMachine) mte).isWaterproof()) {
            show(probeInfo, TextFormatting.GREEN, KEY_WATERPROOF);
        } else {
            show(probeInfo, TextFormatting.RED, KEY_NOT_WATERPROOF);
        }
    }

    private static void show(IProbeInfo probeInfo, TextFormatting color, String key) {
        probeInfo.text(color.toString() + IProbeInfo.STARTLOC + key + IProbeInfo.ENDLOC);
    }

    /**
     * 只保留真正参与 {@code checkWeatherOrTerrainExplosion} 的机器。
     *
     * <p>
     * GT 2.8.10 中调用该方法的类仅有 {@link TieredMetaTileEntity}
     * 与 {@link MetaTileEntityEnergyHatch}；用基类做 {@code instanceof} 判断，
     * 这样 GT 及其它附属的子类也会被正确覆盖。
     * </p>
     */
    private static boolean isExplosionRelevant(MetaTileEntity mte) {
        return mte instanceof TieredMetaTileEntity || mte instanceof MetaTileEntityEnergyHatch;
    }
}
