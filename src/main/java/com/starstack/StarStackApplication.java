package com.starstack;

import com.starstack.config.SingleInstanceGuard;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.awt.Desktop;
import java.net.URI;

@SpringBootApplication
@EnableScheduling
public class StarStackApplication {

    private static final int PORT = 80;

    public static void main(String[] args) {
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
