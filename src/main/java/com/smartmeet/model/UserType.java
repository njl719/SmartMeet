package com.smartmeet.model;

/**
 * User account types stored in the database.
 */
public enum UserType {
    NORMAL("普通用户"),
    VIP("会员用户"),
    ADMIN("系统管理员");

    private final String label;

    UserType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static UserType fromString(String value) {
        if (value == null) {
            return NORMAL;
        }
        for (UserType type : values()) {
            if (type.name().equalsIgnoreCase(value.trim())) {
                return type;
            }
        }
        return NORMAL;
    }
}
