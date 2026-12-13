package com.hrmessenger.server;

import com.hrmessenger.common.PacketType;
import com.hrmessenger.common.Role;
import java.util.List;

/**
 * Giao diện callback đẩy sự kiện thời gian thực từ ServerEngine lên ServerMonitorFrame.
 */
public interface ServerCallback {

    class OnlineSessionInfo {
        private final int userId;
        private final String username;
        private final String fullName;
        private final Role role;
        private final String remoteEndpoint;
        private final String connectedAt;

        public OnlineSessionInfo(int userId, String username, String fullName,
                                 Role role, String remoteEndpoint, String connectedAt) {
            this.userId = userId;
            this.username = username;
            this.fullName = fullName;
            this.role = role;
            this.remoteEndpoint = remoteEndpoint;
            this.connectedAt = connectedAt;
        }

        public int getUserId() {
            return userId;
        }

        public String getUsername() {
            return username;
        }

        public String getFullName() {
            return fullName;
        }

        public Role getRole() {
            return role;
        }

        public String getRemoteEndpoint() {
            return remoteEndpoint;
        }

        public String getConnectedAt() {
            return connectedAt;
        }
    }

    void onServerStateChanged(boolean running, int port, String statusMessage);

    void onOnlineUsersChanged(List<OnlineSessionInfo> onlineUsers);

    void onPacketLogged(String timestamp, String direction, String endpoint,
                        PacketType packetType, String maskedRawJson);

    void onSystemLog(String timestamp, String level, String message);
}
