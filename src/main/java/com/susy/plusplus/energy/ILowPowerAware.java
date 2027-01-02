package com.susy.plusplus.energy;

import org.jetbrains.annotations.NotNull;

/**
 * 由 Mixin 注入到 {@code AbstractRecipeLogic} 的读取接口。
 *
 * <p>
 * TOP / GUI 侧统一通过此接口读取已同步的 {@link LowPowerState}，
 * 不直接依赖 Mixin 类，也不触碰未同步的 {@code hasNotEnoughEnergy} 字段。
 * </p>
 */
public interface ILowPowerAware {

    @NotNull
    LowPowerState susy$getLowPowerState();
}
