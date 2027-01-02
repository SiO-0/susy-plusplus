package com.susy.plusplus.station;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.UnificationEntry;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

import java.io.IOException;

/**
 * 一条「手动制作」配方：由某个锭材料消耗 {@link #needIngots} 个锭，
 * 产出 {@link #yield} 个同材料的部件。
 *
 * <p>
 * 换算基准（来自 JEI 配方的原始输入/产出数量 {@code I : O}）：
 * </p>
 * <ul>
 * <li>先按最大公约数约分为最简整数比 {@code needIngots : yield}；</li>
 * <li>当「锭 : 结果部件数」小于 1（即 {@code needIngots < yield}，一件配方产出多于消耗）
 * 时，以<b>部件数量</b>为优先：保留约分后的 {@code yield}，一次操作消耗
 * {@code needIngots} 个锭、获得 {@code yield} 个部件；</li>
 * <li>当比例 ≥ 1 时直接使用最简整数比，因此无法整除的配方（如 3 锭 → 2 部件）
 * 自动归一到最小整数倍（仍是 3 锭 → 2 部件，不会出现半个锭）。</li>
 * </ul>
 */
public final class ManualCraftRecipe {

    private final ItemStack ingot;
    private final ItemStack output;
    private final int needIngots;
    private final int yield;

    public ManualCraftRecipe(ItemStack ingot, ItemStack output, int needIngots, int yield) {
        this.ingot = ingot == null ? ItemStack.EMPTY : ingot.copy();
        this.output = output == null ? ItemStack.EMPTY : output.copy();
        this.needIngots = needIngots;
        this.yield = yield;
    }

    public ItemStack getIngot() {
        return ingot;
    }

    public ItemStack getOutput() {
        return output;
    }

    public int getNeedIngots() {
        return needIngots;
    }

    public int getYield() {
        return yield;
    }

    public void writeToBuf(PacketBuffer buf) {
        buf.writeItemStack(ingot);
        buf.writeItemStack(output);
        buf.writeVarInt(needIngots);
        buf.writeVarInt(yield);
    }

    public static ManualCraftRecipe readFromBuf(PacketBuffer buf) {
        ItemStack ingot;
        ItemStack output;
        try {
            ingot = buf.readItemStack();
            output = buf.readItemStack();
        } catch (IOException e) {
            return null;
        }
        int need = buf.readVarInt();
        int amount = buf.readVarInt();
        ManualCraftRecipe recipe = new ManualCraftRecipe(ingot, output, need, amount);
        return isValid(recipe) ? recipe : null;
    }

    /** 「同材料部件」前缀白名单（均为 GT 2.8.7 / 2.8.10 共有的 OrePrefix 字段）。 */
    public static boolean isPartPrefix(OrePrefix prefix) {
        return prefix == OrePrefix.plate
                || prefix == OrePrefix.plateDense
                || prefix == OrePrefix.plateDouble
                || prefix == OrePrefix.round
                || prefix == OrePrefix.foil
                || prefix == OrePrefix.stick
                || prefix == OrePrefix.stickLong
                || prefix == OrePrefix.bolt
                || prefix == OrePrefix.screw
                || prefix == OrePrefix.ring
                || prefix == OrePrefix.spring
                || prefix == OrePrefix.springSmall
                || prefix == OrePrefix.wireFine
                || prefix == OrePrefix.rotor
                || prefix == OrePrefix.gear
                || prefix == OrePrefix.gearSmall
                || prefix == OrePrefix.frameGt
                || prefix == OrePrefix.lens
                || prefix == OrePrefix.turbineBlade
                || prefix == OrePrefix.toolHeadBuzzSaw
                || prefix == OrePrefix.toolHeadScrewdriver
                || prefix == OrePrefix.toolHeadDrill
                || prefix == OrePrefix.toolHeadChainsaw
                || prefix == OrePrefix.toolHeadWrench
                // 导线 / 线缆
                || prefix == OrePrefix.wireGtSingle
                || prefix == OrePrefix.wireGtDouble
                || prefix == OrePrefix.wireGtQuadruple
                || prefix == OrePrefix.wireGtOctal
                || prefix == OrePrefix.wireGtHex
                || prefix == OrePrefix.cableGtSingle
                || prefix == OrePrefix.cableGtDouble
                || prefix == OrePrefix.cableGtQuadruple
                || prefix == OrePrefix.cableGtOctal
                || prefix == OrePrefix.cableGtHex
                // 流体管道
                || prefix == OrePrefix.pipeTinyFluid
                || prefix == OrePrefix.pipeSmallFluid
                || prefix == OrePrefix.pipeNormalFluid
                || prefix == OrePrefix.pipeLargeFluid
                || prefix == OrePrefix.pipeHugeFluid
                || prefix == OrePrefix.pipeQuadrupleFluid
                || prefix == OrePrefix.pipeNonupleFluid
                // 物品管道
                || prefix == OrePrefix.pipeTinyItem
                || prefix == OrePrefix.pipeSmallItem
                || prefix == OrePrefix.pipeNormalItem
                || prefix == OrePrefix.pipeLargeItem
                || prefix == OrePrefix.pipeHugeItem
                // 限制性物品管道
                || prefix == OrePrefix.pipeSmallRestrictive
                || prefix == OrePrefix.pipeNormalRestrictive
                || prefix == OrePrefix.pipeLargeRestrictive
                || prefix == OrePrefix.pipeHugeRestrictive;
    }

