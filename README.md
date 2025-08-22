# FeatherFrame: 一个轻量级的 Java 热插拔插件框架

**FeatherFrame** 是一个为现代 Java 应用设计的、极简但功能强大的热插拔插件框架。它允许您将应用拆分为多个独立的模块（插件），并在应用运行时动态地加载、卸载和更新这些模块，而无需重启 JVM。

这个框架的核心目标是解决单体应用的扩展性难题，并彻底告别“依赖地狱”（Dependency Hell）。

---

## ✨ 核心特性

*   **🚀 热插拔 (Hot-Pluggable)**: 在应用运行时，只需将插件 JAR 文件放入指定目录即可动态加载，删除即可卸载。
*   **🧩 依赖隔离 (Dependency Isolation)**: 每个插件都由独立的类加载器加载，完美解决不同插件间的依赖冲突问题。例如，插件 A 可以使用 `log4j 1.2`，而插件 B 可以同时使用 `log4j 2.x`。
*   **📝 简单的插件 API**: 提供一个极其简单的 `BasePlugin` 抽象类，开发者只需继承并实现两个方法即可创建自己的插件。
*   **⚡ 动态发现**: 基于 Java NIO `WatchService` 实现，对插件目录的变更响应近乎实时。
*   **🛡️ 优雅的生命周期**: 框架管理插件的完整生命周期，包括安全的启动和停止，并确保资源（如文件句柄和内存）被正确回收。
*   **🔧 生产级健壮性**: 采用“原子重命名”部署约定，杜绝了加载不完整 JAR 文件的风险。

---

## 🏗️ 架构与工作原理

FeatherFrame 的实现来自于对 Java ClassLoader + SPI 机制的运用。

[//]: # (# ![Architecture Diagram]&#40;https://i.imgur.com/your-diagram-image.png&#41;  <!-- 建议您根据下图描述创建一个简单的架构图并替换链接 -->)

**核心组件:**

1.  **Plugin API (`plugin-api`)**: 定义了主应用和插件之间的“契约” (`Plugin` 接口)。这是两者唯一的耦合点。
2.  **Plugin Framework (`plugin-framework`)**: 框架的核心实现。
    *   `PluginFramework`: 负责监控插件目录，管理插件的生命周期和上下文。
    *   `PluginClassLoader`: 自定义的类加载器，是实现隔离的关键。它采用**“混合委托模型”**：
        *   对于框架 API 和 JDK 核心类，优先委托给**父加载器**，确保插件和主应用共享同一份契約。
        *   对于插件自身的业务类和依赖，优先由**自己加载**，实现隔离。
3.  **Host Application (主应用)**: 启动 `PluginFramework` 并提供一个运行环境。
4.  **Plugins (插件)**: 实现了 `Plugin` 接口并被打包成独立 JAR 文件的功能模块。

当一个插件被加载时，框架会为其创建一个专属的 `PluginClassLoader` 实例。当插件被卸载时，这个 `ClassLoader` 及其加载的所有类都会被丢弃，从而实现干净的资源回收。

---

## 🚀 快速开始

### 1. 添加依赖

首先，将 FeatherFrame 安装到您的本地 Maven 仓库。在框架项目根目录下运行：```bash

```shell
mvn clean install
```

然后，在您的主应用和插件项目中添加依赖。

**(host-app) `pom.xml`:**
```xml
<dependency>
    <groupId>com.zeuslu.pluginframework</groupId>
    <artifactId>plugin-framework</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

**(plugin-api) `pom.xml`:**
```xml
<dependency>
    <groupId>com.zeuslu.pluginframework</groupId>
    <artifactId>plugin-api</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>  
```

### 2. 创建你的第一个插件

创建一个类继承 `com.zeuslu.pluginframework.api.BasePlugin`。

```java
package com.example.myplugin;

import com.zeuslu.pluginframework.api.BasePlugin;

public class MyFirstPlugin extends BasePlugin {

    private volatile boolean isRunning = true;

    @Override
    public String getName() {
        return "My First Awesome Plugin";
    }

    @Override
    public void execute() {
        System.out.println(getName() + " has started!");
        while (isRunning) {
            // 在这里执行你的插件核心逻辑
            System.out.println("Plugin is working...");
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                this.stop();
            }
        }
        System.out.println(getName() + " has stopped.");
    }

    @Override
    public void stop() {
        this.isRunning = false;
    }
}
```

### 3. 注册插件服务

在你的插件项目的 `src/main/resources/META-INF/services/` 目录下，创建一个名为 `com.zeuslu.pluginframework.api.BasePlugin` 的文件。

文件内容应为你的插件实现类的全限定名：
```
com.example.myplugin.MyFirstPlugin
```

### 4. 启动框架

在你的主应用中，创建并启动 `PluginFramework`。

```java
import com.zeuslu.pluginframework.core.PluginFramework;
import java.util.concurrent.*;

public class Main {
    public static void main(String[] args) {
        // 定义插件目录
        String pluginPath = "path/to/your/plugins"; 
        
        // 创建一个线程池用于运行插件
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                5, 10, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>()
        );

        // 初始化并启动框架
        PluginFramework framework = new PluginFramework(executor, pluginPath);
        new Thread(framework, "Plugin-Framework-Monitor").start();
        
        System.out.println("Framework is running. Drop plugins into: " + pluginPath);
    }
}
```

---

## 🧪 运行 Demo

项目自带一个完整的演示，模拟了一个动态数据处理管道。

### 1. 前提条件
*   JDK 11 或更高版本
*   Apache Maven 3.6+

### 2. 构建项目
在项目根目录下执行以下命令，构建并安装框架，同时打包 Demo 应用和插件。
```bash
mvn clean package
```

### 3. 启动主应用
```bash
java -jar host-app/target/host-app-1.0-SNAPSHOT.jar
```
应用启动后，会在项目根目录下创建一个 `runtime` 文件夹，其中包含 `plugins`（插件目录）和 `input`（数据目录）。

### 4. 体验热插拔！

*   **加载插件**:
    将 `plugin/file-mover-plugin/target/file-mover-plugin-1.0-SNAPSHOT.jar` 复制到 `runtime/plugins/` 目录。
    *   **观察**: 控制台几秒后会打印日志，显示 "File Mover Plugin" 已被发现并启动。

*   **测试插件**:
    在 `runtime/input/` 目录下创建一个文件 (例如 `touch runtime/input/data.txt`)。
    *   **观察**: 文件会在几秒内被移动到 `runtime/processed/` 目录，同时控制台会打印移动日志。
     

*   **卸载插件**:
          从 `runtime/plugins/` 目录中删除 `file-mover-plugin-1.0-SNAPSHOT.jar`。
    *   **观察**: 控制台会打印插件被停止和卸载的日志。此时，再向 `input` 目录放入 `.txt` 文件将不会被处理。

*   **加载第二个插件**:
    将 `plugin/log-analyzer-plugin/target/log-analyzer-plugin-1.0-SNAPSHOT.jar` 复制到 `runtime/plugins/` 目录。
    *   **观察**: "Log File Analyzer Plugin" 也被加载并运行。
* **测试第二个插件**:
    在 `runtime/input/` 目录下创建一个日志文件 (例如 `touch runtime/input/log.txt`)。
    *   **观察**: 控制台会打印日志分析结果, 并被移动到 `runtime/analyzed/` 目录。
---

## 🛠️ 构建与测试

*   **从源码构建**: `mvn clean install`
---
