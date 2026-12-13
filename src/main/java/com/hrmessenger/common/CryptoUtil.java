package com.hrmessenger.common;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Thư viện mật mã cốt lõi dùng cho xác thực SHA-256 + Salt
 * và mã hóa đầu cuối cơ bản AES-256-CBC với IV ngẫu nhiên 16 byte tại Client.
 */
public final class CryptoUtil {

    public static final String AES_ALGORITHM = "AES";
    public static final String AES_TRANSFORMATION = "AES/CBC/PKCS5Padding";
    public static final int AES_KEY_BITS = 256;
    public static final int AES_KEY_BYTES = 32;
    public static final int AES_IV_BYTES = 16;
    public static final int SALT_BYTES = 16;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private CryptoUtil() {
    }

    /**
     * Sinh chuỗi Salt ngẫu nhiên 16 byte dạng hex chữ thường (32 ký tự).
     */
    public static String generateSalt() {
        byte[] salt = new byte[SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        return bytesToHexLower(salt);
    }

    /**
     * Băm mật khẩu theo chuẩn SHA-256(salt + password), xuất chuỗi hex chữ thường 64 ký tự.
     */
    public static String hashPassword(String salt, String password) {
        if (salt == null) {
            throw new IllegalArgumentException("Salt không được null.");
        }
        if (password == null) {
            throw new IllegalArgumentException("Mật khẩu không được null.");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] inputBytes = (salt + password).getBytes(StandardCharsets.UTF_8);
            byte[] hashed = digest.digest(inputBytes);
            return bytesToHexLower(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Hệ thống không hỗ trợ thuật toán SHA-256.", e);
        }
    }

    /**
     * Kiểm tra mật khẩu đầu vào so với salt và password_hash trong CSDL (so sánh hằng thời gian).
     */
    public static boolean verifyPassword(String rawPassword, String salt, String expectedHashHex) {
        if (rawPassword == null || salt == null || expectedHashHex == null || expectedHashHex.isBlank()) {
            return false;
        }
        String computed = hashPassword(salt, rawPassword);
        byte[] computedBytes = computed.getBytes(StandardCharsets.UTF_8);
        byte[] expectedBytes = expectedHashHex.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(computedBytes, expectedBytes);
    }

    /**
     * Sinh khóa bí mật AES 256-bit (32 byte) ngẫu nhiên và mã hóa sang Base64.
     */
    public static String generateAesKeyBase64() {
        try {
            KeyGenerator keyGen = KeyGenerator.getInstance(AES_ALGORITHM);
            keyGen.init(AES_KEY_BITS, SECURE_RANDOM);
            SecretKey secretKey = keyGen.generateKey();
            return Base64.getEncoder().encodeToString(secretKey.getEncoded());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JDK không hỗ trợ AES-256.", e);
        }
    }

    /**
     * Sinh vector khởi tạo (IV) ngẫu nhiên 16 byte mới cho từng tin nhắn, mã hóa sang Base64.
     */
    public static String generateIvBase64() {
        byte[] iv = new byte[AES_IV_BYTES];
        SECURE_RANDOM.nextBytes(iv);
        return Base64.getEncoder().encodeToString(iv);
    }

    /**
     * Mã hóa chuỗi tiếng Việt UTF-8 bằng thuật toán AES/CBC/PKCS5Padding với khóa 256-bit và IV 16 byte.
     */
    public static String encryptAES(String plaintext, String aesKeyBase64, String ivBase64)
            throws GeneralSecurityException {
        if (plaintext == null) {
            throw new IllegalArgumentException("Nội dung cần mã hóa (plaintext) không được null.");
        }
        byte[] keyBytes = decodeAndValidateKey(aesKeyBase64);
        byte[] ivBytes = decodeAndValidateIv(ivBase64);

        SecretKeySpec keySpec = new SecretKeySpec(keyBytes, AES_ALGORITHM);
        IvParameterSpec ivSpec = new IvParameterSpec(ivBytes);

        Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec);
        byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(encrypted);
    }

    /**
     * Giải mã bản mã Base64 về chuỗi UTF-8 bằng AES/CBC/PKCS5Padding.
     * Ném GeneralSecurityException nếu sai khóa, sai IV, sai padding hoặc dữ liệu giải mã không phải UTF-8 hợp lệ.
     */
    public static String decryptAES(String ciphertextBase64, String aesKeyBase64, String ivBase64)
            throws GeneralSecurityException {
        if (ciphertextBase64 == null || ciphertextBase64.isBlank()) {
            throw new IllegalArgumentException("Chuỗi bản mã (ciphertextBase64) không được rỗng.");
        }
        byte[] keyBytes = decodeAndValidateKey(aesKeyBase64);
        byte[] ivBytes = decodeAndValidateIv(ivBase64);

        byte[] cipherBytes;
        try {
            cipherBytes = Base64.getDecoder().decode(ciphertextBase64);
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("Chuỗi bản mã không đúng định dạng Base64.", e);
        }

        SecretKeySpec keySpec = new SecretKeySpec(keyBytes, AES_ALGORITHM);
        IvParameterSpec ivSpec = new IvParameterSpec(ivBytes);

        Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec);
        byte[] decryptedBytes = cipher.doFinal(cipherBytes);

        CharsetDecoder strictUtf8Decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            CharBuffer decoded = strictUtf8Decoder.decode(ByteBuffer.wrap(decryptedBytes));
            return decoded.toString();
        } catch (CharacterCodingException e) {
            throw new GeneralSecurityException("Giải mã thất bại: khóa AES hoặc IV không khớp (dữ liệu UTF-8 không hợp lệ).", e);
        }
    }

    private static byte[] decodeAndValidateKey(String aesKeyBase64) throws InvalidKeyException {
        if (aesKeyBase64 == null || aesKeyBase64.isBlank()) {
            throw new InvalidKeyException("Khóa AES Base64 không được để trống.");
        }
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(aesKeyBase64);
        } catch (IllegalArgumentException e) {
            throw new InvalidKeyException("Khóa AES không đúng chuẩn Base64.", e);
        }
        if (keyBytes.length != AES_KEY_BYTES) {
            throw new InvalidKeyException("Khóa AES bắt buộc dài 256-bit (32 byte), nhận được: " + keyBytes.length + " byte.");
        }
        return keyBytes;
    }

    private static byte[] decodeAndValidateIv(String ivBase64) throws GeneralSecurityException {
        if (ivBase64 == null || ivBase64.isBlank()) {
            throw new GeneralSecurityException("IV Base64 không được để trống.");
        }
        byte[] ivBytes;
        try {
            ivBytes = Base64.getDecoder().decode(ivBase64);
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("IV không đúng chuẩn Base64.", e);
        }
        if (ivBytes.length != AES_IV_BYTES) {
            throw new GeneralSecurityException("IV bắt buộc dài 16 byte, nhận được: " + ivBytes.length + " byte.");
        }
        return ivBytes;
    }

    private static String bytesToHexLower(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
