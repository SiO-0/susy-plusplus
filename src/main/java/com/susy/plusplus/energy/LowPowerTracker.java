package com.susy.plusplus.energy;

import org.jetbrains.annotations.NotNull;

/**
 * 单台机器的能量不足状态机（服务端权威，按 tick 推进）。
 *
 * <p>
 * 设计要点：
 * </p>
 *
 * <ul>
 * <li><b>迟滞</b>：升到 L1/L2/L3 需连续 {@value #HYSTERESIS_UP} tick，
 * 回到 L0 需连续 {@value #HYSTERESIS_DOWN} tick，避免电网波动时红黄闪烁；</li>
 * <li><b>状态区分</b>：电压不足 / 供电中断 / 功率不足 / 降载 各自独立，
 * 其中「供电中断」依赖 {@link #wasActive} 记录机器此前是否正常跑过；</li>
 * <li><b>不误报</b>：蒸汽机与原版燃料机（{@code consumesEnergy() == false}）、
 * 玩家主动关闭工作开关的机器，一律返回 {@link LowPowerCode#NONE}。</li>
 * </ul>
 */
public final class LowPowerTracker {

    private static final int HYSTERESIS_UP = 10;
    private static final int HYSTERESIS_DOWN = 20;

    private LowPowerCode current = LowPowerCode.NONE;
    private LowPowerCode pending = LowPowerCode.NONE;
    private int pendingTicks = 0;
    private boolean wasActive = false;

    public synchronized LowPowerState update(boolean consumesEnergy, boolean workingEnabled,
                                             boolean hasNotEnoughEnergy, boolean active,
                                             long inputPerSecond, long maxVoltage, int recipeEUt,
                                             int parallelPerformed, int parallelLimit) {
        long currentPower = Math.max(0L, inputPerSecond / 20L);
        long requiredPower = Math.max(0L, recipeEUt);

        if (!consumesEnergy || !workingEnabled) {
            this.current = LowPowerCode.NONE;
            this.pending = LowPowerCode.NONE;
            this.pendingTicks = 0;
            this.wasActive = false;
            return LowPowerState.NONE;
        }

        if (active) {
            this.wasActive = true;
        }

        LowPowerCode raw = evaluateRaw(hasNotEnoughEnergy, active, currentPower,
                maxVoltage, requiredPower);

        if (raw == this.current) {
            this.pending = LowPowerCode.NONE;
            this.pendingTicks = 0;
        } else {
            if (raw != this.pending) {
                this.pending = raw;
                this.pendingTicks = 1;
            } else {
                this.pendingTicks++;
            }
            int threshold = raw == LowPowerCode.NONE ? HYSTERESIS_DOWN : HYSTERESIS_UP;
            if (this.pendingTicks >= threshold) {
                this.current = raw;
                this.pending = LowPowerCode.NONE;
                this.pendingTicks = 0;
                if (raw == LowPowerCode.NONE) {
                    this.wasActive = false;
                }
            }
        }

        if (this.current == LowPowerCode.NONE) {
            return LowPowerState.NONE;
        }
        return new LowPowerState(this.current, currentPower, requiredPower,
                maxVoltage, parallelPerformed, parallelLimit);
    }

    @NotNull
    private LowPowerCode evaluateRaw(boolean hasNotEnoughEnergy, boolean active,
                                     long currentPower, long maxVoltage, long requiredPower) {
        if (hasNotEnoughEnergy) {
            // 电压低于配方 EU/t：加多少安培都带不动，必须先升级能源仓档位
            if (requiredPower > 0L && maxVoltage < requiredPower) {
                return LowPowerCode.VOLTAGE_TOO_LOW;
            }
            // 此前跑过、现在停了：供电中断（进度保留）
            if (this.wasActive) {
                return LowPowerCode.POWER_INTERRUPTED;
            }
            return LowPowerCode.NOT_ENOUGH_POWER;
        }
        // 电压够、缓存够，但输入功率低于配方需求：靠缓存支撑，吞吐受限
        if (active && requiredPower > 0L && currentPower < requiredPower) {
            return LowPowerCode.DERATED;
        }
        return LowPowerCode.NONE;
    }
}
