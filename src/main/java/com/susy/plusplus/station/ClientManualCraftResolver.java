package com.susy.plusplus.station;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.common.items.MetaItems;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IRecipeRegistry;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import mezz.jei.ingredients.Ingredients;

import net.minecraft.item.ItemStack;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 客户端：按 <b>JEI 原版工作台（crafting）配方</b>计算某锭材料可手工制作的同材料部件列表。
 *
 * <h3>为什么只取工作台配方</h3>
 * <p>
 * 手动制作不使用任何机器、也不消耗工具，等价于工作台手工合成。GTCEu 的工作台部件配方
 * 是<b>有损</b>的（例如 2 锭 → 1 板，而弯板机 / 压缩机只耗 1 锭；1 锭 → 1 杆，而挤压机
 * 1 锭 → 2 杆）。因此这里只扫描 JEI 的 {@code minecraft.crafting} 类别，并按工作台
 * 配方逐级折算锭消耗；机器配方（extruder / bender / wiremill 等）不参与。
 * </p>
 *
 * <h3>多级折算（支持导线 / 管道）</h3>
 * <p>
 * 工作台配方之间可以级联：锭 → 板 → 导线 / 管道、锭 → 杆 → 螺栓 → 螺丝、板 + 杆 → 齿轮…
 * 这里把每条工作台配方抽象为「输入（锭或同材料部件）→ 输出（同材料部件）」的边，
 * 用不动点迭代求每个前缀部件的「每单位所需锭数」有理数（取最小值），
 * 从而得到最终按钮的 {@code need : yield} 最简整数比。
 * </p>
 *
 * <h3>状态处理</h3>
 * <ul>
 * <li><b>无法整除</b>：有理数自动约分为最小整数比（如 1 杆 → 2 螺栓 记为 1:2）；</li>
 * <li><b>锭:部件 &lt; 1</b>：保持约分后的部件数量（部件数量优先）；</li>
 * <li><b>材料不足 / 配方未知</b>：由 {@link ManualCraftGridWidget} 与
 * {@link MetaTileEntityEnhancedCraftingStation#getAvailableIngotCount} 处理。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class ClientManualCraftResolver {

    private static final Map<String, List<ManualCraftRecipe>> CACHE = new HashMap<>();
    private static final int MAX_ROUNDS = 64;
    private static final long MAX_UNITS = 4096L;

    private ClientManualCraftResolver() {
    }

    /** 解析某锭材料的可制作部件（按惰性缓存）。 */
    public static List<ManualCraftRecipe> resolve(ItemStack ingotStack) {
        if (ingotStack == null || ingotStack.isEmpty()) {
            return Collections.emptyList();
        }
        UnificationEntry ingotEntry = OreDictUnifier.getUnificationEntry(ingotStack);
        if (ingotEntry == null || ingotEntry.orePrefix != OrePrefix.ingot) {
            return Collections.emptyList();
        }
        String key = String.valueOf(ingotStack.getItem().getRegistryName())
                + "#" + ingotStack.getMetadata();
        List<ManualCraftRecipe> cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        List<ManualCraftRecipe> list;
        try {
            list = query(ingotStack, ingotEntry);
        } catch (Throwable t) {
            list = Collections.emptyList();
        }
        CACHE.put(key, list);
        return list;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static List<ManualCraftRecipe> query(ItemStack ingotStack, UnificationEntry ingotEntry) {
        IJeiRuntime runtime = StationJeiPlugin.getRuntime();
        if (runtime == null) {
            return Collections.emptyList();
        }
        IRecipeRegistry registry = runtime.getRecipeRegistry();
        if (registry == null) {
            return Collections.emptyList();
        }
        IRecipeCategory category = registry.getRecipeCategory(VanillaRecipeCategoryUid.CRAFTING);
        if (category == null) {
            return Collections.emptyList();
        }
        Material material = ingotEntry.material;
        ItemStack ingotSample = new ItemStack(ingotStack.getItem(), 1, ingotStack.getMetadata());
        List<WorkRecipe> workRecipes = new ArrayList<>();
        Set<String> recipeKeys = new HashSet<>();
        Map<OrePrefix, ItemStack> samples = new HashMap<>();
        samples.put(OrePrefix.ingot, ingotSample);
        Set<OrePrefix> expanded = new HashSet<>();
        expanded.add(OrePrefix.ingot);
        ArrayDeque<ItemStack> queue = new ArrayDeque<>();
        queue.add(ingotSample);
        // 广度优先：以当前已能制作的物品为焦点，只查询它参与的工作台配方，
        // 再把新发现的部件物品加入队列继续展开（锭→板→导线/管道、锭→杆→螺栓→螺丝…）。
        while (!queue.isEmpty()) {
            ItemStack current = queue.poll();
            IFocus<ItemStack> focus;
            try {
                focus = registry.createFocus(IFocus.Mode.INPUT, current);
            } catch (Throwable t) {
                continue;
            }
            List<IRecipeWrapper> wrappers;
            try {
                wrappers = registry.getRecipeWrappers(category, focus);
            } catch (Throwable t) {
                continue;
            }
            if (wrappers == null) {
                continue;
            }
            for (IRecipeWrapper wrapper : wrappers) {
                try {
                    WorkRecipe wr = parseRecipe(wrapper, material, samples);
                    if (wr == null) {
                        continue;
                    }
                    if (!recipeKeys.add(recipeKey(wr))) {
                        continue;
                    }
                    workRecipes.add(wr);
                    OrePrefix outPrefix = wr.outputPrefix;
                    if (expanded.add(outPrefix)) {
                        ItemStack outSample = samples.get(outPrefix);
                        if (outSample != null && !outSample.isEmpty()) {
                            queue.add(outSample);
                        }
                    }
                } catch (Throwable ignored) {
                    // 单条配方解析失败不影响其余
                }
            }
        }
        if (workRecipes.isEmpty()) {
            return Collections.emptyList();
        }

        // 成本传播：cost[prefix] = 每 1 个部件需要的锭数（有理数）
        Map<OrePrefix, Fraction> cost = new HashMap<>();
        cost.put(OrePrefix.ingot, Fraction.of(1, 1));
        for (int round = 0; round < MAX_ROUNDS; round++) {
            boolean changed = false;
            for (WorkRecipe wr : workRecipes) {
                Fraction total = null;
                boolean usable = true;
                for (Map.Entry<OrePrefix, Integer> entry : wr.inputs.entrySet()) {
                    Fraction c = cost.get(entry.getKey());
                    if (c == null) {
                        usable = false;
                        break;
                    }
                    Fraction part = c.multiply(entry.getValue());
                    total = total == null ? part : total.add(part);
                }
                if (!usable || total == null) {
                    continue;
                }
                Fraction perUnit = total.divide(wr.outputCount);
                Fraction current = cost.get(wr.outputPrefix);
                if (current == null || perUnit.compareTo(current) < 0) {
                    cost.put(wr.outputPrefix, perUnit);
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }

        List<ManualCraftRecipe> list = new ArrayList<>();
        for (Map.Entry<OrePrefix, Fraction> entry : cost.entrySet()) {
            OrePrefix prefix = entry.getKey();
            if (prefix == OrePrefix.ingot || !ManualCraftRecipe.isPartPrefix(prefix)) {
                continue;
            }
            ItemStack sample = samples.get(prefix);
            if (sample == null || sample.isEmpty()) {
                continue;
            }
            Fraction f = entry.getValue().simplify();
            if (f.num <= 0 || f.den <= 0 || f.num > MAX_UNITS || f.den > MAX_UNITS) {
                continue;
            }
            ItemStack outSample = new ItemStack(sample.getItem(), 1, sample.getMetadata());
            list.add(new ManualCraftRecipe(ingotSample, outSample, (int) f.num, (int) f.den));
        }
        list.sort(new Comparator<ManualCraftRecipe>() {
            @Override
            public int compare(ManualCraftRecipe a, ManualCraftRecipe b) {
                int oa = orderOf(a.getOutput());
                int ob = orderOf(b.getOutput());
                if (oa != ob) {
                    return Integer.compare(oa, ob);
                }
                return String.valueOf(a.getOutput().getDisplayName())
                        .compareTo(String.valueOf(b.getOutput().getDisplayName()));
            }

            private int orderOf(ItemStack stack) {
                UnificationEntry entry = OreDictUnifier.getUnificationEntry(stack);
                return entry == null ? 100 : ManualCraftRecipe.partOrder(entry.orePrefix);
            }
        });
        return list;
    }

    private static String recipeKey(WorkRecipe wr) {
        List<String> keys = new ArrayList<>();
        for (Map.Entry<OrePrefix, Integer> e : wr.inputs.entrySet()) {
            keys.add(e.getKey().name() + "x" + e.getValue());
        }
        Collections.sort(keys);
        return keys.toString() + "->" + wr.outputPrefix.name() + "x" + wr.outputCount;
    }

    /**
     * 解析一条工作台配方：输入只能是该锭或同材料的部件（工具 / 模具跳过），
     * 输出必须全部是同材料的部件；否则返回 {@code null}。
     */
    private static WorkRecipe parseRecipe(IRecipeWrapper wrapper, Material material,
            Map<OrePrefix, ItemStack> samples) {
        IIngredients ingredients = new Ingredients();
        wrapper.getIngredients(ingredients);
        List<List<ItemStack>> inputs = ingredients.getInputs(VanillaTypes.ITEM);
        List<List<ItemStack>> outputs = ingredients.getOutputs(VanillaTypes.ITEM);
        if (inputs == null || inputs.isEmpty() || outputs == null || outputs.isEmpty()) {
            return null;
        }

        Map<OrePrefix, Integer> in = new HashMap<>();
        for (List<ItemStack> options : inputs) {
            if (options == null || options.isEmpty()) {
                continue;
            }
            List<ItemStack> nonEmpty = new ArrayList<>();
            for (ItemStack s : options) {
                if (s != null && !s.isEmpty()) {
                    nonEmpty.add(s);
                }
            }
            if (nonEmpty.isEmpty()) {
                continue;
            }

            // 工具 / 模具槽：全部候选都是催化剂则整槽忽略（不消耗）
            boolean allCatalyst = true;
            for (ItemStack s : nonEmpty) {
                if (!isCatalyst(s)) {
                    allCatalyst = false;
                    break;
                }
            }
            if (allCatalyst) {
                continue;
            }

            OrePrefix resolved = null;
            int count = 0;
            for (ItemStack s : nonEmpty) {
                if (isCatalyst(s)) {
                    continue;
                }
                UnificationEntry entry = OreDictUnifier.getUnificationEntry(s);
                if (entry == null) {
                    // 其它模组 / 无统一映射的等价候选：忽略
                    continue;
                }
                if (entry.material != material) {
                    return null;
                }
                if (entry.orePrefix != OrePrefix.ingot
                        && !ManualCraftRecipe.isPartPrefix(entry.orePrefix)) {
                    return null;
                }
                if (resolved == null) {
                    resolved = entry.orePrefix;
                    count = Math.max(1, s.getCount());
                } else if (resolved != entry.orePrefix) {
                    return null;
                } else {
                    count = Math.max(count, Math.max(1, s.getCount()));
                }
            }
            if (resolved == null) {
                return null;
            }
            Integer prev = in.get(resolved);
            in.put(resolved, (prev == null ? 0 : prev) + count);
        }
        if (in.isEmpty()) {
            return null;
        }

        OrePrefix outPrefix = null;
        int outCount = 0;
        ItemStack outSample = ItemStack.EMPTY;
        for (List<ItemStack> options : outputs) {
            if (options == null) {
                continue;
            }
            for (ItemStack s : options) {
                if (s == null || s.isEmpty()) {
                    continue;
                }
                UnificationEntry entry = OreDictUnifier.getUnificationEntry(s);
                if (entry == null || entry.material != material
                        || !ManualCraftRecipe.isPartPrefix(entry.orePrefix)) {
                    return null;
                }
                if (outPrefix != null && outPrefix != entry.orePrefix) {
                    return null;
                }
                outPrefix = entry.orePrefix;
                outCount = Math.max(1, s.getCount());
                if (outSample.isEmpty()) {
                    outSample = s.copy();
                }
            }
        }
        if (outPrefix == null || outSample.isEmpty()) {
            return null;
        }
        if (!samples.containsKey(outPrefix)) {
            samples.put(outPrefix, new ItemStack(outSample.getItem(), 1, outSample.getMetadata()));
        }
        return new WorkRecipe(in, outPrefix, outCount);
    }

    /** 不消耗的催化剂（工具 / 模具 / 形状）：不计入锭消耗，也不会被扣掉。 */
    private static boolean isCatalyst(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        try {
            if (!stack.getItem().getToolClasses(stack).isEmpty()) {
                return true;
            }
        } catch (Throwable ignored) {
            // 某些模组工具类可能抛异常，忽略即可
        }
        try {
            if (isShape(MetaItems.SHAPE_MOLDS, stack) || isShape(MetaItems.SHAPE_EXTRUDERS, stack)) {
                return true;
            }
        } catch (Throwable ignored) {
            // GT 形状数组不可用时忽略
        }
        try {
            Set<String> names = OreDictUnifier.getOreDictionaryNames(stack);
            for (String name : names) {
                if (name == null) {
                    continue;
                }
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.startsWith("craftingtool") || lower.startsWith("tool")
                        || lower.contains("shape") || lower.contains("mold")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return false;
    }

    /** 是否是 GT 模具 / 挤压形状（不消耗的配方催化剂）。 */
    @SuppressWarnings("rawtypes")
    private static boolean isShape(gregtech.api.items.metaitem.MetaItem.MetaValueItem[] shapes,
            ItemStack stack) {
        if (shapes == null) {
            return false;
        }
        for (gregtech.api.items.metaitem.MetaItem.MetaValueItem shape : shapes) {
            if (shape == null) {
                continue;
            }
            ItemStack form = shape.getStackForm();
            if (!form.isEmpty() && ItemStack.areItemsEqual(form, stack)) {
                return true;
            }
        }
        return false;
    }

    /** 一条工作台配方：同材料输入集合（前缀 → 数量）→ 单个输出部件前缀与数量。 */
    private static final class WorkRecipe {
        private final Map<OrePrefix, Integer> inputs;
        private final OrePrefix outputPrefix;
        private final int outputCount;

        private WorkRecipe(Map<OrePrefix, Integer> inputs, OrePrefix outputPrefix, int outputCount) {
            this.inputs = inputs;
            this.outputPrefix = outputPrefix;
            this.outputCount = outputCount;
        }
    }

    /** 非负有理数，表示「每 1 个部件需要的锭数」。 */
    private static final class Fraction {
        private final long num;
        private final long den;

        private Fraction(long num, long den) {
            this.num = num;
            this.den = den;
        }

        static Fraction of(long num, long den) {
            return new Fraction(num, den).simplify();
        }

        Fraction simplify() {
            if (den == 0) {
                return new Fraction(1, 1);
            }
            long n = num;
            long d = den;
            if (d < 0) {
                n = -n;
                d = -d;
            }
            long g = gcdLong(n < 0 ? -n : n, d);
            return new Fraction(n / g, d / g);
        }

        Fraction add(Fraction other) {
            long n = num * other.den + other.num * den;
            long d = den * other.den;
            return new Fraction(n, d).simplify();
        }

        Fraction multiply(long factor) {
            return new Fraction(num * factor, den).simplify();
        }

        Fraction divide(long divisor) {
            if (divisor <= 0) {
                return new Fraction(1, 1);
            }
            return new Fraction(num, den * divisor).simplify();
        }

        int compareTo(Fraction other) {
            long left = num * other.den;
            long right = other.num * den;
            return Long.compare(left, right);
        }

        private static long gcdLong(long a, long b) {
            while (b != 0) {
                long t = a % b;
                a = b;
                b = t;
            }
            return a == 0 ? 1L : a;
        }
    }
}
