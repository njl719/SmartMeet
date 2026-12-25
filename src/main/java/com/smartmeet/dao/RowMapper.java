package com.smartmeet.dao;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Functional interface mapping a JDBC ResultSet row to a domain entity.
 */
@FunctionalInterface
public interface RowMapper<T> {
    T map(ResultSet rs) throws SQLException;
}
