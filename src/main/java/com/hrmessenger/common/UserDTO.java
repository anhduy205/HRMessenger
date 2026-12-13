package com.hrmessenger.common;

/**
 * DTO thông tin tài khoản người dùng trao đổi qua JSON (tuyệt đối không chứa password_hash và salt).
 */
public class UserDTO {

    private int userId;
    private String username;
    private String fullName;
    private Role role;
    private String department;
    private boolean active;
    private boolean online;
    private String createdAt;

    public UserDTO() {
    }

    public UserDTO(int userId, String username, String fullName, Role role,
                   String department, boolean active, boolean online, String createdAt) {
        this.userId = userId;
        this.username = username;
        this.fullName = fullName;
        this.role = role;
        this.department = department;
        this.active = active;
        this.online = online;
        this.createdAt = createdAt;
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isOnline() {
        return online;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return fullName + " (@" + username + " - " + role + ")";
    }
}
