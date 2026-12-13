package com.hrmessenger.common;

/**
 * DTO phiên bản khóa AES-256 của một hội thoại 1-1, hỗ trợ Key Rotation (v1, v2, v3...).
 */
public class KeyDTO {

    private int keyId;
    private int convId;
    private int version;
    private String aesKeyBase64;
    private boolean active;
    private Integer createdBy;
    private String createdAt;

    public KeyDTO() {
    }

    public KeyDTO(int keyId, int convId, int version, String aesKeyBase64,
                  boolean active, Integer createdBy, String createdAt) {
        this.keyId = keyId;
        this.convId = convId;
        this.version = version;
        this.aesKeyBase64 = aesKeyBase64;
        this.active = active;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public int getKeyId() {
        return keyId;
    }

    public void setKeyId(int keyId) {
        this.keyId = keyId;
    }

    public int getConvId() {
        return convId;
    }

    public void setConvId(int convId) {
        this.convId = convId;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public String getAesKeyBase64() {
        return aesKeyBase64;
    }

    public void setAesKeyBase64(String aesKeyBase64) {
        this.aesKeyBase64 = aesKeyBase64;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Integer getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Integer createdBy) {
        this.createdBy = createdBy;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getVersionLabel() {
        return "Key v" + version;
    }
}
