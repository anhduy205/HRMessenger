package com.hrmessenger.client;

import com.google.gson.reflect.TypeToken;
import com.hrmessenger.common.Packet;
import com.hrmessenger.common.PacketType;
import com.hrmessenger.common.Role;
import com.hrmessenger.common.UserDTO;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableModel;

/**
 * Hộp thoại Quản trị Nhân sự dành riêng cho vai trò HR_MANAGER:
 * - Tạo tài khoản nhân sự mới (Server tự băm SHA-256 + Salt).
 * - Khóa / Mở khóa tài khoản (ngắt phiên ngay lập tức nếu đang Online).
 * - Thay đổi vai trò RBAC (HR_MANAGER / HR_STAFF / EMPLOYEE).
 * - Xoay khóa AES-256 cho hội thoại bất kỳ.
 */
public class UserManagementDialog extends JDialog {

    private final ClientSocketService socketService;
    private final UserDTO currentAdmin;
    private List<UserDTO> cachedUsers = new ArrayList<>();

    private DefaultTableModel userTableModel;
    private JTable tblUsers;

    // Form tạo tài khoản mới
    private JTextField txtNewUsername;
    private JTextField txtNewFullName;
    private JPasswordField txtNewPassword;
    private JTextField txtNewDepartment;
    private JComboBox<Role> cboNewRole;

    // Điều khiển cập nhật user đang chọn
    private JComboBox<Role> cboEditRole;
    private JButton btnToggleActive;
    private JButton btnChangeRole;

    // Xoay khóa hội thoại bất kỳ
    private DefaultComboBoxModel<UserDTO> modelUserA;
    private DefaultComboBoxModel<UserDTO> modelUserB;
    private JComboBox<UserDTO> cboRotateUserA;
    private JComboBox<UserDTO> cboRotateUserB;

    private JLabel lblFeedback;

    public UserManagementDialog(Frame owner, ClientSocketService socketService,
                                UserDTO currentAdmin, List<UserDTO> initialUsers) {
        super(owner, "Quản trị Hệ thống Nhân sự & Khóa Bảo mật (Chỉ dành cho HR_MANAGER)", false);
        this.socketService = socketService;
        this.currentAdmin = currentAdmin;
        initComponents();
        updateUserList(initialUsers);
        requestFreshUserList();
    }

