package com.hrmessenger.server.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * DAO quản lý bảng Conversations theo quy tắc chuẩn hóa cặp 1-1: user1_id < user2_id.
 */
public class ConversationDAO {

    public int getOrCreateConversationId(int userAId, int userBId) throws SQLException {
        if (userAId == userBId) {
            throw new IllegalArgumentException("Không thể mở hội thoại 1-1 với chính bản thân.");
        }
        int u1 = Math.min(userAId, userBId);
        int u2 = Math.max(userAId, userBId);

        Integer existing = findConversationId(u1, u2);
        if (existing != null) {
            return existing;
        }

        String insertSql = "INSERT INTO dbo.Conversations (user1_id, user2_id) VALUES (?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, u1);
            ps.setInt(2, u2);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        } catch (SQLException e) {
            // Phòng trường hợp 2 Client cùng bấm mở hội thoại đồng thời (race condition)
            Integer retry = findConversationId(u1, u2);
            if (retry != null) {
                return retry;
            }
            throw e;
        }

        throw new SQLException("Không thể khởi tạo hội thoại giữa user " + u1 + " và " + u2);
    }

    public Integer findConversationId(int userAId, int userBId) throws SQLException {
        int u1 = Math.min(userAId, userBId);
        int u2 = Math.max(userAId, userBId);

        String sql = "SELECT conv_id FROM dbo.Conversations WHERE user1_id = ? AND user2_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, u1);
            ps.setInt(2, u2);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("conv_id") : null;
            }
        }
    }

    public int[] getParticipants(int convId) throws SQLException {
        String sql = "SELECT user1_id, user2_id FROM dbo.Conversations WHERE conv_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, convId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new int[]{rs.getInt("user1_id"), rs.getInt("user2_id")};
                }
                return null;
            }
        }
    }

    public boolean isParticipant(int convId, int userId) throws SQLException {
        int[] pair = getParticipants(convId);
        return pair != null && (pair[0] == userId || pair[1] == userId);
    }
}
