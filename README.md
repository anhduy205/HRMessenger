# 🔐 HR Messenger with Basic Encryption
### Ứng dụng Nhắn tin Bảo mật Có Mã hóa Cơ bản cho Phòng Nhân sự

- **Môn học:** Lập trình mạng máy tính
- **Nhóm thực hiện:**
  1. **Đinh Vy Hoàng**
  2. **Đặng Nguyễn Anh Duy**
  3. **Nguyễn Chí Cường**

---

## 1. Tổng Quan Kiến Trúc & Công Nghệ

| Thành phần | Công nghệ / Tiêu chuẩn áp dụng |
| :--- | :--- |
| **Chuẩn dự án & IDE** | Apache Maven (`com.hrmessenger:HRMessenger`), mở và chạy trực tiếp 100% trên **Apache NetBeans** |
| **Phiên bản Java** | `<maven.compiler.release>17</maven.compiler.release>` (tương thích hoàn toàn với **JDK 17 / 21 / 22**) |
| **Tầng mạng (Transport)** | **100% Java TCP Socket thuần** (`ServerSocket`, `Socket`, `ExecutorService`, `ConcurrentHashMap`) |
| **Giao thức ứng dụng** | Gói tin **JSON 1 dòng UTF-8** (`Gson`, `BufferedReader` / `PrintWriter`) chuẩn `{type, status, message, payload}` |
| **Bảo mật mật khẩu** | `SHA-256(salt + password)` xuất chuỗi hex chữ thường 64 ký tự, so sánh hằng thời gian chống timing attack |
| **Mã hóa tin nhắn** | `AES/CBC/PKCS5Padding` **256-bit** kèm **IV ngẫu nhiên 16 byte** cho từng tin nhắn, mã hóa/giải mã ngay tại **Client** |
| **Quản lý khóa** | Hỗ trợ **Xoay khóa AES (Key Rotation)** theo phiên bản (`Key v1` → `Key v2` → `Key v3`...), vẫn giải mã được tin nhắn cũ nhờ tra theo `key_id` |
| **Phân quyền (RBAC)** | Kiểm soát chặt tại Server cho 3 vai trò: `HR_MANAGER`, `HR_STAFF`, `EMPLOYEE` |
| **Giao diện (GUI)** | **Apache NetBeans GUI Builder (`.java` + `.form` mở tab Design 100%)** + **FlatLaf Light** (`#0284C7`, `#E0F2FE`, `#F8FAFC`, `#FFFFFF`) |
| **Cơ sở dữ liệu** | **Microsoft SQL Server** (`mssql-jdbc`), chỉ lưu bản mã (`ciphertext_base64` + `iv_base64`), cấu hình tách riêng tại `db.properties` |

---

## 2. Cấu Trúc Thư Mục Dự Án

```text
HRMessenger/
├── pom.xml                                             # Cấu hình Maven chuẩn NetBeans (Java 17+)
├── README.md                                           # Hướng dẫn cài đặt, vận hành & kịch bản Demo 5 phút
├── database/
│   └── schema_and_seed.sql                             # Script tạo DB HRMessengerDB, 4 bảng & 4 tài khoản mẫu
└── src/
    ├── main/
    │   ├── resources/
    │   │   └── db.properties                           # Cấu hình kết nối SQL Server (url, user, password)
    │   └── java/com/hrmessenger/
    │       ├── common/                                 # Packet, PacketType, Role, CryptoUtil, PermissionChecker, DTOs
    │       ├── server/
    │       │   ├── dao/                                # DBConnection, UserDAO, ConversationDAO, KeyDAO, MessageDAO
    │       │   ├── ui/                                 # FrmServer (.java + .form) — Mở trực tiếp tab Design trên NetBeans
    │       │   └── ...                                 # ServerEngine, ClientHandler, ServerCallback
    │       └── client/
    │           ├── ui/                                 # FrmLogin, FrmChat, DlgUserManager (.java + .form), UiTheme, ContactCellRenderer
    │           └── ...                                 # ClientSocketService, PacketListener
    └── test/
        └── java/com/hrmessenger/                       # JUnit 5: CryptoUtilTest, PermissionCheckerTest, PacketAndServerResilienceTest
```

