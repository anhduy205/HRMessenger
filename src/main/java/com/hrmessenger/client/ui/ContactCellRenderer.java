package com.hrmessenger.client.ui;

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
 * Custom ListCellRenderer gắn vào lstContacts trong initCustomUI() của FrmChat,
 * hiển thị chấm xanh Online/Offline, phòng ban và badge vai trò RBAC.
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
        setLayout(new BorderLayout(8, 2));

        JPanel leftBox = new JPanel(new BorderLayout(8, 0));
        leftBox.setOpaque(false);

        lblStatusDot.setFont(UiTheme.FONT_SUBTITLE);

        JPanel textCol = new JPanel();
        textCol.setOpaque(false);
        textCol.setLayout(new BoxLayout(textCol, BoxLayout.Y_AXIS));

        lblFullName.setFont(UiTheme.FONT_BOLD);
        lblFullName.setForeground(UiTheme.TEXT_PRIMARY);

        lblUsernameDept.setFont(UiTheme.FONT_SMALL);
        lblUsernameDept.setForeground(UiTheme.TEXT_SECONDARY);

        textCol.add(lblFullName);
        textCol.add(Box.createVerticalStrut(2));
        textCol.add(lblUsernameDept);

        leftBox.add(lblStatusDot, BorderLayout.WEST);
        leftBox.add(textCol, BorderLayout.CENTER);

        JPanel rightCol = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 4));
        rightCol.setOpaque(false);

        lblRbacTag.setOpaque(true);
        lblRbacTag.setFont(UiTheme.FONT_SMALL);
        lblRbacTag.setBorder(new EmptyBorder(2, 5, 2, 5));
        lblRbacTag.setBackground(new Color(0xFE, 0xE2, 0xE2));
        lblRbacTag.setForeground(UiTheme.DANGER_RED);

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
            lblStatusDot.setForeground(UiTheme.DANGER_RED);
            lblFullName.setText(user.getFullName() + " (Đã khóa)");
            lblFullName.setForeground(UiTheme.TEXT_SECONDARY);
        } else if (user.isOnline()) {
            lblStatusDot.setText("●");
            lblStatusDot.setForeground(UiTheme.ONLINE_GREEN);
            lblFullName.setText(user.getFullName());
            lblFullName.setForeground(UiTheme.TEXT_PRIMARY);
        } else {
            lblStatusDot.setText("●");
            lblStatusDot.setForeground(UiTheme.OFFLINE_GRAY);
            lblFullName.setText(user.getFullName());
            lblFullName.setForeground(UiTheme.TEXT_PRIMARY);
        }

        String onlineText = !user.isActive() ? "Bị khóa" : (user.isOnline() ? "Online" : "Offline");
        String dept = (user.getDepartment() != null && !user.getDepartment().isBlank())
                ? user.getDepartment() : "Nhân sự";
        lblUsernameDept.setText("@" + user.getUsername() + " • " + dept + " • " + onlineText);

        UiTheme.styleRoleBadge(lblRoleBadge, user.getRole());

        if (!allowedByRbac) {
            lblRbacTag.setText("Hạn chế");
            lblRbacTag.setVisible(true);
        } else {
            lblRbacTag.setVisible(false);
        }

        if (isSelected) {
            setBackground(UiTheme.SKY_LIGHT);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 4, 1, 0, UiTheme.PRIMARY_BLUE),
                    new EmptyBorder(7, 8, 7, 8)
            ));
        } else {
            setBackground(UiTheme.SURFACE_WHITE);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xE2, 0xE8, 0xF0)),
                    new EmptyBorder(7, 12, 7, 8)
            ));
        }
        return this;
    }
}
