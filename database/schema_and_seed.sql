/* ============================================================================
 * ĐỒ ÁN MÔN LẬP TRÌNH MẠNG MÁY TÍNH
 * Đề tài: Ứng dụng nhắn tin có mã hóa cơ bản cho phòng Nhân sự (HR Messenger)
 * Nhóm thực hiện: Đinh Vy Hoàng, Đặng Nguyễn Anh Duy, Nguyễn Chí Cường
 * Hệ quản trị CSDL: Microsoft SQL Server
 * ============================================================================ */

USE master;
GO

IF DB_ID(N'HRMessengerDB') IS NULL
BEGIN
    CREATE DATABASE HRMessengerDB;
END
GO

USE HRMessengerDB;
GO

-- Xóa các bảng cũ theo thứ tự khóa ngoại (an toàn khi chạy lại script)
IF OBJECT_ID(N'dbo.Messages', N'U') IS NOT NULL DROP TABLE dbo.Messages;
IF OBJECT_ID(N'dbo.EncryptionKeys', N'U') IS NOT NULL DROP TABLE dbo.EncryptionKeys;
IF OBJECT_ID(N'dbo.Conversations', N'U') IS NOT NULL DROP TABLE dbo.Conversations;
IF OBJECT_ID(N'dbo.Users', N'U') IS NOT NULL DROP TABLE dbo.Users;
GO

/* ----------------------------------------------------------------------------
 * 1. Bảng Users: Lưu thông tin nhân sự, vai trò RBAC và băm mật khẩu SHA-256 + Salt
 *    Công thức băm tại Java: LOWER_HEX(SHA-256(UTF8(salt + password)))
 * ---------------------------------------------------------------------------- */
CREATE TABLE dbo.Users (
    user_id       INT IDENTITY(1,1) PRIMARY KEY,
    username      VARCHAR(50)   NOT NULL CONSTRAINT UQ_Users_Username UNIQUE,
    full_name     NVARCHAR(100) NOT NULL,
    password_hash CHAR(64)      NOT NULL,
    salt          VARCHAR(64)   NOT NULL,
    role          VARCHAR(20)   NOT NULL CONSTRAINT CK_Users_Role CHECK (role IN ('HR_MANAGER', 'HR_STAFF', 'EMPLOYEE')),
    department    NVARCHAR(100) NOT NULL DEFAULT N'Phòng Nhân sự',
    is_active     BIT           NOT NULL DEFAULT 1,
    created_at    DATETIME2     NOT NULL DEFAULT SYSDATETIME()
);
GO

/* ----------------------------------------------------------------------------
 * 2. Bảng Conversations: Lưu các cặp hội thoại 1-1 chuẩn hóa (user1_id < user2_id)
 * ---------------------------------------------------------------------------- */
CREATE TABLE dbo.Conversations (
    conv_id    INT IDENTITY(1,1) PRIMARY KEY,
    user1_id   INT       NOT NULL CONSTRAINT FK_Conv_User1 FOREIGN KEY REFERENCES dbo.Users(user_id),
    user2_id   INT       NOT NULL CONSTRAINT FK_Conv_User2 FOREIGN KEY REFERENCES dbo.Users(user_id),
    created_at DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT CK_Conversations_Order CHECK (user1_id < user2_id),
    CONSTRAINT UQ_Conversations_Pair  UNIQUE (user1_id, user2_id)
);
GO

/* ----------------------------------------------------------------------------
 * 3. Bảng EncryptionKeys: Quản lý các phiên bản khóa AES-256 cho từng hội thoại
 *    Hỗ trợ Key Rotation: version tăng dần (1, 2, 3...), chỉ bản mới nhất có is_active = 1
 * ---------------------------------------------------------------------------- */
CREATE TABLE dbo.EncryptionKeys (
    key_id         INT IDENTITY(1,1) PRIMARY KEY,
    conv_id        INT          NOT NULL CONSTRAINT FK_Keys_Conv FOREIGN KEY REFERENCES dbo.Conversations(conv_id),
    key_version    INT          NOT NULL CONSTRAINT CK_Keys_Version CHECK (key_version >= 1),
    aes_key_base64 VARCHAR(128) NOT NULL,
    is_active      BIT          NOT NULL DEFAULT 1,
    created_by     INT          NULL CONSTRAINT FK_Keys_Creator FOREIGN KEY REFERENCES dbo.Users(user_id),
    created_at     DATETIME2    NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT UQ_EncryptionKeys_ConvVersion UNIQUE (conv_id, key_version)
);
GO