### Danh sách 4 tài khoản mẫu (Mật khẩu chung: `123456`)

| Username | Họ và tên | Vai trò (`Role`) | Mật khẩu | Quyền hạn chính |
| :--- | :--- | :--- | :---: | :--- |
| `hrmanager` | Đinh Vy Hoàng | `HR_MANAGER` | `123456` | Chat với mọi tài khoản; mở **Quản trị Nhân sự** (tạo user, khóa/mở khóa, đổi vai trò, xoay khóa) |
| `hrstaff` | Đặng Nguyễn Anh Duy | `HR_STAFF` | `123456` | Chat 1-1 với `HR_MANAGER`, `HR_STAFF` khác và mọi `EMPLOYEE`; xoay khóa hội thoại mình tham gia |
| `emp1` | Nguyễn Chí Cường | `EMPLOYEE` | `123456` | Chỉ được chat với `HR_MANAGER` và `HR_STAFF` (**bị Server chặn** nếu cố nhắn cho `EMPLOYEE` khác) |
| `emp2` | Lê Minh Thảo | `EMPLOYEE` | `123456` | Tài khoản Nhân viên thứ 2 dùng để kiểm chứng Server từ chối `emp1 <-> emp2` |

---

## 3. Hướng Dẫn Bật TCP/IP Port 1433 Trên SQL Server & Tạo CSDL

Mặc định sau khi cài đặt, SQL Server thường tắt giao thức TCP/IP nên JDBC không kết nối được qua `localhost:1433`. Thực hiện đúng 4 bước sau:

### Bước 3.1: Bật xác thực tài khoản `sa` (SQL Server Authentication)
1. Mở **SQL Server Management Studio (SSMS)**, đăng nhập bằng *Windows Authentication*.
2. Chuột phải vào tên Server (gốc trên cùng) → chọn **Properties** → mục **Security** → tích chọn **SQL Server and Windows Authentication mode** → nhấn **OK**.
3. Mở thư mục **Security** → **Logins** → chuột phải vào **`sa`** → **Properties**:
   - Ở trang **General**: Đặt mật khẩu (ví dụ `123456`), bỏ tích *Enforce password policy* nếu muốn dùng mật khẩu ngắn.
   - Ở trang **Status**: Chọn **Login = Enabled** → nhấn **OK**.

### Bước 3.2: Bật giao thức TCP/IP và cố định cổng `1433`
1. Nhấn `Win + R`, gõ một trong các lệnh sau tùy phiên bản SQL Server trên máy để mở **SQL Server Configuration Manager**:
   - SQL Server 2022: `SQLServerManager16.msc`
   - SQL Server 2019: `SQLServerManager15.msc`
   - SQL Server 2017: `SQLServerManager14.msc`
2. Chọn **SQL Server Network Configuration** → **Protocols for MSSQLSERVER** *(hoặc `Protocols for SQLEXPRESS`)*.
3. Ở khung bên phải, chuột phải vào **TCP/IP** → chọn **Enable**.
4. Tiếp tục chuột phải vào **TCP/IP** → chọn **Properties** → chuyển sang tab **IP Addresses**:
   - Kéo thanh cuộn xuống cuối cùng tới mục **IPAll**:
     - Ô **TCP Dynamic Ports**: **Xóa trắng hoàn toàn** (không để số `0`).
     - Ô **TCP Port**: Nhập **`1433`**.
   - Nhấn **Apply** → **OK**.

### Bước 3.3: Khởi động lại dịch vụ SQL Server
1. Vẫn trong **SQL Server Configuration Manager**, chọn mục **SQL Server Services** ở cột trái.
2. Chuột phải vào **SQL Server (MSSQLSERVER)** *(hoặc `SQL Server (SQLEXPRESS)`)* → chọn **Restart**.

