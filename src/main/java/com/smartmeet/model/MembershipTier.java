package com.smartmeet.model;

import java.math.BigDecimal;

/**
 * Membership plans and duration rules.
 * Yearly plan defaults to 120 days per coursework specification and can toggle to 365 days.
 */
public enum MembershipTier {
    NONE(0, "非会员", BigDecimal.ZERO),
    MONTHLY(30, "月会员", new BigDecimal("29.00")),
    QUARTERLY(90, "季度会员", new BigDecimal("79.00")),
    YEARLY(120, "年会员", new BigDecimal("199.00"));

    private final int defaultDays;
    private final String displayName;
    private final BigDecimal price;

    MembershipTier(int defaultDays, String displayName, BigDecimal price) {
        this.defaultDays = defaultDays;
        this.displayName = displayName;
        this.price = price;
    }

    public int getDefaultDays() {
        return defaultDays;
    }

    public int resolveDays(int configuredYearlyDays) {
        if (this == YEARLY) {
            return configuredYearlyDays > 0 ? configuredYearlyDays : defaultDays;
        }
        return defaultDays;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public static MembershipTier fromString(String value) {
        if (value == null) {
            return NONE;
        }
        for (MembershipTier tier : values()) {
            if (tier.name().equalsIgnoreCase(value.trim())) {
                return tier;
            }
        }
        return NONE;
    }
}
