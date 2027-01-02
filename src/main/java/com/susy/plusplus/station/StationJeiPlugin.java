package com.susy.plusplus.station;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JEIPlugin;

/**
 * JEI 插件：只做一件事 —— 保存 {@link IJeiRuntime}，
 * 供客户端在增强工作台界面里按当前材料查询配方（手动制作按钮）。
 *
 * <p>
 * 该类的加载由 JEI 通过 {@code @JEIPlugin} 注解触发，因此只有客户端装了 JEI 时
 * 才会被实例化；专用服务器没有 JEI 类，也不会加载本类的静态字段。
 * </p>
 */
@JEIPlugin
public class StationJeiPlugin implements IModPlugin {

    private static volatile IJeiRuntime runtime;

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
    }

    public static IJeiRuntime getRuntime() {
        return runtime;
    }
}
