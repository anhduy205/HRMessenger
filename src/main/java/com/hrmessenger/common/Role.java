package com.hrmessenger.common;

import java.util.Locale;

/**
 * Định nghĩa các vai trò phân quyền (RBAC) trong phòng Nhân sự và doanh nghiệp.
 */
public enum Role {
    HR_MANAGER("Trưởng phòng Nhân sự"),
    HR_STAFF("Chuyên viên Nhân sự"),
    EMPLOYEE("Nhân viên");

    private final String displayName;

    Role(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static Role fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Vai trò (Role) không được để trống.");
        }
        return Role.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    }
}
