package com.zeuslu.pluginframework.core;

import com.zeuslu.pluginframework.api.BasePlugin;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.URL;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 插件化框架的核心实现。
 * 它通过监听指定目录下的插件JAR文件变化，来动态地加载、启动、停止和卸载插件。
 *
 * <p><b>核心特性:</b>
 * <ul>
 *   <li><b>动态发现:</b> 使用 Java NIO 的 WatchService 实时监控插件目录。</li>
 *   <li><b>类隔离:</b> 为每个插件创建独立的 PluginClassLoader 实例，解决依赖冲突。</li>
 *   <li><b>服务加载:</b> 使用 Java SPI (ServiceLoader) 机制在插件JAR包中发现插件实现。</li>
 *   <li><b>生命周期管理:</b> 管理插件的启动和停止，并确保相关资源被正确释放。</li>
 *   <li><b>热插拔:</b> 支持在应用运行时，通过添加或删除JAR文件来动态地加载和卸载功能模块。</li>
 * </ul>
 *
 * <p><b>部署约定 (重要):</b>
 * 为了保证文件操作的原子性和可靠性，插件的更新操作必须遵循 "原子重命名" 策略：
 * <ol>
 *   <li>要新增或更新插件，请先将 JAR 文件复制到插件目录，并使用临时后缀（如 .tmp）。</li>
 *   <li>当文件完全复制完成后，将其重命名为 .jar 后缀。框架只会对 .jar 文件的创建事件做出反应。</li>
 * </ol>
 * 这种方式避免了框架加载到不完整的 JAR 文件。
 *
 * <p><b>未来可行的优化点 (Future Enhancements):</b>
 * <ol>
 *   <li><b>插件间依赖与通信:</b> 实现一个服务注册表（Service Registry），允许插件发布和消费服务，解决插件间的依赖和通信问题。</li>
 *   <li><b>共享依赖库:</b> 允许定义一些被多个插件共享的公共库，由一个单独的类加载器加载，减少内存占用。</li>
 *   <li><b>丰富的生命周期:</b> 增加如 init(PluginContext context), destroy() 等更丰富的生命周期回调，允许插件进行初始化和清理工作。</li>
 *   <li><b>配置管理:</b> 提供一种向插件传递配置信息（如从配置文件中读取）的机制。</li>
 *   <li><b>监控与管理:</b> 通过 JMX (Java Management Extensions) 暴露框架和插件的运行状态（如已加载插件列表、状态等），以便进行外部监控和管理。</li>
 * </ol>
 */
@Slf4j
public class PluginFramework implements Runnable {
    // 插件存放的目录路径
    private final Path pluginPath;
    // 用于执行插件任务的线程池
    private final ThreadPoolExecutor executor;
    // 框架自身的类加载器，将作为所有插件类加载器的父加载器
    private final ClassLoader parentClassLoader = PluginFramework.class.getClassLoader();
    // 事件处理器列表，用于处理不同的文件系统事件
    private final List<PluginEventHandler> pluginEventHandlers = new ArrayList<>();
    // 存储当前正在运行的插件及其上下文信息
    // Key: 插件JAR文件的绝对路径, Value: 插件的上下文对象
    @Getter
    private final ConcurrentHashMap<String, BasePluginContext> plugins = new ConcurrentHashMap<>();

    public PluginFramework(ThreadPoolExecutor threadPoolExecutor, String pluginPath) {
        this.executor = threadPoolExecutor;
        this.pluginPath = Paths.get(pluginPath);
        // 初始化事件处理器
        this.pluginEventHandlers.add(new PluginCreateHandler());
        this.pluginEventHandlers.add(new PluginDeleteHandler());
    }

