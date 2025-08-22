package com.zeuslu.pluginframework.plugin;

import com.zeuslu.pluginframework.api.BasePlugin;
import java.nio.file.*;

public class FileMoverPlugin extends BasePlugin {
    private volatile boolean isRunning = true;
    private final Path inputDir = Paths.get("runtime/input");
    private final Path processedDir = Paths.get("runtime/processed");

    @Override
    public String getName() {
        return "File Mover Plugin";
    }

    @Override
    public void execute() {
        System.out.println(getName() + " started. Watching: " + inputDir);
        while (isRunning) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(inputDir)) {
                for (Path entry : stream) {
                    Path target = processedDir.resolve(entry.getFileName());
                    Files.move(entry, target, StandardCopyOption.REPLACE_EXISTING);
                    System.out.println("[" + getName() + "] Moved file: " + entry.getFileName());
                }
            } catch (Exception e) {
                System.err.println("[" + getName() + "] Error: " + e.getMessage());
            }

            try {
                Thread.sleep(2000); // 每2秒轮询一次
            } catch (InterruptedException e) {
                // Interruption is the signal to stop
                Thread.currentThread().interrupt();
                this.stop();
            }
        }
        System.out.println(getName() + " stopped.");
    }

    @Override
    public void stop() {
        isRunning = false;
    }
}