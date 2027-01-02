package com.susy.plusplus.energy;

import com.susy.plusplus.config.SuConfig;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.metatileentity.MTETrait;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 能量不足提示的运行时辅助（普通类，参与正常 SRG 重混淆）。
 *
 * <p>
 * 所有对 Minecraft vanilla 类型/成员的访问都放在这里，避免出现在
 * {@code remap = false} 的 GT Mixin 中导致生产 jar 里留下未映射的 MCP 名。
 * </p>
 */
public final class LowPowerRuntime {

    private LowPowerRuntime() {
    }

    /**
     * 取配方逻辑所属的机器。
     *
     * <p>
     * {@code getMetaTileEntity()} 声明在父类 {@link MTETrait}，不能作为
     * {@code AbstractRecipeLogic} Mixin 的 {@code @Shadow} 成员。
     * </p>
     */
    @Nullable
    public static MetaTileEntity getMetaTileEntity(AbstractRecipeLogic logic) {
        return logic == null ? null : ((MTETrait) logic).getMetaTileEntity();
    }

    /** 仅服务端启用状态机；客户端只接收同步快照。 */
    public static boolean shouldUpdate(MetaTileEntity mte) {
        if (!SuConfig.enableLowPowerHints || mte == null) {
            return false;
        }
        World world = mte.getWorld();
        return world != null && !world.isRemote;
    }

    public static void writeSnapshot(PacketBuffer buffer, @NotNull LowPowerState state) {
        buffer.writeByte(state.getCode().getNetworkId());
        buffer.writeLong(state.getCurrentPower());
        buffer.writeLong(state.getRequiredPower());
        buffer.writeLong(state.getMaxVoltage());
        buffer.writeInt(state.getParallelPerformed());
        buffer.writeInt(state.getParallelLimit());
    }

    @NotNull
    public static LowPowerState readSnapshot(PacketBuffer buffer) {
        LowPowerCode code = LowPowerCode.byNetworkId(buffer.readByte());
        long currentPower = buffer.readLong();
        long requiredPower = buffer.readLong();
        long maxVoltage = buffer.readLong();
        int parallelPerformed = buffer.readInt();
        int parallelLimit = buffer.readInt();
        if (code == LowPowerCode.NONE) {
            return LowPowerState.NONE;
        }
        return new LowPowerState(code, currentPower, requiredPower,
                maxVoltage, parallelPerformed, parallelLimit);
    }

    /** 玩家主动右键机器时，在服务端为 L2/L3 发一次带数值详情的聊天消息。 */
    public static void notifyOnOpen(EntityPlayer player, @Nullable AbstractRecipeLogic logic) {
        if (!SuConfig.enableLowPowerHints || player == null || logic == null
                || !(logic instanceof ILowPowerAware)) {
            return;
        }
        Entity entity = player;
        World world = entity.world;
        if (world == null || world.isRemote) {
            return;
        }
        LowPowerState state = ((ILowPowerAware) logic).susy$getLowPowerState();
        if (!state.getCode().isError()) {
            return;
        }
        String message = state.toLegacyString(true);
        if (!message.isEmpty()) {
            player.sendStatusMessage(new TextComponentString(message), false);
        }
    }

    /** 从任意 GT 机器上取出配方逻辑（用于 GUI / 交互提示）。 */
    @Nullable
    public static AbstractRecipeLogic findRecipeLogic(MetaTileEntity mte) {
        if (mte == null) {
            return null;
        }
        return mte.getCapability(GregtechTileCapabilities.CAPABILITY_RECIPE_LOGIC, null);
    }

    /**
     * 多方块结构是否成型。
     *
     * <p>
     * {@code isStructureFormed()} 声明在父类 {@link MultiblockControllerBase}，
     * 不能作为 {@code MultiblockWithDisplayBase} Mixin 的 {@code @Shadow} 成员，
     * 因此从这里以声明类型调用（GT 方法保持 MCP 名）。
     * </p>
     */
    public static boolean isStructureFormed(MetaTileEntity mte) {
        return mte instanceof MultiblockControllerBase
                && ((MultiblockControllerBase) mte).isStructureFormed();
    }
}
