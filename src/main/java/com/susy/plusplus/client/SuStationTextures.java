package com.susy.plusplus.client;

import gregtech.client.renderer.texture.cube.SimpleOrientedCubeRenderer;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 增强版合成站的客户端方块纹理。
 *
 * <p>
 * 使用 GT 的 {@link SimpleOrientedCubeRenderer}（支持 {@code "modid:path"} 写法），
 * 贴图路径为 {@code assets/susyplusplus/textures/blocks/station/crafting_station/} 下的
 * {@code top / bottom / front / back / left / right}.png（全部 16×16）。
 * </p>
 *
 * <p>
 * <b>必须在客户端 preInit 调用 {@link #init()}</b>：构造器会把自己加入
 * {@code Textures.iconRegisters}，该列表只在贴图 stitch 时遍历一次；晚于 stitch
 * 才加载会导致 sprite 为 null，物品形态渲染时 NPE。
 * </p>
 */
@SideOnly(Side.CLIENT)
public final class SuStationTextures {

    public static final SimpleOrientedCubeRenderer CRAFTING_STATION =
            new SimpleOrientedCubeRenderer("susyplusplus:station/crafting_station");

    private SuStationTextures() {
    }

    /** 由客户端 preInit 调用：触发类初始化，在贴图 stitch 之前完成登记。 */
    public static void init() {
        CRAFTING_STATION.getClass();
    }
}
