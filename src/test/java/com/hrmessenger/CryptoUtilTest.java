package com.hrmessenger;

import com.hrmessenger.common.CryptoUtil;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kiểm thử đơn vị (JUnit 5) cho thuật toán AES-256-CBC, IV ngẫu nhiên,
 * xoay khóa (Key Rotation) và xác thực mật khẩu SHA-256 + Salt.
 */
class CryptoUtilTest {

    @Test
    @DisplayName("1. Mã hóa và giải mã chính xác tiếng Việt có dấu bằng AES-256-CBC")
    void testEncryptAndDecryptVietnameseText() throws GeneralSecurityException {
        String keyBase64 = CryptoUtil.generateAesKeyBase64();
        String ivBase64 = CryptoUtil.generateIvBase64();

        byte[] rawKey = Base64.getDecoder().decode(keyBase64);
        byte[] rawIv = Base64.getDecoder().decode(ivBase64);
        assertEquals(32, rawKey.length, "Khóa AES phải đúng 256-bit (32 byte)");
        assertEquals(16, rawIv.length, "IV phải đúng 16 byte");

        String originalMessage = "Thông báo mật Phòng Nhân sự: Quyết định điều chỉnh lương & thưởng Tết 2026 "
                + "cho Đinh Vy Hoàng, Đặng Nguyễn Anh Duy, Nguyễn Chí Cường — Mức thưởng: 25.500.000 VNĐ!";

        String ciphertextBase64 = CryptoUtil.encryptAES(originalMessage, keyBase64, ivBase64);
        assertNotNull(ciphertextBase64);
        assertNotEquals(originalMessage, ciphertextBase64);

        String decryptedMessage = CryptoUtil.decryptAES(ciphertextBase64, keyBase64, ivBase64);
        assertEquals(originalMessage, decryptedMessage);
    }

    @Test
    @DisplayName("2. IV mỗi lần gửi phải ngẫu nhiên khác nhau và sinh ra bản mã khác nhau cho cùng nội dung")
    void testUniqueRandomIvPerMessage() throws GeneralSecurityException {
        String keyBase64 = CryptoUtil.generateAesKeyBase64();
        String samePlaintext = "Hồ sơ đánh giá KPI quý IV của nhân sự phòng Kỹ thuật";

        Set<String> generatedIvs = new HashSet<>();
        Set<String> generatedCiphertexts = new HashSet<>();

        int sampleCount = 50;
        for (int i = 0; i < sampleCount; i++) {
            String iv = CryptoUtil.generateIvBase64();
            String ct = CryptoUtil.encryptAES(samePlaintext, keyBase64, iv);
            generatedIvs.add(iv);
            generatedCiphertexts.add(ct);
        }

        assertEquals(sampleCount, generatedIvs.size(), "Mỗi lần gọi generateIvBase64() phải sinh IV khác nhau");
        assertEquals(sampleCount, generatedCiphertexts.size(), "Cùng plaintext + cùng khóa nhưng IV khác nhau phải cho bản mã khác nhau");
    }

    @Test
    @DisplayName("3. Giải mã bằng khóa AES sai bắt buộc phải ném ngoại lệ GeneralSecurityException")
    void testDecryptWithWrongKeyThrowsException() throws GeneralSecurityException {
        String correctKey = CryptoUtil.generateAesKeyBase64();
        String wrongKey = CryptoUtil.generateAesKeyBase64();
        String iv = CryptoUtil.generateIvBase64();

        String secretHrNote = "Biên bản họp hội đồng lương phòng Nhân sự: Nội dung tuyệt mật không được tiết lộ ra ngoài.";
        String ciphertext = CryptoUtil.encryptAES(secretHrNote, correctKey, iv);

        assertThrows(GeneralSecurityException.class,
                () -> CryptoUtil.decryptAES(ciphertext, wrongKey, iv),
                "Giải mã sai khóa AES phải ném GeneralSecurityException");
    }

