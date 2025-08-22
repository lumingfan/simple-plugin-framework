package com.zeuslu.pluginframework.core;

import java.net.URL;
import java.net.URLClassLoader;

/**
 * 自定义插件类加载器，是实现插件化隔离的核心。
 * 本加载器实现了“混合委托模型”（也称为 Child-First / Parent-Last Fallback 模型），
 * 用于在隔离插件依赖的同时，确保插件能与框架共享必要的API和JDK核心库。
 *
 * <p><b>加载策略:</b>
 * <ol>
 *   <li><b>框架API与JDK核心库:</b> 对于框架自身的类 (com.zeuslu.pluginframework.*) 和 Java 核心库 (java.*, javax.*)，
 *       总是优先委托给父加载器（即主应用的 AppClassLoader）加载。这确保了插件与主应用之间共享同一份API定义，
 *       避免了 ClassCastException。</li>
 *   <li><b>插件业务类:</b> 对于所有其他类，优先尝试由本加载器自行从插件的 JAR 包中加载（Child-First）。
 *       这使得每个插件可以使用自己独立的、可能与其他插件或主应用冲突的依赖库版本。</li>
 *   <li><b>回退机制:</b> 如果插件自身的 JAR 包中找不到某个类，会回退到委托父加载器进行加载。
 *       这允许插件使用主应用 classpath 中提供的公共库。</li>
 * </ol>
 */
public class PluginClassLoader extends URLClassLoader {
    public PluginClassLoader(URL[] urls, ClassLoader parent) {
        super(urls, parent);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            // 1. 检查该类是否已经被加载过
            Class<?> c = findLoadedClass(name);

            // 2. 如果是框架API或JDK核心类，则强制使用父加载器优先
            if (name.startsWith("com.zeuslu.pluginframework") ||
                    name.startsWith("java.") || name.startsWith("javax.")
            ) {
                c = super.loadClass(name, resolve);
            } else {
                // 3. 否则，执行 Child-First 策略
                try {
                    // 3a. 优先尝试自己加载
                    if (c == null) {
                        c = findClass(name);
                    }
                } catch (ClassNotFoundException e) {
                    // 3b. 自己加载不到，回退到父加载器
                    if (getParent() != null) {
                        c = getParent().loadClass(name);
                    }
                }

                // 4. 如果所有途径都找不到，则抛出异常
                if (c == null) {
                    throw new ClassNotFoundException(name);
                }
            }

            if (resolve) {
                resolveClass(c);
            }
            return c;
        }
    }
}