### Bước 3.4: Chạy Script khởi tạo Database
1. Mở file `database/schema_and_seed.sql` trong **SSMS**.
2. Nhấn **Execute (`F5`)**.
3. Khi thấy bảng kết quả hiện đủ 4 tài khoản (`hrmanager`, `hrstaff`, `emp1`, `emp2`) là CSDL `HRMessengerDB` đã sẵn sàng!

---

## 4. Cấu Hình Kết Nối `db.properties`

Sau khi `git clone` dự án từ GitHub về máy, hãy copy file mẫu `src/main/resources/db.properties.example` thành `src/main/resources/db.properties` (file `db.properties` thật đã được đưa vào `.gitignore` để không lộ mật khẩu riêng của từng thành viên), sau đó cập nhật đúng mật khẩu `sa` trên máy bạn:

```properties
db.url=jdbc:sqlserver://localhost:1433;databaseName=HRMessengerDB;encrypt=true;trustServerCertificate=true
db.user=sa
db.password=123456
```

> **Mẹo khi test 2 máy qua mạng LAN:**
> - Chỉ **máy chạy Server** mới cần cài SQL Server và cấu hình `db.properties`. Các máy chạy Client kết nối hoàn toàn qua TCP Socket tới địa chỉ IP LAN của máy Server (ví dụ `192.168.1.15`, cổng `9999`), không kết nối trực tiếp vào SQL Server.
> - Trên máy chạy Server, nếu dùng mạng LAN 2 máy, hãy mở cổng `9999` trên Windows Defender Firewall (hoặc chạy PowerShell quyền Administrator: `New-NetFirewallRule -DisplayName "HRMessenger TCP 9999" -Direction Inbound -Protocol TCP -LocalPort 9999 -Action Allow`).

---

## 5. Cách Mở & Chạy 1 Server + Nhiều Client Cùng Lúc Trong Apache NetBeans

1. **Mở dự án:**
   - Mở **Apache NetBeans** → chọn **File** → **Open Project...** → trỏ tới thư mục `HRMessenger` → nhấn **Open Project**.
   - *(Lần đầu mở, nếu muốn kiểm tra nhanh bộ Unit Test JUnit 5, chuột phải vào project `HRMessenger` → chọn **Test (`Alt + F6`)** → kết quả 12/12 bài test xanh 100%).*

2. **Khởi chạy 1 cửa sổ TCP Server (`FrmServer`):**
   - Mở cây thư mục `Source Packages` → gói `com.hrmessenger.server.ui`.
   - *(Mẹo NetBeans Design)* Nháy đúp vào **`FrmServer.java`** rồi bấm tab **Design** để xem/kéo thả giao diện trực quan và xem cây **Navigator** (`pnlHeader`, `txtPort`, `btnStartServer`, `lstOnlineUsers`, `txtPacketLog`...).
   - Chuột phải vào **`FrmServer.java`** → chọn **Run File (`Shift + F6`)**.
   - Trên cửa sổ Server hiện ra:
     - Kiểm tra thanh trạng thái báo **`SQL Server OK (HRMessengerDB @ user 'sa')`**.
     - Nhấn nút **`▶ Start Server`** (cổng mặc định `9999`). Trạng thái chuyển sang **`● Trạng thái Server: ĐANG CHẠY (Port 9999)`**.

