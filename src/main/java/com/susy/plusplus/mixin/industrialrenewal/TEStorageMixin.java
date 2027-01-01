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
 * <h2>IR 的存储结构（0.21.8 反编译 + javap 确认）</h2>
 *
 * <ul>
 * <li>一个 Storage 单元是 <b>3×3×2</b>（{@code BlockStorage#getMachineBlockPosList}），
 * master 在放置位置上方一格；</li>
 * <li>多个单元可以<b>垂直堆叠</b>，相邻单元的中心相差 3 格（{@code pos.up(3)}），
 * 由 {@code TEMultiTankBase#reachTop / checkSize / passValueDown} 串成一条链；</li>
 * <li><b>整条链共用最底部单元的那一个 {@code MultiStackHandler}</b>，容量 = 4096 × 单元数
 * （{@code TEStorage#setSize} 里 {@code slotLimit = 4096 * i}），
 * 上方单元自己的 {@code inventory} 字段<b>从不存东西</b>。</li>
 * </ul>
 *
 * <h2>原有 bug</h2>
 *
 * <p>
 * {@code TEStorage#onMasterBreak()} 是
 * <code>super.onMasterBreak(); if (isBottom() && inventory.getCount() > 0) spawnItems(inventory.getCount());</code>。
 * 拆掉最下面一层时 {@code isBottom()} 为真，于是<b>整条链的所有物品</b>都被喷成掉落物 ——
 * 玩家只拆了一层，上面几层的库存也被"倒"了出来。
 * </p>
 *
 * <h2>本补丁怎么修</h2>
 *
 * <ol>
 * <li><b>拆之前先"分家"</b>（{@code onMasterBreak} HEAD）：若本单元是链底、
 * 且链的总量超过单层容量，就把 {@code count - 4096} 这部分搬进
 * <b>紧邻的上方单元自己的 inventory</b>（用反射取私有字段，不经过
 * {@code getCapability} —— 因为此时 IR 的 capability 仍指向即将被删掉的旧链底）；</li>
 * <li><b>只掉本层</b>：{@link Redirect} 把 {@code onMasterBreak} 里
 * {@code MultiStackHandler#getCount()} 的读数压到 {@code min(count, 4096)}，
 * 于是 {@code spawnItems(...)} 只喷出这一层的容量；</li>
 * <li><b>拆完之后修链</b>（TAIL）：把上方单元正式设为新的链底
 * （{@code setBottom(true)}、链上每个单元的 {@code bottomTE} 都指向它、按剩余层数
 * {@code setSize(层数)} 重置容量并同步）。不改这一步的话，IR 会把链底留在<b>即将消失的旧方块实体</b>上，
 * 下一次拆上层时 {@code isBottom()} 仍为 false，迁移过去的物品就没机会掉落；</li>
 * <li><b>绝不吞物品</b>：凡是没能迁移走的剩余（上方没有合法单元、容量不足、结构异常），
 * 在尾部统一按 IR 原本的观感掉到世界上。补丁关掉时（{@code enableIndustrialRenewalStorageFix}
 * 为 false）两个注入点都直接返回，行为与未打补丁完全一致。</li>
 * </ol>
 *
 * <p>
 * ⚠ 目标类/方法/字段名都是 IR 自己的（未混淆，已用 javap 核实：
 * {@code TEStorage#onMasterBreak()}、{@code TEStorage#inventory}、
 * {@code TEMultiTankBase#bottomTE} 等），所以 {@code remap = false}；
 * 方法体里对 Minecraft / Forge 的调用仍由 RFG 的 reobf 正常映射（已反编译成品 jar 验证）。
 * </p>
 */
@Mixin(value = TEStorage.class, remap = false)
public abstract class TEStorageMixin {

    /** 单个 3×3×2 单元的容量（{@code TEStorage#capacity}，IR 里是 private 常量）。 */
    private static final int SUSY_UNIT_CAPACITY = 4096;

    /** 每个单元在垂直方向上占 3 格。 */
    private static final int SUSY_UNIT_HEIGHT = 3;

    /** 防御性上限：链层数不可能超过这个值，避免异常数据把循环拖死。 */
    private static final int SUSY_MAX_LAYERS = 256;

    /** {@code TEStorage#inventory} 的反射句柄（IR 字段名未混淆，可直接按名查找）。 */
    @Unique
    private static Field susyplusplus$inventoryField;

    /** 本次 {@code onMasterBreak} 里是否成功把物品搬到了上方单元。 */
    @Unique
    private boolean susyplusplus$migrated;

    /** 本次搬运的目标（新的链底候选）。 */
    @Unique
    private TEStorage susyplusplus$migrationTarget;

    /**
     * 拆之前"分家"：把超出单层容量的部分搬进上方单元自己的 inventory。
     *
     * <p>
     * 为什么必须在 {@code HEAD} 做：{@code onMasterBreak()} 内部先调
     * {@code super.onMasterBreak()}，而在那个时刻<b>本单元 3×3×2 的方块还没被清除</b>
     * （{@code breakMultiBlocks} 先调 {@code onMasterBreak}、再清方块），
     * {@code passValueDown} 会把下方仍存在的自己继续当成链底；
     * 等到 {@code TAIL} 再想搬，capability 已经指向这个"准幽灵"TE 了。
     * </p>
     */
    @Inject(method = "onMasterBreak", at = @At("HEAD"))
    private void susyplusplus$splitTowerInventory(CallbackInfo ci) {
        this.susyplusplus$migrated = false;
        this.susyplusplus$migrationTarget = null;

        if (!SuConfig.enableIndustrialRenewalStorageFix) {
            return;
        }
        final TEStorage self = (TEStorage) (Object) this;
        final World world = self.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        final BlockPos pos = self.getPos();
        final int total = self.getCount();
        SusyPlusPlus.LOGGER.info("[SusyIR] HEAD @{}: isBottom={}, count={}", pos, self.isBottom(), total);

        // 只有"链底"单元才可能把整链物品倒出来；非链底单元自己那份 inventory 本来就是空的
        if (!self.isBottom()) {
            SusyPlusPlus.LOGGER.info("[SusyIR] HEAD @{}: not the bottom unit, skip", pos);
            return;
        }
        final int surplus = total - SUSY_UNIT_CAPACITY;
        if (surplus <= 0) {
            SusyPlusPlus.LOGGER.info("[SusyIR] HEAD @{}: count fits in one unit, nothing to split", pos);
            return;
        }

        final TEStorage above = susyplusplus$aboveMaster(world, pos);
        if (above == null) {
            SusyPlusPlus.LOGGER.warn("[SusyIR] HEAD @{}: no master TE at up(3) -> remaining items will all be dropped",
                    pos);
            return;
        }
        final MultiStackHandler src = susyplusplus$inventoryOf(self);
        final MultiStackHandler dst = susyplusplus$inventoryOf(above);
        if (src == null || dst == null || src == dst) {
            SusyPlusPlus.LOGGER.warn("[SusyIR] HEAD @{}: inventory lookup failed (src={}, dst={})", pos, src, dst);
            return;
        }

        // 上方单元的 slotLimit 此刻还是"整条链"的容量，足够放下 surplus；
        // 若因状态异常空间不足，只搬能搬的，剩下的交给尾部兜底掉出。
        final int room = Math.max(0, dst.getSlotLimit(0) - dst.getCount());
        final int toMove = Math.min(surplus, room);
        if (toMove <= 0) {
            SusyPlusPlus.LOGGER.warn("[SusyIR] HEAD @{}: upper unit has no room ({}/{})", pos, dst.getCount(),
                    dst.getSlotLimit(0));
            return;
        }
        final ItemStack template = src.getStackInSlot(0);
        if (template.isEmpty()) {
            return;
        }
        final ItemStack candidate = template.copy();
        candidate.setCount(toMove);
        // 先插入、成功后再从旧库存扣，避免插入失败时物品凭空消失
        final ItemStack leftover = dst.insertItem(0, candidate, false);
        final int moved = toMove - leftover.getCount();
        SusyPlusPlus.LOGGER.info("[SusyIR] HEAD @{}: surplus={}, room={}, moved={}, leftInOld={}", pos, surplus, room,
                moved, self.getCount());
        if (moved <= 0) {
            return;
        }
        src.extractItem(0, moved, false);
        this.susyplusplus$migrated = true;
        this.susyplusplus$migrationTarget = above;
    }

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
     * 拆之后修链 + 兜底掉落。
     *
     * <p>
     * 修链的必要性：{@code super.onMasterBreak()} 的 {@code reachTop()/checkSize()} 在方块尚未清除时
     * 仍会把"自己"算进链里，结果链底又指回本单元（马上被删）。这里把上方单元明确设为链底，
     * 并把链上所有单元的 {@code bottomTE} 改为它、按剩余层数 {@code setSize(...)} 重置容量，
     * 这样 {@code getCapability} 与下一次拆除都能落到正确的地方。
     * </p>
     */
    @Inject(method = "onMasterBreak", at = @At("TAIL"))
    private void susyplusplus$relinkTowerAndDropRest(CallbackInfo ci) {
        final boolean migrated = this.susyplusplus$migrated;
        final TEStorage target = this.susyplusplus$migrationTarget;
        this.susyplusplus$migrated = false;
        this.susyplusplus$migrationTarget = null;

        if (!SuConfig.enableIndustrialRenewalStorageFix) {
            return;
        }
        final TEStorage self = (TEStorage) (Object) this;
        final World world = self.getWorld();
        if (world == null || world.isRemote) {
            return;
        }

        if (migrated && target != null && !target.isInvalid()) {
            susyplusplus$relinkChain(world, target);
        }

        final int remaining = self.getCount();
        SusyPlusPlus.LOGGER.info("[SusyIR] TAIL @{}: migrated={}, target={}, remaining={}", self.getPos(), migrated,
                target == null ? "null" : target.getPos(), remaining);
        // 兜底：无论迁移是否成功，只要旧库存里还有东西（容量不足 / 上方缺单元 / 结构异常），
        // 就按 IR 原本的方式掉到世界上 —— 宁可多掉，也不让物品凭空消失。
        if (remaining > 0) {
            susyplusplus$dropAll(self, world, self.getPos());
        }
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
        // 容量 = 4096 × 剩余层数；已迁移过来的物品不会超过这个值（surplus 的上限就是它）
        newBottom.setSize(layers);
        newBottom.sync();
    }

    /** 取 {@code pos.up(3)} 处、确实为 master 的同一链单元。 */
    private static TEStorage susyplusplus$aboveMaster(World world, BlockPos pos) {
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
     * 反射拿 {@code TEStorage#inventory}。
     *
     * <p>
     * 不用 {@code getCapability}：IR 的 {@code getCapability} 返回的是
     * <b>链底单元的</b> inventory（{@code getMaster().getBottomTE().inventory}），
     * 而在拆底部的那一刻，它指向的正是要被删除的旧单元 —— 拿它当目标会把物品写进"准幽灵"TE。
     * IR 自己的字段名没有混淆（javap 确认），所以按名反射是可靠的；找不到时整条补丁自动降级为原版行为。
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
