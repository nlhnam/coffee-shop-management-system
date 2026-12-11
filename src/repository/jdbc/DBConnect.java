package repository.jdbc;

import exception.DataAccessException;

import java.io.FileInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

import annotation.Author;
@Author(
        name = "Tín",
        branch = "feat/db-core",
        task = "Lưu trữ File .dat/.bak (FR-12, NFR-05), CSDL SQL Server & JDBC Core (FR-13)"
)

/**
 * Tao ket noi JDBC toi SQL Server (CSDL cafe_pos).
 * Doc cau hinh tu tep db.properties o thu muc goc du an.
 */
public final class DBConnect {

    private static final String CONFIG_FILE = "db.properties";
    private static final String DRIVER = "com.microsoft.sqlserver.jdbc.SQLServerDriver";

    private DBConnect() {
    }

    /** Doc db.properties; nem DataAccessException neu thieu tep hoac thieu khoa. */
    private static Properties loadConfig() {
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream(CONFIG_FILE)) {
            props.load(in);
        } catch (IOException e) {
            throw new DataAccessException(
                    "Khong doc duoc " + CONFIG_FILE
                            + ". Hay sao chep db.properties.example thanh db.properties va dien thong tin.", e);
        }
        for (String key : new String[]{"db.url", "db.user", "db.password"}) {
            String value = props.getProperty(key);
            if (value == null || value.isBlank()) {
                throw new DataAccessException(
                        "Thieu khoa '" + key + "' trong " + CONFIG_FILE, null);
            }
        }
        return props;
    }

    /** Tra ve Connection moi; noi goi chiu trach nhiem dong (try-with-resources). */
    public static Connection getConnection() {
        Properties props = loadConfig();
        try {
            Class.forName(DRIVER);
            return DriverManager.getConnection(
                    props.getProperty("db.url").trim(),
                    props.getProperty("db.user").trim(),
                    props.getProperty("db.password"));
        } catch (ClassNotFoundException e) {
            throw new DataAccessException(
                    "Khong tim thay driver SQL Server. Kiem tra lib/mssql-jdbc-*.jar da nam trong classpath.", e);
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Ket noi SQL Server that bai (sai url/tai khoan/mat khau hoac server chua chay): "
                            + e.getMessage(), e);
        }
    }
}