package com.susy.plusplus.mixin;

import com.susy.plusplus.energy.ILowPowerAware;
import com.susy.plusplus.energy.LowPowerCode;
import com.susy.plusplus.energy.LowPowerRuntime;
import com.susy.plusplus.energy.LowPowerState;
import com.susy.plusplus.energy.LowPowerTracker;

import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.metatileentity.MetaTileEntity;

import net.minecraft.network.PacketBuffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 所有 GT 配方机器的「能量不足提示」统一接入点。
 *
 * <p>
 * {@code AbstractRecipeLogic} 是 GTCEu 单方块机器、多方块控制器以及本模组
 * 新增配方机器的共同工作逻辑基类，因此只补这一处即可覆盖全部配方机器。
 * </p>
 *
 * <h3>为什么必须自己同步</h3>
 * <p>
 * 2.8.10 的 {@code AbstractRecipeLogic} 只把 {@code isActive} / {@code workingEnabled}
 * 同步到客户端，原生的 {@code hasNotEnoughEnergy} 是服务端私有字段，客户端永远为 false。
 * 因此这里用固定自定义包 ID {@value #LOW_POWER_DATA_ID} 同步一个精简状态快照，
 * 让 GUI 的 error/warning 文本与 TOP 在两端都能正确显示。
 * </p>
 *
 * <p>
 * GT 类使用 MCP 名且不需要 reobf（{@code remap = false}）；所有 vanilla 访问
 * 都委托给正常重混淆的 {@link LowPowerRuntime}。
 * </p>
 */
@Mixin(value = AbstractRecipeLogic.class, remap = false)
public abstract class AbstractRecipeLogicLowPowerMixin implements ILowPowerAware {

    /** 远大于 GT 自身 {@code GregtechDataCodes} 已分配的 ID，两端固定一致。 */
    private static final int LOW_POWER_DATA_ID = 250;

    @Shadow
    protected int parallelRecipesPerformed;

    @Shadow
    protected abstract long getEnergyInputPerSecond();

    @Shadow
    public abstract long getMaxVoltage();

    @Shadow
    public abstract boolean isHasNotEnoughEnergy();

    @Shadow
    public abstract boolean isActive();

    @Shadow
    public abstract boolean isWorkingEnabled();

    @Shadow
    public abstract boolean consumesEnergy();

    @Shadow
    public abstract int getRecipeEUt();

    @Shadow
    public abstract int getParallelLimit();

    @Unique
    private final LowPowerTracker susy$tracker = new LowPowerTracker();

    @Unique
    private byte susy$lowPowerCode = 0;

    @Unique
    private long susy$currentPower = 0L;

    @Unique
    private long susy$requiredPower = 0L;

    @Unique
    private long susy$maxVoltage = 0L;

    @Unique
    private int susy$parallelPerformed = 0;

    @Unique
    private int susy$parallelLimit = 0;

    @Inject(method = "update", at = @At("TAIL"))
    private void susy$updateLowPower(CallbackInfo ci) {
        if (!LowPowerRuntime.shouldUpdate(
                LowPowerRuntime.getMetaTileEntity((AbstractRecipeLogic) (Object) this))) {
            return;
        }
        LowPowerState state = this.susy$tracker.update(
                this.consumesEnergy(),
                this.isWorkingEnabled(),
                this.isHasNotEnoughEnergy(),
                this.isActive(),
                this.getEnergyInputPerSecond(),
                this.getMaxVoltage(),
                this.getRecipeEUt(),
                this.parallelRecipesPerformed,
                this.getParallelLimit());
        this.susy$applyState(state, true);
    }

    @Inject(method = "writeInitialSyncData", at = @At("TAIL"))
    private void susy$writeLowPowerInitial(PacketBuffer buffer, CallbackInfo ci) {
        LowPowerRuntime.writeSnapshot(buffer, this.susy$getLowPowerState());
    }

    @Inject(method = "receiveInitialSyncData", at = @At("TAIL"))
    private void susy$readLowPowerInitial(PacketBuffer buffer, CallbackInfo ci) {
        this.susy$applyState(LowPowerRuntime.readSnapshot(buffer), false);
    }

    @Inject(method = "receiveCustomData", at = @At("TAIL"))
    private void susy$readLowPowerCustom(int id, PacketBuffer buffer, CallbackInfo ci) {
        if (id == LOW_POWER_DATA_ID) {
            this.susy$applyState(LowPowerRuntime.readSnapshot(buffer), false);
        }
    }

    @Unique
    @Override
    public LowPowerState susy$getLowPowerState() {
        return new LowPowerState(
                LowPowerCode.byNetworkId(this.susy$lowPowerCode),
                this.susy$currentPower,
                this.susy$requiredPower,
                this.susy$maxVoltage,
                this.susy$parallelPerformed,
                this.susy$parallelLimit);
    }

    @Unique
    private void susy$applyState(LowPowerState state, boolean sync) {
        byte code = (byte) state.getCode().getNetworkId();
        boolean changed = code != this.susy$lowPowerCode
                || state.getCurrentPower() != this.susy$currentPower
                || state.getRequiredPower() != this.susy$requiredPower
                || state.getMaxVoltage() != this.susy$maxVoltage
                || state.getParallelPerformed() != this.susy$parallelPerformed
                || state.getParallelLimit() != this.susy$parallelLimit;
        this.susy$lowPowerCode = code;
        this.susy$currentPower = state.getCurrentPower();
        this.susy$requiredPower = state.getRequiredPower();
        this.susy$maxVoltage = state.getMaxVoltage();
        this.susy$parallelPerformed = state.getParallelPerformed();
        this.susy$parallelLimit = state.getParallelLimit();
        MetaTileEntity mte = LowPowerRuntime.getMetaTileEntity((AbstractRecipeLogic) (Object) this);
        if (sync && changed && mte != null) {
            mte.writeCustomData(LOW_POWER_DATA_ID,
                    buffer -> LowPowerRuntime.writeSnapshot(buffer, state));
        }
    }
}
