package com.susy.plusplus.mixin.holoinventory;

import java.lang.reflect.Field;

import com.susy.plusplus.SusyPlusPlus;
import com.susy.plusplus.config.SuConfig;
import com.susy.plusplus.machine.MachineNameHelper;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockJukebox;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.ILockableContainer;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 HoloInventory 对准方块时显示<b>物品形式显示的名称</b>，GT 机器优先显示有效的自定义名称。
 *
 * <h3>为什么原本显示不出来 / 显示错</h3>
 *
 * <p>
 * HoloInventory（{@code net.dries007.holoInventory}，modid {@code holoinventory}）的
 * {@code TileRequest$Handler#onMessage} 流程是：
 * </p>
 *
 * <ol>
 * <li>{@code DimensionManager.getWorld(message.dim)} → {@code world.getTileEntity(pos)}；</li>
 * <li>箱子 / 末影箱 / 唱片机 / {@code IInventory} 各有专门分支；</li>
 * <li>否则取 {@code ITEM_HANDLER} 能力得到 {@code IItemHandler}；</li>
 * <li><b>{@code if (te instanceof INamedItemHandler) name = getItemHandlerName()}</b>，
 * 否则名字是 {@code te.getBlockType().getUnlocalizedName()}（GT 机器方块为 {@code tile.unnamed}）；</li>
 * <li>用 {@code new PlainInventory(pos, name, iih)} 回包。</li>
 * </ol>
 *
 * <p>
 * GT 2.8.x 早于 {@code INamedItemHandler} API，所以全息板对准 GT 机器时名字是 {@code tile.unnamed}。
 * </p>
 *
 * <h3>本补丁怎么做</h3>
 *
 * <p>
 * 在服务端处理器最前面拦下，<b>只接管原本会走 {@code IItemHandler} 且用方块未本地化名兜底的那条路径</b>：
 * </p>
 *
 * <ul>
 * <li>其余分支（末影箱、唱片机、箱子、{@code IInventory}、{@code INamedItemHandler}、被 ban 的类、
 * 无物品槽的方块）一律放行，完全保持 HoloInventory 原样，避免影响其他容器或机器；</li>
 * <li>名称默认取<b>物品形式显示的名称</b>：GT 机器用 {@code mte.getStackForm().getDisplayName()}，
 * 其它方块用 {@code new ItemStack(block, 1, block.damageDropped(state)).getDisplayName()}；</li>
 * <li>若目标是 GT 机器且 {@code CustomName} 含<b>有效可见字符</b>（不是空串、纯空白或纯 {@code §} 格式码），
 * 则优先显示自定义名称；否则回退到上面的物品名称。</li>
 * </ul>
 *
 * <p>
 * 为了不把 HoloInventory 写进编译期依赖，回包类型与 {@code INamedItemHandler} / {@code Helper.banned}
 * 都用反射判断；补丁失败只打一条 WARN 并走回原逻辑。
 * </p>
 */
@Pseudo
@Mixin(targets = "net.dries007.holoInventory.network.request.TileRequest$Handler", remap = false)
public class HoloInventoryTileRequestMixin {

    /** HoloInventory 用来回包的类型（反射使用，避免编译期依赖）。 */
    private static final String PLAIN_INVENTORY =
            "net.dries007.holoInventory.network.response.PlainInventory";

    /** HoloInventory 的命名库存接口（反射使用，避免编译期依赖）。 */
    private static final String NAMED_HANDLER =
            "net.dries007.holoInventory.api.INamedItemHandler";

    /**
     * 必须用<b>完整描述符</b>指向那个"桥接方法"。
     *
     * <p>
     * ⚠ 实测踩坑：只写 {@code method = "onMessage"} 时，Mixin 会绑到
     * {@code onMessage(TileRequest, MessageContext)} 这个具体重载上，并要求注入器第一个参数
     * <b>精确等于</b> {@code TileRequest}（不允许写父类型 {@code IMessage}），
     * 于是直接抛：
     * </p>
     *
     * <pre>
     * InvalidInjectionException: Invalid descriptor ...
     * Expected (...TileRequest;...MessageContext;...CallbackInfoReturnable;)V
     * but found (...IMessage;...MessageContext;...CallbackInfoReturnable;)V
     * </pre>
     *
     * <p>
     * 而 {@code TileRequest} 不在本模组的编译类路径上（我们不依赖 HoloInventory）。
     * 桥接方法 {@code onMessage(IMessage, MessageContext)} 的参数类型是 Forge 的
     * {@code IMessage}/{@code MessageContext}，都可编译期引用，因此显式写出描述符即可。
     * </p>
     */
    @Inject(
            method = "onMessage(Lnet/minecraftforge/fml/common/network/simpleimpl/IMessage;"
                    + "Lnet/minecraftforge/fml/common/network/simpleimpl/MessageContext;)"
                    + "Lnet/minecraftforge/fml/common/network/simpleimpl/IMessage;",
            at = @At("HEAD"), cancellable = true)
    private void susyplusplus$nameGtMachines(IMessage message, MessageContext ctx,
                                             CallbackInfoReturnable<IMessage> cir) {
        if (!SuConfig.enableThirdPartyPatches) {
            return;
        }
        try {
            EntityPlayerMP player = ctx.getServerHandler().player;
            if (player == null) {
                return;
            }
            BlockPos pos = posOf(message);
            if (pos == null) {
                return;
            }

            // 与原版 HoloInventory 一致：按请求携带的维度取世界，而不是玩家当前所在维度
            int dim = dimOf(message);
            World world = dim >= 0 ? DimensionManager.getWorld(dim) : null;
            if (world == null) {
                return;
            }
            TileEntity tileEntity = world.getTileEntity(pos);
            if (tileEntity == null) {
                return;
            }
            // 锁着的容器、被 HoloInventory 拉黑的方块，一律交回原逻辑
            if (tileEntity instanceof ILockableContainer &&
                    !player.canOpen(((ILockableContainer) tileEntity).getLockCode())) {
                return;
            }
            if (isBanned(tileEntity)) {
                return;
            }
            // 原逻辑的专用分支：箱子 / 末影箱 / 唱片机 / IInventory / INamedItemHandler
            // 都不接管，保持其他容器和机器的正常显示
            if (tileEntity instanceof TileEntityEnderChest ||
                    tileEntity instanceof BlockJukebox.TileEntityJukebox ||
                    tileEntity instanceof TileEntityChest ||
                    tileEntity instanceof IInventory ||
                    isNamedItemHandler(tileEntity)) {
                return;
            }
            if (!tileEntity.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
                return;
            }
            IItemHandler handler = tileEntity.getCapability(
                    CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            if (handler == null || handler.getSlots() <= 0) {
                // 没有物品库存的机器本来就不会有全息信息，保持原行为
                return;
            }

            MetaTileEntity mte = tileEntity instanceof IGregTechTileEntity
                    ? ((IGregTechTileEntity) tileEntity).getMetaTileEntity() : null;
            String name = itemDisplayName(world, pos, mte);
            if (mte != null) {
                String customName = MachineNameHelper.getName(world, pos);
                if (hasVisibleCharacters(customName)) {
                    name = customName;
                }
            }

            Object response = buildResponse(pos, name, handler);
            if (response instanceof IMessage) {
                cir.setReturnValue((IMessage) response);
            }
        } catch (Throwable t) {
            SusyPlusPlus.LOGGER.warn("[SusyPlusPlus] HoloInventory machine-name patch skipped: {}", t.toString());
        }
    }

    /**
     * 取方块的<b>物品形式显示名称</b>。
     *
     * <p>
     * GT 机器用 {@code mte.getStackForm().getDisplayName()}（{@code MachineItemBlock}
     * 会按物品元数据还原 MTE 并翻译 {@code getMetaFullName()}）；
     * 其它方块用 {@code new ItemStack(block, 1, block.damageDropped(state)).getDisplayName()}。
     * 两者都用服务端的 {@code net.minecraft.util.text.translation.I18n}，不会触碰客户端类。
     * </p>
     */
    private static String itemDisplayName(World world, BlockPos pos, MetaTileEntity mte) {
        if (mte != null) {
            try {
                return mte.getStackForm().getDisplayName();
            } catch (Throwable ignored) {
                // 回退到直接翻译 MTE 全名
                return I18n.translateToLocal(mte.getMetaFullName());
            }
        }
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        Item item = Item.getItemFromBlock(block);
        if (item != null) {
            try {
                return new ItemStack(item, 1, block.damageDropped(state)).getDisplayName();
            } catch (Throwable ignored) {
                // 回退到方块翻译键
            }
        }
        String key = block.getTranslationKey() + ".name";
        String translated = I18n.translateToLocal(key);
        return translated.equals(key) ? "" : translated;
    }

    /**
     * 自定义名称是否含可见有效字符。
     *
     * <p>
     * 空串、纯空白、纯控制字符，或仅由 {@code §} 颜色/格式码组成的名字都视为无效，
     * 回退到物品名称。中间含空格的正常名字（如 {@code "My Machine"}）仍视为有效。
     * </p>
     */
    private static boolean hasVisibleCharacters(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        boolean skipFormatCode = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (skipFormatCode) {
                skipFormatCode = false;
                continue;
            }
            if (c == '§') {
                skipFormatCode = true;
                continue;
            }
            if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                continue;
            }
            return true;
        }
        return false;
    }

    /**
     * 读取 {@code TileRequest#pos} 字段。
     *
     * <p>
     * ⚠ 实测踩坑（这就是"对准机器仍然是 {@code tile.unnamed}"的真正原因）：
     * {@code TileRequest} 只有 {@code private BlockPos pos} 这一个字段，
     * <b>根本没有 getter</b> —— javap 的结果里只有构造函数、{@code fromBytes}/{@code toBytes}
     * 和编译器生成的 {@code access$000}。
     * </p>
     *
     * <p>
     * 字段名 {@code pos} 属于 HoloInventory 自己的类，不参与 Forge 的混淆映射（运行时仍是 {@code pos}），
     * 因此直接读字段即可。沿父类链查找，兼容将来挪到父类的重构。
     * </p>
     */
    private static BlockPos posOf(Object message) {
        Object value = fieldOf(message, "pos");
        return value instanceof BlockPos ? (BlockPos) value : null;
    }

    /** 读取 {@code RequestMessage#dim} 字段（原版用它定位世界）。 */
    private static int dimOf(Object message) {
        Object value = fieldOf(message, "dim");
        return value instanceof Integer ? (Integer) value : -1;
    }

    private static Object fieldOf(Object message, String name) {
        try {
            Class<?> type = message.getClass();
            while (type != null) {
                try {
                    Field field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    return field.get(message);
                } catch (NoSuchFieldException notHere) {
                    type = type.getSuperclass();
                }
            }
        } catch (Throwable t) {
            SusyPlusPlus.LOGGER.warn("[SusyPlusPlus] HoloInventory machine-name patch skipped: {}", t.toString());
        }
        return null;
    }

    /** 目标类是否被 HoloInventory 拉黑（{@code Helper.banned}）。 */
    private static boolean isBanned(TileEntity tileEntity) {
        try {
            Class<?> helper = Class.forName("net.dries007.holoInventory.Helper");
            Field field = helper.getField("banned");
            Object banned = field.get(null);
            if (banned instanceof java.util.Collection) {
                return ((java.util.Collection<?>) banned).contains(tileEntity.getClass().getCanonicalName());
            }
        } catch (Throwable ignored) {
            // 反射失败时保守放行，走原逻辑
        }
        return false;
    }

    /** 目标方块实体是否实现了 {@code INamedItemHandler}（交给原逻辑使用其自定义名字）。 */
    private static boolean isNamedItemHandler(TileEntity tileEntity) {
        try {
            Class<?> named = Class.forName(NAMED_HANDLER);
            return named.isAssignableFrom(tileEntity.getClass());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 反射构造 {@code new PlainInventory(pos, name, handler)}。 */
    private static Object buildResponse(BlockPos pos, String name, IItemHandler handler) {
        try {
            Class<?> type = Class.forName(PLAIN_INVENTORY);
            return type.getConstructor(BlockPos.class, String.class, IItemHandler.class)
                    .newInstance(pos, name, handler);
        } catch (Throwable t) {
            SusyPlusPlus.LOGGER.warn("[SusyPlusPlus] Cannot build HoloInventory response: {}", t.toString());
            return null;
        }
    }
}
