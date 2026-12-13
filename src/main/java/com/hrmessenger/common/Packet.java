package com.hrmessenger.common;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.lang.reflect.Type;

/**
 * Khung gói tin chuẩn truyền qua TCP Socket theo từng dòng UTF-8.
 * Cấu trúc bắt buộc gồm 4 trường: type, status, message, payload.
 */
public class Packet {

    public static final String STATUS_OK = "OK";
    public static final String STATUS_ERROR = "ERROR";

    private PacketType type;
    private String status;
    private String message;
    private JsonObject payload;

    public Packet() {
        this.payload = new JsonObject();
    }

    public Packet(PacketType type, String status, String message, JsonObject payload) {
        this.type = type;
        this.status = status;
        this.message = message;
        this.payload = (payload != null) ? payload : new JsonObject();
    }

    public static Packet ok(PacketType type, String message) {
        return new Packet(type, STATUS_OK, message, new JsonObject());
    }

    public static Packet ok(PacketType type, String message, JsonObject payload) {
        return new Packet(type, STATUS_OK, message, payload);
    }

    public static Packet error(PacketType type, String message) {
        return new Packet(type, STATUS_ERROR, message, new JsonObject());
    }

    public static Packet permissionDenied(String message, String attemptedAction, Integer targetUserId) {
        Packet pkt = new Packet(PacketType.PERMISSION_DENIED, STATUS_ERROR, message, new JsonObject());
        pkt.putString("attemptedAction", attemptedAction);
        if (targetUserId != null) {
            pkt.putInt("targetUserId", targetUserId);
        }
        return pkt;
    }

    public boolean isOk() {
        return STATUS_OK.equalsIgnoreCase(status);
    }

    public Packet putString(String key, String value) {
        ensurePayload().addProperty(key, value);
        return this;
    }

    public Packet putInt(String key, Integer value) {
        ensurePayload().addProperty(key, value);
        return this;
    }

    public Packet putLong(String key, Long value) {
        ensurePayload().addProperty(key, value);
        return this;
    }

    public Packet putBoolean(String key, Boolean value) {
        ensurePayload().addProperty(key, value);
        return this;
    }

    public Packet putObject(String key, Object obj) {
        ensurePayload().add(key, JsonUtil.GSON.toJsonTree(obj));
        return this;
    }

    public String getString(String key) {
        if (payload == null || !payload.has(key) || payload.get(key).isJsonNull()) {
            return null;
        }
        return payload.get(key).getAsString();
    }

    public Integer getInt(String key) {
        if (payload == null || !payload.has(key) || payload.get(key).isJsonNull()) {
            return null;
        }
        return payload.get(key).getAsInt();
    }

    public Boolean getBoolean(String key) {
        if (payload == null || !payload.has(key) || payload.get(key).isJsonNull()) {
            return null;
        }
        return payload.get(key).getAsBoolean();
    }

    public <T> T getObject(String key, Class<T> clazz) {
        if (payload == null || !payload.has(key) || payload.get(key).isJsonNull()) {
            return null;
        }
        JsonElement el = payload.get(key);
        return JsonUtil.GSON.fromJson(el, clazz);
    }

    public <T> T getObject(String key, Type typeOfT) {
        if (payload == null || !payload.has(key) || payload.get(key).isJsonNull()) {
            return null;
        }
        JsonElement el = payload.get(key);
        return JsonUtil.GSON.fromJson(el, typeOfT);
    }

    private JsonObject ensurePayload() {
        if (payload == null) {
            payload = new JsonObject();
        }
        return payload;
    }

    /**
     * Đóng gói thành 1 dòng JSON duy nhất (loại bỏ ký tự xuống dòng thô nếu có).
     */
    public String toJson() {
        return JsonUtil.GSON.toJson(this)
                .replace("\r", "")
                .replace("\n", "");
    }

    public static Packet fromJson(String jsonLine) {
        return JsonUtil.GSON.fromJson(jsonLine, Packet.class);
    }

    public PacketType getType() {
        return type;
    }

    public void setType(PacketType type) {
        this.type = type;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public JsonObject getPayload() {
        return payload;
    }

    public void setPayload(JsonObject payload) {
        this.payload = payload;
    }
}
