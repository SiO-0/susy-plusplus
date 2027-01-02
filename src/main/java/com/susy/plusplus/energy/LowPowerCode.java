package com.susy.plusplus.energy;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 机器「能量不足」的结构化原因码（GTCEM 风格）。
 *
 * <p>
 * 与 GTCEM 的 {@code RecipeFailureCode} 一样，每个码同时携带：
 * </p>
 *
 * <ul>
 * <li>主消息键：简短定性，默认展示；</li>
 * <li>详情消息键 + 参数个数：给出「当前值 / 需求值」对比，仅在潜行或悬停时展开；</li>
 * <li>旧版中文消息：用于物品 tooltip 与聊天栏等纯文本场景。</li>
 * </ul>
 *
 * <p>
 * 客户端本地化一律通过 {@link net.minecraft.util.text.TextComponentTranslation} 完成，
 * 不在代码里拼装本地化句子。
 * </p>
 */
public enum LowPowerCode {

    /** 供能正常，不显示任何提示。 */
    NONE(0, 0, null, null, 0, ""),

    /** L1：电压够但输入功率不足，靠缓存维持运行（降载）。 */
    DERATED(1, 1,
            "susyplusplus.energy.low_power.derated",
            "susyplusplus.energy.low_power.derated_detail", 2,
            "电力受限，已降载运行"),

    /** L2：配方停滞，且此前并未运行过。 */
    NOT_ENOUGH_POWER(2, 2,
            "susyplusplus.energy.low_power.not_enough",
            "susyplusplus.energy.low_power.not_enough_detail", 2,
            "电力不足，无法满足当前配方的运行需求"),

    /** L2：能源仓电压低于配方 EU/t，根本带不动。 */
    VOLTAGE_TOO_LOW(3, 2,
            "susyplusplus.energy.low_power.voltage_low",
            "susyplusplus.energy.low_power.voltage_low_detail", 2,
            "能源仓电压低于配方需求，无法满足当前配方的运行需求"),

    /** L3：曾正常运行，因断电/拔能源仓导致进度停滞。 */
    POWER_INTERRUPTED(4, 3,
            "susyplusplus.energy.low_power.interrupted",
            "susyplusplus.energy.low_power.interrupted_detail", 2,
            "供电中断，配方已暂停（进度保留）");

    private final int networkId;
    /** 1 = warning（黄），2 = error（红），3 = error（红，边沿提醒）。 */
    private final int level;
    @Nullable
    private final String translationKey;
    @Nullable
    private final String detailTranslationKey;
    private final int detailArgCount;
    @NotNull
    private final String legacyMessage;

    LowPowerCode(int networkId, int level, @Nullable String translationKey,
                 @Nullable String detailTranslationKey, int detailArgCount,
                 @NotNull String legacyMessage) {
        this.networkId = networkId;
        this.level = level;
        this.translationKey = translationKey;
        this.detailTranslationKey = detailTranslationKey;
        this.detailArgCount = detailArgCount;
        this.legacyMessage = legacyMessage;
    }

    public int getNetworkId() {
        return this.networkId;
    }

    public int getLevel() {
        return this.level;
    }

    public boolean isWarning() {
        return this.level == 1;
    }

    public boolean isError() {
        return this.level >= 2;
    }

    public boolean isInterrupted() {
        return this.level == 3;
    }

    @Nullable
    public String getTranslationKey() {
        return this.translationKey;
    }

    @Nullable
    public String getDetailTranslationKey() {
        return this.detailTranslationKey;
    }

    public int getDetailArgCount() {
        return this.detailArgCount;
    }

    @NotNull
    public String getLegacyMessage() {
        return this.legacyMessage;
    }

    @NotNull
    public static LowPowerCode byNetworkId(int id) {
        for (LowPowerCode code : values()) {
            if (code.networkId == id) {
                return code;
            }
        }
        return NONE;
    }
}
