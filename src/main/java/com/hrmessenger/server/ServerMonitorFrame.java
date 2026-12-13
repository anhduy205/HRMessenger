package com.hrmessenger.server;

import com.formdev.flatlaf.FlatLightLaf;
import com.hrmessenger.common.JsonUtil;
import com.hrmessenger.common.PacketType;
import com.hrmessenger.server.dao.DBConnection;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Giao diện giám sát TCP Server (Swing thuần code + FlatLaf Light).
 * Hiển thị danh sách User đang Online và bảng Live Encrypted Packet Log để chứng minh
 * mọi gói tin chat đi qua Server đều ở dạng bản mã AES-256-CBC (ciphertextBase64 + ivBase64 + keyId).
 */
public class ServerMonitorFrame extends JFrame implements ServerCallback {

    private static final Color PRIMARY_BLUE = new Color(0x02, 0x84, 0xC7);   // #0284C7
    private static final Color LIGHT_SKY = new Color(0xE0, 0xF2, 0xFE);      // #E0F2FE
    private static final Color BG_SLATE = new Color(0xF8, 0xFA, 0xFC);       // #F8FAFC
    private static final Color CARD_WHITE = new Color(0xFF, 0xFF, 0xFF);     // #FFFFFF
    private static final Color TEXT_DARK = new Color(0x0F, 0x17, 0x2A);      // #0F172A
    private static final Color TEXT_MUTED = new Color(0x47, 0x55, 0x69);     // #475569
    private static final Color BORDER_COLOR = new Color(0xCB, 0xD5, 0xE1);   // #CBD5E1
    private static final Color SUCCESS_GREEN = new Color(0x15, 0x80, 0x3D);  // #15803D
    private static final Color DANGER_RED = new Color(0xDC, 0x26, 0x26);     // #DC2626

    private static final int MAX_PACKET_ROWS = 500;

    private final ServerEngine serverEngine;

    private JTextField txtPort;
    private JButton btnStart;
    private JButton btnStop;
    private JButton btnCheckDb;
    private JButton btnClearLog;
    private JLabel lblServerStatus;
    private JLabel lblDbStatus;
    private JLabel lblOnlineCount;

    private DefaultTableModel onlineTableModel;
    private JTable tblOnlineUsers;

    private DefaultTableModel packetTableModel;
    private JTable tblPackets;

    private JTextArea txtPacketInspector;
    private JTextArea txtSystemLog;

    public ServerMonitorFrame() {
        this.serverEngine = new ServerEngine(this);
        initComponents();
        checkDatabaseAsync();
    }

