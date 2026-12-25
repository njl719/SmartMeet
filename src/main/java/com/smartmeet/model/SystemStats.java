package com.smartmeet.model;

import java.math.BigDecimal;

/**
 * Aggregated metrics for the admin dashboard.
 */
public class SystemStats {
    private final long totalUsers;
    private final long activeVipUsers;
    private final long totalMeetings;
    private final long totalMinutes;
    private final BigDecimal totalRevenue;

    public SystemStats(long totalUsers, long activeVipUsers, long totalMeetings, long totalMinutes, BigDecimal totalRevenue) {
        this.totalUsers = totalUsers;
        this.activeVipUsers = activeVipUsers;
        this.totalMeetings = totalMeetings;
        this.totalMinutes = totalMinutes;
        this.totalRevenue = totalRevenue != null ? totalRevenue : BigDecimal.ZERO;
    }

    public long getTotalUsers() {
        return totalUsers;
    }

    public long getActiveVipUsers() {
        return activeVipUsers;
    }

    public long getTotalMeetings() {
        return totalMeetings;
    }

    public long getTotalMinutes() {
        return totalMinutes;
    }

    public BigDecimal getTotalRevenue() {
        return totalRevenue;
    }
}
