package com.hrmessenger.common;

import java.util.List;

/**
 * DTO gói dữ liệu trả về khi Client mở hội thoại 1-1 (gồm khóa hiện hành, lịch sử khóa và lịch sử bản mã).
 */
public class ConversationPayloadDTO {

    private int convId;
    private UserDTO partner;
    private KeyDTO activeKey;
    private List<KeyDTO> keyHistory;
    private List<MessageDTO> messages;

    public ConversationPayloadDTO() {
    }

    public ConversationPayloadDTO(int convId, UserDTO partner, KeyDTO activeKey,
                                  List<KeyDTO> keyHistory, List<MessageDTO> messages) {
        this.convId = convId;
        this.partner = partner;
        this.activeKey = activeKey;
        this.keyHistory = keyHistory;
        this.messages = messages;
    }

    public int getConvId() {
        return convId;
    }

    public void setConvId(int convId) {
        this.convId = convId;
    }

    public UserDTO getPartner() {
        return partner;
    }

    public void setPartner(UserDTO partner) {
        this.partner = partner;
    }

    public KeyDTO getActiveKey() {
        return activeKey;
    }

    public void setActiveKey(KeyDTO activeKey) {
        this.activeKey = activeKey;
    }

    public List<KeyDTO> getKeyHistory() {
        return keyHistory;
    }

    public void setKeyHistory(List<KeyDTO> keyHistory) {
        this.keyHistory = keyHistory;
    }

    public List<MessageDTO> getMessages() {
        return messages;
    }

    public void setMessages(List<MessageDTO> messages) {
        this.messages = messages;
    }
}