    /** 取部件前缀的排序权重，仅用于 UI 排序。 */
    public static int partOrder(OrePrefix prefix) {
        if (prefix == OrePrefix.ingot) return 0;
        if (prefix == OrePrefix.plate) return 1;
        if (prefix == OrePrefix.plateDouble) return 2;
        if (prefix == OrePrefix.plateDense) return 3;
        if (prefix == OrePrefix.stick) return 4;
        if (prefix == OrePrefix.stickLong) return 5;
        if (prefix == OrePrefix.bolt) return 6;
        if (prefix == OrePrefix.screw) return 7;
        if (prefix == OrePrefix.ring) return 8;
        if (prefix == OrePrefix.spring) return 9;
        if (prefix == OrePrefix.springSmall) return 10;
        if (prefix == OrePrefix.gear) return 11;
        if (prefix == OrePrefix.gearSmall) return 12;
        if (prefix == OrePrefix.round) return 13;
        if (prefix == OrePrefix.foil) return 14;
        if (prefix == OrePrefix.wireFine) return 15;
        if (prefix == OrePrefix.rotor) return 16;
        if (prefix == OrePrefix.frameGt) return 17;
        if (prefix == OrePrefix.lens) return 18;
        if (prefix == OrePrefix.turbineBlade) return 19;
        // 导线 / 线缆
        if (prefix == OrePrefix.wireGtSingle) return 20;
        if (prefix == OrePrefix.wireGtDouble) return 21;
        if (prefix == OrePrefix.wireGtQuadruple) return 22;
        if (prefix == OrePrefix.wireGtOctal) return 23;
        if (prefix == OrePrefix.wireGtHex) return 24;
        if (prefix == OrePrefix.cableGtSingle) return 25;
        if (prefix == OrePrefix.cableGtDouble) return 26;
        if (prefix == OrePrefix.cableGtQuadruple) return 27;
        if (prefix == OrePrefix.cableGtOctal) return 28;
        if (prefix == OrePrefix.cableGtHex) return 29;
        // 管道
        if (prefix == OrePrefix.pipeTinyFluid) return 30;
        if (prefix == OrePrefix.pipeSmallFluid) return 31;
        if (prefix == OrePrefix.pipeNormalFluid) return 32;
        if (prefix == OrePrefix.pipeLargeFluid) return 33;
        if (prefix == OrePrefix.pipeHugeFluid) return 34;
        if (prefix == OrePrefix.pipeQuadrupleFluid) return 35;
        if (prefix == OrePrefix.pipeNonupleFluid) return 36;
        if (prefix == OrePrefix.pipeTinyItem) return 37;
        if (prefix == OrePrefix.pipeSmallItem) return 38;
        if (prefix == OrePrefix.pipeNormalItem) return 39;
        if (prefix == OrePrefix.pipeLargeItem) return 40;
        if (prefix == OrePrefix.pipeHugeItem) return 41;
        if (prefix == OrePrefix.pipeSmallRestrictive) return 42;
        if (prefix == OrePrefix.pipeNormalRestrictive) return 43;
        if (prefix == OrePrefix.pipeLargeRestrictive) return 44;
        if (prefix == OrePrefix.pipeHugeRestrictive) return 45;
        return 50;
    }

    /**
     * 校验配方数据是否合法（服务端执行前同样会调用，客户端数据不可全信）。
     */
    public static boolean isValid(ManualCraftRecipe recipe) {
        if (recipe == null || recipe.ingot.isEmpty() || recipe.output.isEmpty()) {
            return false;
        }
        if (recipe.needIngots <= 0 || recipe.needIngots > 64 * 9 * 8) {
            return false;
        }
        if (recipe.yield <= 0 || recipe.yield > 64 * 9 * 8) {
            return false;
        }
        UnificationEntry ingotEntry = OreDictUnifier.getUnificationEntry(recipe.ingot);
        if (ingotEntry == null || ingotEntry.orePrefix != OrePrefix.ingot) {
            return false;
        }
        UnificationEntry outEntry = OreDictUnifier.getUnificationEntry(recipe.output);
        if (outEntry != null) {
            return outEntry.material == ingotEntry.material && isPartPrefix(outEntry.orePrefix);
        }
        // 部分管道/线缆等物品可能没有 UnificationEntry，退化为按材料信息校验
        MaterialStack materialStack = OreDictUnifier.getMaterial(recipe.output);
        return materialStack != null && materialStack.material == ingotEntry.material;
    }

    /** 是否按「部件数量优先」计算（锭:结果部件数 < 1）。 */
    public boolean isPartCountFirst() {
        return yield > needIngots;
    }
}
