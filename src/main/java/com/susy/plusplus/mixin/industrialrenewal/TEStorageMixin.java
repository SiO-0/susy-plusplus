package com.susy.plusplus.mixin.industrialrenewal;

import com.susy.plusplus.SusyPlusPlus;
import com.susy.plusplus.config.SuConfig;

import cassiokf.industrialrenewal.tileentity.TEStorage;
import cassiokf.industrialrenewal.util.MultiStackHandler;
import cassiokf.industrialrenewal.util.Utils;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

/**
 * 修复 Industrial Renewal（modid {@code industrialrenewal}）「Storage」多方块
 * 在垂直堆叠时被拆掉最下面一层、<b>整叠物品全部掉落</b>的问题。
 *
 * <h2>IR 的存储结构（0.21.8 反编译 + javap 核实）</h2>
 *
 * <ul>
 * <li>一个 Storage 单元是 <b>3×3×2</b>，多个单元可以<b>垂直堆叠</b>，
 * 相邻单元中心相差 3 格（{@code TEMultiTankBase} 里一律 {@code pos.up(3)} /
 * {@code pos.down(3)}）；</li>
 * <li><b>整条链共用最底部单元的那一个 {@code MultiStackHandler}</b>
 * （{@code getCapability} → {@code getBottomTE().inventory}），容量 =
 * 4096 × 层数（{@code TEStorage#setSize} 里 {@code setSlotLimit(4096 * i)}）；
 * 上方单元自己的 {@code inventory} 平时<b>是空的</b>；</li>
 * <li>{@code MultiStackHandler} 是<b>单槽聚合库存</b>：一个 {@code count} 计数 +
 * 一个模板堆叠（{@code getStackInSlot} 返回模板并把数量改成 {@code count}），
 * 链内本来就只能存一种物品；</li>
 * <li>{@code TEStorage#onMasterBreak()} =
 * <code>super.onMasterBreak(); if (isBottom() &amp;&amp; count &gt; 0) spawnItems(count);</code>
 * —— 拆掉最下面一层时 {@code isBottom()} 为真，于是<b>整条链的所有物品</b>都被喷出。</li>
 * </ul>
 *
 * <h2>本补丁的修法（1.1.4 重写）</h2>
 *
 * <ol>
 * <li><b>只掉一层</b>：{@link Redirect} 把 {@code onMasterBreak} 里
 * {@code inventory.getCount()} 的读数压到 {@code min(count, 4096)}，
 * {@code spawnItems} 内部的 {@code removeFromCount(quantity)} 只扣掉这一层的量；</li>
 * <li><b>剩余全部转移到新的链底</b>（TAIL）：此时 vanilla 已掉出 ≤4096，
 * 旧库存剩下的 {@code leftover = count} 必然 ≤ 4096 ×（剩余层数）——
 * 也就是新链底容量上限之内。找到 {@code pos.up(3)} 的上一单元
 * （vanilla 的 {@code super.onMasterBreak()} 已把它 {@code setBottom(true)}），
 * 重新把链上所有单元的 {@code bottomTE} 指向它、按剩余层数 {@code setSize(...)}，
 * 再对它的 {@code MultiStackHandler} 直接 {@code addToCount(leftover)}
 * （它在原链里本来就是空的，加上后即成为新的"共享库存"），并 {@code sync()}。
 * <p>
 * 1.1.2 / 1.1.3 的旧实现是在拆之前把 surplus {@code insertItem} 进上方单元
 * —— {@code insertItem} 受该单元自身 {@code maxStack = 4096} 限制，
 * <b>三层以上的塔必然迁移不完</b>（surplus 最多可达 4096×(层数-1)），
 * 迁不完的部分被兜底逻辑全部掉落，实际观感就是"修复不生效"；
 * 改为按容量直接转记计数后，任意层数都能完整转移。
 * </p></li>
 * <li><b>绝不吞物品</b>：若上方没有合法单元 / 结构异常，剩余物品按 IR 原本的
 * 观感掉到世界上。补丁关掉时（{@code enableIndustrialRenewalStorageFix} 为 false）
 * 所有注入点直接返回，行为与未打补丁完全一致。</li>
 * </ol>
 *
 * <p>
 * ⚠ 目标类/方法/字段名都是 IR 自己的（未混淆，javap 核实），所以 {@code remap = false}；
 * 方法体里对 Minecraft / Forge 的调用由 RFG reobf 正常映射（旧版反编译成品 jar 已验证）。
 * </p>
 */
