package com.susy.plusplus.client.renderer;

import com.susy.plusplus.Tags;
import com.susy.plusplus.pipe.steam.SteamPipePressure;
import com.susy.plusplus.pipe.steam.SteamPipeSize;
import com.susy.plusplus.pipe.steam.SteamPipeType;

import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.unification.material.Material;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.pipe.PipeRenderer;
import gregtech.client.renderer.texture.Textures;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.vec.uv.IconTransformation;
import org.jetbrains.annotations.Nullable;

/**
 * 蒸汽管道的渲染器（CCL {@code ICCBlockRenderer} + {@code IItemRenderer}）。
 *
 * <h3>为什么不能复用 {@code FluidPipeRenderer}</h3>
 *
 * <p>
 * GT 的 {@code FluidPipeRenderer} 内部是
 * {@code EnumMap<FluidPipeType, TextureAtlasSprite>} 并用 {@code material} 取材质颜色/贴图；
 * 本模组的管道既不是 {@code FluidPipeType} 也没有 {@code Material}，
 * 直接复用会在 {@code buildRenderer} 里被类型检查拦掉（什么都不画）。
 * 因此这里写一个最小的渲染器。
 * </p>
 *
 * <h3>贴图（全部 16×16，本模组自带）</h3>
 *
 * <ul>
 * <li>每种压力（低压 / 高压）× 5 种粗细各一张端面贴图，外加每个压力一张侧面贴图：
 * {@code textures/blocks/pipe/steam_<low|high>_<tiny|small|normal|large|huge>.png}
 * 与 {@code steam_<low|high>_side.png}；</li>
 * <li>颜色直接烘焙进贴图：低压为铜/青铜橙色，高压为深色钢铁——不再像早期那样
 * 把 GT 的亮灰金属贴图整体乘以 {@code 0x1A1A1A}（会把所有高光一起乘没，只剩黑块）；</li>
 * <li>{@link #registerIcons(TextureMap)} 由 {@code PipeRenderer#preInit()} 自动登记到
 * CCL 的贴图注册表，资源重载时会重新调用；</li>
 * <li>万一贴图没能注册成功（返回 null），自动退回 GT 的管道贴图 + 压力颜色乘算，
 * 保证任何情况下都不会"什么都不画"；</li>
 * <li>贴图本身已带压力颜色，所以渲染上下文默认的 {@code color}
 * （未染色时为白色、喷漆后为油漆色）继续生效 —— 喷漆染色与 GT 管道一致。</li>
 * </ul>
 *
 * <h3>注册流程（与 GT 一致）</h3>
 *
 * <ol>
 * <li>客户端 preInit 调用 {@link #preInit()}：创建 CCL 渲染类型并注册自身，
 * 同时登记贴图回调；</li>
 * <li>物品模型用 {@link #getModelLocation()} 作为 {@code ModelResourceLocation}
 * （见 {@code SuClientEvents}）；</li>
 * <li>方块通过 {@code BlockSteamPipe#getRenderType} 返回本项目创建的类型。</li>
 * </ol>
 */
@SideOnly(Side.CLIENT)
public final class SteamPipeRenderer extends PipeRenderer {

    /**
     * 与 {@link SteamPipeSize} 的枚举顺序一致。
     *
     * <p>
     * ⚠ 必须声明在 {@link #INSTANCE} <b>之前</b>：Java 的静态初始化按文本顺序执行，
     * 而 {@code INSTANCE = new SteamPipeRenderer()} 的构造过程会读取本数组
     * （实例字段 {@code lowOpen/highOpen} 按其长度分配）。若把它放在 INSTANCE 之后，
     * 构造时它还是 {@code null}，启动即 NPE —— 1.1.3 首个构建实际踩到
     * （{@code NullPointerException at SteamPipeRenderer.<init>}）。
     * </p>
     */
    private static final String[] SIZE_NAMES = { "tiny", "small", "normal", "large", "huge" };

    /** 兜底用：退回 GT 贴图时的压力染色。 */
    private static final int LOW_PRESSURE_TINT = 0xFF8C1A;
    private static final int HIGH_PRESSURE_TINT = 0x4A5560;

