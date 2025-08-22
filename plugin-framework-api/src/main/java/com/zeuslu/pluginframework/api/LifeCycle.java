package com.zeuslu.pluginframework.api;

/**
 * 定义了所有可管理组件的通用生命周期接口。
 * 提供了启动和停止的基本契约。
 */
public interface LifeCycle {
    /**
     * 启动组件。
     */
    void start();

    /**
     * 停止组件。
     */
    void stop();
}