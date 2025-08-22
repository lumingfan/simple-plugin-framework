package com.zeuslu.pluginframework.hostapp;

import com.zeuslu.pluginframework.core.PluginFramework;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.*;

public class HostApplication {
    public static void main(String[] args) throws IOException {
        System.out.println("Host Application starting...");

        // 1. 创建插件和数据处理所需的目录
        Path baseDir = Paths.get("runtime");
        Path pluginsDir = baseDir.resolve("plugins");
        Path inputDir = baseDir.resolve("input");
        Path processedDir = baseDir.resolve("processed");
        Path analyzedDir = baseDir.resolve("analyzed");
        Files.createDirectories(pluginsDir);
        Files.createDirectories(inputDir);
        Files.createDirectories(processedDir);
        Files.createDirectories(analyzedDir);

        System.out.println("Runtime directories created at: " + baseDir.toAbsolutePath());
        System.out.println("Drop your plugin JARs into: " + pluginsDir.toAbsolutePath());
        System.out.println("Drop data files to process into: " + inputDir.toAbsolutePath());

        // 2. 创建用于运行插件的线程池
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                5, 10, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>()
        );

        // 3. 初始化并启动插件框架
        PluginFramework framework = new PluginFramework(executor, pluginsDir.toString());
        Thread frameworkThread = new Thread(framework);
        frameworkThread.setName("Plugin-Framework-Monitor");
        frameworkThread.start();

        // 4. 添加一个 JVM 关闭钩子，用于优雅地关闭资源
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Host Application shutting down...");
            frameworkThread.interrupt();
            try {
                frameworkThread.join(2000); // 等待框架线程结束
            } catch (InterruptedException e) {
                // ignore
            }
            executor.shutdown();
            System.out.println("Shutdown complete.");
        }));

        System.out.println("Host Application is running. Press Ctrl+C to stop.");
    }
}
