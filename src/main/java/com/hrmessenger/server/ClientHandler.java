package com.hrmessenger.server;

import com.google.gson.JsonSyntaxException;
import com.hrmessenger.common.ConversationPayloadDTO;
import com.hrmessenger.common.JsonUtil;
import com.hrmessenger.common.KeyDTO;
import com.hrmessenger.common.MessageDTO;
import com.hrmessenger.common.Packet;
import com.hrmessenger.common.PacketType;
import com.hrmessenger.common.PermissionChecker;
import com.hrmessenger.common.Role;
import com.hrmessenger.common.UserDTO;
import com.hrmessenger.server.dao.UserDAO;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Luồng phục vụ riêng cho từng kết nối TCP Client.
 * Thực thi kiểm tra phân quyền RBAC nghiêm ngặt, lưu bản mã vào SQL Server và định tuyến thời gian thực.
 */
public class ClientHandler implements Runnable {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Socket socket;
    private final ServerEngine engine;
    private final String remoteEndpoint;
    private final String connectedAt;
    private final Object writerLock = new Object();

    private BufferedReader reader;
    private PrintWriter writer;
    private volatile UserDTO currentUser;
    private volatile boolean closed = false;

    public ClientHandler(Socket socket, ServerEngine engine) {
        this.socket = socket;
        this.engine = engine;
        this.remoteEndpoint = socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
        this.connectedAt = LocalTime.now().format(TIME_FMT);
    }

    @Override
    public void run() {
        try {
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            String rawLine;
            while (!closed && (rawLine = reader.readLine()) != null) {
                rawLine = rawLine.trim();
                if (rawLine.isEmpty()) {
                    continue;
                }
                processIncomingJson(rawLine);
            }
        } catch (SocketException se) {
            if (!closed) {
                engine.logSystem("INFO", "Kết nối đóng đột ngột từ " + describeActor() + " (" + se.getMessage() + ")");
            }
        } catch (IOException ioe) {
            if (!closed) {
                engine.logSystem("WARN", "Lỗi đọc luồng Socket từ " + describeActor() + ": " + ioe.getMessage());
            }
        } finally {
            closeQuietly();
            engine.unregisterClient(this);
        }
    }

    private void processIncomingJson(String rawLine) {
        Packet packet;
        try {
            packet = Packet.fromJson(rawLine);
        } catch (JsonSyntaxException ex) {
            engine.logPacket("IN", describeActor(), PacketType.ERROR, rawLine);
            sendPacket(Packet.error(PacketType.ERROR, "Định dạng gói tin JSON không hợp lệ."));
            return;
        }

        if (packet == null || packet.getType() == null) {
            sendPacket(Packet.error(PacketType.ERROR, "Thiếu trường 'type' trong gói tin JSON."));
            return;
        }

        engine.logPacket("IN", describeActor(), packet.getType(), JsonUtil.maskSensitiveFieldsForLog(rawLine));

        try {
            switch (packet.getType()) {
                case LOGIN_REQ -> handleLogin(packet);
                case LOGOUT_REQ -> {
                    engine.logSystem("INFO", "Client chủ động đăng xuất: " + describeActor());
                    closeQuietly();
                }
                case OPEN_CONVERSATION_REQ -> handleOpenConversation(packet);
                case SEND_MESSAGE -> handleSendMessage(packet);
                case ROTATE_KEY_REQ -> handleRotateKey(packet);
                case ADMIN_LIST_USERS_REQ -> handleAdminListUsers();
                case ADMIN_CREATE_USER_REQ -> handleAdminCreateUser(packet);
                case ADMIN_TOGGLE_ACTIVE_REQ -> handleAdminToggleActive(packet);
                case ADMIN_CHANGE_ROLE_REQ -> handleAdminChangeRole(packet);
                case ADMIN_ROTATE_KEY_REQ -> handleAdminRotateConversationKey(packet);
                default -> sendPacket(Packet.error(PacketType.ERROR,
                        "Server không hỗ trợ loại gói tin yêu cầu: " + packet.getType()));
            }
        } catch (SQLException sqlEx) {
            engine.logSystem("ERROR", "Lỗi SQL Server khi xử lý " + packet.getType() + ": " + sqlEx.getMessage());
            sendPacket(Packet.error(PacketType.ERROR, "Lỗi truy xuất CSDL SQL Server: " + sqlEx.getMessage()));
        } catch (Exception ex) {
            engine.logSystem("ERROR", "Lỗi xử lý gói " + packet.getType() + ": " + ex.getMessage());
            sendPacket(Packet.error(PacketType.ERROR, "Lỗi xử lý tại Server: " + ex.getMessage()));
        }
    }