CREATE INDEX IX_EncryptionKeys_ConvActive ON dbo.EncryptionKeys(conv_id, is_active);
GO

/* ----------------------------------------------------------------------------
 * 4. Bảng Messages: CHỈ LƯU BẢN MÃ (ciphertext_base64) + IV (iv_base64) + key_id
 *    Server tuyệt đối không giải mã và không lưu nội dung tin nhắn gốc (plaintext)
 * ---------------------------------------------------------------------------- */
CREATE TABLE dbo.Messages (
    msg_id            BIGINT IDENTITY(1,1) PRIMARY KEY,
    conv_id           INT           NOT NULL CONSTRAINT FK_Msg_Conv     FOREIGN KEY REFERENCES dbo.Conversations(conv_id),
    sender_id         INT           NOT NULL CONSTRAINT FK_Msg_Sender   FOREIGN KEY REFERENCES dbo.Users(user_id),
    receiver_id       INT           NOT NULL CONSTRAINT FK_Msg_Receiver FOREIGN KEY REFERENCES dbo.Users(user_id),
    key_id            INT           NOT NULL CONSTRAINT FK_Msg_Key      FOREIGN KEY REFERENCES dbo.EncryptionKeys(key_id),
    ciphertext_base64 NVARCHAR(MAX) NOT NULL,
    iv_base64         VARCHAR(64)   NOT NULL,
    sent_at           DATETIME2     NOT NULL DEFAULT SYSDATETIME()
);
GO

CREATE INDEX IX_Messages_ConvSentAt ON dbo.Messages(conv_id, sent_at);
GO

/* ----------------------------------------------------------------------------
 * 5. Dữ liệu khởi tạo (Seed Data): 4 tài khoản mẫu (Mật khẩu chung: 123456)
 *    password_hash = LOWER_HEX(SHA-256(salt + '123456'))
 * ---------------------------------------------------------------------------- */
INSERT INTO dbo.Users (username, full_name, password_hash, salt, role, department, is_active)
VALUES
    -- 1. Trưởng phòng Nhân sự (HR_MANAGER) - Mật khẩu: 123456
    ('hrmanager', N'Đinh Vy Hoàng',
     '457a2ff654a76ac5a19ce5a4e04e5c54ad717e94712db4dc28d54c03d13c452b',
     'a1b2c3d4e5f60718293a4b5c6d7e8f90',
     'HR_MANAGER', N'Phòng Nhân sự', 1),

    -- 2. Chuyên viên Nhân sự (HR_STAFF) - Mật khẩu: 123456
    ('hrstaff', N'Đặng Nguyễn Anh Duy',
     'c459ca3c71085b14a70c35c615d936baa18d349ec8ad9f548e7cc973be8d3274',
     'b2c3d4e5f60718293a4b5c6d7e8f90a1',
     'HR_STAFF', N'Phòng Nhân sự', 1),

    -- 3. Nhân viên 1 (EMPLOYEE) - Mật khẩu: 123456
    ('emp1', N'Nguyễn Chí Cường',
     '7af275ed809491cfe748c9418e7038c0ff6894ed03603e192800e9bc461e44e2',
     'c3d4e5f60718293a4b5c6d7e8f90a1b2',
     'EMPLOYEE', N'Phòng Kỹ thuật', 1),

    -- 4. Nhân viên 2 (EMPLOYEE) - Mật khẩu: 123456 (dùng để test Server chặn EMPLOYEE <-> EMPLOYEE)
    ('emp2', N'Lê Minh Thảo',
     '904e7f6b8db27813a6f0ec6593290b524d6e4efdee5ee96c20654dd854ac1f2a',
     'd4e5f60718293a4b5c6d7e8f90a1b2c3',
     'EMPLOYEE', N'Phòng Kế toán', 1);
GO

SELECT user_id, username, full_name, role, department, is_active, created_at
FROM dbo.Users
ORDER BY user_id;
GO