    @Override
    public void run() {
        try (WatchService watchService = FileSystems.getDefault().newWatchService()) {
            // 注册只关心的事件：文件创建和删除
            pluginPath.register(watchService,
                    StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.ENTRY_DELETE
            );
            log.info("PluginFramework started. Watching directory: {}", pluginPath);

            // 主监控循环
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    // 阻塞等待文件系统事件
                    WatchKey take = watchService.take();
                    for (WatchEvent<?> event : take.pollEvents()) {
                        WatchEvent.Kind<?> kind = event.kind();
                        Path context = (Path) event.context();

                        // 只处理 .jar 文件，忽略其他文件（如 .tmp 文件）
                        if (!context.toString().endsWith(".jar")) {
                            continue;
                        }

                        Path fullPath = pluginPath.resolve(context);
                        log.info("Detected event: Kind: {}, Context: {}, FullPath: {}", kind, context, fullPath);

                        URL url = fullPath.toUri().toURL();
                        // 遍历事件处理器，找到能处理当前事件的处理器
                        for (PluginEventHandler handler : pluginEventHandlers) {
                            if (handler.canHandle(kind)) {
                                handler.handle(url);
                            }
                        }
                    }
                    // 重置 WatchKey 以继续接收后续事件
                    boolean valid = take.reset();
                    if (!valid) {
                        log.warn("WatchKey is no longer valid. Directory might have been deleted: {}", take.watchable());
                        break;
                    }
                } catch (IOException e) {
                    log.error("Error processing watch event", e);
                } catch (InterruptedException e) {
                    log.info("Watch service interrupted, exiting...");
                    // 恢复中断状态，以便上层代码能感知到中断
                    Thread.currentThread().interrupt();
                    // 收到中断信号后退出循环
                    return;
                }
            }
        } catch (IOException e) {
            log.error("Failed to initialize WatchService for path: {}", pluginPath, e);
            throw new RuntimeException(e);
        }
        log.info("PluginFramework stopped.");
    }

    /**
     * 内部接口，定义了文件系统事件处理器的契约。
     */
    interface PluginEventHandler {
        void handle(URL url);
        Boolean canHandle(WatchEvent.Kind<?> kind);
    }

    /**
     * 处理插件 JAR 文件创建事件的处理器。
     */
    class PluginCreateHandler implements PluginEventHandler {
        @Override
        public void handle(URL url) {
            // 为新插件创建一个独立的类加载器
            PluginClassLoader pluginClassLoader = new PluginClassLoader(new URL[]{url}, parentClassLoader);
            // 使用 SPI 发现插件实现
            ServiceLoader<BasePlugin> serviceLoader = ServiceLoader.load(BasePlugin.class, pluginClassLoader);
            for (BasePlugin plugin : serviceLoader) {
                log.info("Found plugin: {} with classLoader: {}", plugin.getName(), pluginClassLoader);
                // 提交插件的启动任务到线程池
                Future<?> task = executor.submit(plugin::start);
                // 将插件及其上下文存入 map 中进行管理
                plugins.put(url.getPath(), new BasePluginContext(plugin, task, pluginClassLoader));
            }
        }

        @Override
        public Boolean canHandle(WatchEvent.Kind<?> kind) {
            return kind == StandardWatchEventKinds.ENTRY_CREATE;
        }
    }

    /**
     * 处理插件 JAR 文件删除事件的处理器。
     */
    class PluginDeleteHandler implements PluginEventHandler {
        @Override
        public void handle(URL url) {
            log.info("Plugin deleted: {}", url.getPath());
            // 从 map 中移除插件上下文，并执行停止和清理逻辑
            Optional.ofNullable(plugins.remove(url.getPath())).ifPresent(basePluginContext -> {
                log.info("Stopping plugin: {}", basePluginContext.plugin.getName());
                // 1. 请求插件优雅停止
                basePluginContext.plugin.stop();
                // 2. 中断执行线程，以处理可能发生的阻塞情况
                basePluginContext.task.cancel(true);
                try {
                    // 3. 关闭类加载器，立即释放对 JAR 文件的句柄
                    basePluginContext.pluginClassLoader.close();
                    log.info("ClassLoader for plugin {} closed.", basePluginContext.plugin.getName());
                } catch (IOException e) {
                    log.error("Error closing plugin classloader for path: {}", url.getPath(), e);
                }
            });
        }

        @Override
        public Boolean canHandle(WatchEvent.Kind<?> kind) {
            return kind == StandardWatchEventKinds.ENTRY_DELETE;
        }
    }

    /**
     * 内部类，用于封装一个插件的所有相关资源上下文。
     * 这确保了在管理插件时，所有资源都可以被统一追踪和清理。
     */
    class BasePluginContext {
        private final BasePlugin plugin;
        private final Future<?> task;
        private final PluginClassLoader pluginClassLoader;
        public BasePluginContext(BasePlugin plugin, Future<?> task, PluginClassLoader pluginClassLoader) {
            this.plugin = plugin;
            this.task = task;
            this.pluginClassLoader = pluginClassLoader;
        }
    }
}