    private void handleLogin(Packet packet) throws SQLException {
        String username = packet.getString("username");
        String password = packet.getString("password");

        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            sendPacket(Packet.error(PacketType.LOGIN_RES, "Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu."));
            return;
        }

        UserDAO.AuthResult auth = engine.getUserDAO().authenticate(username, password);
        switch (auth.getStatus()) {
            case INVALID_CREDENTIALS -> {
                engine.logSystem("WARN", "Đăng nhập thất bại (sai thông tin) cho username='" + username + "' từ " + remoteEndpoint);
                sendPacket(Packet.error(PacketType.LOGIN_RES, "Tên đăng nhập hoặc mật khẩu không chính xác."));
            }
            case ACCOUNT_LOCKED -> {
                engine.logSystem("WARN", "Từ chối đăng nhập tài khoản bị khóa: @" + username);
                sendPacket(Packet.error(PacketType.LOGIN_RES,
                        "Tài khoản '" + username + "' đang bị khóa (is_active = 0). Vui lòng liên hệ Trưởng phòng Nhân sự."));
            }
            case SUCCESS -> {
                UserDTO user = auth.getUser();
                user.setOnline(true);
                this.currentUser = user;

                // Đăng ký phiên trước khi lấy danh bạ để danh bạ có trạng thái online chính xác
                engine.registerAuthenticatedClient(user, this);

                List<UserDTO> directory = engine.buildDirectoryWithOnlineStatus();
                Packet res = Packet.ok(PacketType.LOGIN_RES, "Đăng nhập thành công. Xin chào " + user.getFullName() + "!");
                res.putObject("user", user);
                res.putObject("contacts", directory);
                sendPacket(res);

                // Phát sóng trạng thái Online mới tới toàn bộ Client đang kết nối
                engine.broadcastUserListToAll();
            }
        }
    }

    private void handleOpenConversation(Packet packet) throws SQLException {
        if (!ensureAuthenticated()) {
            return;
        }
        Integer targetUserId = packet.getInt("targetUserId");
        if (targetUserId == null || targetUserId == currentUser.getUserId()) {
            sendPacket(Packet.error(PacketType.ERROR, "Người nhận hội thoại không hợp lệ."));
            return;
        }

        UserDTO targetUser = engine.getUserDAO().findById(targetUserId);
        if (targetUser == null) {
            sendPacket(Packet.error(PacketType.ERROR, "Không tìm thấy người dùng mục tiêu trong hệ thống."));
            return;
        }

        // Kiểm tra phân quyền RBAC nghiêm ngặt tại Server
        if (!PermissionChecker.canChat(currentUser.getRole(), targetUser.getRole())) {
            String denialMsg = PermissionChecker.explainChatDenial(currentUser.getRole(), targetUser.getRole());
            engine.logSystem("WARN", "CHẶN PHÂN QUYỀN RBAC: @" + currentUser.getUsername()
                    + " (" + currentUser.getRole() + ") cố mở hội thoại với @"
                    + targetUser.getUsername() + " (" + targetUser.getRole() + ")");
            sendPacket(Packet.permissionDenied(denialMsg, "OPEN_CONVERSATION", targetUserId));
            return;
        }

        int convId = engine.getConversationDAO().getOrCreateConversationId(currentUser.getUserId(), targetUserId);
        KeyDTO activeKey = engine.getKeyDAO().getOrCreateActiveKey(convId, currentUser.getUserId());
        List<KeyDTO> keyHistory = engine.getKeyDAO().getKeyHistory(convId);
        List<MessageDTO> encryptedMessages = engine.getMessageDAO().getMessagesByConversation(convId);
        targetUser.setOnline(engine.isUserOnline(targetUserId));

        ConversationPayloadDTO payloadDto = new ConversationPayloadDTO(
                convId, targetUser, activeKey, keyHistory, encryptedMessages
        );

        Packet res = Packet.ok(PacketType.OPEN_CONVERSATION_RES,
                "Đã tải hội thoại bảo mật (AES-256-CBC, " + activeKey.getVersionLabel() + ")");
        res.putObject("conversation", payloadDto);
        sendPacket(res);
    }

    private void handleSendMessage(Packet packet) throws SQLException {
        if (!ensureAuthenticated()) {
            return;
        }

        Integer convId = packet.getInt("convId");
        Integer receiverId = packet.getInt("receiverId");
        Integer keyId = packet.getInt("keyId");
        String ciphertextBase64 = packet.getString("ciphertextBase64");
        String ivBase64 = packet.getString("ivBase64");

        if (convId == null || receiverId == null || keyId == null
                || ciphertextBase64 == null || ciphertextBase64.isBlank()
                || ivBase64 == null || ivBase64.isBlank()) {
            sendPacket(Packet.error(PacketType.ERROR,
                    "Gói tin SEND_MESSAGE thiếu thông tin bắt buộc (convId, receiverId, keyId, ciphertextBase64, ivBase64)."));
            return;
        }

        UserDTO receiver = engine.getUserDAO().findById(receiverId);
        if (receiver == null) {
            sendPacket(Packet.error(PacketType.ERROR, "Người nhận không tồn tại."));
            return;
        }
        if (!receiver.isActive()) {
            sendPacket(Packet.error(PacketType.ERROR,
                    "Tài khoản người nhận (@" + receiver.getUsername() + ") hiện đang bị khóa, không thể gửi tin nhắn."));
            return;
        }

        // Kiểm tra phân quyền RBAC nghiêm ngặt tại Server trước khi lưu hoặc định tuyến
        if (!PermissionChecker.canChat(currentUser.getRole(), receiver.getRole())) {
            String denialMsg = PermissionChecker.explainChatDenial(currentUser.getRole(), receiver.getRole());
            engine.logSystem("WARN", "CHẶN PHÂN QUYỀN RBAC (SEND_MESSAGE): @" + currentUser.getUsername()
                    + " -> @" + receiver.getUsername());
            sendPacket(Packet.permissionDenied(denialMsg, "SEND_MESSAGE", receiverId));
            return;
        }

        // Xác minh convId đúng là hội thoại của 2 người dùng này
        if (!engine.getConversationDAO().isParticipant(convId, currentUser.getUserId())
                || !engine.getConversationDAO().isParticipant(convId, receiverId)) {
            sendPacket(Packet.permissionDenied("Bạn không thuộc hội thoại convId=" + convId, "SEND_MESSAGE", receiverId));
            return;
        }

        // Xác minh keyId thuộc đúng hội thoại convId
        KeyDTO usedKey = engine.getKeyDAO().findById(keyId);
        if (usedKey == null || usedKey.getConvId() != convId) {
            sendPacket(Packet.error(PacketType.ERROR, "Khóa mã hóa keyId=" + keyId + " không hợp lệ cho hội thoại này."));
            return;
        }

        // Server CHỈ lưu thẳng bản mã (ciphertextBase64 + ivBase64 + keyId) vào SQL Server
        MessageDTO savedEncryptedMsg = engine.getMessageDAO().insertEncryptedMessage(
                convId, currentUser.getUserId(), receiverId, keyId, ciphertextBase64, ivBase64
        );

        // Gửi ACK cho người gửi
        Packet ack = Packet.ok(PacketType.SEND_MESSAGE_ACK, "Đã lưu bản mã và định tuyến an toàn.");
        ack.putObject("messageDto", savedEncryptedMsg);
        sendPacket(ack);

        // Định tuyến nguyên bản mã sang người nhận nếu đang Online
        ClientHandler receiverHandler = engine.getOnlineHandler(receiverId);
        if (receiverHandler != null) {
            Packet forward = Packet.ok(PacketType.RECEIVE_MESSAGE, "Tin nhắn mã hóa mới từ " + currentUser.getFullName());
            forward.putObject("messageDto", savedEncryptedMsg);
            receiverHandler.sendPacket(forward);
        }
    }

    private void handleRotateKey(Packet packet) throws SQLException {
        if (!ensureAuthenticated()) {
            return;
        }

        Integer convId = packet.getInt("convId");
        if (convId == null) {
            sendPacket(Packet.error(PacketType.ERROR, "Thiếu mã hội thoại (convId) cần xoay khóa."));
            return;
        }

        if (!PermissionChecker.canRotateKey(currentUser.getRole())) {
            engine.logSystem("WARN", "CHẶN PHÂN QUYỀN RBAC (ROTATE_KEY): @" + currentUser.getUsername()
                    + " (" + currentUser.getRole() + ") không có quyền xoay khóa AES.");
            sendPacket(Packet.permissionDenied(
                    "Từ chối phân quyền (RBAC): Chỉ cán bộ phòng Nhân sự (HR_MANAGER hoặc HR_STAFF) mới được phép xoay khóa AES.",
                    "ROTATE_KEY", null));
            return;
        }

        int[] participants = engine.getConversationDAO().getParticipants(convId);
        if (participants == null) {
            sendPacket(Packet.error(PacketType.ERROR, "Không tìm thấy hội thoại convId=" + convId));
            return;
        }

        boolean isMember = (participants[0] == currentUser.getUserId() || participants[1] == currentUser.getUserId());
        if (!isMember && !PermissionChecker.canRotateAnyConversationKey(currentUser.getRole())) {
            sendPacket(Packet.permissionDenied("Bạn không có quyền xoay khóa hội thoại của người khác.", "ROTATE_KEY", null));
            return;
        }

        KeyDTO newKey = engine.getKeyDAO().rotateKey(convId, currentUser.getUserId());
        String actorDesc = currentUser.getFullName() + " (" + currentUser.getRole() + ")";

        engine.logSystem("INFO", "XOAY KHÓA AES thành công cho convId=" + convId
                + " -> " + newKey.getVersionLabel() + " (keyId=" + newKey.getKeyId() + ") bởi " + actorDesc);

        Packet rotatedEvent = Packet.ok(PacketType.KEY_ROTATED,
                "Đã xoay khóa bảo mật sang " + newKey.getVersionLabel() + " bởi " + actorDesc);
        rotatedEvent.putInt("convId", convId);
        rotatedEvent.putString("rotatedBy", actorDesc);
        rotatedEvent.putObject("newKey", newKey);

        // Đẩy thông báo khóa mới cho cả 2 thành viên hội thoại nếu đang Online
        ClientHandler h1 = engine.getOnlineHandler(participants[0]);
        ClientHandler h2 = engine.getOnlineHandler(participants[1]);
        if (h1 != null) {
            h1.sendPacket(rotatedEvent);
        }
        if (h2 != null && h2 != h1) {
            h2.sendPacket(rotatedEvent);
        }
        if (!isMember) {
            sendPacket(rotatedEvent);
        }
    }

    private void handleAdminListUsers() throws SQLException {
        if (!ensureAdminPermission("ADMIN_LIST_USERS")) {
            return;
        }
        List<UserDTO> allUsers = engine.buildDirectoryWithOnlineStatus();
        Packet res = Packet.ok(PacketType.ADMIN_ACTION_RES, "Đã tải danh sách tài khoản nhân sự.");
        res.putString("action", "LIST_USERS");
        res.putObject("users", allUsers);
        sendPacket(res);
    }

    private void handleAdminCreateUser(Packet packet) throws SQLException {
        if (!ensureAdminPermission("ADMIN_CREATE_USER")) {
            return;
        }

        String username = packet.getString("username");
        String fullName = packet.getString("fullName");
        String password = packet.getString("password");
        String roleStr = packet.getString("role");
        String department = packet.getString("department");

        if (username == null || !username.trim().matches("^[a-zA-Z0-9_.-]{3,30}$")) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES,
                    "Username phải dài 3-30 ký tự, chỉ gồm chữ cái không dấu, số hoặc dấu gạch dưới."));
            return;
        }
        if (fullName == null || fullName.isBlank()) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Họ và tên nhân sự không được để trống."));
            return;
        }
        if (password == null || password.length() < 4) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Mật khẩu phải có ít nhất 4 ký tự."));
            return;
        }

        Role role;
        try {
            role = Role.fromString(roleStr);
        } catch (IllegalArgumentException e) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Vai trò RBAC không hợp lệ."));
            return;
        }

        if (engine.getUserDAO().findByUsername(username) != null) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES,
                    "Tên đăng nhập '" + username.trim() + "' đã tồn tại trong hệ thống."));
            return;
        }

        UserDTO created = engine.getUserDAO().createUser(username, fullName, password, role, department);
        engine.logSystem("INFO", "QUẢN TRỊ: @" + currentUser.getUsername()
                + " đã tạo tài khoản mới @" + created.getUsername() + " (" + created.getRole() + ")");

        engine.broadcastUserListToAll();

        Packet res = Packet.ok(PacketType.ADMIN_ACTION_RES,
                "Đã tạo tài khoản @" + created.getUsername() + " (" + created.getRole() + ") thành công!");
        res.putString("action", "CREATE_USER");
        res.putObject("users", engine.buildDirectoryWithOnlineStatus());
        sendPacket(res);
    }

    private void handleAdminToggleActive(Packet packet) throws SQLException {
        if (!ensureAdminPermission("ADMIN_TOGGLE_ACTIVE")) {
            return;
        }

        Integer targetUserId = packet.getInt("targetUserId");
        Boolean active = packet.getBoolean("active");
        if (targetUserId == null || active == null) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Thiếu thông tin targetUserId hoặc trạng thái active."));
            return;
        }
        if (targetUserId == currentUser.getUserId()) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Không thể tự khóa tài khoản HR_MANAGER đang đăng nhập."));
            return;
        }

        UserDTO target = engine.getUserDAO().findById(targetUserId);
        if (target == null) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Không tìm thấy người dùng cần cập nhật."));
            return;
        }

        engine.getUserDAO().updateActiveStatus(targetUserId, active);
        if (!active) {
            engine.kickUserIfOnline(targetUserId,
                    "Tài khoản của bạn đã bị khóa bởi Trưởng phòng Nhân sự (" + currentUser.getFullName() + ").");
        }
        engine.broadcastUserListToAll();

        String stateText = active ? "MỞ KHÓA" : "KHÓA";
        engine.logSystem("INFO", "QUẢN TRỊ: @" + currentUser.getUsername() + " đã " + stateText
                + " tài khoản @" + target.getUsername());

        Packet res = Packet.ok(PacketType.ADMIN_ACTION_RES,
                "Đã " + stateText.toLowerCase() + " tài khoản @" + target.getUsername() + " thành công.");
        res.putString("action", "TOGGLE_ACTIVE");
        res.putObject("users", engine.buildDirectoryWithOnlineStatus());
        sendPacket(res);
    }

    private void handleAdminChangeRole(Packet packet) throws SQLException {
        if (!ensureAdminPermission("ADMIN_CHANGE_ROLE")) {
            return;
        }

        Integer targetUserId = packet.getInt("targetUserId");
        String newRoleStr = packet.getString("newRole");
        if (targetUserId == null || newRoleStr == null) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Thiếu thông tin targetUserId hoặc newRole."));
            return;
        }
        if (targetUserId == currentUser.getUserId()) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Không thể tự hạ quyền của chính mình."));
            return;
        }

        Role newRole;
        try {
            newRole = Role.fromString(newRoleStr);
        } catch (IllegalArgumentException e) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Vai trò mới không hợp lệ."));
            return;
        }

        UserDTO target = engine.getUserDAO().findById(targetUserId);
        if (target == null) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Không tìm thấy tài khoản mục tiêu."));
            return;
        }

        engine.getUserDAO().updateRole(targetUserId, newRole);
        engine.updateOnlineUserRoleIfPresent(targetUserId, newRole);
        engine.broadcastUserListToAll();

        engine.logSystem("INFO", "QUẢN TRỊ: @" + currentUser.getUsername()
                + " đổi vai trò của @" + target.getUsername() + " từ " + target.getRole() + " -> " + newRole);

        Packet res = Packet.ok(PacketType.ADMIN_ACTION_RES,
                "Đã cập nhật vai trò của @" + target.getUsername() + " sang " + newRole + ".");
        res.putString("action", "CHANGE_ROLE");
        res.putObject("users", engine.buildDirectoryWithOnlineStatus());
        sendPacket(res);
    }

    private void handleAdminRotateConversationKey(Packet packet) throws SQLException {
        if (!ensureAdminPermission("ADMIN_ROTATE_KEY")) {
            return;
        }

        Integer userAId = packet.getInt("userAId");
        Integer userBId = packet.getInt("userBId");
        if (userAId == null || userBId == null || userAId.equals(userBId)) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Vui lòng chọn 2 tài khoản khác nhau để xoay khóa hội thoại."));
            return;
        }

        UserDTO userA = engine.getUserDAO().findById(userAId);
        UserDTO userB = engine.getUserDAO().findById(userBId);
        if (userA == null || userB == null) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES, "Không tìm thấy người dùng được chọn."));
            return;
        }

        if (!PermissionChecker.canChat(userA.getRole(), userB.getRole())) {
            sendPacket(Packet.error(PacketType.ADMIN_ACTION_RES,
                    "Hai tài khoản EMPLOYEE không được phép có hội thoại với nhau theo chính sách RBAC."));
            return;
        }

        int convId = engine.getConversationDAO().getOrCreateConversationId(userAId, userBId);
        KeyDTO newKey = engine.getKeyDAO().rotateKey(convId, currentUser.getUserId());
        String actorDesc = currentUser.getFullName() + " (HR_MANAGER)";

        Packet rotatedEvent = Packet.ok(PacketType.KEY_ROTATED,
                "HR_MANAGER đã xoay khóa hội thoại sang " + newKey.getVersionLabel());
        rotatedEvent.putInt("convId", convId);
        rotatedEvent.putString("rotatedBy", actorDesc);
        rotatedEvent.putObject("newKey", newKey);

        ClientHandler hA = engine.getOnlineHandler(userAId);
        ClientHandler hB = engine.getOnlineHandler(userBId);
        if (hA != null) {
            hA.sendPacket(rotatedEvent);
        }
        if (hB != null && hB != hA) {
            hB.sendPacket(rotatedEvent);
        }

        engine.logSystem("INFO", "QUẢN TRỊ XOAY KHÓA: Hội thoại (@" + userA.getUsername()
                + " <-> @" + userB.getUsername() + ") -> " + newKey.getVersionLabel());

        Packet res = Packet.ok(PacketType.ADMIN_ACTION_RES,
                "Đã xoay khóa AES cho hội thoại @" + userA.getUsername() + " <-> @" + userB.getUsername()
                        + " lên " + newKey.getVersionLabel() + " thành công!");
        res.putString("action", "ADMIN_ROTATE_KEY");
        res.putObject("users", engine.buildDirectoryWithOnlineStatus());
        sendPacket(res);
    }

    private boolean ensureAuthenticated() {
        if (currentUser == null) {
            sendPacket(Packet.error(PacketType.ERROR, "Phiên làm việc chưa được xác thực. Vui lòng đăng nhập."));
            return false;
        }
        return true;
    }

    private boolean ensureAdminPermission(String attemptedAction) {
        if (!ensureAuthenticated()) {
            return false;
        }
        if (!PermissionChecker.canManageUsers(currentUser.getRole())) {
            engine.logSystem("WARN", "CHẶN PHÂN QUYỀN QUẢN TRỊ: @" + currentUser.getUsername()
                    + " (" + currentUser.getRole() + ") cố gọi " + attemptedAction);
            sendPacket(Packet.permissionDenied(
                    "Từ chối phân quyền (RBAC): Chỉ Trưởng phòng Nhân sự (HR_MANAGER) mới có quyền quản trị hệ thống.",
                    attemptedAction, null));
            return false;
        }
        return true;
    }

    public void sendPacket(Packet packet) {
        if (closed || packet == null) {
            return;
        }
        String jsonLine = packet.toJson();
        synchronized (writerLock) {
            if (writer != null && !closed) {
                writer.println(jsonLine);
                writer.flush();
            }
        }
        engine.logPacket("OUT", describeActor(), packet.getType(), JsonUtil.maskSensitiveFieldsForLog(jsonLine));
    }

    public void closeQuietly() {
        closed = true;
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }

    private String describeActor() {
        UserDTO u = this.currentUser;
        if (u != null) {
            return "@" + u.getUsername() + " [" + u.getRole() + "] (" + remoteEndpoint + ")";
        }
        return remoteEndpoint;
    }

    public UserDTO getCurrentUser() {
        return currentUser;
    }

    public String getRemoteEndpoint() {
        return remoteEndpoint;
    }

    public String getConnectedAt() {
        return connectedAt;
    }
}
