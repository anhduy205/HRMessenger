package com.hrmessenger.client;

import com.google.gson.reflect.TypeToken;
import com.hrmessenger.common.Packet;
import com.hrmessenger.common.PacketType;
import com.hrmessenger.common.UserDTO;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

/**
 * Màn hình Đăng nhập Client (Swing thuần code + FlatLaf Light).
 * Cho phép cấu hình Server IP / Port trực tiếp để chạy Localhost hoặc test 2 máy qua mạng LAN.
 */
public class LoginFrame extends JFrame implements PacketListener {

    private final ClientSocketService socketService = new ClientSocketService();

    private JTextField txtServerIp;
    private JTextField txtServerPort;
    private JTextField txtUsername;
    private JPasswordField txtPassword;
    private JCheckBox chkShowPassword;
    private JButton btnLogin;
    private JLabel lblStatus;

    private volatile boolean handedOffToMainFrame = false;

    public LoginFrame() {
        this("127.0.0.1", 9999);
    }

    public LoginFrame(String presetHost, int presetPort) {
        ThemeConfig.setupLookAndFeel();
        initComponents(presetHost, presetPort);
    }

    private void initComponents(String presetHost, int presetPort) {
        setTitle("HR Messenger — Đăng nhập Hệ thống Nhắn tin Bảo mật Phòng Nhân sự");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(ThemeConfig.BG_SLATE);
        root.setBorder(new EmptyBorder(24, 28, 24, 28));

        JPanel card = new JPanel(new BorderLayout(0, 16));
        card.setBackground(ThemeConfig.SURFACE_WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemeConfig.BORDER_COLOR, 1, true),
                new EmptyBorder(0, 0, 18, 0)
        ));
        card.setPreferredSize(new Dimension(470, 500));

        // Banner tiêu đề màu xanh #0284C7
        JPanel banner = new JPanel();
        banner.setBackground(ThemeConfig.PRIMARY_BLUE);
        banner.setBorder(new EmptyBorder(18, 22, 18, 22));
        banner.setLayout(new BoxLayout(banner, BoxLayout.Y_AXIS));

        JLabel lblBrand = new JLabel("🔐 HR MESSENGER");
        lblBrand.setFont(ThemeConfig.FONT_TITLE);
        lblBrand.setForeground(ThemeConfig.SURFACE_WHITE);

        JLabel lblSub = new JLabel("Ứng dụng Nhắn tin Mã hóa AES-256-CBC cho Phòng Nhân sự");
        lblSub.setFont(ThemeConfig.FONT_BODY);
        lblSub.setForeground(ThemeConfig.SKY_LIGHT);

        JLabel lblAuthors = new JLabel("Nhóm: Đinh Vy Hoàng • Đặng Nguyễn Anh Duy • Nguyễn Chí Cường");
        lblAuthors.setFont(ThemeConfig.FONT_SMALL);
        lblAuthors.setForeground(ThemeConfig.SURFACE_WHITE);

        banner.add(lblBrand);
        banner.add(Box.createVerticalStrut(4));
        banner.add(lblSub);
        banner.add(Box.createVerticalStrut(6));
        banner.add(lblAuthors);

        // Form nhập liệu
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        form.setBorder(new EmptyBorder(4, 24, 0, 24));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 4, 5, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Hàng 1: Server IP & Port
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0.65;
        form.add(createFieldLabel("Địa chỉ Server IP (LAN / Localhost):"), gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.35;
        form.add(createFieldLabel("Cổng TCP (Port):"), gbc);

        txtServerIp = new JTextField(presetHost);
        txtServerIp.setFont(ThemeConfig.FONT_MONO);
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0.65;
        form.add(txtServerIp, gbc);

        txtServerPort = new JTextField(String.valueOf(presetPort));
        txtServerPort.setFont(ThemeConfig.FONT_MONO);
        gbc.gridx = 1;
        gbc.weightx = 0.35;
        form.add(txtServerPort, gbc);

        // Hàng 2: Tên đăng nhập
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(12, 4, 4, 4);
        form.add(createFieldLabel("Tên đăng nhập (Username):"), gbc);

        txtUsername = new JTextField();
        txtUsername.setFont(ThemeConfig.FONT_BODY);
        gbc.gridy = 3;
        gbc.insets = new Insets(0, 4, 6, 4);
        form.add(txtUsername, gbc);

        // Hàng 3: Mật khẩu
        gbc.gridy = 4;
        gbc.insets = new Insets(8, 4, 4, 4);
        form.add(createFieldLabel("Mật khẩu:"), gbc);

        txtPassword = new JPasswordField();
        txtPassword.setFont(ThemeConfig.FONT_BODY);
        char defaultEchoChar = txtPassword.getEchoChar();
        gbc.gridy = 5;
        gbc.insets = new Insets(0, 4, 4, 4);
        form.add(txtPassword, gbc);

        // Checkbox hiện mật khẩu
        chkShowPassword = new JCheckBox("Hiển thị mật khẩu");
        chkShowPassword.setOpaque(false);
        chkShowPassword.setFont(ThemeConfig.FONT_SMALL);
        chkShowPassword.setForeground(ThemeConfig.TEXT_SECONDARY);
        chkShowPassword.addActionListener(e ->
                txtPassword.setEchoChar(chkShowPassword.isSelected() ? (char) 0 : defaultEchoChar));
        gbc.gridy = 6;
        gbc.insets = new Insets(0, 2, 8, 4);
        form.add(chkShowPassword, gbc);

        // Nút đăng nhập chính
        btnLogin = ThemeConfig.createPrimaryButton("Đăng nhập & Kết nối Socket");
        btnLogin.setPreferredSize(new Dimension(0, 38));
        btnLogin.addActionListener(e -> performLogin());
        gbc.gridy = 7;
        gbc.insets = new Insets(6, 4, 6, 4);
        form.add(btnLogin, gbc);

        // Nhãn trạng thái
        lblStatus = new JLabel("Sẵn sàng kết nối tới TCP Server.");
        lblStatus.setFont(ThemeConfig.FONT_SMALL);
        lblStatus.setForeground(ThemeConfig.TEXT_SECONDARY);
        gbc.gridy = 8;
        gbc.insets = new Insets(2, 4, 4, 4);
        form.add(lblStatus, gbc);

        // Thanh điền nhanh 4 tài khoản mẫu hỗ trợ Demo nhanh trước giảng viên
        JPanel quickDemoPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        quickDemoPanel.setBackground(ThemeConfig.SKY_LIGHT);
        quickDemoPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xBA, 0xE6, 0xFD), 1, true),
                new EmptyBorder(4, 6, 4, 6)
        ));

        JLabel lblQuick = new JLabel("Điền nhanh Demo:");
        lblQuick.setFont(ThemeConfig.FONT_SMALL);
        lblQuick.setForeground(ThemeConfig.PRIMARY_DARK);
        quickDemoPanel.add(lblQuick);

        quickDemoPanel.add(createQuickFillChip("hrmanager"));
        quickDemoPanel.add(createQuickFillChip("hrstaff"));
        quickDemoPanel.add(createQuickFillChip("emp1"));
        quickDemoPanel.add(createQuickFillChip("emp2"));

        gbc.gridy = 9;
        gbc.insets = new Insets(8, 4, 0, 4);
        form.add(quickDemoPanel, gbc);

        card.add(banner, BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);

        root.add(card, BorderLayout.CENTER);
        setContentPane(root);
        getRootPane().setDefaultButton(btnLogin);
        pack();
        setLocationRelativeTo(null);
    }

    private JLabel createFieldLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(ThemeConfig.FONT_BOLD);
        lbl.setForeground(ThemeConfig.TEXT_PRIMARY);
        return lbl;
    }

    private JButton createQuickFillChip(String demoUsername) {
        JButton chip = new JButton(demoUsername);
        chip.setFont(ThemeConfig.FONT_SMALL);
        chip.setBackground(ThemeConfig.SURFACE_WHITE);
        chip.setForeground(ThemeConfig.PRIMARY_DARK);
        chip.setFocusPainted(false);
        chip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        chip.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ThemeConfig.PRIMARY_BLUE, 1, true),
                new EmptyBorder(2, 6, 2, 6)
        ));
        chip.setToolTipText("Điền nhanh tài khoản mẫu '" + demoUsername + "' (mật khẩu: 123456)");
        chip.addActionListener(e -> {
            txtUsername.setText(demoUsername);
            txtPassword.setText("123456");
        });
        return chip;
    }

    private void performLogin() {
        String host = txtServerIp.getText().trim();
        String portStr = txtServerPort.getText().trim();
        String username = txtUsername.getText().trim();
        String password = new String(txtPassword.getPassword());

        if (host.isEmpty()) {
            showInlineError("Vui lòng nhập địa chỉ Server IP.");
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portStr);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            showInlineError("Cổng TCP (Port) không hợp lệ (ví dụ: 9999).");
            return;
        }

        if (username.isEmpty() || password.isEmpty()) {
            showInlineError("Vui lòng nhập đầy đủ Tên đăng nhập và Mật khẩu.");
            return;
        }

        setFormBusy(true, "Đang kết nối TCP Socket tới " + host + ":" + port + "...");

        Thread connectWorker = new Thread(() -> {
            try {
                handedOffToMainFrame = false;
                socketService.connect(host, port, this);

                Packet loginReq = Packet.ok(PacketType.LOGIN_REQ, "Yêu cầu xác thực tài khoản");
                loginReq.putString("username", username);
                loginReq.putString("password", password);
                socketService.sendPacket(loginReq);
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> {
                    setFormBusy(false, "Không thể kết nối tới Server " + host + ":" + port);
                    JOptionPane.showMessageDialog(this,
                            "Không thể kết nối tới TCP Server tại " + host + ":" + port + ".\n"
                                    + "Hãy kiểm tra ServerMonitorFrame đã bấm 'Start Server' chưa.\n\nChi tiết: " + ex.getMessage(),
                            "Lỗi kết nối mạng", JOptionPane.ERROR_MESSAGE);
                });
            }
        }, "HR-LoginConnectWorker");
        connectWorker.setDaemon(true);
        connectWorker.start();
    }

    private void setFormBusy(boolean busy, String statusMsg) {
        btnLogin.setEnabled(!busy);
        txtServerIp.setEnabled(!busy);
        txtServerPort.setEnabled(!busy);
        txtUsername.setEnabled(!busy);
        txtPassword.setEnabled(!busy);
        lblStatus.setText(statusMsg);
        lblStatus.setForeground(busy ? ThemeConfig.PRIMARY_BLUE : ThemeConfig.TEXT_SECONDARY);
    }

    private void showInlineError(String errorMsg) {
        lblStatus.setText("⚠ " + errorMsg);
        lblStatus.setForeground(ThemeConfig.DANGER_RED);
    }

    @Override
    public void onPacketReceived(Packet packet) {
        if (handedOffToMainFrame || packet == null) {
            return;
        }

        if (packet.getType() == PacketType.LOGIN_RES) {
            if (packet.isOk()) {
                UserDTO loggedInUser = packet.getObject("user", UserDTO.class);
                java.lang.reflect.Type listType = new TypeToken<List<UserDTO>>() {}.getType();
                List<UserDTO> contacts = packet.getObject("contacts", listType);

                handedOffToMainFrame = true;
                MainChatFrame mainFrame = new MainChatFrame(socketService, loggedInUser, contacts);
                mainFrame.setVisible(true);
                dispose();
            } else {
                String err = packet.getMessage() != null ? packet.getMessage() : "Đăng nhập thất bại.";
                socketService.disconnectQuietly();
                setFormBusy(false, "Đăng nhập bị từ chối.");
                showInlineError(err);
                JOptionPane.showMessageDialog(this, err, "Đăng nhập thất bại", JOptionPane.WARNING_MESSAGE);
            }
        } else if (packet.getType() == PacketType.ERROR) {
            String err = packet.getMessage() != null ? packet.getMessage() : "Lỗi từ Server.";
            socketService.disconnectQuietly();
            setFormBusy(false, err);
            showInlineError(err);
        }
    }

    @Override
    public void onDisconnected(String reason, boolean intentional) {
        if (!handedOffToMainFrame && !intentional) {
            setFormBusy(false, reason);
            showInlineError(reason);
        }
    }

    public static void main(String[] args) {
        ThemeConfig.setupLookAndFeel();
        SwingUtilities.invokeLater(() -> {
            LoginFrame frame = new LoginFrame();
            frame.setVisible(true);
        });
    }
}
