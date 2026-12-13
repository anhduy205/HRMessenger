package com.hrmessenger.server;

import com.hrmessenger.common.Packet;
import com.hrmessenger.common.PacketType;
import com.hrmessenger.common.Role;
import com.hrmessenger.common.UserDTO;
import com.hrmessenger.server.dao.ConversationDAO;
import com.hrmessenger.server.dao.KeyDAO;
import com.hrmessenger.server.dao.MessageDAO;
import com.hrmessenger.server.dao.UserDAO;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Nhân điều phối TCP Socket Server thuần (ServerSocket + ExecutorService + ConcurrentHashMap).
 * Định tuyến gói tin bản mã thread-safe, quản lý phiên đăng nhập và đồng bộ trạng thái Online.
 */
public class ServerEngine {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ConcurrentHashMap<Integer, ClientHandler> onlineClients = new ConcurrentHashMap<>();
    private final Set<ClientHandler> activeConnections = ConcurrentHashMap.newKeySet();
    private final AtomicInteger workerSeq = new AtomicInteger(1);

    private final UserDAO userDAO = new UserDAO();
    private final ConversationDAO conversationDAO = new ConversationDAO();
    private final KeyDAO keyDAO = new KeyDAO();
    private final MessageDAO messageDAO = new MessageDAO();

    private volatile ServerCallback callback;
    private volatile ServerSocket serverSocket;
    private volatile ExecutorService clientExecutor;
    private volatile boolean running = false;
    private volatile int currentPort = 9999;

    public ServerEngine(ServerCallback callback) {
        this.callback = callback;
    }

    public void setCallback(ServerCallback callback) {
        this.callback = callback;
    }

    public boolean isRunning() {
        return running;
    }

