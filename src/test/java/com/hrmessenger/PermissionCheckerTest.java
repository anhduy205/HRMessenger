package com.hrmessenger;

import com.hrmessenger.common.PermissionChecker;
import com.hrmessenger.common.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kiểm thử đơn vị (JUnit 5) cho toàn bộ ma trận phân quyền RBAC giữa
 * HR_MANAGER, HR_STAFF và EMPLOYEE.
 */
class PermissionCheckerTest {

    @Test
    @DisplayName("1. HR_MANAGER được phép nhắn tin với mọi vai trò (HR_MANAGER, HR_STAFF, EMPLOYEE)")
    void testHrManagerChatPermissions() {
        assertTrue(PermissionChecker.canChat(Role.HR_MANAGER, Role.HR_MANAGER));
        assertTrue(PermissionChecker.canChat(Role.HR_MANAGER, Role.HR_STAFF));
        assertTrue(PermissionChecker.canChat(Role.HR_MANAGER, Role.EMPLOYEE));
    }

    @Test
    @DisplayName("2. HR_STAFF được phép nhắn tin với HR_MANAGER, HR_STAFF khác và EMPLOYEE")
    void testHrStaffChatPermissions() {
        assertTrue(PermissionChecker.canChat(Role.HR_STAFF, Role.HR_MANAGER));
        assertTrue(PermissionChecker.canChat(Role.HR_STAFF, Role.HR_STAFF));
        assertTrue(PermissionChecker.canChat(Role.HR_STAFF, Role.EMPLOYEE));
    }

    @Test
    @DisplayName("3. EMPLOYEE chỉ được nhắn tin với HR_MANAGER và HR_STAFF, BỊ CẤM nhắn tin với EMPLOYEE khác")
    void testEmployeeChatPermissions() {
        assertTrue(PermissionChecker.canChat(Role.EMPLOYEE, Role.HR_MANAGER));
        assertTrue(PermissionChecker.canChat(Role.EMPLOYEE, Role.HR_STAFF));

        // Cặp bị cấm nghiêm ngặt ở Server
        assertFalse(PermissionChecker.canChat(Role.EMPLOYEE, Role.EMPLOYEE),
                "EMPLOYEE không được phép nhắn tin hoặc tải lịch sử hội thoại với EMPLOYEE khác");

        String denialMsg = PermissionChecker.explainChatDenial(Role.EMPLOYEE, Role.EMPLOYEE);
        assertNotNull(denialMsg);
        assertTrue(denialMsg.contains("EMPLOYEE"));
    }

    @Test
    @DisplayName("4. Kiểm tra an toàn với tham số null trong canChat")
    void testNullRoleSafety() {
        assertFalse(PermissionChecker.canChat(null, Role.HR_MANAGER));
        assertFalse(PermissionChecker.canChat(Role.HR_MANAGER, null));
        assertFalse(PermissionChecker.canChat(null, null));
    }

    @Test
    @DisplayName("5. Quyền quản trị tài khoản và xoay khóa theo phân quyền phòng Nhân sự")
    void testAdminAndKeyRotationPermissions() {
        // Quản trị người dùng: chỉ HR_MANAGER
        assertTrue(PermissionChecker.canManageUsers(Role.HR_MANAGER));
        assertFalse(PermissionChecker.canManageUsers(Role.HR_STAFF));
        assertFalse(PermissionChecker.canManageUsers(Role.EMPLOYEE));
        assertFalse(PermissionChecker.canManageUsers(null));

        // Xoay khóa hội thoại bất kỳ từ panel quản trị: chỉ HR_MANAGER
        assertTrue(PermissionChecker.canRotateAnyConversationKey(Role.HR_MANAGER));
        assertFalse(PermissionChecker.canRotateAnyConversationKey(Role.HR_STAFF));
        assertFalse(PermissionChecker.canRotateAnyConversationKey(Role.EMPLOYEE));

        // Xoay khóa trong khung chat nhân sự: HR_MANAGER & HR_STAFF được phép, EMPLOYEE bị chặn
        assertTrue(PermissionChecker.canRotateKey(Role.HR_MANAGER));
        assertTrue(PermissionChecker.canRotateKey(Role.HR_STAFF));
        assertFalse(PermissionChecker.canRotateKey(Role.EMPLOYEE));
        assertFalse(PermissionChecker.canRotateKey(null));
    }
}
