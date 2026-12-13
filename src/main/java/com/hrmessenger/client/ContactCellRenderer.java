package com.hrmessenger.client;

import com.hrmessenger.common.PermissionChecker;
import com.hrmessenger.common.Role;
import com.hrmessenger.common.UserDTO;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.border.EmptyBorder;

/**
 * Custom ListCellRenderer hiển thị danh sách nhân sự trong MainChatFrame
 * kèm chấm xanh Online/Offline, phòng ban và badge vai trò (HR_MANAGER, HR_STAFF, EMPLOYEE).
 */
public class ContactCellRenderer extends JPanel implements ListCellRenderer<UserDTO> {

    private final Role viewerRole;

    private final JLabel lblStatusDot = new JLabel("●");
    private final JLabel lblFullName = new JLabel();
    private final JLabel lblUsernameDept = new JLabel();
    private final JLabel lblRoleBadge = new JLabel();
    private final JLabel lblRbacTag = new JLabel();

    public ContactCellRenderer(Role viewerRole) {
        this.viewerRole = viewerRole;
        setLayout(new BorderLayout(10, 4));

        JPanel leftBox = new JPanel(new BorderLayout(8, 0));
        leftBox.setOpaque(false);

        lblStatusDot.setFont(ThemeConfig.FONT_SUBTITLE);

        JPanel textCol = new JPanel();
        textCol.setOpaque(false);
        textCol.setLayout(new BoxLayout(textCol, BoxLayout.Y_AXIS));

        lblFullName.setFont(ThemeConfig.FONT_BOLD);
        lblFullName.setForeground(ThemeConfig.TEXT_PRIMARY);

        lblUsernameDept.setFont(ThemeConfig.FONT_SMALL);
        lblUsernameDept.setForeground(ThemeConfig.TEXT_SECONDARY);

        textCol.add(lblFullName);
        textCol.add(Box.createVerticalStrut(2));
        textCol.add(lblUsernameDept);

        leftBox.add(lblStatusDot, BorderLayout.WEST);
        leftBox.add(textCol, BorderLayout.CENTER);

        JPanel rightCol = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 4));
        rightCol.setOpaque(false);

        lblRbacTag.setOpaque(true);
        lblRbacTag.setFont(ThemeConfig.FONT_SMALL);
        lblRbacTag.setBorder(new EmptyBorder(2, 6, 2, 6));
        lblRbacTag.setBackground(new Color(0xFE, 0xE2, 0xE2));
        lblRbacTag.setForeground(ThemeConfig.DANGER_RED);

        rightCol.add(lblRbacTag);
        rightCol.add(lblRoleBadge);

        add(leftBox, BorderLayout.CENTER);
        add(rightCol, BorderLayout.EAST);
    }

    @Override
    public Component getListCellRendererComponent(JList<? extends UserDTO> list, UserDTO user,
                                                  int index, boolean isSelected, boolean cellHasFocus) {
        if (user == null) {
            return this;
        }

        boolean allowedByRbac = PermissionChecker.canChat(viewerRole, user.getRole());

        if (!user.isActive()) {
            lblStatusDot.setText("✖");
            lblStatusDot.setForeground(ThemeConfig.DANGER_RED);
            lblFullName.setText(user.getFullName() + " (Đã khóa)");
            lblFullName.setForeground(ThemeConfig.TEXT_SECONDARY);
        } else if (user.isOnline()) {
            lblStatusDot.setText("●");
            lblStatusDot.setForeground(ThemeConfig.ONLINE_GREEN);
            lblFullName.setText(user.getFullName());
            lblFullName.setForeground(ThemeConfig.TEXT_PRIMARY);
        } else {
            lblStatusDot.setText("●");
            lblStatusDot.setForeground(ThemeConfig.OFFLINE_GRAY);
            lblFullName.setText(user.getFullName());
            lblFullName.setForeground(ThemeConfig.TEXT_PRIMARY);
        }

        String onlineText = !user.isActive() ? "Bị khóa" : (user.isOnline() ? "Online" : "Offline");
        String dept = (user.getDepartment() != null && !user.getDepartment().isBlank())
                ? user.getDepartment() : "Nhân sự";
        lblUsernameDept.setText("@" + user.getUsername() + " • " + dept + " • " + onlineText);

        ThemeConfig.styleRoleBadge(lblRoleBadge, user.getRole());

        if (!allowedByRbac) {
            lblRbacTag.setText("Hạn chế");
            lblRbacTag.setVisible(true);
        } else {
            lblRbacTag.setVisible(false);
        }

        if (isSelected) {
            setBackground(ThemeConfig.SKY_LIGHT);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 4, 1, 0, ThemeConfig.PRIMARY_BLUE),
                    new EmptyBorder(8, 8, 8, 10)
            ));
        } else {
            setBackground(ThemeConfig.SURFACE_WHITE);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xE2, 0xE8, 0xF0)),
                    new EmptyBorder(8, 12, 8, 10)
            ));
        }

        return this;
    }
}
