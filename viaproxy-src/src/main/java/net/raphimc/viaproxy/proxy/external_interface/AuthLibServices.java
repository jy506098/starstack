/*
 * This file is part of ViaProxy - https://github.com/RaphiMC/ViaProxy
 * Copyright (C) 2021-2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viaproxy.proxy.external_interface;

import com.mojang.authlib.Environment;
import com.mojang.authlib.GameProfileRepository;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import net.raphimc.viaproxy.util.logging.Logger;

import java.net.Proxy;

public class AuthLibServices {

    public static YggdrasilAuthenticationService AUTHENTICATION_SERVICE = new YggdrasilAuthenticationService(Proxy.NO_PROXY);
    public static MinecraftSessionService SESSION_SERVICE = AUTHENTICATION_SERVICE.createMinecraftSessionService();
    public static GameProfileRepository PROFILE_REPOSITORY = AUTHENTICATION_SERVICE.createProfileRepository();

    /**
     * 切换到自定义 Yggdrasil 认证服务器。
     *
     * <p>官方实现写死了 Mojang 的会话服务器（sessionserver.mojang.com），所以
     * LittleSkin 这类 authlib 站点完全没法用：代理拿到的 hasJoined 结果永远是空。
     *
     * <p>apiRoot 形如 {@code https://littleskin.cn/api/yggdrasil}。authlib 的会话
     * 地址是 {@code <sessionHost>/minecraft/hasJoined}，所以 sessionHost 要填
     * {@code <apiRoot>/sessionserver/session}，最终请求的正是 LittleSkin 的
     * {@code /api/yggdrasil/sessionserver/session/minecraft/hasJoined}。
     */
    public static void useAuthServer(final String apiRoot) {
        if (apiRoot == null || apiRoot.isBlank()) return;
        try {
            final String root = apiRoot.endsWith("/") ? apiRoot.substring(0, apiRoot.length() - 1) : apiRoot;
            final Environment environment = new Environment(root + "/sessionserver/session", root, "custom");
            final YggdrasilAuthenticationService service = new YggdrasilAuthenticationService(Proxy.NO_PROXY, environment);
            AUTHENTICATION_SERVICE = service;
            SESSION_SERVICE = service.createMinecraftSessionService();
            PROFILE_REPOSITORY = service.createProfileRepository();
            Logger.LOGGER.info("Using custom auth server: " + root
                    + " (hasJoined: " + root + "/sessionserver/session/minecraft/hasJoined)");
        } catch (Throwable t) {
            Logger.LOGGER.error("Failed to use custom auth server: " + apiRoot, t);
        }
    }

}
