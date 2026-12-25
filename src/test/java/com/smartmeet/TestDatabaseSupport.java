package com.smartmeet;

import com.smartmeet.config.DataSourceManager;
import org.h2.jdbcx.JdbcDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/**
 * Provides isolated in-memory H2 (MySQL compatibility mode) schemas for DAO and Service tests.
 */
public final class TestDatabaseSupport {

    private TestDatabaseSupport() {
    }

    public static void initFreshH2Database() throws SQLException {
        JdbcDataSource ds = new JdbcDataSource();
        String dbName = "smartmeet_" + UUID.randomUUID().toString().replace("-", "");
        ds.setURL("jdbc:h2:mem:" + dbName + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");

        try (Connection conn = ds.getConnection(); Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE users (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "username VARCHAR(64) NOT NULL UNIQUE," +
                    "password_hash VARCHAR(128) NOT NULL," +
                    "member_name VARCHAR(64) NOT NULL," +
                    "contact VARCHAR(64) NOT NULL," +
                    "user_type VARCHAR(20) NOT NULL DEFAULT 'NORMAL'," +
                    "membership_tier VARCHAR(20) NOT NULL DEFAULT 'NONE'," +
                    "member_start_time TIMESTAMP NULL," +
                    "member_end_time TIMESTAMP NULL," +
                    "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP" +
                    ")");

            st.execute("CREATE TABLE membership_orders (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "order_no VARCHAR(64) NOT NULL UNIQUE," +
                    "user_id BIGINT NOT NULL," +
                    "plan_code VARCHAR(20) NOT NULL," +
                    "days_added INT NOT NULL," +
                    "amount DECIMAL(10,2) NOT NULL," +
                    "pay_channel VARCHAR(32) NOT NULL DEFAULT 'SIMULATED'," +
                    "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE" +
                    ")");

            st.execute("CREATE TABLE meetings (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "meeting_code VARCHAR(32) NOT NULL UNIQUE," +
                    "host_user_id BIGINT NOT NULL," +
                    "title VARCHAR(128) NOT NULL," +
                    "video_path VARCHAR(512) NULL," +
                    "audio_path VARCHAR(512) NULL," +
                    "capture_mode VARCHAR(32) NOT NULL DEFAULT 'SCREEN_SILENT'," +
                    "duration_sec INT NOT NULL DEFAULT 0," +
                    "status VARCHAR(20) NOT NULL DEFAULT 'RECORDING'," +
                    "started_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "ended_at TIMESTAMP NULL," +
                    "FOREIGN KEY (host_user_id) REFERENCES users(id) ON DELETE CASCADE" +
                    ")");

            st.execute("CREATE TABLE meeting_minutes (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "meeting_id BIGINT NOT NULL UNIQUE," +
                    "content CLOB NOT NULL," +
                    "engine_type VARCHAR(32) NOT NULL DEFAULT 'LOCAL_WHISPER'," +
                    "keywords VARCHAR(255) NULL," +
                    "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "FOREIGN KEY (meeting_id) REFERENCES meetings(id) ON DELETE CASCADE" +
                    ")");
        }

        DataSourceManager.getInstance().setCustomDataSource(ds);
    }
}
