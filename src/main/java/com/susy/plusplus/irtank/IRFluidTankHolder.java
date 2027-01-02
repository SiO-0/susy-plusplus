package com.susy.plusplus.irtank;

import cassiokf.industrialrenewal.tileentity.TEFluidTank;

import gregtech.api.gui.IUIHolder;

import net.minecraft.tileentity.TileEntity;

/**
 * Industrial Renewal Fluid Tank 的 MUI1 UI 持有者。
 *
 * <p>
 * GT 的 {@code UIFactory} 要求持有者实现 {@code IUIHolder}；IR 的
 * {@link TEFluidTank} 是普通方块实体，没有实现该接口，因此包一层。
 * </p>
 */
public final class IRFluidTankHolder implements IUIHolder {

    public final TEFluidTank tile;

    public IRFluidTankHolder(TEFluidTank tile) {
        this.tile = tile;
    }

    @Override
    public boolean isValid() {
        return this.tile != null && !this.tile.isInvalid();
    }

    @Override
    public boolean isRemote() {
        if (this.tile == null) {
            return false;
        }
        TileEntity te = this.tile;
        // 客户端读同步包时世界/TE 可能尚未就绪，避免 null 世界导致 NPE
        return te.getWorld() != null && te.getWorld().isRemote;
    }

    @Override
    public void markAsDirty() {
        // getWorld / markDirty 都声明在 TileEntity 上，避免 RFG reobf 不沿继承链映射。
        ((TileEntity) this.tile).markDirty();
        this.tile.sync();
    }
}