    public synchronized void start(int port) throws IOException {
        if (running) {
            return;
        }
        this.currentPort = port;
        this.serverSocket = new ServerSocket(port);
        this.clientExecutor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "HR-ClientWorker-" + workerSeq.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
        this.running = true;

        logSystem("INFO", "TCP Server đã khởi động và đang lắng nghe tại cổng " + port);
        notifyServerState(true, port, "Đang chạy (Port " + port + ")");

        Thread acceptThread = new Thread(this::acceptLoop, "HR-ServerAcceptThread");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                clientSocket.setTcpNoDelay(true);
                clientSocket.setKeepAlive(true);

                ClientHandler handler = new ClientHandler(clientSocket, this);
                activeConnections.add(handler);
                ExecutorService pool = this.clientExecutor;
                if (pool != null && !pool.isShutdown()) {
                    pool.submit(handler);
                } else {
                    handler.closeQuietly();
                }
            } catch (SocketException se) {
                if (running) {
                    logSystem("WARN", "Socket accept kết thúc: " + se.getMessage());
                }
                break;
            } catch (IOException ioe) {
                if (running) {
                    logSystem("ERROR", "Lỗi chấp nhận kết nối Client: " + ioe.getMessage());
                }
            }
        }
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;

        Packet shutdownNotice = Packet.ok(PacketType.FORCE_LOGOUT,
                "Server đã dừng hoạt động theo lệnh của quản trị viên.");
        shutdownNotice.putString("reason", "SERVER_STOPPED");

        for (ClientHandler handler : onlineClients.values()) {
            handler.sendPacket(shutdownNotice);
        }

        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }

        for (ClientHandler handler : activeConnections) {
            handler.closeQuietly();
        }
        activeConnections.clear();
        onlineClients.clear();

        if (clientExecutor != null) {
            clientExecutor.shutdownNow();
            clientExecutor = null;
        }

        notifyOnlineUsersChanged();
        logSystem("INFO", "TCP Server tại cổng " + currentPort + " đã dừng an toàn.");
        notifyServerState(false, currentPort, "Đã dừng");
    }

    /**
     * Đăng ký phiên đăng nhập mới; nếu tài khoản đang có phiên cũ thì ngắt phiên cũ an toàn.
     */
    public void registerAuthenticatedClient(UserDTO user, ClientHandler newHandler) {
        ClientHandler previous = onlineClients.put(user.getUserId(), newHandler);
        if (previous != null && previous != newHandler) {
            logSystem("WARN", "Phát hiện đăng nhập trùng tài khoản @" + user.getUsername()
                    + " — Ngắt phiên cũ tại " + previous.getRemoteEndpoint());
            Packet kickPacket = Packet.ok(PacketType.FORCE_LOGOUT,
                    "Tài khoản của bạn vừa đăng nhập ở một thiết bị/cửa sổ khác. Phiên cũ đã được ngắt an toàn.");
            kickPacket.putString("reason", "DUPLICATE_SESSION");
            previous.sendPacket(kickPacket);
            previous.closeQuietly();
        }

        logSystem("INFO", "Đăng nhập thành công: " + user.getFullName()
                + " (@" + user.getUsername() + ", vai trò: " + user.getRole() + ") từ " + newHandler.getRemoteEndpoint());
        notifyOnlineUsersChanged();
    }

    /**
     * Dọn dẹp phiên kết nối khi Client đăng xuất hoặc ngắt kết nối đột ngột.
     * Sử dụng remove(key, value) nguyên tử của ConcurrentHashMap để tránh xóa nhầm phiên mới.
     */
    public void unregisterClient(ClientHandler handler) {
        activeConnections.remove(handler);
        UserDTO user = handler.getCurrentUser();
        if (user != null) {
            boolean removed = onlineClients.remove(user.getUserId(), handler);
            if (removed) {
                logSystem("INFO", "Người dùng thoát kết nối: @" + user.getUsername()
                        + " (" + handler.getRemoteEndpoint() + ")");
                notifyOnlineUsersChanged();
                broadcastUserListToAll();
            }
        }
    }

    public boolean isUserOnline(int userId) {
        return onlineClients.containsKey(userId);
    }

    public ClientHandler getOnlineHandler(int userId) {
        return onlineClients.get(userId);
    }

    /**
     * Ngắt phiên ngay lập tức nếu HR_MANAGER khóa tài khoản đang Online.
     */
    public void kickUserIfOnline(int userId, String reasonMessage) {
        ClientHandler handler = onlineClients.remove(userId);
        if (handler != null) {
            Packet kick = Packet.ok(PacketType.FORCE_LOGOUT, reasonMessage);
            kick.putString("reason", "ACCOUNT_LOCKED");
            handler.sendPacket(kick);
            handler.closeQuietly();
            logSystem("WARN", "Đã ngắt phiên trực tuyến của userId=" + userId + " do bị khóa tài khoản.");
            notifyOnlineUsersChanged();
        }
    }

    /**
     * Cập nhật ngay vai trò RBAC trên phiên đang Online khi HR_MANAGER đổi vai trò.
     */
    public void updateOnlineUserRoleIfPresent(int userId, Role newRole) {
        ClientHandler handler = onlineClients.get(userId);
        if (handler != null && handler.getCurrentUser() != null) {
            handler.getCurrentUser().setRole(newRole);
            notifyOnlineUsersChanged();
        }
    }

    /**
     * Tải toàn bộ danh sách nhân sự từ CSDL kèm cờ trạng thái Online thời gian thực.
     */
    public List<UserDTO> buildDirectoryWithOnlineStatus() throws SQLException {
        List<UserDTO> users = userDAO.findAllUsers();
        for (UserDTO u : users) {
            u.setOnline(onlineClients.containsKey(u.getUserId()));
        }
        return users;
    }

    /**
     * Phát sóng danh bạ + trạng thái Online/Offline/Role mới nhất tới toàn bộ Client đang kết nối.
     */
    public void broadcastUserListToAll() {
        if (!running || onlineClients.isEmpty()) {
            return;
        }
        try {
            List<UserDTO> directory = buildDirectoryWithOnlineStatus();
            Packet updatePkt = Packet.ok(PacketType.USER_LIST_UPDATE, "Cập nhật danh bạ nhân sự");
            updatePkt.putObject("contacts", directory);

            for (ClientHandler handler : onlineClients.values()) {
                handler.sendPacket(updatePkt);
            }
        } catch (SQLException e) {
            logSystem("ERROR", "Không thể tải danh bạ để broadcast: " + e.getMessage());
        }
    }

    public void notifyOnlineUsersChanged() {
        ServerCallback cb = this.callback;
        if (cb == null) {
            return;
        }
        List<ServerCallback.OnlineSessionInfo> list = new ArrayList<>();
        for (ClientHandler handler : onlineClients.values()) {
            UserDTO u = handler.getCurrentUser();
            if (u != null) {
                list.add(new ServerCallback.OnlineSessionInfo(
                        u.getUserId(),
                        u.getUsername(),
                        u.getFullName(),
                        u.getRole(),
                        handler.getRemoteEndpoint(),
                        handler.getConnectedAt()
                ));
            }
        }
        list.sort(Comparator.comparingInt(ServerCallback.OnlineSessionInfo::getUserId));
        cb.onOnlineUsersChanged(list);
    }

    public void logPacket(String direction, String endpoint, PacketType type, String maskedRawJson) {
        ServerCallback cb = this.callback;
        if (cb != null) {
            cb.onPacketLogged(LocalTime.now().format(TIME_FMT), direction, endpoint, type, maskedRawJson);
        }
    }

    public void logSystem(String level, String message) {
        ServerCallback cb = this.callback;
        if (cb != null) {
            cb.onSystemLog(LocalTime.now().format(TIME_FMT), level, message);
        }
    }

    private void notifyServerState(boolean isRunning, int port, String msg) {
        ServerCallback cb = this.callback;
        if (cb != null) {
            cb.onServerStateChanged(isRunning, port, msg);
        }
    }

    public UserDAO getUserDAO() {
        return userDAO;
    }

    public ConversationDAO getConversationDAO() {
        return conversationDAO;
    }

    public KeyDAO getKeyDAO() {
        return keyDAO;
    }

    public MessageDAO getMessageDAO() {
        return messageDAO;
    }
}
