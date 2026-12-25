package com.smartmeet.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Simulated membership recharge transaction record.
 */
public class MembershipOrder {
    private Long id;
    private String orderNo;
    private Long userId;
    private String username;
    private MembershipTier planCode;
    private int daysAdded;
    private BigDecimal amount;
    private String payChannel;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public MembershipTier getPlanCode() {
        return planCode;
    }

    public void setPlanCode(MembershipTier planCode) {
        this.planCode = planCode;
    }

    public int getDaysAdded() {
        return daysAdded;
    }

    public void setDaysAdded(int daysAdded) {
        this.daysAdded = daysAdded;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getPayChannel() {
        return payChannel;
    }

    public void setPayChannel(String payChannel) {
        this.payChannel = payChannel;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
