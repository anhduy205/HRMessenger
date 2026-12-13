package com.hrmessenger.server.dao;

import com.hrmessenger.common.MessageDTO;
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
 * DAO thao tác bảng Messages: CHỈ LƯU VÀ TRUY VẤN BẢN MÃ (ciphertext_base64 + iv_base64 + key_id).
 * Server hoàn toàn không có khả năng và không thực hiện giải mã.
 */
public class MessageDAO {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy");

    public MessageDTO insertEncryptedMessage(int convId, int senderId, int receiverId,
                                             int keyId, String ciphertextBase64, String ivBase64) throws SQLException {
        String sql = "INSERT INTO dbo.Messages (conv_id, sender_id, receiver_id, key_id, ciphertext_base64, iv_base64) "
                   + "VALUES (?, ?, ?, ?, ?, ?)";

        long msgId;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, convId);
            ps.setInt(2, senderId);
            ps.setInt(3, receiverId);
            ps.setInt(4, keyId);
            ps.setString(5, ciphertextBase64);
            ps.setString(6, ivBase64);
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Không lấy được msg_id sau khi lưu bản mã.");
                }
                msgId = keys.getLong(1);
            }
        }
        return findById(msgId);
    }

    public MessageDTO findById(long msgId) throws SQLException {
        String sql = "SELECT m.msg_id, m.conv_id, m.sender_id, u.full_name AS sender_name, "
                   + "       m.receiver_id, m.key_id, k.key_version, m.ciphertext_base64, m.iv_base64, m.sent_at "
                   + "FROM dbo.Messages m "
                   + "INNER JOIN dbo.Users u ON m.sender_id = u.user_id "
                   + "INNER JOIN dbo.EncryptionKeys k ON m.key_id = k.key_id "
                   + "WHERE m.msg_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, msgId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public List<MessageDTO> getMessagesByConversation(int convId) throws SQLException {
        String sql = "SELECT m.msg_id, m.conv_id, m.sender_id, u.full_name AS sender_name, "
                   + "       m.receiver_id, m.key_id, k.key_version, m.ciphertext_base64, m.iv_base64, m.sent_at "
                   + "FROM dbo.Messages m "
                   + "INNER JOIN dbo.Users u ON m.sender_id = u.user_id "
                   + "INNER JOIN dbo.EncryptionKeys k ON m.key_id = k.key_id "
                   + "WHERE m.conv_id = ? "
                   + "ORDER BY m.msg_id ASC";

        List<MessageDTO> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, convId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    private MessageDTO mapRow(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("sent_at");
        String sentAtStr = (ts != null) ? ts.toLocalDateTime().format(TIME_FMT) : "";
        return new MessageDTO(
                rs.getLong("msg_id"),
                rs.getInt("conv_id"),
                rs.getInt("sender_id"),
                rs.getString("sender_name"),
                rs.getInt("receiver_id"),
                rs.getInt("key_id"),
                rs.getInt("key_version"),
                rs.getString("ciphertext_base64"),
                rs.getString("iv_base64"),
                sentAtStr
        );
    }
}