    private void initComponents() {
        setMinimumSize(new Dimension(920, 620));
        setPreferredSize(new Dimension(960, 650));

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(ThemeConfig.BG_SLATE);
        root.setBorder(new EmptyBorder(14, 16, 14, 16));

        // Tiêu đề
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(ThemeConfig.SURFACE_WHITE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemeConfig.BORDER_COLOR, 1, true),
                new EmptyBorder(10, 14, 10, 14)
        ));

        JLabel lblTitle = new JLabel("⚙ BẢNG ĐIỀU KHIỂN QUẢN TRỊ PHÒNG NHÂN SỰ (RBAC: HR_MANAGER)");
        lblTitle.setFont(ThemeConfig.FONT_SUBTITLE);
        lblTitle.setForeground(ThemeConfig.PRIMARY_BLUE);

        JButton btnRefresh = ThemeConfig.createSecondaryButton("⟳ Làm mới danh sách");
        btnRefresh.addActionListener(e -> requestFreshUserList());

        header.add(lblTitle, BorderLayout.WEST);
        header.add(btnRefresh, BorderLayout.EAST);

        // Bảng danh sách user ở giữa
        userTableModel = new DefaultTableModel(
                new Object[]{"ID", "Username", "Họ và tên", "Phòng ban", "Vai trò RBAC", "Trạng thái", "Kết nối"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tblUsers = new JTable(userTableModel);
        tblUsers.setRowHeight(27);
        tblUsers.setFont(ThemeConfig.FONT_BODY);
        tblUsers.getTableHeader().setFont(ThemeConfig.FONT_BOLD);
        tblUsers.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tblUsers.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                syncSelectionControls();
            }
        });

        JPanel tableCard = new JPanel(new BorderLayout(0, 8));
        tableCard.setBackground(ThemeConfig.SURFACE_WHITE);
        tableCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemeConfig.BORDER_COLOR, 1, true),
                new EmptyBorder(10, 10, 10, 10)
        ));

        // Thanh thao tác trên dòng đang chọn
        JPanel rowActionBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        rowActionBar.setBackground(ThemeConfig.SKY_LIGHT);
        rowActionBar.setBorder(new EmptyBorder(4, 8, 4, 8));

        btnToggleActive = ThemeConfig.createDangerButton("🔒 Khóa / Mở khóa tài khoản");
        btnToggleActive.setEnabled(false);
        btnToggleActive.addActionListener(e -> toggleSelectedUserActive());

        JLabel lblRoleChange = new JLabel("Đổi vai trò sang:");
        lblRoleChange.setFont(ThemeConfig.FONT_BOLD);
        cboEditRole = new JComboBox<>(Role.values());
        cboEditRole.setFont(ThemeConfig.FONT_BODY);
        cboEditRole.setEnabled(false);

        btnChangeRole = ThemeConfig.createSecondaryButton("🛡 Áp dụng Vai trò");
        btnChangeRole.setEnabled(false);
        btnChangeRole.addActionListener(e -> changeSelectedUserRole());

        rowActionBar.add(btnToggleActive);
        rowActionBar.add(lblRoleChange);
        rowActionBar.add(cboEditRole);
        rowActionBar.add(btnChangeRole);

        tableCard.add(new JScrollPane(tblUsers), BorderLayout.CENTER);
        tableCard.add(rowActionBar, BorderLayout.SOUTH);

        // Khu vực dưới gồm 2 khối: (1) Tạo tài khoản mới & (2) Xoay khóa hội thoại
        JPanel bottomGrid = new JPanel(new GridLayout(1, 2, 12, 0));
        bottomGrid.setOpaque(false);
        bottomGrid.add(buildCreateUserPanel());
        bottomGrid.add(buildAdminKeyRotationPanel());

        // Thanh trạng thái dưới cùng
        JPanel southWrapper = new JPanel(new BorderLayout(0, 8));
        southWrapper.setOpaque(false);

        lblFeedback = new JLabel("Chọn một tài khoản trên bảng để khóa/mở khóa hoặc phân quyền lại.");
        lblFeedback.setFont(ThemeConfig.FONT_BOLD);
        lblFeedback.setForeground(ThemeConfig.TEXT_SECONDARY);

        southWrapper.add(bottomGrid, BorderLayout.CENTER);
        southWrapper.add(lblFeedback, BorderLayout.SOUTH);

        root.add(header, BorderLayout.NORTH);
        root.add(tableCard, BorderLayout.CENTER);
        root.add(southWrapper, BorderLayout.SOUTH);

        setContentPane(root);
        pack();
        setLocationRelativeTo(getOwner());
    }

    private JPanel buildCreateUserPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(ThemeConfig.SURFACE_WHITE);
        TitledBorder tb = BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(ThemeConfig.BORDER_COLOR, 1, true),
                " 1. Tạo Tài Khoản Nhân Sự Mới (SHA-256 + Salt) "
        );
        tb.setTitleFont(ThemeConfig.FONT_BOLD);
        tb.setTitleColor(ThemeConfig.PRIMARY_DARK);
        panel.setBorder(BorderFactory.createCompoundBorder(tb, new EmptyBorder(6, 10, 8, 10)));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        txtNewUsername = new JTextField();
        txtNewFullName = new JTextField();
        txtNewPassword = new JPasswordField();
        txtNewDepartment = new JTextField("Phòng Nhân sự");
        cboNewRole = new JComboBox<>(Role.values());
        cboNewRole.setSelectedItem(Role.EMPLOYEE);

        addFormRow(panel, gbc, 0, "Username:", txtNewUsername);
        addFormRow(panel, gbc, 1, "Họ và tên:", txtNewFullName);
        addFormRow(panel, gbc, 2, "Mật khẩu:", txtNewPassword);
        addFormRow(panel, gbc, 3, "Phòng ban:", txtNewDepartment);
        addFormRow(panel, gbc, 4, "Vai trò RBAC:", cboNewRole);

        JButton btnCreate = ThemeConfig.createPrimaryButton("➕ Tạo Tài Khoản Mới");
        btnCreate.addActionListener(e -> createNewUserAction());
        gbc.gridx = 0;
        gbc.gridy = 5;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(8, 4, 2, 4);
        panel.add(btnCreate, gbc);

        return panel;
    }

    private JPanel buildAdminKeyRotationPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(ThemeConfig.SURFACE_WHITE);
        TitledBorder tb = BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(ThemeConfig.BORDER_COLOR, 1, true),
                " 2. Xoay Khóa Bảo Mật Hội Thoại (AES-256 Key Rotation) "
        );
        tb.setTitleFont(ThemeConfig.FONT_BOLD);
        tb.setTitleColor(ThemeConfig.PRIMARY_DARK);
        panel.setBorder(BorderFactory.createCompoundBorder(tb, new EmptyBorder(6, 10, 8, 10)));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 4, 6, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        modelUserA = new DefaultComboBoxModel<>();
        modelUserB = new DefaultComboBoxModel<>();
        cboRotateUserA = new JComboBox<>(modelUserA);
        cboRotateUserB = new JComboBox<>(modelUserB);

        addFormRow(panel, gbc, 0, "Thành viên 1:", cboRotateUserA);
        addFormRow(panel, gbc, 1, "Thành viên 2:", cboRotateUserB);

        JLabel lblNote = new JLabel("<html><i>Lưu ý: Khi xoay khóa, khóa cũ chuyển sang is_active=0 (vẫn giải mã tin nhắn cũ), "
                + "khóa AES-256 mới (Key vN+1) được kích hoạt tức thì cho cả 2 phía.</i></html>");
        lblNote.setFont(ThemeConfig.FONT_SMALL);
        lblNote.setForeground(ThemeConfig.TEXT_SECONDARY);
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        panel.add(lblNote, gbc);

        JButton btnAdminRotate = ThemeConfig.createSecondaryButton("🔄 Xoay Khóa AES Cho Cặp Hội Thoại Này");
        btnAdminRotate.addActionListener(e -> rotateSelectedPairKeyAction());
        gbc.gridy = 3;
        gbc.insets = new Insets(10, 4, 2, 4);
        panel.add(btnAdminRotate, gbc);

        return panel;
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, java.awt.Component field) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.gridwidth = 1;
        gbc.weightx = 0.32;
        JLabel lbl = new JLabel(label);
        lbl.setFont(ThemeConfig.FONT_BOLD);
        panel.add(lbl, gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.68;
        panel.add(field, gbc);
    }

    private void requestFreshUserList() {
        socketService.sendPacket(Packet.ok(PacketType.ADMIN_LIST_USERS_REQ, "Tải danh sách nhân sự cho bảng quản trị"));
    }

    public void updateUserList(List<UserDTO> users) {
        if (users == null) {
            return;
        }
        this.cachedUsers = new ArrayList<>(users);

        Integer prevSelectedId = getSelectedUserId();
        userTableModel.setRowCount(0);

        int rowToSelect = -1;
        for (int i = 0; i < cachedUsers.size(); i++) {
            UserDTO u = cachedUsers.get(i);
            userTableModel.addRow(new Object[]{
                    u.getUserId(),
                    "@" + u.getUsername(),
                    u.getFullName(),
                    u.getDepartment(),
                    u.getRole().name(),
                    u.isActive() ? "Đang hoạt động (1)" : "Đã khóa (0)",
                    u.isOnline() ? "● Online" : "○ Offline"
            });
            if (prevSelectedId != null && prevSelectedId == u.getUserId()) {
                rowToSelect = i;
            }
        }

        if (rowToSelect >= 0) {
            tblUsers.setRowSelectionInterval(rowToSelect, rowToSelect);
        }

        modelUserA.removeAllElements();
        modelUserB.removeAllElements();
        for (UserDTO u : cachedUsers) {
            modelUserA.addElement(u);
            modelUserB.addElement(u);
        }
        if (cachedUsers.size() >= 2) {
            cboRotateUserA.setSelectedIndex(0);
            cboRotateUserB.setSelectedIndex(1);
        }

        syncSelectionControls();
    }

    private Integer getSelectedUserId() {
        int row = tblUsers.getSelectedRow();
        if (row < 0 || row >= cachedUsers.size()) {
            return null;
        }
        return cachedUsers.get(row).getUserId();
    }

    private UserDTO getSelectedUser() {
        int row = tblUsers.getSelectedRow();
        if (row < 0 || row >= cachedUsers.size()) {
            return null;
        }
        return cachedUsers.get(row);
    }

    private void syncSelectionControls() {
        UserDTO selected = getSelectedUser();
        if (selected == null || selected.getUserId() == currentAdmin.getUserId()) {
            btnToggleActive.setEnabled(false);
            cboEditRole.setEnabled(false);
            btnChangeRole.setEnabled(false);
            if (selected != null && selected.getUserId() == currentAdmin.getUserId()) {
                btnToggleActive.setText("Tài khoản của bạn");
            } else {
                btnToggleActive.setText("🔒 Khóa / Mở khóa tài khoản");
            }
            return;
        }

        btnToggleActive.setEnabled(true);
        cboEditRole.setEnabled(true);
        btnChangeRole.setEnabled(true);
        cboEditRole.setSelectedItem(selected.getRole());

        if (selected.isActive()) {
            btnToggleActive.setText("🔒 Khóa @" + selected.getUsername());
        } else {
            btnToggleActive.setText("🔓 Mở khóa @" + selected.getUsername());
        }
    }

    private void createNewUserAction() {
        String username = txtNewUsername.getText().trim();
        String fullName = txtNewFullName.getText().trim();
        String password = new String(txtNewPassword.getPassword());
        String dept = txtNewDepartment.getText().trim();
        Role role = (Role) cboNewRole.getSelectedItem();

        if (username.isEmpty() || fullName.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Vui lòng nhập đầy đủ Username, Họ tên và Mật khẩu.",
                    "Thiếu thông tin", JOptionPane.WARNING_MESSAGE);
            return;
        }

        Packet req = Packet.ok(PacketType.ADMIN_CREATE_USER_REQ, "Yêu cầu tạo tài khoản nhân sự mới");
        req.putString("username", username);
        req.putString("fullName", fullName);
        req.putString("password", password);
        req.putString("department", dept);
        req.putString("role", role != null ? role.name() : Role.EMPLOYEE.name());
        socketService.sendPacket(req);
    }

    private void toggleSelectedUserActive() {
        UserDTO selected = getSelectedUser();
        if (selected == null) {
            return;
        }
        boolean targetActive = !selected.isActive();
        String verb = targetActive ? "mở khóa" : "khóa";

        int confirm = JOptionPane.showConfirmDialog(this,
                "Bạn có chắc chắn muốn " + verb + " tài khoản @" + selected.getUsername()
                        + " (" + selected.getFullName() + ")?",
                "Xác nhận quản trị", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        Packet req = Packet.ok(PacketType.ADMIN_TOGGLE_ACTIVE_REQ, "Cập nhật trạng thái hoạt động");
        req.putInt("targetUserId", selected.getUserId());
        req.putBoolean("active", targetActive);
        socketService.sendPacket(req);
    }

    private void changeSelectedUserRole() {
        UserDTO selected = getSelectedUser();
        Role newRole = (Role) cboEditRole.getSelectedItem();
        if (selected == null || newRole == null) {
            return;
        }
        if (selected.getRole() == newRole) {
            JOptionPane.showMessageDialog(this,
                    "Tài khoản @" + selected.getUsername() + " hiện đã có vai trò " + newRole + ".");
            return;
        }

        Packet req = Packet.ok(PacketType.ADMIN_CHANGE_ROLE_REQ, "Thay đổi vai trò RBAC");
        req.putInt("targetUserId", selected.getUserId());
        req.putString("newRole", newRole.name());
        socketService.sendPacket(req);
    }

    private void rotateSelectedPairKeyAction() {
        UserDTO uA = (UserDTO) cboRotateUserA.getSelectedItem();
        UserDTO uB = (UserDTO) cboRotateUserB.getSelectedItem();
        if (uA == null || uB == null || uA.getUserId() == uB.getUserId()) {
            JOptionPane.showMessageDialog(this,
                    "Vui lòng chọn 2 tài khoản khác nhau để xoay khóa hội thoại.",
                    "Lựa chọn không hợp lệ", JOptionPane.WARNING_MESSAGE);
            return;
        }

        Packet req = Packet.ok(PacketType.ADMIN_ROTATE_KEY_REQ, "Xoay khóa AES hội thoại từ bảng quản trị");
        req.putInt("userAId", uA.getUserId());
        req.putInt("userBId", uB.getUserId());
        socketService.sendPacket(req);
    }

    public void handleAdminActionResponse(Packet packet) {
        if (packet == null) {
            return;
        }
        if (packet.isOk()) {
            java.lang.reflect.Type listType = new TypeToken<List<UserDTO>>() {}.getType();
            List<UserDTO> updatedUsers = packet.getObject("users", listType);
            if (updatedUsers != null) {
                updateUserList(updatedUsers);
            }
            String action = packet.getString("action");
            if ("CREATE_USER".equals(action)) {
                txtNewUsername.setText("");
                txtNewFullName.setText("");
                txtNewPassword.setText("");
            }
            lblFeedback.setText("✔ " + packet.getMessage());
            lblFeedback.setForeground(ThemeConfig.ONLINE_GREEN);
            if (!"LIST_USERS".equals(action)) {
                JOptionPane.showMessageDialog(this, packet.getMessage(),
                        "Thao tác quản trị thành công", JOptionPane.INFORMATION_MESSAGE);
            }
        } else {
            lblFeedback.setText("✘ " + packet.getMessage());
            lblFeedback.setForeground(ThemeConfig.DANGER_RED);
            JOptionPane.showMessageDialog(this, packet.getMessage(),
                    "Không thể thực hiện thao tác", JOptionPane.ERROR_MESSAGE);
        }
    }
}
