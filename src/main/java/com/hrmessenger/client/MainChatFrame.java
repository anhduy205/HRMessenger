package com.hrmessenger.client;

import com.google.gson.reflect.TypeToken;
import com.hrmessenger.common.ConversationPayloadDTO;
import com.hrmessenger.common.CryptoUtil;
import com.hrmessenger.common.KeyDTO;
import com.hrmessenger.common.MessageDTO;
import com.hrmessenger.common.Packet;
import com.hrmessenger.common.PacketType;
import com.hrmessenger.common.PermissionChecker;
import com.hrmessenger.common.UserDTO;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Rectangle;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Màn hình Nhắn tin Bảo mật Chính (MainChatFrame - Swing thuần code + FlatLaf Light).
 * - Mã hóa plaintext ngay tại Client bằng AES/CBC/PKCS5Padding 256-bit + IV ngẫu nhiên 16 byte.
 * - Quản lý kho khóa cục bộ (keyId -> KeyDTO) để giải mã xuyên suốt nhiều phiên bản khóa (Key v1, Key v2...).
 * - Hỗ trợ nút "Xoay khóa AES" và checkbox "Chế độ soi bản mã" hiển thị song song bản rõ & Ciphertext/IV.
 */
public class MainChatFrame extends JFrame implements PacketListener {

    private final ClientSocketService socketService;
    private UserDTO currentUser;
    private List<UserDTO> allDirectoryUsers = new ArrayList<>();

    // Bộ nhớ khóa AES tại Client: keyId -> KeyDTO và convId -> active KeyDTO
    private final Map<Integer, KeyDTO> keyCacheByKeyId = new ConcurrentHashMap<>();
    private final Map<Integer, KeyDTO> activeKeyByConvId = new ConcurrentHashMap<>();

    private Integer currentConvId = null;
    private UserDTO currentPartner = null;
    private final List<MessageDTO> currentMessages = new ArrayList<>();

    // Thành phần Top Bar
    private JLabel lblCurrentUserInfo;
    private JLabel lblCurrentRoleBadge;
    private JLabel lblConnectionBadge;
    private JButton btnAdminPanel;
    private JButton btnLogout;

    // Thành phần Danh bạ bên trái
    private JTextField txtSearchContact;
    private DefaultListModel<UserDTO> contactListModel;
    private JList<UserDTO> lstContacts;
    private boolean updatingContactList = false;

    // Thành phần Khung Chat bên phải
    private JLabel lblPartnerTitle;
    private JLabel lblPartnerRoleBadge;
    private JLabel lblKeyVersionBadge;
    private JButton btnRotateKey;
    private JCheckBox chkInspectCiphertext;

    private ScrollableMessagePanel messagesContainer;
    private JScrollPane messagesScrollPane;

    private JTextField txtMessageInput;
    private JButton btnSend;
    private JLabel lblBottomNotice;

    private UserManagementDialog adminDialog;

    public MainChatFrame(ClientSocketService socketService, UserDTO currentUser, List<UserDTO> initialContacts) {
        this.socketService = socketService;
        this.currentUser = currentUser;
        if (initialContacts != null) {
            this.allDirectoryUsers = new ArrayList<>(initialContacts);
        }

        ThemeConfig.setupLookAndFeel();
        initComponents();
        refreshContactDirectory();

        // Chuyển luồng nhận gói tin từ LoginFrame sang MainChatFrame
        this.socketService.setListener(this);
    }

