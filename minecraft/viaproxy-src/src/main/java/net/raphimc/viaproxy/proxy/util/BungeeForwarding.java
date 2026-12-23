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
package net.raphimc.viaproxy.proxy.util;

import com.google.common.net.HostAndPort;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import io.netty.channel.ChannelFutureListener;
import net.raphimc.netminecraft.packet.impl.handshaking.C2SHandshakingClientIntentionPacket;
import net.raphimc.viaproxy.proxy.session.ProxyConnection;
import net.raphimc.viaproxy.util.logging.Logger;

import java.io.File;
import java.util.Map;

/**
 * BungeeCord 风格的玩家信息转发。
 *
 * <p>后端（Paper/Spigot）打开 {@code spigot.yml -> settings.bungeecord: true} 之后，
 * 会从握手包的 host 字段里读 {@code \0} 分隔的转发数据：
 *
 * <pre>
 *   主机名 \0 玩家IP \0 玩家UUID [\0 玩家属性JSON]
 * </pre>
 *
 * <p>属性 JSON 是 {@code [{"name":"textures","value":"<base64>"}]} 这种格式，
 * 后端会把 textures 直接写进玩家档案，这样玩家的皮肤在其它客户端那边也能显示。
 *
 * <p>转发数据必须等玩家身份确认完（UUID / 皮肤）才能拼，所以登录阶段的握手要推迟
 * 到 {@link net.raphimc.viaproxy.proxy.packethandler.LoginPacketHandler} 里再发。
 */
public final class BungeeForwarding {

    private BungeeForwarding() {
    }

    /** 拼出发给后端的转发数据。 */
    public static String[] buildForwardedParts(final ProxyConnection proxyConnection, final String[] baseParts) {
        final String host = baseParts != null && baseParts.length > 0 ? baseParts[0] : "";
        final GameProfile profile = proxyConnection.getGameProfile();

        String uuid = null;
        String name = null;
        if (profile != null) {
            if (profile.getId() != null) uuid = profile.getId().toString();
            name = profile.getName();
        }
        if (uuid == null || isOfflineUuid(uuid, name)) {
            // 离线玩家（1.0~1.6.4 这类没法做 Yggdrasil 认证的老客户端），
            // 按名字从服务端白名单里取真实 UUID，这样白名单、玩家数据、
            // 世界进度都能和用新客户端登录时对上。
            final String whitelisted = whitelistedUuid(name);
            if (whitelisted != null) uuid = whitelisted;
        }
        if (uuid == null) {
            uuid = net.raphimc.vialegacy.api.util.GameProfileUtil.getOfflinePlayerUuid(
                    name != null ? name : "Unknown").toString();
        }

        return new String[]{
                host,
                clientIp(proxyConnection),
                uuid,
                propertiesJson(proxyConnection)
        };
    }

