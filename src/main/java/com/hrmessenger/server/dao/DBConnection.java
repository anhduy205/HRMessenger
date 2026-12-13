package com.hrmessenger.server.dao;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Quản lý kết nối JDBC tới Microsoft SQL Server thông qua file cấu hình db.properties.
 */
public final class DBConnection {

    private static final String RESOURCE_NAME = "db.properties";
    private static String dbUrl;
    private static String dbUser;
    private static String dbPassword;

    static {
        try {
            Class.forName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Không tìm thấy thư viện mssql-jdbc trên classpath.", e);
        }
        DriverManager.setLoginTimeout(5);
        reloadConfiguration();
    }

    private DBConnection() {
    }

    /**
     * Đọc lại cấu hình từ file db.properties (ưu tiên file ngoài thư mục chạy nếu có,
     * sau đó đọc từ src/main/resources/db.properties).
     */
    public static synchronized void reloadConfiguration() {
        Properties props = new Properties();
        File externalFile = new File(RESOURCE_NAME);

        if (externalFile.isFile()) {
            try (InputStream in = new FileInputStream(externalFile);
                 InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                props.load(reader);
            } catch (IOException e) {
                throw new IllegalStateException("Lỗi đọc file cấu hình ngoài: " + externalFile.getAbsolutePath(), e);
            }
        } else {
            try (InputStream in = DBConnection.class.getClassLoader().getResourceAsStream(RESOURCE_NAME)) {
                if (in == null) {
                    throw new IllegalStateException("Không tìm thấy src/main/resources/" + RESOURCE_NAME
                            + " (hãy copy từ db.properties.example sang db.properties và điền mật khẩu sa).");
                }
                try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    props.load(reader);
                }
            } catch (IOException e) {
                throw new IllegalStateException("Lỗi đọc cấu hình db.properties từ classpath.", e);
            }
        }

        dbUrl = props.getProperty("db.url", "").trim();
        dbUser = props.getProperty("db.user", "").trim();
        dbPassword = props.getProperty("db.password", "");

        if (dbUrl.isEmpty()) {
            throw new IllegalStateException("Thuộc tính 'db.url' trong db.properties không được để trống.");
        }
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(dbUrl, dbUser, dbPassword);
    }

    public static String getDbUrl() {
        return dbUrl;
    }

    public static String getDbUser() {
        return dbUser;
    }

    /**
     * Kiểm tra nhanh kết nối SQL Server để hiển thị trạng thái trên ServerMonitorFrame.
     */
    public static String testConnectionSummary() {
        try (Connection conn = getConnection()) {
            return "SQL Server OK (" + conn.getCatalog() + " @ user '" + dbUser + "')";
        } catch (SQLException e) {
            return "Lỗi SQL Server: " + e.getMessage();
        }
    }
}
