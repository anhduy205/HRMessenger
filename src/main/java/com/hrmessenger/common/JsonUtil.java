package com.hrmessenger.common;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Tiện ích chuyển đổi JSON dùng chung cho giao thức TCP truyền theo dòng UTF-8.
 */
public final class JsonUtil {

    /**
     * Gson xuất trên 1 dòng duy nhất, tắt HTML escaping để bảo toàn chuỗi Base64 (=, +, /).
     */
    public static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .create();

    /**
     * Gson định dạng nhiều dòng để hiển thị chi tiết gói tin trên ServerMonitorFrame.
     */
    public static final Gson PRETTY_GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .setPrettyPrinting()
            .create();

    private JsonUtil() {
    }

    /**
     * Ẩn trường mật khẩu (nếu có trong gói LOGIN_REQ / ADMIN_CREATE_USER_REQ)
     * khi ghi lên bảng Monitor của Server, nhưng giữ nguyên 100% ciphertextBase64, ivBase64, keyId.
     */
    public static String maskSensitiveFieldsForLog(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return "";
        }
        try {
            JsonElement root = JsonParser.parseString(rawJson);
            if (root.isJsonObject()) {
                JsonObject obj = root.getAsJsonObject();
                if (obj.has("payload") && obj.get("payload").isJsonObject()) {
                    JsonObject payload = obj.getAsJsonObject("payload");
                    if (payload.has("password")) {
                        payload.addProperty("password", "******");
                    }
                }
                return GSON.toJson(obj);
            }
        } catch (Exception ignored) {
            // Trả nguyên chuỗi nếu không parse được
        }
        return rawJson;
    }

    public static String toPrettyJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return "";
        }
        try {
            JsonElement el = JsonParser.parseString(rawJson);
            return PRETTY_GSON.toJson(el);
        } catch (Exception e) {
            return rawJson;
        }
    }
}
