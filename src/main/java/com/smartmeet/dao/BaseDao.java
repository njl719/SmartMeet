package com.smartmeet.dao;

import com.smartmeet.config.DataSourceManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Generic JDBC Template DAO providing resource-safe query and update operations.
 * Demonstrates inheritance and the Template Method pattern.
 */
public abstract class BaseDao<T> {

    protected Connection openConnection() throws SQLException {
        return DataSourceManager.getInstance().getConnection();
    }

    protected Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> list = queryList(sql, mapper, params);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    protected List<T> queryList(String sql, RowMapper<T> mapper, Object... params) {
        List<T> results = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParameters(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapper.map(rs));
                }
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to execute query: " + sql, e);
        }
    }

    protected int executeUpdate(String sql, Object... params) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParameters(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Failed to execute update: " + sql, e);
        }
    }

    protected long executeInsertAndReturnKey(String sql, Object... params) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindParameters(ps, params);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new DataAccessException("Insert succeeded but no generated key returned");
        } catch (SQLException e) {
            throw new DataAccessException("Failed to execute insert: " + sql, e);
        }
    }

    protected <V> V queryScalar(String sql, Class<V> type, Object... params) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParameters(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Object obj = rs.getObject(1);
                    if (obj == null) {
                        return null;
                    }
                    if (type == Long.class && obj instanceof Number) {
                        return type.cast(((Number) obj).longValue());
                    }
                    return type.cast(obj);
                }
            }
            return null;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to execute scalar query: " + sql, e);
        }
    }

    protected void bindParameters(PreparedStatement ps, Object... params) throws SQLException {
        if (params == null) {
            return;
        }
        for (int i = 0; i < params.length; i++) {
            Object param = params[i];
            if (param instanceof LocalDateTime) {
                ps.setTimestamp(i + 1, Timestamp.valueOf((LocalDateTime) param));
            } else {
                ps.setObject(i + 1, param);
            }
        }
    }

    protected static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }
}
