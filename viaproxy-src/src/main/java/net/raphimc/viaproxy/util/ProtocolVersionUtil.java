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
package net.raphimc.viaproxy.util;

import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.protocol.version.VersionType;
import net.raphimc.viaproxy.protocoltranslator.ProtocolTranslator;

public class ProtocolVersionUtil {

    /** ViaLegacy 为 Classic/Alpha/Beta/1.0~1.6.4 注册的自定义 VersionType。 */
    private static final VersionType[] LEGACY_VERSION_TYPES = {
            VersionType.valueOf("CLASSIC"),
            VersionType.valueOf("ALPHA_INITIAL"),
            VersionType.valueOf("ALPHA_LATER"),
            VersionType.valueOf("BETA_INITIAL"),
            VersionType.valueOf("BETA_LATER"),
            VersionType.valueOf("RELEASE_INITIAL"),
    };

    /**
     * 老版本（Classic ~ 1.6.4）的协议号。
     *
     * <p>这些版本不能用协议号大小来跟 1.7.2（协议号 4）比较：1.6.4 的协议号是 78，
     * 比 1.7.2 大得多，但版本上却是"更老"。
     */
    private static final int[] LEGACY_PROTOCOL_IDS = {22, 51, 60, 61, 62, 63, 73, 74, 77, 78};

    public static ProtocolVersion fromNameLenient(final String name) {
        if (name.equalsIgnoreCase("auto")) { // Short form for auto-detect
            return ProtocolTranslator.AUTO_DETECT_PROTOCOL;
        }

        final ProtocolVersion version = ProtocolVersion.getClosest(name);
        if (version == null) {
            return ProtocolVersion.getClosest(name.replace("-", " "));
        }
        return version;
    }

    /** 是否是 Classic / Alpha / Beta / 1.0 ~ 1.6.4 这种老版本。 */
    public static boolean isLegacyProtocol(final int protocolVersion) {
        // 1.7.2 及以上都注册在 RELEASE 类型下，不可能是老版本
        if (ProtocolVersion.isRegistered(VersionType.RELEASE, protocolVersion)) return false;

        for (final VersionType type : LEGACY_VERSION_TYPES) {
            if (ProtocolVersion.isRegistered(type, protocolVersion)) return true;
        }
        for (final int legacy : LEGACY_PROTOCOL_IDS) {
            if (legacy == protocolVersion) return true;
        }
        return protocolVersion < 4;
    }

    /** 该协议版本是不是老版本（1.7.2 以下）。 */
    public static boolean isLegacyClient(final ProtocolVersion version) {
        return version != null && isLegacyProtocol(version.getOriginalVersion());
    }

    /**
     * 版本是否 >= 指定版本，且正确处理老版本（1.0~1.6.4）。
     *
     * <p>老版本的协议号比 1.7.2 大得多（1.6.4 是 78，1.7.2 是 4），
     * 直接用 {@code newerThanOrEqualTo} 会把老版本当成新版，
     * 从而给它们发新版才有的包（比如压缩包）。
     */
    public static boolean isAtLeast(final ProtocolVersion version, final ProtocolVersion min) {
        if (version == null) return false;
        if (isLegacyClient(version)) return false;
        return version.newerThanOrEqualTo(min);
    }

}
