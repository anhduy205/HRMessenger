package com.hrmessenger.client;

import com.hrmessenger.common.Packet;

/**
 * Giao diện lắng nghe gói tin bất đồng bộ từ ClientSocketService.
 * Toàn bộ callback luôn được chuyển về luồng giao diện Swing (SwingUtilities.invokeLater).
 */
public interface PacketListener {

    void onPacketReceived(Packet packet);

    void onDisconnected(String reason, boolean intentional);
}
