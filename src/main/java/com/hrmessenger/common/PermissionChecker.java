package com.hrmessenger.common;

/**
 * Bộ kiểm tra phân quyền truy cập (RBAC) cho hệ thống nhắn tin phòng Nhân sự.
 * Server bắt buộc gọi class này trước mọi thao tác mở hội thoại, gửi tin, xoay khóa và quản trị.
 */
public final class PermissionChecker {

    private PermissionChecker() {
    }

    /**
     * Kiểm tra quyền nhắn tin và mở lịch sử hội thoại 1-1 giữa 2 vai trò:
     * - HR_MANAGER: Nhắn tin được với HR_MANAGER, HR_STAFF, EMPLOYEE.
     * - HR_STAFF  : Nhắn tin được với HR_MANAGER, HR_STAFF, EMPLOYEE.
     * - EMPLOYEE  : CHỈ nhắn tin được với HR_MANAGER và HR_STAFF (CẤM EMPLOYEE <-> EMPLOYEE).
     */
    public static boolean canChat(Role senderRole, Role receiverRole) {
        if (senderRole == null || receiverRole == null) {
            return false;
        }
        if (senderRole == Role.EMPLOYEE && receiverRole == Role.EMPLOYEE) {
            return false;
        }
        return true;
    }

    /**
     * Kiểm tra quyền mở bảng quản trị nhân sự (thêm tài khoản, khóa/mở khóa, đổi vai trò).
     * Chỉ duy nhất HR_MANAGER được phép.
     */
    public static boolean canManageUsers(Role actorRole) {
        return actorRole == Role.HR_MANAGER;
    }

    /**
     * Kiểm tra quyền xoay khóa AES (Key Rotation) trong hội thoại 1-1 đang tham gia.
     * Cán bộ phòng Nhân sự (HR_MANAGER và HR_STAFF) được phép xoay khóa hội thoại mình tham gia;
     * EMPLOYEE không được phép tự ý xoay khóa bảo mật.
     */
    public static boolean canRotateKey(Role actorRole) {
        return actorRole == Role.HR_MANAGER || actorRole == Role.HR_STAFF;
    }

    /**
     * Kiểm tra quyền xoay khóa bất kỳ hội thoại nào từ bảng Quản trị hệ thống.
     */
    public static boolean canRotateAnyConversationKey(Role actorRole) {
        return actorRole == Role.HR_MANAGER;
    }

    /**
     * Sinh thông điệp từ chối phân quyền rõ ràng để Server trả về cho Client.
     */
    public static String explainChatDenial(Role senderRole, Role receiverRole) {
        if (senderRole == Role.EMPLOYEE && receiverRole == Role.EMPLOYEE) {
            return "Từ chối phân quyền (RBAC): Tài khoản Nhân viên (EMPLOYEE) chỉ được phép nhắn tin "
                    + "với bộ phận Nhân sự (HR_MANAGER hoặc HR_STAFF), không được nhắn tin trực tiếp với EMPLOYEE khác.";
        }
        return "Từ chối phân quyền (RBAC): Bạn không có quyền thực hiện hội thoại này.";
    }
}
