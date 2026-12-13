package com.hrmessenger.server.dao;

import com.hrmessenger.common.CryptoUtil;
import com.hrmessenger.common.Role;
import com.hrmessenger.common.UserDTO;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO truy xuất bảng Users: xác thực SHA-256 + Salt, kiểm tra is_active và quản trị RBAC.
 */
public class UserDAO {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public enum AuthStatus {
        SUCCESS,
        INVALID_CREDENTIALS,
        ACCOUNT_LOCKED
    }

    public static class AuthResult {
        private final AuthStatus status;
        private final UserDTO user;

        public AuthResult(AuthStatus status, UserDTO user) {
            this.status = status;
            this.user = user;
        }

        public AuthStatus getStatus() {
            return status;
        }

        public UserDTO getUser() {
            return user;
        }
    }

    public AuthResult authenticate(String username, String rawPassword) throws SQLException {
        if (username == null || username.isBlank() || rawPassword == null) {
            return new AuthResult(AuthStatus.INVALID_CREDENTIALS, null);
        }

        String sql = "SELECT user_id, username, full_name, password_hash, salt, role, department, is_active, created_at "
                   + "FROM dbo.Users WHERE username = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return new AuthResult(AuthStatus.INVALID_CREDENTIALS, null);
                }

                String expectedHash = rs.getString("password_hash");
                String salt = rs.getString("salt");
                boolean active = rs.getBoolean("is_active");

                if (!CryptoUtil.verifyPassword(rawPassword, salt, expectedHash)) {
                    return new AuthResult(AuthStatus.INVALID_CREDENTIALS, null);
                }

                UserDTO dto = mapRow(rs);
                if (!active) {
                    return new AuthResult(AuthStatus.ACCOUNT_LOCKED, dto);
                }
                return new AuthResult(AuthStatus.SUCCESS, dto);
            }
        }
    }

    public UserDTO findById(int userId) throws SQLException {
        String sql = "SELECT user_id, username, full_name, role, department, is_active, created_at "
                   + "FROM dbo.Users WHERE user_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public UserDTO findByUsername(String username) throws SQLException {
        String sql = "SELECT user_id, username, full_name, role, department, is_active, created_at "
                   + "FROM dbo.Users WHERE username = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public List<UserDTO> findAllUsers() throws SQLException {
        String sql = "SELECT user_id, username, full_name, role, department, is_active, created_at "
                   + "FROM dbo.Users "
                   + "ORDER BY CASE role "
                   + "    WHEN 'HR_MANAGER' THEN 1 "
                   + "    WHEN 'HR_STAFF' THEN 2 "
                   + "    ELSE 3 END, full_name ASC";

        List<UserDTO> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        }
        return list;
    }

    public UserDTO createUser(String username, String fullName, String rawPassword,
                              Role role, String department) throws SQLException {
        String cleanUsername = username.trim();
        String salt = CryptoUtil.generateSalt();
        String passwordHash = CryptoUtil.hashPassword(salt, rawPassword);
        String cleanDept = (department == null || department.isBlank()) ? "Phòng Nhân sự" : department.trim();

        String sql = "INSERT INTO dbo.Users (username, full_name, password_hash, salt, role, department, is_active) "
                   + "VALUES (?, ?, ?, ?, ?, ?, 1)";

        int newId;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, cleanUsername);
            ps.setString(2, fullName.trim());
            ps.setString(3, passwordHash);
            ps.setString(4, salt);
            ps.setString(5, role.name());
            ps.setString(6, cleanDept);
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Không lấy được user_id vừa tạo.");
                }
                newId = keys.getInt(1);
            }
        }
        return findById(newId);
    }

    public boolean updateActiveStatus(int userId, boolean active) throws SQLException {
        String sql = "UPDATE dbo.Users SET is_active = ? WHERE user_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateRole(int userId, Role newRole) throws SQLException {
        String sql = "UPDATE dbo.Users SET role = ? WHERE user_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newRole.name());
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    private UserDTO mapRow(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        String createdAtStr = (ts != null) ? ts.toLocalDateTime().format(TS_FMT) : "";
        return new UserDTO(
                rs.getInt("user_id"),
                rs.getString("username"),
                rs.getString("full_name"),
                Role.fromString(rs.getString("role")),
                rs.getString("department"),
                rs.getBoolean("is_active"),
                false,
                createdAtStr
        );
    }
}