@Mixin(value = TEStorage.class, remap = false)
public abstract class TEStorageMixin {

    /** 单个 3×3×2 单元的容量（{@code TEStorage#capacity}，IR 里是 private 常量，javap 核实 = 4096）。 */
    private static final int SUSY_UNIT_CAPACITY = 4096;

    /** 每个单元在垂直方向上占 3 格。 */
    private static final int SUSY_UNIT_HEIGHT = 3;

    /** 防御性上限：链层数不可能超过这个值，避免异常数据把循环拖死。 */
    private static final int SUSY_MAX_LAYERS = 256;

    /** {@code TEStorage#inventory} 的反射句柄（IR 字段名未混淆，可直接按名查找）。 */
    @Unique
    private static Field susyplusplus$inventoryField;

    /**
     * 把 {@code spawnItems(...)} 的入参（以及前面的 {@code > 0} 判断）限制在单层容量内。
     *
     * <p>
     * {@code onMasterBreak} 里有<b>两处</b> {@code this.inventory.getCount()}：
     * 一处是 {@code if (isBottom() && count > 0)} 的判断，一处作为 {@code spawnItems(count)} 的参数。
     * 两处都压到 {@code min(count, 4096)} 是安全的：判断结果对非空库存不变，
     * 而参数被压缩后 {@code spawnItems} 内部的 {@code removeFromCount(quantity)} 只扣掉这一层的量。
     * </p>
     */
    @Redirect(
            method = "onMasterBreak",
            at = @At(
                    value = "INVOKE",
                    target = "Lcassiokf/industrialrenewal/util/MultiStackHandler;getCount()I"))
    private int susyplusplus$limitDropToUnitCapacity(MultiStackHandler handler) {
        final int count = handler.getCount();
        if (!SuConfig.enableIndustrialRenewalStorageFix) {
            return count;
        }
        final int capped = Math.min(count, SUSY_UNIT_CAPACITY);
        SusyPlusPlus.LOGGER.info("[SusyIR] onMasterBreak getCount(): {} -> {}", count, capped);
        return capped;
    }

    /**
     * 拆之后修链 + 把剩余物品转移到新链底（或兜底掉落）。
     *
     * <p>
     * 修链的必要性：{@code super.onMasterBreak()} 的 {@code reachTop()/checkSize()/passValueDown()}
     * 在方块尚未清除时仍会把"自己（即将消失的旧链底）"算进链里，结果链底又指回本单元。
     * 这里把上方单元明确设为链底，并把链上所有单元的 {@code bottomTE} 改为它、
     * 按剩余层数 {@code setSize(...)} 重置容量。
     * </p>
     */
    @Inject(method = "onMasterBreak", at = @At("TAIL"))
    private void susyplusplus$transferRestToNewBottom(CallbackInfo ci) {
        if (!SuConfig.enableIndustrialRenewalStorageFix) {
            return;
        }
        final TEStorage self = (TEStorage) (Object) this;
        final World world = self.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        // 非链底单元被拆时 vanilla 不会掉共享库存，此时 count 是它自己的（=0），自然走空
        final int leftover = self.getCount();
        final TEStorage newBottom = susyplusplus$findNewBottom(world, self.getPos());
        SusyPlusPlus.LOGGER.info("[SusyIR] TAIL @{}: leftover={}, newBottom={}", self.getPos(), leftover,
                newBottom == null ? "null" : newBottom.getPos().toString());

        if (newBottom != null) {
            susyplusplus$relinkChain(world, newBottom);
            if (leftover > 0) {
                final MultiStackHandler dst = susyplusplus$inventoryOf(newBottom);
                if (dst != null) {
                    // 新链底在原链里本来就是空的；leftover ≤ 4096 × 剩余层数 = 新容量，必然放得下
                    dst.addToCount(leftover);
                    final MultiStackHandler src = susyplusplus$inventoryOf(self);
                    if (src != null && src.getCount() > 0) {
                        src.setCount(0);
                    }
                    newBottom.markDirty();
                    newBottom.sync();
                    SusyPlusPlus.LOGGER.info("[SusyIR] transferred {} items to new bottom @{}",
                            leftover, newBottom.getPos());
                }
            }
        }

        // 兜底：没有合法的新链底（或转移失败）时，按 IR 原本的观感把剩余物品掉到世界上 —— 宁可多掉，也不吞物品。
        final int rest = self.getCount();
        if (rest > 0) {
            SusyPlusPlus.LOGGER.warn("[SusyIR] dropping {} items (no valid upper unit / transfer failed)", rest);
            susyplusplus$dropAll(self, world, self.getPos());
        }
    }

