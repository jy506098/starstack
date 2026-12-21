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
import net.raphimc.vialegacy.protocol.release.r1_2_4_5tor1_3_1_2.provider.OldAuthProvider;
import net.raphimc.viaproxy.ViaProxy;
import net.raphimc.viaproxy.proxy.external_interface.ExternalInterface;
import net.raphimc.viaproxy.proxy.session.ProxyConnection;
import net.raphimc.viaproxy.saves.impl.accounts.MicrosoftAccount;

public class ViaProxyOldAuthProvider extends OldAuthProvider {

    @Override
    public void sendAuthRequest(final UserConnection user, final String serverId) throws Throwable {
        // 只有配了微软账号才需要向会话服务器证明会话。
        // 老客户端（1.0 ~ 1.6.4）走的是离线流程，后端也是离线模式，不需要这一步，
        // 否则会直接被 "requires a valid authentication mode" 踢掉。
        if (ViaProxy.getConfig().getAccount() instanceof MicrosoftAccount) {
            ExternalInterface.joinServer(serverId, ProxyConnection.fromUserConnection(user));
        }
    }

}
