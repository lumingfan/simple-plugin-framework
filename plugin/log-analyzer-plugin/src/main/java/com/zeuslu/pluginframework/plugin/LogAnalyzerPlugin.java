package com.zeuslu.pluginframework.plugin;


import com.zeuslu.pluginframework.api.BasePlugin;
import java.nio.file.*;
import java.util.List;

public class LogAnalyzerPlugin extends BasePlugin {
    private volatile boolean isRunning = true;
    private final Path inputDir = Paths.get("runtime/input");
    private final Path analyzedDir = Paths.get("runtime/analyzed");

    @Override
    public String getName() {
        return "Log File Analyzer Plugin";
    }

    @Override
    public void execute() {
        System.out.println(getName() + " started. Watching: " + inputDir);
        while (isRunning) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(inputDir, "*.log")) {
                for (Path entry : stream) {
                    List<String> lines = Files.readAllLines(entry);
                    long errorCount = lines.stream().filter(line -> line.contains("ERROR")).count();
                    System.out.println("[" + getName() + "] Analyzed " + entry.getFileName() + ": Found " + errorCount + " ERRORs.");
                    Path target = analyzedDir.resolve(entry.getFileName());
                    Files.move(entry, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception e) {
                System.err.println("[" + getName() + "] Error: " + e.getMessage());
            }

            try {
                Thread.sleep(2000);
            } catch (InterruptedException e) {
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