3. **Khởi chạy đồng thời nhiều cửa sổ Client (`FrmLogin`):**
   - Mở gói `com.hrmessenger.client.ui` *(có thể mở tab **Design** trên `FrmLogin.java`, `FrmChat.java`, `DlgUserManager.java` để trình bày thiết kế Form trước giảng viên)*.
   - **Cửa sổ Client 1:** Chuột phải vào **`FrmLogin.java`** → chọn **Run File (`Shift + F6`)** *(hoặc nhấn `F6` Run Project)*.
   - **Cửa sổ Client 2:** Tiếp tục chuột phải vào **`FrmLogin.java`** → chọn **Run File (`Shift + F6`)** lần thứ 2.
   - **Cửa sổ Client 3:** Tiếp tục chuột phải vào **`FrmLogin.java`** → chọn **Run File (`Shift + F6`)** lần thứ 3.
   - NetBeans cho phép mở không giới hạn số tiến trình JVM độc lập bằng `Run File (Shift + F6)`, giúp mô phỏng toàn bộ phòng Nhân sự ngay trên 1 màn hình!

---

## 6. Kịch Bản Demo 5 Phút Ăn Điểm Tuyệt Đối Trước Giảng Viên

Chuẩn bị sẵn trên màn hình: **1 cửa sổ `FrmServer`** (đặt nửa trên/góc màn hình) và **3 cửa sổ `FrmLogin`** (đặt cạnh nhau).

### ⏱ Phút 1: Khởi động Server, Xác thực SHA-256 + Salt & Đồng bộ Online thời gian thực
1. Trên `FrmServer`, bấm **`▶ Start Server`** tại cổng `9999`.
2. Trên 3 cửa sổ Client (`FrmLogin`), bấm các nút **Demo nhanh** (mật khẩu `123456`) để đăng nhập lần lượt:
   - **Client 1:** `hrmanager` (Đinh Vy Hoàng — `HR_MANAGER`)
   - **Client 2:** `emp1` (Nguyễn Chí Cường — `EMPLOYEE`)
   - **Client 3:** `emp2` (Lê Minh Thảo — `EMPLOYEE`)
3. **Điểm nhấn thuyết trình:**
   - Chỉ cho giảng viên thấy danh sách **`lstOnlineUsers`** (`Nhân sự đang Online (3)`) trên `FrmServer` và chấm xanh `● Online` kèm badge vai trò tự động bật sáng tức thì trên cả 3 cửa sổ `FrmChat`.
   - Xem gói `LOGIN_REQ` trên khung `txtPacketLog` của Server: mật khẩu đã được che `******`, Server xác thực bằng `SHA-256(salt + password)`.

### ⏱ Phút 2: Nhắn tin Mã hóa Đầu cuối Cơ bản AES-256-CBC & Chứng minh Server Mù Bản Rõ
1. Trên cửa sổ `hrmanager` (`FrmChat`), chọn `Nguyễn Chí Cường (@emp1)` ở `lstContacts` bên trái → nhãn `lblKeyVersion` hiện **`🔐 AES-256-CBC | Key v1`**.
2. Gửi 2 tin nhắn tiếng Việt có dấu liên tiếp, ví dụ:
   - Tin 1: `"Thông báo lương thưởng Tết: 25.000.000 VNĐ"`
   - Tin 2: `"Thông báo lương thưởng Tết: 25.000.000 VNĐ"` *(cố tình gửi y hệt nội dung tin 1!)*
3. **Điểm nhấn thuyết trình (Ăn điểm cốt lõi):**
   - Mở cửa sổ `emp1` (Client 2), tích vào ô **`🔍 Chế độ soi bản mã` (`chkShowCiphertext`)**: giảng viên thấy ngay trên `txtChatHistory` hiển thị song song nội dung tiếng Việt đã giải mã và chuỗi **`IV ngẫu nhiên (16 byte)` + `Bản mã gốc (Ciphertext)`**. Dù 2 tin có nội dung giống hệt nhau nhưng **IV ngẫu nhiên khác nhau nên 2 bản mã hoàn toàn khác nhau**!
   - Chuyển sang **`FrmServer`**, xem khung **`txtPacketLog`**: chứng minh trên đường truyền Socket và tại Server **chỉ tồn tại `ciphertextBase64`, `ivBase64`, `keyId`**, hoàn toàn không có chữ tiếng Việt nào.
   - *(Tùy chọn cộng điểm)* Chạy `SELECT TOP 5 * FROM dbo.Messages` trong SSMS để chứng minh SQL Server cũng chỉ lưu toàn bản mã Base64!

