package com.zeuslu.pluginframework.api;

/**
 * 插件接口，是主应用与所有插件之间的核心“契约”。
 * 任何希望被此框架加载的模块都必须实现此接口。
 * 它继承了 LifeCycle 接口，表明插件是具有生命周期的。
 */
public interface Plugin extends LifeCycle {
    /**
     * 插件要执行的核心业务逻辑。
     * 对于长时间运行的插件，此方法内部应实现为循环，并定期检查运行状态。
     */
    void execute();

    /**
     * 获取插件的唯一名称，用于识别和管理。
     * @return 插件的名称
     */
    String getName();
}