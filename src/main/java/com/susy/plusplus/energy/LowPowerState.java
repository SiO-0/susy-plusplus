package com.susy.plusplus.energy;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 某一台机器在某个时刻的「能量不足」状态快照（不可变）。
 *
 * <p>
 * 服务端负责计算与同步，客户端只持有已同步的快照并据此做本地化显示。
 * </p>
 */
public final class LowPowerState {

    public static final LowPowerState NONE = new LowPowerState(LowPowerCode.NONE, 0L, 0L, 0L, 0, 0);

    private final LowPowerCode code;
    private final long currentPower;
    private final long requiredPower;
    private final long maxVoltage;
    private final int parallelPerformed;
    private final int parallelLimit;

    public LowPowerState(@NotNull LowPowerCode code, long currentPower, long requiredPower,
                         long maxVoltage, int parallelPerformed, int parallelLimit) {
        this.code = code;
        this.currentPower = currentPower;
        this.requiredPower = requiredPower;
        this.maxVoltage = maxVoltage;
        this.parallelPerformed = parallelPerformed;
        this.parallelLimit = parallelLimit;
    }

    @NotNull
    public LowPowerCode getCode() {
        return this.code;
    }

    public boolean isNone() {
        return this.code == LowPowerCode.NONE;
    }

    public long getCurrentPower() {
        return this.currentPower;
    }

    public long getRequiredPower() {
        return this.requiredPower;
    }

    public long getMaxVoltage() {
        return this.maxVoltage;
    }

    public int getParallelPerformed() {
        return this.parallelPerformed;
    }

    public int getParallelLimit() {
        return this.parallelLimit;
    }

    /** 主消息的参数（固定两参，便于客户端本地化）。 */
    private Object[] detailArgs() {
        switch (this.code) {
            case DERATED:
                return new Object[] { this.parallelPerformed, this.parallelLimit };
            case VOLTAGE_TOO_LOW:
                return new Object[] { format(this.maxVoltage), format(this.requiredPower) };
            default:
                return new Object[] { format(this.currentPower), format(this.requiredPower) };
        }
    }

    /**
     * 生成带统一前缀的主消息（GUI error / warning 栏与 TOP 红字共用）。
     *
     * @return {@code null} 表示状态正常；否则返回已着色的 {@code 配方失败原因：%s}
     */
    @Nullable
    public ITextComponent toReasonComponent() {
        if (this.code.getTranslationKey() == null) {
            return null;
        }
        TextFormatting color = this.code.isWarning() ? TextFormatting.YELLOW : TextFormatting.RED;
        ITextComponent reason = new TextComponentTranslation(this.code.getTranslationKey());
        reason.getStyle().setColor(color);
        return new TextComponentTranslation("susyplusplus.energy.low_power.prefix", reason);
    }

    /**
     * 生成「当前值 / 需求值」详情行（仅潜行 TOP / 悬停 tooltip 展示）。
     */
    @Nullable
    public ITextComponent toDetailComponent() {
        if (this.code.getDetailTranslationKey() == null) {
            return null;
        }
        ITextComponent detail = new TextComponentTranslation(
                this.code.getDetailTranslationKey(), this.detailArgs());
        detail.getStyle().setColor(TextFormatting.GRAY);
        return detail;
    }

    /** 纯文本形式（物品 tooltip / 聊天栏状态消息）。 */
    @NotNull
    public String toLegacyString(boolean detailed) {
        if (this.code == LowPowerCode.NONE) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(this.code.isWarning() ? "§e" : "§c")
                .append(this.code.getLegacyMessage());
        if (detailed) {
            String d = getDetailLegacyString();
            if (!d.isEmpty()) {
                sb.append(" §7(").append(d).append(')');
            }
        }
        return sb.toString();
    }

    @NotNull
    public String getDetailLegacyString() {
        switch (this.code) {
            case DERATED:
                return String.format("已降载至 %d / %d 并行",
                        this.parallelPerformed, this.parallelLimit);
            case VOLTAGE_TOO_LOW:
                return String.format("能源仓电压 %s EU/t，低于配方需求 %s EU/t",
                        format(this.maxVoltage), format(this.requiredPower));
            case NOT_ENOUGH_POWER:
            case POWER_INTERRUPTED:
                return String.format("当前供电 %s EU/t，配方需求 %s EU/t",
                        format(this.currentPower), format(this.requiredPower));
            default:
                return "";
        }
    }

    private static String format(long value) {
        return String.format("%,d", value);
    }
}
