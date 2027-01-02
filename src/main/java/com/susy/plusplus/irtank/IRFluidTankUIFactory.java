package com.susy.plusplus.irtank;

import cassiokf.industrialrenewal.tileentity.TEFluidTank;

import gregtech.api.GregTechAPI;
import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.UIFactory;
import gregtech.api.gui.widgets.TankWidget;
import gregtech.api.util.GTUtility;
import gregtech.api.util.LocalizationUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Industrial Renewal「Fluid Tank」多方块储罐的 MUI1 界面工厂。
 *
 * <h2>布局（照抄运行版 GTCEu 2.8.10 的 {@code MetaTileEntityMultiblockTank#createUITemplate}）</h2>
 *
 * <pre>
 * ModularUI.defaultBuilder()
 *     .widget(new LabelWidget(6, 6, getMetaFullName()))
 *     .widget(new TankWidget(importFluids.getTankAt(0), 52, 18, 72, 61)
 *             .setBackgroundTexture(GuiTextures.SLOT)
 *             .setContainerClicking(true, true))
 *     .bindPlayerInventory(entityPlayer.inventory, GuiTextures.SLOT, 0);
 * </pre>
 *
 * <p>
 * 因此这里用同一套坐标与控件：标题 + 72×61 的流体槽（支持手持桶直接点击装/卸）
 * + 玩家背包。槽位通过 {@link FluidTankBridge} 读写 IR 储罐底层共享的
 * {@code master.getBottomTE().tank}，不需要额外的同步容器。
 * </p>
 *
 * <h2>为什么不能直接把 {@code bottom.tank} 交给 {@link TankWidget}</h2>
 *
 * <p>
 * IR 的 {@code TEFluidTank#tank} 覆写了 {@code canFill()}/{@code canDrain()} 并返回 {@code false}，
 * 只允许通过 {@code fillInternal}/{@code drainInternal}（即 {@code inTank#fill} 与 {@code onTick}
 * 的输出路径）改内容物；而 GT 的 {@link TankWidget} 在点击输入时会<b>先</b>把手中容器排空，
 * 再调用 {@code fluidTank.fill(...)} 且<b>忽略返回值</b>。直接传 {@code bottom.tank} 会导致
 * 桶被清空、罐内流体却毫无变化（"吞流体"）；点击空桶取液时则会反向凭空造液。
 * {@link FluidTankBridge} 把 {@code fill}/{@code drain} 映射到 IR 的
 * {@code fillInternal}/{@code drainInternal}，与 IR 自己的 {@code inTank} 行为一致，
 * 同时保持 GT 原生的左键整组 / 右键单桶确认方式与"消耗量 = 装入量"守恒。
 * </p>
 *
 * <h2>为什么自写 {@link UIFactory}</h2>
 *
 * <p>
 * GT 的 {@code MetaTileEntityUIFactory} 只接受 {@code IGregTechTileEntity}，
 * 而 IR 的储罐是普通 {@link TileEntity}。参照 {@code MetaTileEntityUIFactory}
 * 的实现（仅通过网络同步一个 {@link BlockPos}，两端各自从世界取回 TE），
 * 注册到 {@code GregTechAPI.UI_FACTORY_REGISTRY} 的 id 5（GT 占 0-2，
 * 本模组的打包板条箱占 3-4）。
 * </p>
 */
public final class IRFluidTankUIFactory extends UIFactory<IRFluidTankHolder> {

    public static final IRFluidTankUIFactory INSTANCE = new IRFluidTankUIFactory();

    private IRFluidTankUIFactory() {
    }

    /** 两端都要调用（preInit）。 */
    public static void init() {
        GregTechAPI.UI_FACTORY_REGISTRY.register(5,
                GTUtility.gregtechId("ir_fluid_tank_ui"), INSTANCE);
    }

    /** 服务端打开界面。 */
    public void openFor(TEFluidTank tank, EntityPlayerMP player) {
        openUI(new IRFluidTankHolder(tank), player);
    }

    @Override
    protected ModularUI createUITemplate(IRFluidTankHolder holder, EntityPlayer player) {
        TEFluidTank te = holder.tile;
        if (te == null || te.isInvalid()) {
            return null;
        }
        TEFluidTank master = (TEFluidTank) te.getMaster();
        if (master == null || master.isInvalid()) {
            return null;
        }
        TEFluidTank bottom = master.getBottomTE();
        if (bottom == null || bottom.isInvalid()) {
            bottom = master;
        }
        return ModularUI.builder(GuiTextures.BACKGROUND, 176, 166)
                .label(6, 6, LocalizationUtils.format("susyplusplus.gui.ir_fluid_tank.title"))
                .widget(new TankWidget(new FluidTankBridge(bottom), 52, 18, 72, 61)
                        .setBackgroundTexture(GuiTextures.SLOT)
                        .setContainerClicking(true, true))
                .bindPlayerInventory(player.inventory, GuiTextures.SLOT, 0)
                .build(holder, player);
    }

    /**
     * IR 储罐的可读写桥接层，给 GT 的 {@link TankWidget} 使用。
     *
     * <p>
     * {@code canFill()}/{@code canDrain()} 返回 {@code true}，让 {@link TankWidget} 的
     * {@code setContainerClicking(true, true)} 生效；实际读写走 IR 的
     * {@code fillInternal}/{@code drainInternal}（与 {@code inTank#fill} 及
     * {@code onTick} 的输出路径一致），由底层 {@code tank#onContentsChanged} 触发 {@code sync()}。
     * 所有读数实时代理到底层共享 tank，因此无需额外同步容器。
     * </p>
     */
    private static final class FluidTankBridge implements IFluidTank, IFluidHandler {

        private final TEFluidTank bottom;

        private FluidTankBridge(TEFluidTank bottom) {
            this.bottom = bottom;
        }

        @Override
        public FluidTankProperties[] getTankProperties() {
            return new FluidTankProperties[]{
                    new FluidTankProperties(getFluid(), getCapacity(), canFill(), canDrain())
            };
        }

        @Override
        public FluidStack getFluid() {
            return bottom.tank.getFluid();
        }

        @Override
        public int getCapacity() {
            return bottom.tank.getCapacity();
        }

        @Override
        public int getFluidAmount() {
            return bottom.tank.getFluidAmount();
        }

        @Override
        public net.minecraftforge.fluids.FluidTankInfo getInfo() {
            return bottom.tank.getInfo();
        }

        public boolean canFill() {
            return true;
        }

        public boolean canDrain() {
            return true;
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return bottom.tank.fillInternal(resource, doFill);
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return bottom.tank.drainInternal(maxDrain, doDrain);
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return bottom.tank.drainInternal(resource, doDrain);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    protected IRFluidTankHolder readHolderFromSyncData(PacketBuffer syncData) {
        BlockPos pos = syncData.readBlockPos();
        TileEntity te = Minecraft.getMinecraft().world.getTileEntity(pos);
        return te instanceof TEFluidTank ? new IRFluidTankHolder((TEFluidTank) te) : null;
    }

    @Override
    protected void writeHolderToSyncData(PacketBuffer syncData, IRFluidTankHolder holder) {
        // getPos() 声明在 TileEntity 上，转成声明类型避免 RFG reobf 不沿继承链映射。
        syncData.writeBlockPos(((TileEntity) holder.tile).getPos());
    }
}
