package com.starstack.config;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * 单实例探测。
 *
 * <p>背景：jpackage 打包的 app-image 启动时<b>没有控制台窗口</b>。如果 80 端口
 * 已被占用（上一个实例还在跑，或者用户双击了两次），Spring Boot 会抛
 * "Port 80 was already in use" 然后进程静默退出 —— 用户看到的就是
 * "双击了没反应，软件打不开"。
 *
 * <p>所以在真正启动前先探一下端口：如果端口通着，说明已经有一个实例在服务，
 * 那就直接打开浏览器指向那个已经跑着的实例，然后正常退出（退出码 0），
 * 而不是让 Spring 启动失败。
 */
public final class SingleInstanceGuard {

    private SingleInstanceGuard() {
    }

    /** 探测端口是否已经有服务在监听。 */
    public static boolean isPortInUse(int port) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", port), 800);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
