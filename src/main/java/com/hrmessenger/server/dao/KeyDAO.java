package com.hrmessenger.server.dao;

import com.hrmessenger.common.CryptoUtil;
import com.hrmessenger.common.KeyDTO;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO quản lý bảng EncryptionKeys: cấp khóa AES-256 ban đầu (Key v1) và thực thi
 * Xoay khóa an toàn (Key Rotation: Key v1 -> Key v2 -> Key v3...) trong Transaction.
 */
public class KeyDAO {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public KeyDTO getOrCreateActiveKey(int convId, Integer creatorUserId) throws SQLException {
        KeyDTO active = findActiveKey(convId);
        if (active != null) {
            return active;
        }
        return rotateKey(convId, creatorUserId);
    }

    public KeyDTO findActiveKey(int convId) throws SQLException {
        String sql = "SELECT TOP 1 key_id, conv_id, key_version, aes_key_base64, is_active, created_by, created_at "
                   + "FROM dbo.EncryptionKeys "
                   + "WHERE conv_id = ? AND is_active = 1 "
                   + "ORDER BY key_version DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, convId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public KeyDTO findById(int keyId) throws SQLException {
        String sql = "SELECT key_id, conv_id, key_version, aes_key_base64, is_active, created_by, created_at "
                   + "FROM dbo.EncryptionKeys WHERE key_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, keyId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public List<KeyDTO> getKeyHistory(int convId) throws SQLException {
        String sql = "SELECT key_id, conv_id, key_version, aes_key_base64, is_active, created_by, created_at "
                   + "FROM dbo.EncryptionKeys WHERE conv_id = ? ORDER BY key_version ASC";

        List<KeyDTO> list = new ArrayList<>();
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

    /**
     * Xoay khóa AES-256 trong 1 Transaction nguyên tử:
     * 1. Khóa dòng (UPDLOCK, HOLDLOCK) để lấy version lớn nhất hiện tại.
     * 2. Chuyển tất cả khóa cũ của hội thoại sang is_active = 0.
     * 3. Sinh khóa AES-256 mới với key_version = max + 1, is_active = 1.
     */
    public KeyDTO rotateKey(int convId, Integer actorUserId) throws SQLException {
        String maxVerSql = "SELECT ISNULL(MAX(key_version), 0) AS max_ver "
                         + "FROM dbo.EncryptionKeys WITH (UPDLOCK, HOLDLOCK) WHERE conv_id = ?";
        String deactivateSql = "UPDATE dbo.EncryptionKeys SET is_active = 0 WHERE conv_id = ? AND is_active = 1";
        String insertSql = "INSERT INTO dbo.EncryptionKeys (conv_id, key_version, aes_key_base64, is_active, created_by) "
                         + "VALUES (?, ?, ?, 1, ?)";

        int newKeyId;
        try (Connection conn = DBConnection.getConnection()) {
            boolean prevAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                int nextVersion;
                try (PreparedStatement psMax = conn.prepareStatement(maxVerSql)) {
                    psMax.setInt(1, convId);
                    try (ResultSet rs = psMax.executeQuery()) {
                        rs.next();
                        nextVersion = rs.getInt("max_ver") + 1;
                    }
                }

                try (PreparedStatement psDeact = conn.prepareStatement(deactivateSql)) {
                    psDeact.setInt(1, convId);
                    psDeact.executeUpdate();
                }

                String newAesKeyBase64 = CryptoUtil.generateAesKeyBase64();
                try (PreparedStatement psIns = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    psIns.setInt(1, convId);
                    psIns.setInt(2, nextVersion);
                    psIns.setString(3, newAesKeyBase64);
                    if (actorUserId != null) {
                        psIns.setInt(4, actorUserId);
                    } else {
                        psIns.setNull(4, Types.INTEGER);
                    }
                    psIns.executeUpdate();

                    try (ResultSet keys = psIns.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Không nhận được key_id mới khi xoay khóa.");
                        }
                        newKeyId = keys.getInt(1);
                    }
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(prevAutoCommit);
            }
        }
        return findById(newKeyId);
    }

    private KeyDTO mapRow(ResultSet rs) throws SQLException {
        int createdByVal = rs.getInt("created_by");
        Integer createdBy = rs.wasNull() ? null : createdByVal;
        Timestamp ts = rs.getTimestamp("created_at");
        String createdAtStr = (ts != null) ? ts.toLocalDateTime().format(TS_FMT) : "";

        return new KeyDTO(
                rs.getInt("key_id"),
                rs.getInt("conv_id"),
                rs.getInt("key_version"),
                rs.getString("aes_key_base64"),
                rs.getBoolean("is_active"),
                createdBy,
                createdAtStr
        );
    }
}
