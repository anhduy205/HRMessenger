package com.hrmessenger.client.ui;

import com.formdev.flatlaf.FlatLightLaf;
import com.hrmessenger.common.Role;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;

/**
 * Tiện ích cấu hình giao diện FlatLaf Light và bảng màu chuẩn độ tương phản cao
 * (#0284C7, #E0F2FE, #F8FAFC, #FFFFFF). Được gọi trong initCustomUI() bên ngoài
 * initComponents() để không xung đột với NetBeans GUI Builder (tab Design).
 */
public final class UiTheme {

    public static final Color PRIMARY_BLUE = new Color(0x02, 0x84, 0xC7);   // #0284C7
    public static final Color PRIMARY_DARK = new Color(0x03, 0x69, 0xA1);   // #0369A1
    public static final Color SKY_LIGHT = new Color(0xE0, 0xF2, 0xFE);      // #E0F2FE
    public static final Color BG_SLATE = new Color(0xF8, 0xFA, 0xFC);       // #F8FAFC
    public static final Color SURFACE_WHITE = new Color(0xFF, 0xFF, 0xFF);  // #FFFFFF

    public static final Color TEXT_PRIMARY = new Color(0x0F, 0x17, 0x2A);   // #0F172A
    public static final Color TEXT_SECONDARY = new Color(0x47, 0x55, 0x69); // #475569
    public static final Color BORDER_COLOR = new Color(0xCB, 0xD5, 0xE1);   // #CBD5E1

    public static final Color ONLINE_GREEN = new Color(0x16, 0xA3, 0x4A);   // #16A34A
    public static final Color OFFLINE_GRAY = new Color(0x94, 0xA3, 0xB8);   // #94A3B8
    public static final Color DANGER_RED = new Color(0xDC, 0x26, 0x26);     // #DC2626

    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 16);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 11);
    public static final Font FONT_BADGE = new Font("Segoe UI", Font.BOLD, 11);
    public static final Font FONT_MONO = new Font("Consolas", Font.PLAIN, 12);

    private static boolean initialized = false;

    private UiTheme() {
    }

    public static synchronized void setupFlatLaf() {
        if (initialized) {
            return;
        }
        try {
            FlatLightLaf.setup();
            UIManager.put("Button.arc", 8);
            UIManager.put("Component.arc", 8);
            UIManager.put("TextComponent.arc", 8);
            UIManager.put("ScrollBar.width", 10);
            UIManager.put("ScrollBar.thumbArc", 999);
            UIManager.put("Component.focusWidth", 1);
            UIManager.put("Component.focusedBorderColor", PRIMARY_BLUE);
            initialized = true;
        } catch (Exception ignored) {
        }
    }

    public static void styleCardPanel(JPanel panel, int padTop, int padLeft, int padBottom, int padRight) {
        panel.setBackground(SURFACE_WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(padTop, padLeft, padBottom, padRight)
        ));
    }

    public static void stylePrimaryButton(JButton btn) {
        btn.setFont(FONT_BOLD);
        btn.setBackground(PRIMARY_BLUE);
        btn.setForeground(SURFACE_WHITE);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PRIMARY_DARK, 1, true),
                new EmptyBorder(6, 14, 6, 14)
        ));
    }

    public static void styleSecondaryButton(JButton btn) {
        btn.setFont(FONT_BOLD);
        btn.setBackground(SKY_LIGHT);
        btn.setForeground(PRIMARY_DARK);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PRIMARY_BLUE, 1, true),
                new EmptyBorder(6, 12, 6, 12)
        ));
    }

    public static void styleNeutralButton(JButton btn) {
        btn.setFont(FONT_BOLD);
        btn.setBackground(SURFACE_WHITE);
        btn.setForeground(TEXT_PRIMARY);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(6, 12, 6, 12)
        ));
    }

    public static void styleDangerButton(JButton btn) {
        btn.setFont(FONT_BOLD);
        btn.setBackground(new Color(0xFE, 0xE2, 0xE2));
        btn.setForeground(DANGER_RED);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(DANGER_RED, 1, true),
                new EmptyBorder(6, 12, 6, 12)
        ));
    }

    public static void styleRoleBadge(JLabel label, Role role) {
        label.setOpaque(true);
        label.setFont(FONT_BADGE);
        label.setBorder(new EmptyBorder(2, 8, 2, 8));
        if (role == null) {
            label.setText("UNKNOWN");
            label.setBackground(BG_SLATE);
            label.setForeground(TEXT_SECONDARY);
            return;
        }
        label.setText(role.name());
        switch (role) {
            case HR_MANAGER -> {
                label.setBackground(SKY_LIGHT);
                label.setForeground(PRIMARY_DARK);
            }
            case HR_STAFF -> {
                label.setBackground(new Color(0xCC, 0xFB, 0xF1));
                label.setForeground(new Color(0x0F, 0x76, 0x6E));
            }
            case EMPLOYEE -> {
                label.setBackground(new Color(0xF1, 0xF5, 0xF9));
                label.setForeground(new Color(0x33, 0x41, 0x55));
            }
        }
    }
}
