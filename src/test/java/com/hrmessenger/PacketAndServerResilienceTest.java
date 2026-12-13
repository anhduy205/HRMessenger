package com.hrmessenger;

import com.hrmessenger.common.JsonUtil;
import com.hrmessenger.common.MessageDTO;
import com.hrmessenger.common.Packet;
import com.hrmessenger.common.PacketType;
import com.hrmessenger.server.ServerEngine;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kiểm thử giao thức đóng gói JSON UTF-8 và khả năng chịu lỗi của ServerEngine
 * khi Client gửi gói lỗi hoặc ngắt kết nối Socket đột ngột.
 */
class PacketAndServerResilienceTest {

    @Test
    @DisplayName("1. Đóng gói Packet JSON trên 1 dòng UTF-8 và che mật khẩu nhưng giữ nguyên Ciphertext trên Log")
    void testPacketSingleLineJsonAndSensitiveMasking() {
        Packet login = Packet.ok(PacketType.LOGIN_REQ, "Đăng nhập");
        login.putString("username", "hrmanager");
        login.putString("password", "123456");

        String rawLoginJson = login.toJson();
        assertFalse(rawLoginJson.contains("\n"), "Gói tin truyền qua Socket phải nằm trên 1 dòng duy nhất");

        String maskedLogin = JsonUtil.maskSensitiveFieldsForLog(rawLoginJson);
        assertFalse(maskedLogin.contains("123456"), "Mật khẩu không được lộ trên bảng Log của Server");
        assertTrue(maskedLogin.contains("******"));

        MessageDTO encryptedDto = new MessageDTO(
                10L, 1, 1, "Đinh Vy Hoàng", 3, 2, 2,
                "AbCdEfGhIjKlMnOpQrStUvWxYz0123456789==",
                "1234567890abcdef123456==",
                "10:30:00 13/12/2026"
        );
        Packet chatPkt = Packet.ok(PacketType.RECEIVE_MESSAGE, "Tin nhắn mã hóa");
        chatPkt.putObject("messageDto", encryptedDto);

        String chatJson = chatPkt.toJson();
        String maskedChat = JsonUtil.maskSensitiveFieldsForLog(chatJson);
        assertTrue(maskedChat.contains("AbCdEfGhIjKlMnOpQrStUvWxYz0123456789=="),
                "Log của Server phải giữ nguyên ciphertextBase64 để chứng minh bảo mật khi vấn đáp");

        Packet parsed = Packet.fromJson(chatJson);
        MessageDTO restored = parsed.getObject("messageDto", MessageDTO.class);
        assertNotNull(restored);
        assertEquals("Đinh Vy Hoàng", restored.getSenderName());
        assertEquals(2, restored.getKeyVersion());
    }

    @Test
    @DisplayName("2. ServerEngine vẫn hoạt động ổn định sau khi Client ngắt kết nối đột ngột (Abrupt Disconnect)")
    void testServerResilienceOnAbruptClientDisconnect() throws Exception {
        int freePort;
        try (ServerSocket probe = new ServerSocket(0)) {
            freePort = probe.getLocalPort();
        }

        ServerEngine engine = new ServerEngine(null);
        try {
            engine.start(freePort);
            assertTrue(engine.isRunning());

            // Client 1 kết nối rồi đóng Socket đột ngột (setSoLinger RST) mà không gửi LOGOUT_REQ
            try (Socket abruptClient = new Socket("127.0.0.1", freePort)) {
                abruptClient.setSoLinger(true, 0);
            }

            // Client 2 kết nối ngay sau đó, gửi yêu cầu khi chưa xác thực -> Server vẫn phản hồi bình thường
            try (Socket secondClient = new Socket("127.0.0.1", freePort);
                 PrintWriter out = new PrintWriter(new OutputStreamWriter(secondClient.getOutputStream(), StandardCharsets.UTF_8), true);
                 BufferedReader in = new BufferedReader(new InputStreamReader(secondClient.getInputStream(), StandardCharsets.UTF_8))) {

                secondClient.setSoTimeout(3000);
                Packet unauthSend = Packet.ok(PacketType.SEND_MESSAGE, "Gửi khi chưa login");
                out.println(unauthSend.toJson());

                String responseLine = in.readLine();
                assertNotNull(responseLine, "Server phải tiếp tục phục vụ Client mới sau khi Client trước ngắt đột ngột");
                Packet resp = Packet.fromJson(responseLine);
                assertEquals(Packet.STATUS_ERROR, resp.getStatus());
            }
        } finally {
            engine.stop();
            assertFalse(engine.isRunning());
        }
    }
}