    @Test
    @DisplayName("4. Mô phỏng Key Rotation: Tin cũ giải mã bằng Key v1, tin mới giải mã bằng Key v2")
    void testKeyRotationBackwardCompatibility() throws GeneralSecurityException {
        String keyV1 = CryptoUtil.generateAesKeyBase64();
        String iv1 = CryptoUtil.generateIvBase64();
        String oldPlaintext = "Tin nhắn giai đoạn 1 mã hóa bằng Key v1 (trước khi xoay khóa)";
        String oldCiphertext = CryptoUtil.encryptAES(oldPlaintext, keyV1, iv1);

        // Xoay sang Key v2
        String keyV2 = CryptoUtil.generateAesKeyBase64();
        String iv2 = CryptoUtil.generateIvBase64();
        String newPlaintext = "Tin nhắn giai đoạn 2 mã hóa bằng Key v2 (sau khi xoay khóa)";
        String newCiphertext = CryptoUtil.encryptAES(newPlaintext, keyV2, iv2);

        // Tin cũ vẫn giải mã bình thường nhờ tra theo keyId của Key v1
        assertEquals(oldPlaintext, CryptoUtil.decryptAES(oldCiphertext, keyV1, iv1));
        // Tin mới giải mã bằng Key v2
        assertEquals(newPlaintext, CryptoUtil.decryptAES(newCiphertext, keyV2, iv2));
        // Dùng Key v2 giải mã tin cũ phải thất bại
        assertThrows(GeneralSecurityException.class, () -> CryptoUtil.decryptAES(oldCiphertext, keyV2, iv1));
    }

    @Test
    @DisplayName("5. Băm và xác thực mật khẩu SHA-256(salt + password) chuẩn hex chữ thường 64 ký tự & khớp SQL Seed")
    void testSha256SaltPasswordVerificationAndSqlSeedCompatibility() {
        String salt = CryptoUtil.generateSalt();
        assertEquals(32, salt.length(), "Salt 16 byte ở dạng hex phải dài 32 ký tự");

        String hash = CryptoUtil.hashPassword(salt, "MatKhauNhanSu@2026");
        assertEquals(64, hash.length(), "SHA-256 hex phải dài đúng 64 ký tự");
        assertTrue(hash.matches("^[0-9a-f]{64}$"), "SHA-256 hash phải là chuỗi hex chữ thường");

        assertTrue(CryptoUtil.verifyPassword("MatKhauNhanSu@2026", salt, hash));
        assertFalse(CryptoUtil.verifyPassword("SaiMatKhau", salt, hash));
        assertFalse(CryptoUtil.verifyPassword("MatKhauNhanSu@2026", CryptoUtil.generateSalt(), hash));

        // Kiểm chứng khớp 100% với 4 tài khoản mẫu trong database/schema_and_seed.sql (mật khẩu 123456)
        assertTrue(CryptoUtil.verifyPassword("123456",
                "a1b2c3d4e5f60718293a4b5c6d7e8f90",
                "457a2ff654a76ac5a19ce5a4e04e5c54ad717e94712db4dc28d54c03d13c452b"),
                "Hash của tài khoản hrmanager phải khớp với SQL seed");

        assertTrue(CryptoUtil.verifyPassword("123456",
                "b2c3d4e5f60718293a4b5c6d7e8f90a1",
                "c459ca3c71085b14a70c35c615d936baa18d349ec8ad9f548e7cc973be8d3274"),
                "Hash của tài khoản hrstaff phải khớp với SQL seed");

        assertTrue(CryptoUtil.verifyPassword("123456",
                "c3d4e5f60718293a4b5c6d7e8f90a1b2",
                "7af275ed809491cfe748c9418e7038c0ff6894ed03603e192800e9bc461e44e2"),
                "Hash của tài khoản emp1 phải khớp với SQL seed");

        assertTrue(CryptoUtil.verifyPassword("123456",
                "d4e5f60718293a4b5c6d7e8f90a1b2c3",
                "904e7f6b8db27813a6f0ec6593290b524d6e4efdee5ee96c20654dd854ac1f2a"),
                "Hash của tài khoản emp2 phải khớp với SQL seed");
    }
}