    private void initComponents() {
        setTitle("HR Messenger — " + currentUser.getFullName()
                + " (@" + currentUser.getUsername() + " | " + currentUser.getRole() + ")");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1040, 660));
        setPreferredSize(new Dimension(1160, 720));

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(ThemeConfig.BG_SLATE);
        root.setBorder(new EmptyBorder(10, 12, 10, 12));

        root.add(buildTopNavigationBar(), BorderLayout.NORTH);
        root.add(buildMainSplitWorkspace(), BorderLayout.CENTER);
        root.add(buildBottomStatusBar(), BorderLayout.SOUTH);

        setContentPane(root);
        pack();
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                performLogout(true);
            }
        });
    }

    private JPanel buildTopNavigationBar() {
        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setBackground(ThemeConfig.SURFACE_WHITE);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemeConfig.BORDER_COLOR, 1, true),
                new EmptyBorder(10, 16, 10, 16)
        ));

        JPanel leftProfile = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftProfile.setOpaque(false);

        JLabel lblAppTag = new JLabel("🔐 HR MESSENGER");
        lblAppTag.setFont(ThemeConfig.FONT_SUBTITLE);
        lblAppTag.setForeground(ThemeConfig.PRIMARY_BLUE);

        lblCurrentUserInfo = new JLabel();
        lblCurrentUserInfo.setFont(ThemeConfig.FONT_BOLD);
        lblCurrentUserInfo.setForeground(ThemeConfig.TEXT_PRIMARY);

        lblCurrentRoleBadge = new JLabel();
        updateOwnHeaderLabels();

        lblConnectionBadge = new JLabel("● TCP " + socketService.getServerEndpoint());
        lblConnectionBadge.setFont(ThemeConfig.FONT_SMALL);
        lblConnectionBadge.setForeground(ThemeConfig.ONLINE_GREEN);
        lblConnectionBadge.setBorder(new EmptyBorder(0, 8, 0, 0));

        leftProfile.add(lblAppTag);
        leftProfile.add(new JLabel("|"));
        leftProfile.add(lblCurrentUserInfo);
        leftProfile.add(lblCurrentRoleBadge);
        leftProfile.add(lblConnectionBadge);

        JPanel rightActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightActions.setOpaque(false);

        btnAdminPanel = ThemeConfig.createPrimaryButton("⚙ Quản trị Nhân sự");
        btnAdminPanel.setVisible(PermissionChecker.canManageUsers(currentUser.getRole()));
        btnAdminPanel.addActionListener(e -> openAdminManagementDialog());

        btnLogout = ThemeConfig.createNeutralButton("Đăng xuất");
        btnLogout.addActionListener(e -> performLogout(false));

        rightActions.add(btnAdminPanel);
        rightActions.add(btnLogout);

        bar.add(leftProfile, BorderLayout.WEST);
        bar.add(rightActions, BorderLayout.EAST);
        return bar;
    }

    private JSplitPane buildMainSplitWorkspace() {
        // Cột trái: Danh bạ nhân sự
        JPanel sidebar = new JPanel(new BorderLayout(0, 8));
        sidebar.setBackground(ThemeConfig.SURFACE_WHITE);
        sidebar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemeConfig.BORDER_COLOR, 1, true),
                new EmptyBorder(10, 10, 10, 10)
        ));

        JPanel sidebarHeader = new JPanel(new BorderLayout(0, 6));
        sidebarHeader.setOpaque(false);

        JLabel lblContactsTitle = new JLabel("Danh bạ Phòng Nhân sự & Nhân viên");
        lblContactsTitle.setFont(ThemeConfig.FONT_SUBTITLE);
        lblContactsTitle.setForeground(ThemeConfig.TEXT_PRIMARY);

        txtSearchContact = new JTextField();
        txtSearchContact.setFont(ThemeConfig.FONT_BODY);
        txtSearchContact.putClientProperty("JTextField.placeholderText", "Tìm theo tên, @username, phòng ban...");
        txtSearchContact.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                refreshContactDirectory();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                refreshContactDirectory();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                refreshContactDirectory();
            }
        });

        sidebarHeader.add(lblContactsTitle, BorderLayout.NORTH);
        sidebarHeader.add(txtSearchContact, BorderLayout.SOUTH);

        contactListModel = new DefaultListModel<>();
        lstContacts = new JList<>(contactListModel);
        lstContacts.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lstContacts.setCellRenderer(new ContactCellRenderer(currentUser.getRole()));
        lstContacts.setBackground(ThemeConfig.SURFACE_WHITE);
        lstContacts.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !updatingContactList) {
                UserDTO selected = lstContacts.getSelectedValue();
                if (selected != null) {
                    requestOpenConversation(selected);
                }
            }
        });

        JScrollPane contactScroll = new JScrollPane(lstContacts);
        contactScroll.setBorder(BorderFactory.createLineBorder(new Color(0xE2, 0xE8, 0xF0)));

        sidebar.add(sidebarHeader, BorderLayout.NORTH);
        sidebar.add(contactScroll, BorderLayout.CENTER);

        // Cột phải: Khung hội thoại 1-1 có mã hóa AES-256
        JPanel chatCard = new JPanel(new BorderLayout(0, 0));
        chatCard.setBackground(ThemeConfig.SURFACE_WHITE);
        chatCard.setBorder(BorderFactory.createLineBorder(ThemeConfig.BORDER_COLOR, 1, true));

        chatCard.add(buildConversationHeader(), BorderLayout.NORTH);
        chatCard.add(buildMessageTimelinePane(), BorderLayout.CENTER);
        chatCard.add(buildComposerBar(), BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, sidebar, chatCard);
        split.setDividerLocation(340);
        split.setResizeWeight(0.28);
        split.setBorder(null);
        return split;
    }

    private JPanel buildConversationHeader() {
        JPanel header = new JPanel(new BorderLayout(10, 6));
        header.setBackground(ThemeConfig.SURFACE_WHITE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, ThemeConfig.BORDER_COLOR),
                new EmptyBorder(10, 14, 10, 14)
        ));

        JPanel partnerInfo = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        partnerInfo.setOpaque(false);

        lblPartnerTitle = new JLabel("Chọn một nhân sự ở danh bạ bên trái để bắt đầu trò chuyện bảo mật");
        lblPartnerTitle.setFont(ThemeConfig.FONT_SUBTITLE);
        lblPartnerTitle.setForeground(ThemeConfig.TEXT_SECONDARY);

        lblPartnerRoleBadge = new JLabel();
        lblPartnerRoleBadge.setVisible(false);

        partnerInfo.add(lblPartnerTitle);
        partnerInfo.add(lblPartnerRoleBadge);

        JPanel cryptoControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        cryptoControls.setOpaque(false);

        lblKeyVersionBadge = new JLabel("🔐 Chưa mở khóa phiên");
        lblKeyVersionBadge.setOpaque(true);
        lblKeyVersionBadge.setFont(ThemeConfig.FONT_BADGE);
        lblKeyVersionBadge.setBackground(ThemeConfig.SKY_LIGHT);
        lblKeyVersionBadge.setForeground(ThemeConfig.PRIMARY_DARK);
        lblKeyVersionBadge.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x7D, 0xD3, 0xFC), 1, true),
                new EmptyBorder(4, 10, 4, 10)
        ));

        btnRotateKey = ThemeConfig.createSecondaryButton("🔄 Xoay khóa AES");
        btnRotateKey.setEnabled(false);
        btnRotateKey.setToolTipText("Sinh phiên bản khóa AES-256 mới (Key vN+1) cho cuộc trò chuyện này");
        btnRotateKey.addActionListener(e -> requestRotateCurrentConversationKey());

        chkInspectCiphertext = new JCheckBox("🔍 Chế độ soi bản mã");
        chkInspectCiphertext.setOpaque(false);
        chkInspectCiphertext.setFont(ThemeConfig.FONT_BOLD);
        chkInspectCiphertext.setForeground(ThemeConfig.PRIMARY_DARK);
        chkInspectCiphertext.setToolTipText("Hiển thị song song tin nhắn đã giải mã và chuỗi Ciphertext + IV + Key version gốc");
        chkInspectCiphertext.addActionListener(e -> renderAllCurrentMessages());

        cryptoControls.add(lblKeyVersionBadge);
        cryptoControls.add(btnRotateKey);
        cryptoControls.add(chkInspectCiphertext);

        header.add(partnerInfo, BorderLayout.WEST);
        header.add(cryptoControls, BorderLayout.EAST);
        return header;
    }

    private JScrollPane buildMessageTimelinePane() {
        messagesContainer = new ScrollableMessagePanel();
        messagesContainer.setLayout(new BoxLayout(messagesContainer, BoxLayout.Y_AXIS));
        messagesContainer.setBackground(ThemeConfig.BG_SLATE);
        messagesContainer.setBorder(new EmptyBorder(14, 16, 14, 16));

        showEmptyConversationPlaceholder();

        messagesScrollPane = new JScrollPane(messagesContainer);
        messagesScrollPane.setBorder(null);
        messagesScrollPane.getVerticalScrollBar().setUnitIncrement(18);
        return messagesScrollPane;
    }

    private JPanel buildComposerBar() {
        JPanel composer = new JPanel(new BorderLayout(10, 0));
        composer.setBackground(ThemeConfig.SURFACE_WHITE);
        composer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, ThemeConfig.BORDER_COLOR),
                new EmptyBorder(10, 14, 10, 14)
        ));

        txtMessageInput = new JTextField();
        txtMessageInput.setFont(ThemeConfig.FONT_BODY);
        txtMessageInput.setEnabled(false);
        txtMessageInput.putClientProperty("JTextField.placeholderText",
                "Nhập nội dung tin nhắn... (sẽ được mã hóa AES-256-CBC + IV ngẫu nhiên ngay tại Client trước khi gửi)");
        txtMessageInput.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    sendEncryptedMessageAction();
                }
            }
        });

        btnSend = ThemeConfig.createPrimaryButton("Gửi tin mã hóa ➤");
        btnSend.setEnabled(false);
        btnSend.addActionListener(e -> sendEncryptedMessageAction());

        composer.add(txtMessageInput, BorderLayout.CENTER);
        composer.add(btnSend, BorderLayout.EAST);
        return composer;
    }

    private JPanel buildBottomStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        lblBottomNotice = new JLabel(
                "Bảo mật đầu cuối cơ bản: Client tự mã hóa AES/CBC/PKCS5Padding (256-bit) • Server chỉ định tuyến và lưu bản mã.");
        lblBottomNotice.setFont(ThemeConfig.FONT_SMALL);
        lblBottomNotice.setForeground(ThemeConfig.TEXT_SECONDARY);
        bar.add(lblBottomNotice, BorderLayout.WEST);
        return bar;
    }

    private void updateOwnHeaderLabels() {
        lblCurrentUserInfo.setText(currentUser.getFullName() + " (@" + currentUser.getUsername() + ")");
        ThemeConfig.styleRoleBadge(lblCurrentRoleBadge, currentUser.getRole());
        setTitle("HR Messenger — " + currentUser.getFullName()
                + " (@" + currentUser.getUsername() + " | " + currentUser.getRole() + ")");
    }

    private void refreshContactDirectory() {
        updatingContactList = true;
        try {
            Integer selectedPartnerId = (currentPartner != null) ? currentPartner.getUserId() : null;
            String keyword = (txtSearchContact != null && txtSearchContact.getText() != null)
                    ? txtSearchContact.getText().trim().toLowerCase(Locale.ROOT)
                    : "";

            // Cập nhật lại cellRenderer theo role hiện tại của currentUser
            lstContacts.setCellRenderer(new ContactCellRenderer(currentUser.getRole()));
            contactListModel.clear();

            int indexToReselect = -1;
            int idx = 0;
            for (UserDTO u : allDirectoryUsers) {
                if (u.getUserId() == currentUser.getUserId()) {
                    continue;
                }
                if (!keyword.isEmpty()) {
                    String haystack = (u.getFullName() + " " + u.getUsername() + " "
                            + u.getDepartment() + " " + u.getRole()).toLowerCase(Locale.ROOT);
                    if (!haystack.contains(keyword)) {
                        continue;
                    }
                }
                contactListModel.addElement(u);
                if (selectedPartnerId != null && u.getUserId() == selectedPartnerId) {
                    indexToReselect = idx;
                    currentPartner = u;
                }
                idx++;
            }

            if (indexToReselect >= 0) {
                lstContacts.setSelectedIndex(indexToReselect);
            }
            if (currentPartner != null) {
                updatePartnerHeaderInfo(currentPartner);
            }
        } finally {
            updatingContactList = false;
        }
    }

    private void requestOpenConversation(UserDTO partner) {
        Packet req = Packet.ok(PacketType.OPEN_CONVERSATION_REQ, "Yêu cầu mở hội thoại 1-1");
        req.putInt("targetUserId", partner.getUserId());
        socketService.sendPacket(req);
    }

    private void requestRotateCurrentConversationKey() {
        if (currentConvId == null || currentPartner == null) {
            return;
        }
        if (!PermissionChecker.canRotateKey(currentUser.getRole())) {
            // Vẫn gửi lên Server để chứng minh kiểm soát RBAC phía Server nếu cần,
            // hoặc thông báo rõ chính sách phân quyền
            Packet req = Packet.ok(PacketType.ROTATE_KEY_REQ, "Yêu cầu xoay khóa AES");
            req.putInt("convId", currentConvId);
            socketService.sendPacket(req);
            return;
        }

        KeyDTO activeKey = activeKeyByConvId.get(currentConvId);
        String curVer = (activeKey != null) ? activeKey.getVersionLabel() : "hiện tại";

        int confirm = JOptionPane.showConfirmDialog(this,
                "Xoay khóa AES-256 mới cho cuộc trò chuyện với " + currentPartner.getFullName() + "?\n"
                        + "• Khóa " + curVer + " sẽ chuyển sang trạng thái cũ (is_active = 0) nhưng vẫn dùng để giải mã tin cũ.\n"
                        + "• Khóa phiên bản tiếp theo sẽ được kích hoạt ngay cho mọi tin nhắn mới.",
                "Xác nhận Xoay khóa AES (Key Rotation)", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        Packet req = Packet.ok(PacketType.ROTATE_KEY_REQ, "Xoay khóa AES hội thoại");
        req.putInt("convId", currentConvId);
        socketService.sendPacket(req);
    }

    /**
     * Luồng mã hóa bắt buộc tại Client:
     * Plaintext -> CryptoUtil.encryptAES(AES/CBC/PKCS5Padding, 256-bit key, random 16B IV)
     * -> Gửi duy nhất (convId, receiverId, keyId, ciphertextBase64, ivBase64) qua TCP Socket.
     */
    private void sendEncryptedMessageAction() {
        if (currentConvId == null || currentPartner == null) {
            return;
        }
        String plaintext = txtMessageInput.getText().trim();
        if (plaintext.isEmpty()) {
            return;
        }

        KeyDTO activeKey = activeKeyByConvId.get(currentConvId);
        if (activeKey == null) {
            JOptionPane.showMessageDialog(this,
                    "Chưa có khóa AES hợp lệ cho cuộc trò chuyện này. Vui lòng chọn lại hội thoại.",
                    "Thiếu khóa mã hóa", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try {
            String randomIvBase64 = CryptoUtil.generateIvBase64();
            String ciphertextBase64 = CryptoUtil.encryptAES(
                    plaintext, activeKey.getAesKeyBase64(), randomIvBase64
            );

            Packet sendPkt = Packet.ok(PacketType.SEND_MESSAGE, "Gửi tin nhắn bản mã AES-256-CBC");
            sendPkt.putInt("convId", currentConvId);
            sendPkt.putInt("receiverId", currentPartner.getUserId());
            sendPkt.putInt("keyId", activeKey.getKeyId());
            sendPkt.putString("ciphertextBase64", ciphertextBase64);
            sendPkt.putString("ivBase64", randomIvBase64);

            if (socketService.sendPacket(sendPkt)) {
                txtMessageInput.setText("");
                txtMessageInput.requestFocusInWindow();
            } else {
                JOptionPane.showMessageDialog(this,
                        "Không thể gửi gói tin do kết nối Socket đã gián đoạn.",
                        "Lỗi kết nối", JOptionPane.ERROR_MESSAGE);
            }
        } catch (GeneralSecurityException ex) {
            JOptionPane.showMessageDialog(this,
                    "Lỗi mã hóa AES-256 tại Client: " + ex.getMessage(),
                    "Lỗi mật mã", JOptionPane.ERROR_MESSAGE);
        }
    }

    @Override
    public void onPacketReceived(Packet packet) {
        if (packet == null || packet.getType() == null) {
            return;
        }

        switch (packet.getType()) {
            case USER_LIST_UPDATE -> handleUserListUpdate(packet);
            case OPEN_CONVERSATION_RES -> handleOpenConversationResponse(packet);
            case SEND_MESSAGE_ACK, RECEIVE_MESSAGE -> handleIncomingEncryptedMessage(packet);
            case KEY_ROTATED -> handleKeyRotatedEvent(packet);
            case ADMIN_ACTION_RES -> {
                if (adminDialog != null && adminDialog.isDisplayable()) {
                    adminDialog.handleAdminActionResponse(packet);
                }
            }
            case PERMISSION_DENIED -> handlePermissionDenied(packet);
            case FORCE_LOGOUT -> handleForceLogout(packet);
            case ERROR -> {
                String msg = packet.getMessage() != null ? packet.getMessage() : "Server thông báo lỗi.";
                JOptionPane.showMessageDialog(this, msg, "Thông báo từ Server", JOptionPane.ERROR_MESSAGE);
            }
            default -> {
            }
        }
    }

    private void handleUserListUpdate(Packet packet) {
        java.lang.reflect.Type listType = new TypeToken<List<UserDTO>>() {}.getType();
        List<UserDTO> updated = packet.getObject("contacts", listType);
        if (updated == null) {
            return;
        }
        this.allDirectoryUsers = new ArrayList<>(updated);

        // Đồng bộ lại vai trò của chính mình nếu HR_MANAGER vừa thay đổi quyền
        for (UserDTO u : updated) {
            if (u.getUserId() == currentUser.getUserId()) {
                this.currentUser = u;
                updateOwnHeaderLabels();
                btnAdminPanel.setVisible(PermissionChecker.canManageUsers(currentUser.getRole()));
                updateRotateButtonState();
                break;
            }
        }

        refreshContactDirectory();

        if (adminDialog != null && adminDialog.isDisplayable()) {
            adminDialog.updateUserList(updated);
        }
    }

    private void handleOpenConversationResponse(Packet packet) {
        if (!packet.isOk()) {
            JOptionPane.showMessageDialog(this, packet.getMessage(),
                    "Không thể mở hội thoại", JOptionPane.WARNING_MESSAGE);
            return;
        }

        ConversationPayloadDTO conv = packet.getObject("conversation", ConversationPayloadDTO.class);
        if (conv == null) {
            return;
        }

        this.currentConvId = conv.getConvId();
        this.currentPartner = conv.getPartner();

        if (conv.getKeyHistory() != null) {
            for (KeyDTO k : conv.getKeyHistory()) {
                keyCacheByKeyId.put(k.getKeyId(), k);
            }
        }
        if (conv.getActiveKey() != null) {
            keyCacheByKeyId.put(conv.getActiveKey().getKeyId(), conv.getActiveKey());
            activeKeyByConvId.put(conv.getConvId(), conv.getActiveKey());
        }

        currentMessages.clear();
        if (conv.getMessages() != null) {
            currentMessages.addAll(conv.getMessages());
        }

        updatePartnerHeaderInfo(currentPartner);
        updateActiveKeyBadge(conv.getActiveKey());
        updateRotateButtonState();

        boolean partnerActive = currentPartner != null && currentPartner.isActive();
        txtMessageInput.setEnabled(partnerActive);
        btnSend.setEnabled(partnerActive);

        renderAllCurrentMessages();
        if (partnerActive) {
            txtMessageInput.requestFocusInWindow();
        }
    }

    private void handleIncomingEncryptedMessage(Packet packet) {
        MessageDTO msg = packet.getObject("messageDto", MessageDTO.class);
        if (msg == null) {
            return;
        }

        if (currentConvId != null && msg.getConvId() == currentConvId) {
            // Nếu khóa mới chưa kịp có trong cache cục bộ, tải lại hội thoại để đồng bộ lịch sử khóa
            if (!keyCacheByKeyId.containsKey(msg.getKeyId()) && currentPartner != null) {
                requestOpenConversation(currentPartner);
                return;
            }
            currentMessages.add(msg);
            appendSingleMessageBubble(msg);
            scrollToBottom();
        } else if (packet.getType() == PacketType.RECEIVE_MESSAGE) {
            lblBottomNotice.setText("💬 Tin nhắn mã hóa mới từ " + msg.getSenderName()
                    + " (Key v" + msg.getKeyVersion() + ") — Chọn tên người gửi ở danh bạ để đọc.");
            lblBottomNotice.setForeground(ThemeConfig.PRIMARY_BLUE);
        }
    }

    private void handleKeyRotatedEvent(Packet packet) {
        Integer convId = packet.getInt("convId");
        KeyDTO newKey = packet.getObject("newKey", KeyDTO.class);
        String rotatedBy = packet.getString("rotatedBy");

        if (convId == null || newKey == null) {
            return;
        }

        keyCacheByKeyId.put(newKey.getKeyId(), newKey);
        activeKeyByConvId.put(convId, newKey);

        if (currentConvId != null && currentConvId.equals(convId)) {
            updateActiveKeyBadge(newKey);
            appendSystemEventBanner("🔑 Phiên bản khóa AES đã được xoay sang " + newKey.getVersionLabel()
                    + " (keyId=#" + newKey.getKeyId() + ") bởi " + (rotatedBy != null ? rotatedBy : "Nhân sự")
                    + ". Lịch sử cũ vẫn giải mã bằng khóa cũ; tin nhắn mới tự động dùng " + newKey.getVersionLabel() + ".");
            scrollToBottom();
        }
        lblBottomNotice.setText("🔑 Hội thoại #" + convId + " vừa được xoay sang " + newKey.getVersionLabel());
        lblBottomNotice.setForeground(ThemeConfig.ONLINE_GREEN);
    }

    private void handlePermissionDenied(Packet packet) {
        String denialMessage = packet.getMessage() != null
                ? packet.getMessage()
                : "Server đã từ chối yêu cầu do vi phạm chính sách phân quyền RBAC.";
        String action = packet.getString("attemptedAction");

        if ("OPEN_CONVERSATION".equals(action)) {
            this.currentConvId = null;
            this.currentPartner = null;
            this.currentMessages.clear();

            updatingContactList = true;
            lstContacts.clearSelection();
            updatingContactList = false;

            lblPartnerTitle.setText("⛔ Truy cập hội thoại bị Server chặn bởi chính sách RBAC");
            lblPartnerTitle.setForeground(ThemeConfig.DANGER_RED);
            lblPartnerRoleBadge.setVisible(false);
            lblKeyVersionBadge.setText("🔐 Không cấp khóa");
            btnRotateKey.setEnabled(false);
            txtMessageInput.setEnabled(false);
            btnSend.setEnabled(false);

            messagesContainer.removeAll();
            appendSystemEventBanner("⛔ " + denialMessage);
            messagesContainer.revalidate();
            messagesContainer.repaint();
        }

        JOptionPane.showMessageDialog(this, denialMessage,
                "Từ chối Phân quyền Truy cập (Server RBAC)", JOptionPane.WARNING_MESSAGE);
    }

    private void handleForceLogout(Packet packet) {
        String reason = packet.getMessage() != null
                ? packet.getMessage()
                : "Phiên đăng nhập đã bị ngắt bởi Server.";
        String host = socketService.getServerHost();
        int port = socketService.getServerPort();

        socketService.disconnectQuietly();
        closeAdminDialogIfOpen();

        JOptionPane.showMessageDialog(this, reason,
                "Phiên đăng nhập kết thúc", JOptionPane.WARNING_MESSAGE);

        dispose();
        new LoginFrame(host, port).setVisible(true);
    }

    @Override
    public void onDisconnected(String reason, boolean intentional) {
        if (intentional) {
            return;
        }
        String host = socketService.getServerHost();
        int port = socketService.getServerPort();
        closeAdminDialogIfOpen();

        JOptionPane.showMessageDialog(this,
                "Kết nối tới Server đã bị ngắt:\n" + reason,
                "Mất kết nối TCP Socket", JOptionPane.WARNING_MESSAGE);

        dispose();
        new LoginFrame(host, port).setVisible(true);
    }

    private void updatePartnerHeaderInfo(UserDTO partner) {
        if (partner == null) {
            return;
        }
        String state = !partner.isActive() ? " (Đã khóa)" : (partner.isOnline() ? " • ● Online" : " • ○ Offline");
        lblPartnerTitle.setText(partner.getFullName() + " (@" + partner.getUsername() + ")" + state);
        lblPartnerTitle.setForeground(ThemeConfig.TEXT_PRIMARY);

        ThemeConfig.styleRoleBadge(lblPartnerRoleBadge, partner.getRole());
        lblPartnerRoleBadge.setVisible(true);
    }

    private void updateActiveKeyBadge(KeyDTO activeKey) {
        if (activeKey == null) {
            lblKeyVersionBadge.setText("🔐 Chưa có khóa");
            return;
        }
        lblKeyVersionBadge.setText("🔐 AES-256-CBC | " + activeKey.getVersionLabel() + " (ID #" + activeKey.getKeyId() + ")");
    }

    private void updateRotateButtonState() {
        boolean hasOpenConv = (currentConvId != null && currentPartner != null);
        boolean canRotate = PermissionChecker.canRotateKey(currentUser.getRole());
        btnRotateKey.setEnabled(hasOpenConv && canRotate);
        if (!canRotate) {
            btnRotateKey.setToolTipText("Chỉ cán bộ phòng Nhân sự (HR_MANAGER / HR_STAFF) mới có quyền xoay khóa AES");
        } else {
            btnRotateKey.setToolTipText("Sinh khóa AES-256 phiên bản tiếp theo cho cuộc trò chuyện này");
        }
    }

    private void showEmptyConversationPlaceholder() {
        messagesContainer.removeAll();
        appendSystemEventBanner("Chọn một tài khoản nhân sự ở cột bên trái để tải khóa AES-256 và bắt đầu trò chuyện bảo mật.");
        messagesContainer.revalidate();
        messagesContainer.repaint();
    }

    private void renderAllCurrentMessages() {
        messagesContainer.removeAll();
        if (currentConvId == null) {
            showEmptyConversationPlaceholder();
            return;
        }
        if (currentMessages.isEmpty()) {
            KeyDTO k = activeKeyByConvId.get(currentConvId);
            String kLabel = (k != null) ? k.getVersionLabel() : "Key v1";
            appendSystemEventBanner("Hội thoại bảo mật đã sẵn sàng với " + kLabel
                    + ". Mọi tin nhắn đều được mã hóa AES-256-CBC kèm IV 16 byte ngẫu nhiên tại Client.");
        } else {
            for (MessageDTO msg : currentMessages) {
                appendSingleMessageBubble(msg);
            }
        }
        messagesContainer.revalidate();
        messagesContainer.repaint();
        scrollToBottom();
    }

    /**
     * Giải mã bản mã ngay tại Client bằng khóa tra theo msg.getKeyId() và vẽ bong bóng hội thoại.
     * Khi bật "Chế độ soi bản mã", hiển thị song song nội dung giải mã và Ciphertext + IV gốc.
     */
    private void appendSingleMessageBubble(MessageDTO msg) {
        boolean isOutgoing = (msg.getSenderId() == currentUser.getUserId());
        KeyDTO usedKey = keyCacheByKeyId.get(msg.getKeyId());

        String decryptedText;
        boolean decryptFailed = false;
        if (usedKey == null) {
            decryptedText = "[⚠ Không tìm thấy khóa giải mã cho keyId=" + msg.getKeyId() + "]";
            decryptFailed = true;
        } else {
            try {
                decryptedText = CryptoUtil.decryptAES(
                        msg.getCiphertextBase64(), usedKey.getAesKeyBase64(), msg.getIvBase64()
                );
            } catch (GeneralSecurityException ex) {
                decryptedText = "[⚠ Giải mã thất bại với keyId=" + msg.getKeyId() + ": " + ex.getMessage() + "]";
                decryptFailed = true;
            }
        }

        JPanel rowWrapper = new JPanel(new BorderLayout());
        rowWrapper.setOpaque(false);
        rowWrapper.setBorder(new EmptyBorder(4, 0, 4, 0));

        Color bubbleBg = isOutgoing ? ThemeConfig.SKY_LIGHT : ThemeConfig.SURFACE_WHITE;
        Color bubbleBorder = isOutgoing ? new Color(0x7D, 0xD3, 0xFC) : ThemeConfig.BORDER_COLOR;

        JPanel bubble = new JPanel(new BorderLayout(0, 6));
        bubble.setBackground(bubbleBg);
        bubble.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(bubbleBorder, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));

        // Dòng metadata phía trên bong bóng (Người gửi, Thời gian, Phiên bản Key vN)
        JPanel metaHeader = new JPanel(new BorderLayout(12, 0));
        metaHeader.setOpaque(false);

        String senderLabel = isOutgoing ? "Bạn (" + currentUser.getFullName() + ")" : msg.getSenderName();
        JLabel lblMetaLeft = new JLabel(senderLabel + "  •  " + msg.getSentAt());
        lblMetaLeft.setFont(ThemeConfig.FONT_SMALL);
        lblMetaLeft.setForeground(ThemeConfig.TEXT_SECONDARY);

        int keyVer = (usedKey != null) ? usedKey.getVersion() : msg.getKeyVersion();
        JLabel lblKeyTag = new JLabel("Key v" + keyVer);
        lblKeyTag.setOpaque(true);
        lblKeyTag.setFont(ThemeConfig.FONT_BADGE);
        lblKeyTag.setBackground(isOutgoing ? ThemeConfig.SURFACE_WHITE : ThemeConfig.SKY_LIGHT);
        lblKeyTag.setForeground(ThemeConfig.PRIMARY_DARK);
        lblKeyTag.setBorder(new EmptyBorder(1, 6, 1, 6));

        metaHeader.add(lblMetaLeft, BorderLayout.WEST);
        metaHeader.add(lblKeyTag, BorderLayout.EAST);

        // Nội dung tiếng Việt đã giải mã tại Client
        JTextArea txtPlain = new JTextArea(decryptedText);
        txtPlain.setEditable(false);
        txtPlain.setLineWrap(true);
        txtPlain.setWrapStyleWord(true);
        txtPlain.setOpaque(false);
        txtPlain.setFont(ThemeConfig.FONT_BODY);
        txtPlain.setForeground(decryptFailed ? ThemeConfig.DANGER_RED : ThemeConfig.TEXT_PRIMARY);
        txtPlain.setColumns(42);

        bubble.add(metaHeader, BorderLayout.NORTH);
        bubble.add(txtPlain, BorderLayout.CENTER);

        // Khối "Chế độ soi bản mã" hiển thị song song Ciphertext & IV ngay dưới bản rõ
        if (chkInspectCiphertext.isSelected()) {
            String rawCryptoDump = "[SOI BẢN MÃ GỐC TRUYỀN QUA SOCKET]\n"
                    + "• Khóa AES : Key v" + keyVer + " (keyId=#" + msg.getKeyId() + ", AES/CBC/PKCS5Padding 256-bit)\n"
                    + "• IV (16B) : " + msg.getIvBase64() + "\n"
                    + "• Bản mã   : " + msg.getCiphertextBase64();

            JTextArea txtCipher = new JTextArea(rawCryptoDump);
            txtCipher.setEditable(false);
            txtCipher.setLineWrap(true);
            txtCipher.setWrapStyleWord(false);
            txtCipher.setFont(ThemeConfig.FONT_MONO);
            txtCipher.setBackground(new Color(0xF8, 0xFA, 0xFC));
            txtCipher.setForeground(new Color(0x03, 0x69, 0xA1));
            txtCipher.setColumns(48);
            txtCipher.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0xCB, 0xD5, 0xE1), 1, true),
                    new EmptyBorder(6, 8, 6, 8)
            ));
            bubble.add(txtCipher, BorderLayout.SOUTH);
        }

        // Căn lề phải cho tin gửi đi, căn lề trái cho tin nhận về
        JPanel alignHolder = new JPanel(new BorderLayout());
        alignHolder.setOpaque(false);
        if (isOutgoing) {
            alignHolder.setBorder(new EmptyBorder(0, 90, 0, 0));
            alignHolder.add(bubble, BorderLayout.EAST);
        } else {
            alignHolder.setBorder(new EmptyBorder(0, 0, 0, 90));
            alignHolder.add(bubble, BorderLayout.WEST);
        }

        rowWrapper.add(alignHolder, BorderLayout.CENTER);
        messagesContainer.add(rowWrapper);
        messagesContainer.revalidate();
        messagesContainer.repaint();
    }

    private void appendSystemEventBanner(String text) {
        JPanel wrapper = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 6));
        wrapper.setOpaque(false);

        JTextArea banner = new JTextArea(text);
        banner.setEditable(false);
        banner.setLineWrap(true);
        banner.setWrapStyleWord(true);
        banner.setColumns(52);
        banner.setFont(ThemeConfig.FONT_SMALL);
        banner.setBackground(new Color(0xE0, 0xF2, 0xFE));
        banner.setForeground(ThemeConfig.PRIMARY_DARK);
        banner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xBA, 0xE6, 0xFD), 1, true),
                new EmptyBorder(6, 12, 6, 12)
        ));

        wrapper.add(banner);
        messagesContainer.add(wrapper);
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            JScrollBar vbar = messagesScrollPane.getVerticalScrollBar();
            vbar.setValue(vbar.getMaximum());
        });
    }

    private void openAdminManagementDialog() {
        if (!PermissionChecker.canManageUsers(currentUser.getRole())) {
            JOptionPane.showMessageDialog(this,
                    "Chỉ Trưởng phòng Nhân sự (HR_MANAGER) mới được mở bảng Quản trị.",
                    "Từ chối phân quyền", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (adminDialog == null || !adminDialog.isDisplayable()) {
            adminDialog = new UserManagementDialog(this, socketService, currentUser, allDirectoryUsers);
        }
        adminDialog.setVisible(true);
        adminDialog.toFront();
    }

    private void closeAdminDialogIfOpen() {
        if (adminDialog != null && adminDialog.isDisplayable()) {
            adminDialog.dispose();
        }
    }

    private void performLogout(boolean exitApp) {
        String host = socketService.getServerHost();
        int port = socketService.getServerPort();
        socketService.logoutAndDisconnect();
        closeAdminDialogIfOpen();
        dispose();

        if (exitApp) {
            System.exit(0);
        } else {
            new LoginFrame(host, port).setVisible(true);
        }
    }

    /**
     * Panel tùy chỉnh cài đặt Scrollable để khóa chiều ngang theo Viewport của JScrollPane,
     * giúp các đoạn văn bản tiếng Việt dài và chuỗi Base64 Ciphertext tự động xuống dòng chuẩn xác.
     */
    private static class ScrollableMessagePanel extends JPanel implements Scrollable {
        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 20;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 80;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