### ⏱ Phút 3: Xoay Khóa Bảo Mật (Key Rotation: `Key v1` → `Key v2`)
1. Ngay trên khung chat của `hrmanager` với `emp1`, bấm nút **`🔄 Xoay khóa AES` (`btnRotateKey`)** → chọn **Yes**.
2. **Điểm nhấn thuyết trình:**
   - Cả 2 cửa sổ `hrmanager` và `emp1` lập tức nhận gói `KEY_ROTATED` và cập nhật `lblKeyVersion` lên **`🔐 AES-256-CBC | Key v2`**.
   - Từ cửa sổ `emp1`, gửi lại tin nhắn mới: `"Em đã nhận được quyết định từ phòng Nhân sự ạ!"`.
   - Giữ chế độ **`🔍 Chế độ soi bản mã`**: chỉ cho giảng viên thấy các tin nhắn phía trên vẫn gắn nhãn **`[Key v1]`** và giải mã bình thường, còn tin nhắn mới gắn nhãn **`[Key v2]`** được mã hóa bằng khóa mới (`is_active = 1` trong bảng `EncryptionKeys`).

### ⏱ Phút 4: Kiểm chứng Phân Quyền RBAC Nghiêm Ngặt tại Server (`EMPLOYEE` ↔ `EMPLOYEE`)
1. Chuyển sang cửa sổ **`emp1` (`EMPLOYEE`)** → bấm chọn **`Lê Minh Thảo (@emp2 - EMPLOYEE)`** (có gắn nhãn `Hạn chế`) ở cột danh bạ bên trái.
2. **Điểm nhấn thuyết trình:**
   - Client vẫn gửi gói `OPEN_CONVERSATION_REQ` lên Server, và **chính Server** kiểm tra `PermissionChecker.canChat(EMPLOYEE, EMPLOYEE)` → từ chối ngay lập tức, ghi gói `PERMISSION_DENIED` trên `FrmServer` và bật cảnh báo phân quyền rõ ràng trên màn hình của `emp1`.
   - Trong khi đó, `hrmanager` (`HR_MANAGER`) hoặc `hrstaff` (`HR_STAFF`) bấm vào cả `emp1` lẫn `emp2` đều nhắn tin bình thường.

### ⏱ Phút 5: Quản Trị Nhân Sự Thời Gian Thực (`DlgUserManager`) & Chịu Lỗi Ngắt Kết Nối
1. Chỉ trên cửa sổ `hrmanager` mới xuất hiện nút **`⚙ Quản trị Nhân sự` (`btnManageUsers`)**.
2. Bấm **`⚙ Quản trị Nhân sự`** để mở hộp thoại **`DlgUserManager`**:
   - **Tạo nhanh 1 nhân sự mới** (ví dụ `hrstaff2` / `Trần Bảo Ngọc` / vai trò `HR_STAFF` → bấm `➕ Tạo tài khoản`) → toàn bộ Client đang Online thấy ngay nhân sự mới xuất hiện trên danh bạ!
   - Chọn tài khoản **`@emp2`** trên bảng `tblUsers` → bấm **`🔒 Khóa @emp2` (`btnToggleActive`)** → chọn **Yes**:
     - Cửa sổ Client 3 của `emp2` **lập tức bị Server ngắt phiên (`FORCE_LOGOUT`)** và đẩy về màn hình đăng nhập `FrmLogin`; thử đăng nhập lại bằng `emp2` bị Server chặn ngay vì `is_active = 0`!
3. Kết thúc bằng việc mở tab **Design** của `FrmChat.java` trên NetBeans cho giảng viên xem cây **Navigator** gọn gàng và chạy `Test Project (Alt + F6)` (12/12 JUnit 5 PASS 100%).