    public static final SteamPipeRenderer INSTANCE = new SteamPipeRenderer();

    /** 本模组自带的端面贴图（按 {@link SteamPipeSize#ordinal()} 索引）。 */
    private final TextureAtlasSprite[] lowOpen = new TextureAtlasSprite[SIZE_NAMES.length];
    private final TextureAtlasSprite[] highOpen = new TextureAtlasSprite[SIZE_NAMES.length];
    private TextureAtlasSprite lowSide;
    private TextureAtlasSprite highSide;

    private SteamPipeRenderer() {
        super("susyplusplus_steam_pipe", new ResourceLocation(Tags.MOD_ID, "steam_pipe"));
    }

    @Override
    public void registerIcons(TextureMap textureMap) {
        for (int i = 0; i < SIZE_NAMES.length; i++) {
            lowOpen[i] = textureMap.registerSprite(
                    new ResourceLocation(Tags.MOD_ID, "blocks/pipe/steam_low_" + SIZE_NAMES[i]));
            highOpen[i] = textureMap.registerSprite(
                    new ResourceLocation(Tags.MOD_ID, "blocks/pipe/steam_high_" + SIZE_NAMES[i]));
        }
        lowSide = textureMap.registerSprite(new ResourceLocation(Tags.MOD_ID, "blocks/pipe/steam_low_side"));
        highSide = textureMap.registerSprite(new ResourceLocation(Tags.MOD_ID, "blocks/pipe/steam_high_side"));
    }

    @Override
    public void buildRenderer(PipeRenderContext renderContext, BlockPipe<?, ?, ?> blockPipe,
                              @Nullable IPipeTile<?, ?> pipeTile, IPipeType<?> pipeType,
                              @Nullable Material material) {
        if (!(pipeType instanceof SteamPipeType)) {
            return;
        }
        SteamPipeType type = (SteamPipeType) pipeType;
        boolean high = type.getPressure() == SteamPipePressure.HIGH_PRESSURE;

        int sizeIndex = type.getSize().ordinal();
        TextureAtlasSprite openFace = (high ? highOpen : lowOpen)[sizeIndex];
        TextureAtlasSprite sideFace = high ? highSide : lowSide;

        if (openFace != null && sideFace != null) {
            // 贴图自带压力配色；默认颜色操作（白色 / 喷漆色）仍由 PipeRenderer 附加。
            renderContext.addOpenFaceRender(new IconTransformation(openFace));
            renderContext.addSideRender(new IconTransformation(sideFace));
            return;
        }

        // 兜底：退回 GT 的管道贴图，用颜色乘算区分压力。
        TextureAtlasSprite gtOpenFace = getGtOpenFace(type.getSize());
        int tint = GTUtility.convertRGBtoOpaqueRGBA_CL(high ? HIGH_PRESSURE_TINT : LOW_PRESSURE_TINT);
        if (gtOpenFace != null) {
            renderContext.addOpenFaceRender(new ColourMultiplier(tint), new IconTransformation(gtOpenFace));
        }
        if (Textures.PIPE_SIDE != null) {
            renderContext.addSideRender(new ColourMultiplier(tint), new IconTransformation(Textures.PIPE_SIDE));
        }
    }

    @Nullable
    private static TextureAtlasSprite getGtOpenFace(SteamPipeSize size) {
        switch (size) {
            case TINY:
                return Textures.PIPE_TINY;
            case SMALL:
                return Textures.PIPE_SMALL;
            case NORMAL:
                return Textures.PIPE_NORMAL;
            case LARGE:
                return Textures.PIPE_LARGE;
            case HUGE:
            default:
                return Textures.PIPE_HUGE;
        }
    }

    @Override
    public TextureAtlasSprite getParticleTexture(IPipeType<?> pipeType, @Nullable Material material) {
        if (pipeType instanceof SteamPipeType) {
            SteamPipeType type = (SteamPipeType) pipeType;
            TextureAtlasSprite side = type.getPressure() == SteamPipePressure.HIGH_PRESSURE ? highSide : lowSide;
            if (side != null) {
                return side;
            }
        }
        return Textures.PIPE_SIDE;
    }
}
