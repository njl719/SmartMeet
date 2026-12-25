package com.smartmeet.dao;

import com.smartmeet.model.MembershipOrder;
import com.smartmeet.model.MembershipTier;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/**
 * JDBC repository for simulated membership recharge order history.
 */
public class OrderDao extends BaseDao<MembershipOrder> {

    private static MembershipOrder mapRow(ResultSet rs) throws SQLException {
        MembershipOrder order = new MembershipOrder();
        order.setId(rs.getLong("id"));
        order.setOrderNo(rs.getString("order_no"));
        order.setUserId(rs.getLong("user_id"));
        order.setUsername(rs.getString("username"));
        order.setPlanCode(MembershipTier.fromString(rs.getString("plan_code")));
        order.setDaysAdded(rs.getInt("days_added"));
        order.setAmount(rs.getBigDecimal("amount"));
        order.setPayChannel(rs.getString("pay_channel"));
        order.setCreatedAt(toLocalDateTime(rs.getTimestamp("created_at")));
        return order;
    }

    public long insert(MembershipOrder order) {
        String sql = "INSERT INTO membership_orders (order_no, user_id, plan_code, days_added, amount, pay_channel, created_at) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?)";
        LocalDateTime createdAt = order.getCreatedAt() != null ? order.getCreatedAt() : LocalDateTime.now();
        long id = executeInsertAndReturnKey(
                sql,
                order.getOrderNo(),
                order.getUserId(),
                order.getPlanCode().name(),
                order.getDaysAdded(),
                order.getAmount(),
                order.getPayChannel(),
                createdAt
        );
        order.setId(id);
        order.setCreatedAt(createdAt);
        return id;
    }

    public List<MembershipOrder> findByUserId(long userId) {
        String sql = "SELECT o.id, o.order_no, o.user_id, u.username, o.plan_code, o.days_added, o.amount, o.pay_channel, o.created_at " +
                     "FROM membership_orders o JOIN users u ON o.user_id = u.id " +
                     "WHERE o.user_id = ? ORDER BY o.created_at DESC, o.id DESC";
        return queryList(sql, OrderDao::mapRow, userId);
    }

    public List<MembershipOrder> findAll() {
        String sql = "SELECT o.id, o.order_no, o.user_id, u.username, o.plan_code, o.days_added, o.amount, o.pay_channel, o.created_at " +
                     "FROM membership_orders o JOIN users u ON o.user_id = u.id " +
                     "ORDER BY o.created_at DESC, o.id DESC";
        return queryList(sql, OrderDao::mapRow);
    }

    public BigDecimal sumRevenue() {
        BigDecimal sum = queryScalar("SELECT COALESCE(SUM(amount), 0) FROM membership_orders", BigDecimal.class);
        return sum == null ? BigDecimal.ZERO : sum;
    }
}