    private void initComponents() {
        setTitle("HR Messenger Server — Giám sát TCP Socket & Bản mã AES-256 (Port 9999)");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1120, 700));
        setPreferredSize(new Dimension(1240, 760));

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(BG_SLATE);
        root.setBorder(new EmptyBorder(12, 14, 12, 14));

        root.add(buildHeaderCard(), BorderLayout.NORTH);
        root.add(buildCenterSplitPane(), BorderLayout.CENTER);

        setContentPane(root);
        pack();
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                handleExit();
            }
        });
    }

    private JPanel buildHeaderCard() {
        JPanel card = new JPanel(new BorderLayout(16, 10));
        card.setBackground(CARD_WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(12, 16, 12, 16)
        ));

        // Khối tiêu đề bên trái
        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));

        JLabel lblTitle = new JLabel("HR MESSENGER — TCP SERVER & ENCRYPTED PACKET MONITOR");
        lblTitle.setFont(new Font("Segoe UI", Font.BOLD, 17));
        lblTitle.setForeground(PRIMARY_BLUE);

        JLabel lblTeam = new JLabel("Nhóm thực hiện: Đinh Vy Hoàng • Đặng Nguyễn Anh Duy • Nguyễn Chí Cường");
        lblTeam.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblTeam.setForeground(TEXT_MUTED);

        titleBox.add(lblTitle);
        titleBox.add(Box.createVerticalStrut(3));
        titleBox.add(lblTeam);

        // Khối điều khiển bên phải
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        controls.setOpaque(false);

        JLabel lblPort = new JLabel("TCP Port:");
        lblPort.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblPort.setForeground(TEXT_DARK);

        txtPort = new JTextField("9999", 6);
        txtPort.setFont(new Font("Consolas", Font.BOLD, 13));
        txtPort.setHorizontalAlignment(JTextField.CENTER);

        btnStart = createStyledButton("▶ Start Server", PRIMARY_BLUE, Color.WHITE);
        btnStop = createStyledButton("■ Stop Server", DANGER_RED, Color.WHITE);
        btnStop.setEnabled(false);

        btnCheckDb = createStyledButton("Kiểm tra SQL", LIGHT_SKY, PRIMARY_BLUE);
        btnClearLog = createStyledButton("Xóa Log", BG_SLATE, TEXT_DARK);

        btnStart.addActionListener(e -> startServerAction());
        btnStop.addActionListener(e -> stopServerAction());
        btnCheckDb.addActionListener(e -> checkDatabaseAsync());
        btnClearLog.addActionListener(e -> {
            packetTableModel.setRowCount(0);
            txtPacketInspector.setText("");
            txtSystemLog.setText("");
        });

        controls.add(lblPort);
        controls.add(txtPort);
        controls.add(btnStart);
        controls.add(btnStop);
        controls.add(btnCheckDb);
        controls.add(btnClearLog);

        // Dòng trạng thái phía dưới header
        JPanel statusStrip = new JPanel(new BorderLayout(12, 0));
        statusStrip.setBackground(LIGHT_SKY);
        statusStrip.setBorder(new EmptyBorder(6, 12, 6, 12));

        lblServerStatus = new JLabel("● Trạng thái Server: ĐÃ DỪNG");
        lblServerStatus.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblServerStatus.setForeground(DANGER_RED);

        lblDbStatus = new JLabel("Đang kiểm tra kết nối SQL Server...");
        lblDbStatus.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblDbStatus.setForeground(TEXT_DARK);

        statusStrip.add(lblServerStatus, BorderLayout.WEST);
        statusStrip.add(lblDbStatus, BorderLayout.EAST);

        card.add(titleBox, BorderLayout.WEST);
        card.add(controls, BorderLayout.EAST);
        card.add(statusStrip, BorderLayout.SOUTH);
        return card;
    }

    private JSplitPane buildCenterSplitPane() {
        // Bảng 1: Danh sách User đang Online (bên trái)
        JPanel leftCard = new JPanel(new BorderLayout(0, 8));
        leftCard.setBackground(CARD_WHITE);
        leftCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(10, 10, 10, 10)
        ));

        lblOnlineCount = new JLabel("Nhân sự đang Online (0)");
        lblOnlineCount.setFont(new Font("Segoe UI", Font.BOLD, 14));
        lblOnlineCount.setForeground(TEXT_DARK);

        onlineTableModel = new DefaultTableModel(
                new Object[]{"ID", "Username", "Họ và tên", "Vai trò", "IP:Port", "Giờ vào"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tblOnlineUsers = new JTable(onlineTableModel);
        tblOnlineUsers.setRowHeight(26);
        tblOnlineUsers.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        tblOnlineUsers.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tblOnlineUsers.getColumnModel().getColumn(0).setPreferredWidth(36);
        tblOnlineUsers.getColumnModel().getColumn(1).setPreferredWidth(85);
        tblOnlineUsers.getColumnModel().getColumn(2).setPreferredWidth(135);
        tblOnlineUsers.getColumnModel().getColumn(3).setPreferredWidth(95);
        tblOnlineUsers.getColumnModel().getColumn(4).setPreferredWidth(105);
        tblOnlineUsers.getColumnModel().getColumn(5).setPreferredWidth(68);

        leftCard.add(lblOnlineCount, BorderLayout.NORTH);
        leftCard.add(new JScrollPane(tblOnlineUsers), BorderLayout.CENTER);

        // Bảng 2: Live Encrypted Packet Log (bên phải trên)
        JPanel packetCard = new JPanel(new BorderLayout(0, 8));
        packetCard.setBackground(CARD_WHITE);
        packetCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(10, 10, 10, 10)
        ));

        JLabel lblPacketTitle = new JLabel(
                "Bảng Log Gói Tin JSON Trực Tiếp Qua Socket (Chứng minh Server chỉ thấy Ciphertext + IV + KeyID)");
        lblPacketTitle.setFont(new Font("Segoe UI", Font.BOLD, 14));
        lblPacketTitle.setForeground(PRIMARY_BLUE);

        packetTableModel = new DefaultTableModel(
                new Object[]{"Thời gian", "Chiều", "Phiên Client", "PacketType", "Chuỗi JSON Gốc Đi Qua Mạng"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tblPackets = new JTable(packetTableModel);
        tblPackets.setRowHeight(25);
        tblPackets.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tblPackets.setFont(new Font("Consolas", Font.PLAIN, 12));
        tblPackets.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tblPackets.getColumnModel().getColumn(0).setPreferredWidth(75);
        tblPackets.getColumnModel().getColumn(1).setPreferredWidth(55);
        tblPackets.getColumnModel().getColumn(2).setPreferredWidth(185);
        tblPackets.getColumnModel().getColumn(3).setPreferredWidth(150);
        tblPackets.getColumnModel().getColumn(4).setPreferredWidth(460);

        tblPackets.setDefaultRenderer(Object.class, new PacketRowRenderer());

        tblPackets.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = tblPackets.getSelectedRow();
                if (row >= 0) {
                    String rawJson = String.valueOf(packetTableModel.getValueAt(row, 4));
                    txtPacketInspector.setText(JsonUtil.toPrettyJson(rawJson));
                    txtPacketInspector.setCaretPosition(0);
                }
            }
        });

        packetCard.add(lblPacketTitle, BorderLayout.NORTH);
        packetCard.add(new JScrollPane(tblPackets), BorderLayout.CENTER);

        // Khung dưới bên phải: Chi tiết gói tin JSON & Nhật ký hệ thống
        JTabbedPane bottomTabs = new JTabbedPane();
        bottomTabs.setFont(new Font("Segoe UI", Font.BOLD, 12));

        txtPacketInspector = new JTextArea();
        txtPacketInspector.setEditable(false);
        txtPacketInspector.setFont(new Font("Consolas", Font.PLAIN, 13));
        txtPacketInspector.setBackground(new Color(0xF8, 0xFA, 0xFC));
        txtPacketInspector.setForeground(TEXT_DARK);
        txtPacketInspector.setBorder(new EmptyBorder(8, 10, 8, 10));
        txtPacketInspector.setText("// Bấm chọn một dòng trong Bảng Log Gói Tin phía trên để phóng to cấu trúc JSON (ciphertextBase64, ivBase64, keyId)...");

        txtSystemLog = new JTextArea();
        txtSystemLog.setEditable(false);
        txtSystemLog.setFont(new Font("Consolas", Font.PLAIN, 12));
        txtSystemLog.setBackground(CARD_WHITE);
        txtSystemLog.setForeground(TEXT_DARK);
        txtSystemLog.setBorder(new EmptyBorder(8, 10, 8, 10));

        bottomTabs.addTab("🔍 Soi Chi Tiết JSON Gói Tin Đang Chọn", new JScrollPane(txtPacketInspector));
        bottomTabs.addTab("📋 Nhật Ký Sự Kiện & Phân Quyền RBAC", new JScrollPane(txtSystemLog));

        JSplitPane rightVerticalSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, packetCard, bottomTabs);
        rightVerticalSplit.setResizeWeight(0.64);
        rightVerticalSplit.setBorder(null);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftCard, rightVerticalSplit);
        mainSplit.setResizeWeight(0.32);
        mainSplit.setDividerLocation(400);
        mainSplit.setBorder(null);
        return mainSplit;
    }

    private JButton createStyledButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(bg.darker(), 1, true),
                new EmptyBorder(6, 12, 6, 12)
        ));
        return btn;
    }

    private void startServerAction() {
        int port;
        try {
            port = Integer.parseInt(txtPort.getText().trim());
            if (port < 1024 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Cổng TCP (Port) phải là số nguyên từ 1024 đến 65535 (mặc định: 9999).",
                    "Cổng không hợp lệ", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try {
            DBConnection.reloadConfiguration();
            serverEngine.start(port);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this,
                    "Không thể mở cổng TCP " + port + " (có thể cổng đang được sử dụng bởi tiến trình khác):\n" + ex.getMessage(),
                    "Lỗi khởi động Server", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void stopServerAction() {
        serverEngine.stop();
    }

    private void checkDatabaseAsync() {
        lblDbStatus.setText("Đang kiểm tra kết nối SQL Server...");
        lblDbStatus.setForeground(TEXT_MUTED);
        Thread t = new Thread(() -> {
            DBConnection.reloadConfiguration();
            String summary = DBConnection.testConnectionSummary();
            boolean ok = summary.startsWith("SQL Server OK");
            SwingUtilities.invokeLater(() -> {
                lblDbStatus.setText((ok ? "✔ " : "✘ ") + summary);
                lblDbStatus.setForeground(ok ? SUCCESS_GREEN : DANGER_RED);
            });
        }, "HR-DBHealthCheck");
        t.setDaemon(true);
        t.start();
    }

    private void handleExit() {
        if (serverEngine.isRunning()) {
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Server đang hoạt động. Bạn có chắc muốn ngắt toàn bộ kết nối và đóng Server?",
                    "Xác nhận tắt Server", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (confirm != JOptionPane.YES_OPTION) {
                return;
            }
            serverEngine.stop();
        }
        dispose();
        System.exit(0);
    }

    @Override
    public void onServerStateChanged(boolean running, int port, String statusMessage) {
        SwingUtilities.invokeLater(() -> {
            btnStart.setEnabled(!running);
            txtPort.setEnabled(!running);
            btnStop.setEnabled(running);
            if (running) {
                lblServerStatus.setText("● Trạng thái Server: ĐANG CHẠY (" + statusMessage + ")");
                lblServerStatus.setForeground(SUCCESS_GREEN);
            } else {
                lblServerStatus.setText("● Trạng thái Server: ĐÃ DỪNG");
                lblServerStatus.setForeground(DANGER_RED);
            }
        });
    }

    @Override
    public void onOnlineUsersChanged(List<OnlineSessionInfo> onlineUsers) {
        SwingUtilities.invokeLater(() -> {
            onlineTableModel.setRowCount(0);
            for (OnlineSessionInfo info : onlineUsers) {
                onlineTableModel.addRow(new Object[]{
                        info.getUserId(),
                        "@" + info.getUsername(),
                        info.getFullName(),
                        info.getRole().name(),
                        info.getRemoteEndpoint(),
                        info.getConnectedAt()
                });
            }
            lblOnlineCount.setText("Nhân sự đang Online (" + onlineUsers.size() + ")");
        });
    }

    @Override
    public void onPacketLogged(String timestamp, String direction, String endpoint,
                               PacketType packetType, String maskedRawJson) {
        SwingUtilities.invokeLater(() -> {
            if (packetTableModel.getRowCount() >= MAX_PACKET_ROWS) {
                packetTableModel.removeRow(0);
            }
            packetTableModel.addRow(new Object[]{
                    timestamp,
                    direction,
                    endpoint,
                    packetType != null ? packetType.name() : "UNKNOWN",
                    maskedRawJson
            });
            int lastRow = packetTableModel.getRowCount() - 1;
            if (lastRow >= 0 && tblPackets.getSelectedRow() == -1) {
                tblPackets.scrollRectToVisible(tblPackets.getCellRect(lastRow, 0, true));
            }
        });
    }

    @Override
    public void onSystemLog(String timestamp, String level, String message) {
        SwingUtilities.invokeLater(() -> {
            txtSystemLog.append("[" + timestamp + "] [" + level + "] " + message + "\n");
            txtSystemLog.setCaretPosition(txtSystemLog.getDocument().getLength());
        });
    }

    /**
     * Tô màu trực quan cho từng nhóm gói tin trên bảng Monitor để dễ thuyết trình khi vấn đáp.
     */
    private static class PacketRowRenderer extends DefaultTableCellRenderer {
        private static final Color BG_ENCRYPTED_MSG = new Color(0xE0, 0xF2, 0xFE); // Xanh nhạt cho tin nhắn bản mã
        private static final Color BG_KEY_ROTATION = new Color(0xDC, 0xFC, 0xE7);  // Xanh lá nhạt cho xoay khóa
        private static final Color BG_DENIED = new Color(0xFE, 0xE2, 0xE2);        // Đỏ nhạt cho chặn RBAC / lỗi

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus, int row, int column) {
            Component comp = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected) {
                String typeStr = String.valueOf(table.getModel().getValueAt(row, 3));
                if ("SEND_MESSAGE".equals(typeStr) || "RECEIVE_MESSAGE".equals(typeStr)) {
                    comp.setBackground(BG_ENCRYPTED_MSG);
                    comp.setForeground(TEXT_DARK);
                } else if ("ROTATE_KEY_REQ".equals(typeStr) || "KEY_ROTATED".equals(typeStr)) {
                    comp.setBackground(BG_KEY_ROTATION);
                    comp.setForeground(TEXT_DARK);
                } else if ("PERMISSION_DENIED".equals(typeStr) || "ERROR".equals(typeStr)) {
                    comp.setBackground(BG_DENIED);
                    comp.setForeground(DANGER_RED);
                } else {
                    comp.setBackground(CARD_WHITE);
                    comp.setForeground(TEXT_DARK);
                }
            }
            return comp;
        }
    }

    public static void main(String[] args) {
        try {
            FlatLightLaf.setup();
            UIManager.put("Button.arc", 8);
            UIManager.put("Component.arc", 8);
            UIManager.put("TextComponent.arc", 8);
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> {
            ServerMonitorFrame frame = new ServerMonitorFrame();
            frame.setVisible(true);
        });
    }
}