    /** 这个 UUID 是不是"离线 UUID"（即没有通过认证服务器验证）。 */
    private static boolean isOfflineUuid(final String uuid, final String name) {
        if (name == null || name.isBlank()) return false;
        try {
            return uuid.equalsIgnoreCase(net.raphimc.vialegacy.api.util.GameProfileUtil
                    .getOfflinePlayerUuid(name).toString());
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 从服务端的 whitelist.json 里按名字查 UUID。
     *
     * <p>代理的工作目录是 {@code minecraft/playserver/via/}，服务端的白名单文件在上一级。
     */
    private static String whitelistedUuid(final String name) {
        if (name == null || name.isBlank()) return null;
        for (final String path : new String[]{"../whitelist.json", "whitelist.json", "../../whitelist.json"}) {
            final File file = new File(path);
            if (!file.isFile()) continue;
            try (java.io.Reader reader = new java.io.InputStreamReader(
                    new java.io.FileInputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
                final com.google.gson.JsonElement root = com.google.gson.JsonParser.parseReader(reader);
                if (!root.isJsonArray()) continue;
                for (final com.google.gson.JsonElement element : root.getAsJsonArray()) {
                    if (!element.isJsonObject()) continue;
                    final com.google.gson.JsonObject object = element.getAsJsonObject();
                    if (!object.has("name") || !object.has("uuid")) continue;
                    if (name.equalsIgnoreCase(object.get("name").getAsString())) {
                        return object.get("uuid").getAsString();
                    }
                }
            } catch (Throwable ignored) {
                // 读不到就按离线玩家处理
            }
        }
        return null;
    }

    /**
     * 客户端真实 IP。
     *
     * <p>必须用连接的远端地址，不能用握手里的主机名 —— Paper 校验第 2 段必须是合法 IP，
     * 填主机名（jy.yoliyo.cn / DESKTOP-F42ULT）会被拒：
     * "If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"
     */
    private static String clientIp(final ProxyConnection proxyConnection) {
        try {
            final java.net.SocketAddress remote = proxyConnection.getC2P().remoteAddress();
            if (remote instanceof java.net.InetSocketAddress isa) {
                final java.net.InetAddress addr = isa.getAddress();
                if (addr != null) return addr.getHostAddress();
                final String host = isa.getHostString();
                if (host != null && !host.isBlank()) return host;
            }
        } catch (Throwable ignored) {
            // 拿不到就用握手里的地址兜底
        }
        final HostAndPort address = proxyConnection.getClientHandshakeAddress();
        if (address == null) return "127.0.0.1";
        final String host = address.getHost();
        return host == null || host.isBlank() ? "127.0.0.1" : host;
    }

    /** 玩家属性 JSON（textures 皮肤等）。 */
    private static String propertiesJson(final ProxyConnection proxyConnection) {
        final JsonArray array = new JsonArray();
        final GameProfile profile = proxyConnection.getGameProfile();
        if (profile != null) {
            addProperties(array, profile.getProperties());
        }
        addProperties(array, proxyConnection.getForwardedProperties());
        return array.toString();
    }

    private static void addProperties(final JsonArray array, final PropertyMap map) {
        if (map == null) return;
        for (final Map.Entry<String, Property> entry : map.entries()) {
            final Property property = entry.getValue();
            if (property == null || property.value() == null) continue;
            final JsonObject object = new JsonObject();
            object.addProperty("name", entry.getKey());
            object.addProperty("value", property.value());
            if (property.signature() != null) {
                object.addProperty("signature", property.signature());
            }
            array.add(object);
        }
    }

    /**
     * 把（带转发数据的）握手包发给后端。只发一次。
     */
    public static void writeBackendHandshake(final ProxyConnection proxyConnection) {
        if (proxyConnection.isBackendHandshakeWritten()) return;
        final String[] parts = proxyConnection.getPendingHandshakeParts();
        if (parts == null) return;
        proxyConnection.markBackendHandshakeWritten();

        final String[] forwarded = buildForwardedParts(proxyConnection, parts);
        Logger.LOGGER.info("[bungee-forward] -> " + String.join(" | ", forwarded));

        // 发给后端的握手要写"后端"的协议号。
        // 后端是现代服务端（26.3），写客户端的协议号会被它当成老客户端拒掉；
        // 而且老协议的握手转换会把带 \0 的转发字段截断。
        final ProtocolVersion serverVersion = proxyConnection.getServerVersion();
        final int protocolVersion = serverVersion != null && serverVersion.getOriginalVersion() > 0
                ? serverVersion.getOriginalVersion()
                : proxyConnection.getClientVersion().getOriginalVersion();

        final C2SHandshakingClientIntentionPacket packet = new C2SHandshakingClientIntentionPacket(
                protocolVersion,
                String.join("\0", forwarded),
                proxyConnection.getPendingHandshakePort(),
                proxyConnection.getPendingHandshakeState());
        proxyConnection.setP2sConnectionState(proxyConnection.getPendingHandshakeState().getConnectionState());
        proxyConnection.getChannel().writeAndFlush(packet)
                .addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
    }
}
