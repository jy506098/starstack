package com.starstack;

import com.starstack.config.SingleInstanceGuard;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.awt.Desktop;
import java.net.URI;
import java.nio.file.Path;

@SpringBootApplication
@EnableScheduling
public class StarStackApplication {

    private static final int PORT = 80;

    public static void main(String[] args) {
        // 桌面模式：安装版(jpackage app-image) 走 DesktopApp —— 真正的桌面窗口，
        // 而不是"打开浏览器看网站"。命令行启动仍然是纯服务模式。
        if (isDesktopMode()) {
            com.starstack.desktop.DesktopApp.main(args);
            return;
        }

        // 单实例保护：安装版没有控制台窗口，若 80 端口已被占用，Spring Boot 会
        // "Port 80 was already in use" 静默退出，用户只看到"双击没反应"。
        // 这里先探测：已有实例在跑就直接打开浏览器、正常退出。
        if (SingleInstanceGuard.isPortInUse(PORT)) {
            System.out.println("[StarStack] 服务已在运行 (端口 " + PORT + ")，打开浏览器。");
            openBrowser();
            return;
        }

        SpringApplication.run(StarStackApplication.class, args);
    }

    /**
     * 是否是桌面（安装版）模式。
     *
     * <p>jpackage 的启动器通过 {@code -Dstarstack.desktop=true} 打开；
     * 另外如果代码是从 app-image 的 {@code app/} 目录加载的（旁边有 runtime/），
     * 也按桌面模式处理。
     */
    private static boolean isDesktopMode() {
        if (Boolean.parseBoolean(System.getProperty("starstack.desktop", "false"))) return true;
        try {
            final java.net.URL location = StarStackApplication.class.getProtectionDomain()
                    .getCodeSource().getLocation();
            final java.io.File appDir = new java.io.File(location.toURI()).getParentFile();
            if (appDir == null) return false;
            return "app".equalsIgnoreCase(appDir.getName())
                    && new java.io.File(appDir.getParentFile(), "runtime").isDirectory();
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * 在当前进程里启动后端（桌面客户端用）。
     *
     * <p>数据目录通过系统属性传给 Spring Boot，和命令行启动保持一致 ——
     * 之前就是因为一处用系统属性、一处用环境变量，导致数据目录分裂。
     */
    public static void startServer(final Path dataDir) {
        if (dataDir != null) {
            final Path dir = dataDir.toAbsolutePath().normalize();
            System.setProperty("STARSTACK_DATA_DIR", dir.toString());
            // jpackage 的 app-image 里没有控制台，Tomcat 默认要在 %TEMP% 下建临时
            // 目录，有概率被系统策略拦掉（AccessDeniedException）导致启动失败。
            // 指定自己的 baseDir 就不会去碰 %TEMP%。
            System.setProperty("server.tomcat.basedir", dir.resolve("tomcat").toString());
        }
        SpringApplication.run(StarStackApplication.class);
    }

    /** 尽力打开默认浏览器；失败不影响主流程。 */
    private static void openBrowser() {
        try {
            if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create("http://127.0.0.1:" + PORT + "/"));
            }
        } catch (Exception ignored) {
            // 打不开就算了，用户可以自己访问
        }
    }
}
