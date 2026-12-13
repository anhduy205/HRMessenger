package com.hrmessenger.common;

/**
 * DTO gói tin nhắn ĐÃ MÃ HÓA truyền qua TCP Socket và lưu xuống SQL Server.
 * Tuyệt đối KHÔNG có trường plaintext để đảm bảo Server chỉ định tuyến và lưu bản mã.
 */
public class MessageDTO {

    private long msgId;
    private int convId;
    private int senderId;
    private String senderName;
    private int receiverId;
    private int keyId;
    private int keyVersion;
    private String ciphertextBase64;
    private String ivBase64;
    private String sentAt;

    public MessageDTO() {
    }

    public MessageDTO(long msgId, int convId, int senderId, String senderName,
                      int receiverId, int keyId, int keyVersion,
                      String ciphertextBase64, String ivBase64, String sentAt) {
        this.msgId = msgId;
        this.convId = convId;
        this.senderId = senderId;
        this.senderName = senderName;
        this.receiverId = receiverId;
        this.keyId = keyId;
        this.keyVersion = keyVersion;
        this.ciphertextBase64 = ciphertextBase64;
        this.ivBase64 = ivBase64;
        this.sentAt = sentAt;
    }

    public long getMsgId() {
        return msgId;
    }

    public void setMsgId(long msgId) {
        this.msgId = msgId;
    }

    public int getConvId() {
        return convId;
    }

    public void setConvId(int convId) {
        this.convId = convId;
    }

    public int getSenderId() {
        return senderId;
    }

    public void setSenderId(int senderId) {
        this.senderId = senderId;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public int getReceiverId() {
        return receiverId;
    }

    public void setReceiverId(int receiverId) {
        this.receiverId = receiverId;
    }

    public int getKeyId() {
        return keyId;
    }

    public void setKeyId(int keyId) {
        this.keyId = keyId;
    }

    public int getKeyVersion() {
        return keyVersion;
    }

    public void setKeyVersion(int keyVersion) {
        this.keyVersion = keyVersion;
    }

    public String getCiphertextBase64() {
        return ciphertextBase64;
    }

    public void setCiphertextBase64(String ciphertextBase64) {
        this.ciphertextBase64 = ciphertextBase64;
    }

    public String getIvBase64() {
        return ivBase64;
    }

    public void setIvBase64(String ivBase64) {
        this.ivBase64 = ivBase64;
    }

    public String getSentAt() {
        return sentAt;
    }

    public void setSentAt(String sentAt) {
        this.sentAt = sentAt;
    }
}
