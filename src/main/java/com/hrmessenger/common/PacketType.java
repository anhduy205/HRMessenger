package com.hrmessenger.common;

/**
 * Danh mục mã loại gói tin JSON trao đổi qua TCP Socket giữa Client và Server.
 */
public enum PacketType {
    // Xác thực & Quản lý phiên
    LOGIN_REQ,
    LOGIN_RES,
    LOGOUT_REQ,
    FORCE_LOGOUT,

    // Danh bạ & Trạng thái trực tuyến
    USER_LIST_UPDATE,

    // Hội thoại 1-1 & Truyền nhận bản mã AES-256-CBC
    OPEN_CONVERSATION_REQ,
    OPEN_CONVERSATION_RES,
    SEND_MESSAGE,
    SEND_MESSAGE_ACK,
    RECEIVE_MESSAGE,

    // Quản lý phiên bản khóa (Key Rotation)
    ROTATE_KEY_REQ,
    KEY_ROTATED,

    // Quản trị nhân sự (chỉ dành cho HR_MANAGER)
    ADMIN_LIST_USERS_REQ,
    ADMIN_CREATE_USER_REQ,
    ADMIN_TOGGLE_ACTIVE_REQ,
    ADMIN_CHANGE_ROLE_REQ,
    ADMIN_ROTATE_KEY_REQ,
    ADMIN_ACTION_RES,

    // Gói tin từ chối phân quyền RBAC & báo lỗi
    PERMISSION_DENIED,
    ERROR
}
