package com.hrmessenger.client;

import com.hrmessenger.common.Packet;
import com.hrmessenger.common.PacketType;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import javax.swing.SwingUtilities;

/**
 * Dịch vụ kết nối TCP Socket phía Client:
 * - Gửi gói JSON UTF-8 theo dòng thread-safe.
 * - Chạy luồng nền lắng nghe bất đồng bộ và đẩy sự kiện lên Swing UI qua SwingUtilities.invokeLater.
 */
public class ClientSocketService {

    private static final int CONNECT_TIMEOUT_MS = 5000;

    private final Object writeLock = new Object();

    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;
    private volatile PacketListener listener;
    private volatile boolean connected = false;
    private volatile boolean intentionalClose = false;
    private String serverHost;
    private int serverPort;

    public void setListener(PacketListener listener) {
        this.listener = listener;
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }

    public String getServerEndpoint() {
        return serverHost + ":" + serverPort;
    }

    public String getServerHost() {
        return serverHost;
    }

    public int getServerPort() {
        return serverPort;
    }

    public void connect(String host, int port, PacketListener initialListener) throws IOException {
        closeSocketOnly();
        this.serverHost = host.trim();
        this.serverPort = port;
        this.listener = initialListener;
        this.intentionalClose = false;

        Socket s = new Socket();
        s.connect(new InetSocketAddress(this.serverHost, this.serverPort), CONNECT_TIMEOUT_MS);
        s.setTcpNoDelay(true);
        s.setKeepAlive(true);

        this.socket = s;
        this.reader = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
        this.connected = true;

        Thread readerThread = new Thread(this::listenLoop, "HR-ClientSocketReader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    private void listenLoop() {
        String disconnectReason = "Mất kết nối tới TCP Server.";
        try {
            String line;
            while (connected && (line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                try {
                    Packet packet = Packet.fromJson(line);
                    if (packet != null) {
                        dispatchPacketToUi(packet);
                    }
                } catch (Exception parseEx) {
                    // Bỏ qua dòng không hợp lệ để không làm gãy luồng đọc
                }
            }
            if (!intentionalClose) {
                disconnectReason = "Server đã đóng kết nối.";
            }
        } catch (IOException ioe) {
            if (!intentionalClose) {
                disconnectReason = "Ngắt kết nối mạng với Server: " + ioe.getMessage();
            }
        } finally {
            boolean wasIntentional = this.intentionalClose;
            connected = false;
            closeSocketOnly();
            String finalReason = disconnectReason;
            SwingUtilities.invokeLater(() -> {
                PacketListener current = this.listener;
                if (current != null) {
                    current.onDisconnected(finalReason, wasIntentional);
                }
            });
        }
    }

    private void dispatchPacketToUi(Packet packet) {
        SwingUtilities.invokeLater(() -> {
            PacketListener current = this.listener;
            if (current != null) {
                current.onPacketReceived(packet);
            }
        });
    }

    public boolean sendPacket(Packet packet) {
        if (!isConnected() || packet == null) {
            return false;
        }
        String jsonLine = packet.toJson();
        synchronized (writeLock) {
            if (writer != null && connected) {
                writer.println(jsonLine);
                writer.flush();
                return !writer.checkError();
            }
        }
        return false;
    }

    public void logoutAndDisconnect() {
        this.intentionalClose = true;
        if (isConnected()) {
            sendPacket(Packet.ok(PacketType.LOGOUT_REQ, "Client chủ động đăng xuất."));
        }
        this.connected = false;
        closeSocketOnly();
    }

    public void disconnectQuietly() {
        this.intentionalClose = true;
        this.connected = false;
        closeSocketOnly();
    }

    private void closeSocketOnly() {
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }
}
