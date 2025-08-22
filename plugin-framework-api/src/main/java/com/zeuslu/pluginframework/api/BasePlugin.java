package com.zeuslu.pluginframework.api;

/**
 * 为插件实现提供一个便利的基类。
 * 它实现了生命周期管理的核心逻辑，特别是优雅停止的机制。
 * 插件开发者应继承此类，只需实现自己的 getName() 和 execute() 方法。
 */
public abstract class BasePlugin implements Plugin {

    /**
     * 控制插件运行状态的 volatile 标志。
     * volatile 保证了多线程间的可见性。当框架线程调用 stop() 时，
     * 插件的执行线程能立即看到 isRunning 的变化。
     */
    protected volatile boolean isRunning = false;

    /**
     * 启动插件。此方法设置 isRunning 标志为 true，并调用 execute() 方法。
     * 插件的任务将在线程池中执行此方法。
     */
    @Override
    public void start() {
        isRunning = true;
        // 建议在 execute 方法中使用 isRunning 作为循环条件
        this.execute();
    }

    /**
     * 请求停止插件。此方法将 isRunning 标志设置为 false。
     * execute() 方法中的循环逻辑应响应该标志的变化，并退出循环以完成停止。
     * 这是一个“合作式”的停止机制。
     */
    @Override
    public void stop() {
        isRunning = false;
    }
}