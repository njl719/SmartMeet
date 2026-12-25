package com.smartmeet.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Singleton JDBC connection pool manager backed by HikariCP.
 * Supports swapping the DataSource in unit/integration tests.
 */
public final class DataSourceManager {
    private static final Logger log = LoggerFactory.getLogger(DataSourceManager.class);
    private static volatile DataSourceManager instance;

    private DataSource dataSource;
    private HikariDataSource ownedPool;

    private DataSourceManager() {
    }

    public static DataSourceManager getInstance() {
        if (instance == null) {
            synchronized (DataSourceManager.class) {
                if (instance == null) {
                    instance = new DataSourceManager();
                }
            }
        }
        return instance;
    }

    public synchronized void initDefaultPool(AppConfig config) {
        close();
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(config.getDbUrl());
        hc.setUsername(config.getDbUsername());
        hc.setPassword(config.getDbPassword());
        hc.setMaximumPoolSize(config.getDbPoolMaxSize());
        hc.setMinimumIdle(1);
        hc.setConnectionTimeout(5000);
        hc.setPoolName("SmartMeetPool");
        this.ownedPool = new HikariDataSource(hc);
        this.dataSource = this.ownedPool;
        log.info("Initialized HikariCP DataSource for {}", config.getDbUrl());
    }

    public synchronized void setCustomDataSource(DataSource customDataSource) {
        close();
        this.dataSource = customDataSource;
    }

    public synchronized Connection getConnection() throws SQLException {
        if (dataSource == null) {
            initDefaultPool(AppConfig.getInstance());
        }
        return dataSource.getConnection();
    }

    public synchronized boolean isInitialized() {
        return dataSource != null;
    }

    public synchronized void close() {
        if (ownedPool != null && !ownedPool.isClosed()) {
            ownedPool.close();
        }
        ownedPool = null;
        dataSource = null;
    }
}