    /**
     * 取 {@code pos.up(3)} 处、确实为 master 的同一链单元（vanilla 的
     * {@code super.onMasterBreak()} 已把它标为新的链底）。
     */
    private static TEStorage susyplusplus$findNewBottom(World world, BlockPos pos) {
        final TileEntity above = world.getTileEntity(pos.up(SUSY_UNIT_HEIGHT));
        if (!(above instanceof TEStorage)) {
            return null;
        }
        final TEStorage aboveStorage = (TEStorage) above;
        if (aboveStorage.isInvalid() || !aboveStorage.isMaster()) {
            return null;
        }
        return aboveStorage;
    }

    /**
     * 把 {@code newBottom} 及其上方的每个单元重新指向它，并按剩余层数重置容量。
     */
    private static void susyplusplus$relinkChain(World world, TEStorage newBottom) {
        int layers = 0;
        TEStorage current = newBottom;
        while (current != null && layers < SUSY_MAX_LAYERS) {
            layers++;
            // public 字段：T bottomTE（泛型擦除后就是 TEStorage）
            current.bottomTE = newBottom;
            if (current != newBottom) {
                current.setBottom(false);
            }
            final TileEntity next = world.getTileEntity(current.getPos().up(SUSY_UNIT_HEIGHT));
            if (!(next instanceof TEStorage) || !((TEStorage) next).isMaster()) {
                break;
            }
            current = (TEStorage) next;
        }
        newBottom.setBottom(true);
        // 容量 = 4096 × 剩余层数
        newBottom.setSize(layers);
    }

    /**
     * 反射拿 {@code TEStorage#inventory}。
     *
     * <p>
     * 不用 {@code getCapability}：IR 的 {@code getCapability} 返回的是
     * <b>链底单元的</b> inventory（{@code getMaster().getBottomTE().inventory}），
     * 而在拆底部的那一刻，它指向的正是要被删除的旧单元。IR 自己的字段名没有混淆
     * （javap 确认），按名反射是可靠的；找不到时相关路径自动降级。
     * </p>
     */
    private static MultiStackHandler susyplusplus$inventoryOf(TEStorage storage) {
        Field field = susyplusplus$inventoryField;
        if (field == null) {
            try {
                field = TEStorage.class.getDeclaredField("inventory");
                field.setAccessible(true);
                susyplusplus$inventoryField = field;
            } catch (Throwable t) {
                SusyPlusPlus.LOGGER.warn(
                        "[SusyPlusPlus] Industrial Renewal TEStorage#inventory not found, storage fix disabled: {}",
                        t.toString());
                return null;
            }
        }
        try {
            final Object value = field.get(storage);
            return value instanceof MultiStackHandler ? (MultiStackHandler) value : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 把该存储当前持有的物品全部掉到世界上（保底路径）。
     *
     * <p>
     * 用 IR 自己的 {@link Utils#spawnItemStack} 而不是 {@code Block.spawnAsEntity}：
     * 前者按随机 10~30 个一堆拆开，与 IR 正常破坏时的掉落实体数量观感一致。
     * </p>
     */
    private static void susyplusplus$dropAll(TEStorage storage, World world, BlockPos pos) {
        final MultiStackHandler handler = susyplusplus$inventoryOf(storage);
        if (handler == null) {
            return;
        }
        final int count = handler.getCount();
        if (count <= 0) {
            return;
        }
        final ItemStack stack = handler.getStackInSlot(0);
        if (stack.isEmpty()) {
            handler.setCount(0);
            return;
        }
        final ItemStack toDrop = stack.copy();
        toDrop.setCount(count);
        try {
            Utils.spawnItemStack(world, pos.up(), toDrop);
            handler.setCount(0);
        } catch (Throwable t) {
            SusyPlusPlus.LOGGER.warn("[SusyPlusPlus] Industrial Renewal storage drop failed at {}: {}",
                    pos, t.toString());
        }
    }
}
