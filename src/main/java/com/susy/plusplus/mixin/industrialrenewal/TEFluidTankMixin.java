package com.susy.plusplus.mixin.industrialrenewal;

import com.susy.plusplus.config.SuConfig;

import cassiokf.industrialrenewal.tileentity.TEFluidTank;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * 解除 Industrial Renewal（modid {@code industrialrenewal}）「Fluid Tank」多方块储罐的
 * <b>输出速率限制</b>。
 *
 * <h2>IR 0.21.8 的原始实现（javap 反编译核实）</h2>
 *
 * <p>
 * {@code TEFluidTank#onTick()} 里，最底层 master 每 tick 主动向输出口推流时，
 * 把单次排液量硬编码为 <code>1000</code> mB（1 桶/tick）：
 * </p>
 *
 * <pre>
 * tank.drainInternal(handler.fill(tank.drainInternal(1000, false), true), true);
 * </pre>
 *
 * <p>
 * 而 tank 本身通过 {@code getCapability} 暴露给管道/机器的流体库存是<b>不限速</b>的，
 * 所以这 1000 是唯一的瓶颈。把它改成 {@link Integer#MAX_VALUE} 后，
 * 每 tick 能推多少完全取决于下游 {@code IFluidHandler#fill} 实际接收多少
 * （{@code FluidTank#drainInternal} 内部会对当前 fluid.amount 取 min，不会溢出）。
 * </p>
 *
 * <h2>开关</h2>
 *
 * <p>
 * 默认开启；{@code vanillaGtCompat = true} 时自动关闭（与原版 GT 兼容性模式一致）。
 * 另需安装 Industrial Renewal，未安装时 {@code SuMixinPlugin} 会跳过本 mixin。
 * </p>
 *
 * <p>
 * ⚠ 目标类/方法/字段名都是 IR 自己的（未混淆，javap 核实），所以 {@code remap = false}；
 * 注入点只含一个 int 常量 {@code 1000}，{@link ModifyConstant} 精确匹配它，
 * 不触碰后面的 {@code drainInternal(..., true)}。
 * </p>
 */
@Mixin(value = TEFluidTank.class, remap = false)
public abstract class TEFluidTankMixin {

    @ModifyConstant(method = "onTick", constant = @Constant(intValue = 1000))
    private int susy$removeFluidOutputCap(int original) {
        return SuConfig.enableIndustrialRenewalFluidTankTweaks && !SuConfig.vanillaGtCompat
                ? Integer.MAX_VALUE
                : original;
    }
}
