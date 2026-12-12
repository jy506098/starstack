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
package net.raphimc.viaproxy.protocoltranslator.providers;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.protocol.version.VersionType;
import com.viaversion.viaversion.protocol.SpecialProtocolVersion;
import com.viaversion.viaversion.protocol.version.BaseVersionProvider;
import net.raphimc.netminecraft.constants.MCVersion;
import net.raphimc.viaproxy.proxy.session.ProxyConnection;

public class ViaProxyVersionProvider extends BaseVersionProvider {

    /** ViaLegacy 为 Classic/Alpha/Beta/1.0~1.6.4 注册的自定义 VersionType。 */
    private static final VersionType[] LEGACY_VERSION_TYPES = {
        VersionType.valueOf("CLASSIC"),
        VersionType.valueOf("ALPHA_INITIAL"),
        VersionType.valueOf("ALPHA_LATER"),
        VersionType.valueOf("BETA_INITIAL"),
        VersionType.valueOf("BETA_LATER"),
        VersionType.valueOf("RELEASE_INITIAL"),
    };


    @Override
    public ProtocolVersion getClientProtocol(UserConnection connection) {
        final ProtocolVersion clientProtocol = connection.getProtocolInfo().protocolVersion();
        // ViaLegacy 把 1.0~1.6.4 注册在 SPECIAL 类型下，而协议号属于 RELEASE_INITIAL，
        // isKnown() 为 true 导致上游走不到 SPECIAL 分支 -> 被判"不支持"踢掉。
        // 这里改为只要 SPECIAL 注册了同协议号就优先用它。
        // ViaLegacy 把 1.0~1.6.4 注册在自定义 VersionType (CLASSIC / ALPHA_* /
        // BETA_* / RELEASE_INITIAL) 下, 而握手包里的 versionType 查不到它们。
        // 只在"未知版本"时才用 legacy 类型 —— 1.7+ 走正常的 RELEASE 路径,
        // 否则会把本该走 RELEASE 转换的老版本带偏。
        if (!clientProtocol.isKnown()) {
            for (VersionType legacyType : LEGACY_VERSION_TYPES) {
                if (ProtocolVersion.isRegistered(legacyType, clientProtocol.getOriginalVersion())) {
                    return ProtocolVersion.getProtocol(legacyType, clientProtocol.getOriginalVersion());
                }
            }
        }
        if (ProtocolVersion.isRegistered(VersionType.SPECIAL, clientProtocol.getOriginalVersion())) {
            return ProtocolVersion.getProtocol(VersionType.SPECIAL, clientProtocol.getOriginalVersion());
        } else {
            return super.getClientProtocol(connection);
        }
    }

    @Override
    public ProtocolVersion getClosestServerProtocol(UserConnection connection) {
        final ProtocolVersion clientProtocol = connection.getProtocolInfo().protocolVersion();
        if (connection.isClientSide()) {
            return ProxyConnection.fromUserConnection(connection).getServerVersion();
        } else if (clientProtocol.getVersionType() == VersionType.RELEASE) {
            if (MCVersion.ALL_VERSIONS.containsKey(clientProtocol.getVersion())) {
                return clientProtocol;
            } else { // Version not supported by NetMinecraft
                return MCVersion.ALL_VERSIONS.keySet().stream().min((o1, o2) -> {
                    final int diff1 = Math.abs(o1 - clientProtocol.getVersion());
                    final int diff2 = Math.abs(o2 - clientProtocol.getVersion());
                    return Integer.compare(diff1, diff2);
                }).map(ProtocolVersion::getProtocol).orElse(ProtocolVersion.unknown);
            }
        } else if (clientProtocol instanceof SpecialProtocolVersion specialProtocolVersion) {
            return specialProtocolVersion.getDelegate();
        } else {
            return ProtocolVersion.v1_7_2;
        }
    }

}
