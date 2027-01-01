package com.susy.plusplus.mixin;

import com.susy.plusplus.crate.TapedCrateHelper;

import gregtech.common.metatileentities.storage.MetaTileEntityCrate;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 打包板条箱的两个拾取开关（{@link TapedCrateHelper#KEY_PICKUP} /
 * {@link TapedCrateHelper#KEY_VOID}）在"放置 → 重新打包 → 再拆下"往返中的持久化。
 *
 * <h2>为什么要动 GT 的板条箱方块实体</h2>
 *
 * <p>
 * 开关平时存在<b>物品根标签</b>上（见 {@link TapedCrateHelper}）。但 GT 2.8.10 的
 * {@code MetaTileEntityCrate#initFromItemStackData}（javap 核实）会把 {@code Taped}、
 * {@code PaintingColor} 从数据里移除并 {@code isTaped=false} ——
 * 也就是说<b>打包板条箱放到世界后，"打包"状态本身就不保留</b>（内容物转移进方块实体），
 * 物品根标签随之消失，开关如果不进方块实体 NBT 就会丢。
 * </p>
 *
 * <p>本 Mixin 在四个存取点把开关带进/带出方块实体 NBT：</p>
 * <ol>
 * <li>{@code initFromItemStackData} TAIL：从物品数据读入（GT 只清自己的键，不碰本模组键）；</li>
 * <li>{@code readFromNBT} TAIL：从方块存档读入；</li>
 * <li>{@code writeToNBT} TAIL：非默认值才写入方块存档（不污染未开开关的板条箱存档）；</li>
 * <li>{@code writeItemStackData} TAIL：仅当 GT 自己写了 {@code Taped=true}
 * （即拆下的是打包状态）才写入物品数据 —— 与 GT 的注释同理，
 * 避免未打包的空板条箱因 NBT 差异而无法在背包里堆叠。</li>
 * </ol>
 *
 * <p>
 * {@code remap = false} 与项目里其它 GT 类 Mixin（{@code MetaTileEntityWaterproofMixin} 等）
 * 保持一致：GT 发布 jar 的自有方法保留 MCP 名。
 * </p>
 */
@Mixin(value = MetaTileEntityCrate.class, remap = false)
public class MetaTileEntityCrateMixin {

    @Unique
    private boolean susyplusplus$pickupEnabled = false;

    @Unique
    private boolean susyplusplus$voidEnabled = false;

    // ------------------------------------------------------------------ 读

    @Inject(method = "initFromItemStackData", at = @At("RETURN"))
    private void susyplusplus$readFlagsFromItem(NBTTagCompound data, CallbackInfo ci) {
        this.susyplusplus$pickupEnabled = data.getBoolean(TapedCrateHelper.KEY_PICKUP);
        this.susyplusplus$voidEnabled = data.getBoolean(TapedCrateHelper.KEY_VOID);
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"))
    private void susyplusplus$readFlagsFromWorld(NBTTagCompound data, CallbackInfo ci) {
        this.susyplusplus$pickupEnabled = data.getBoolean(TapedCrateHelper.KEY_PICKUP);
        this.susyplusplus$voidEnabled = data.getBoolean(TapedCrateHelper.KEY_VOID);
    }

    // ------------------------------------------------------------------ 写

    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void susyplusplus$writeFlagsToWorld(NBTTagCompound data,
                                                CallbackInfoReturnable<NBTTagCompound> cir) {
        if (this.susyplusplus$pickupEnabled) {
            data.setBoolean(TapedCrateHelper.KEY_PICKUP, true);
        }
        if (this.susyplusplus$voidEnabled) {
            data.setBoolean(TapedCrateHelper.KEY_VOID, true);
        }
    }

    @Inject(method = "writeItemStackData", at = @At("RETURN"))
    private void susyplusplus$writeFlagsToItem(NBTTagCompound data, CallbackInfo ci) {
        // 只在打包状态（GT 已写入 Taped=true）下写入，保证未打包的板条箱可以堆叠
        if (data.getBoolean(TapedCrateHelper.KEY_TAPED)) {
            if (this.susyplusplus$pickupEnabled) {
                data.setBoolean(TapedCrateHelper.KEY_PICKUP, true);
            }
            if (this.susyplusplus$voidEnabled) {
                data.setBoolean(TapedCrateHelper.KEY_VOID, true);
            }
        }
    }

    // ------------------------------------------------------------------ tooltip 提示

    @Inject(method = "addInformation", at = @At("TAIL"))
    private void susyplusplus$addHandheldHints(ItemStack stack, World world, List<String> tooltip,
                                               boolean advanced, CallbackInfo ci) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.getBoolean(TapedCrateHelper.KEY_TAPED)) {
            return;
        }
        tooltip.add(I18n.translateToLocal("susyplusplus.tooltip.taped_crate.open"));
        tooltip.add(I18n.translateToLocal("susyplusplus.tooltip.taped_crate.config"));
    }
}
