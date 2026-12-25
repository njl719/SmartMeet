package com.smartmeet.model;

import java.time.LocalDateTime;

/**
 * Factory pattern instantiating the concrete AbstractUser subtype from persisted user type.
 */
public final class UserFactory {

    private UserFactory() {
    }

    public static AbstractUser create(UserType type, LocalDateTime memberEndTime) {
        if (type == UserType.ADMIN) {
            return new AdminUser();
        }
        if (type == UserType.VIP || (memberEndTime != null && memberEndTime.isAfter(LocalDateTime.now()))) {
            return new VipUser();
        }
        return new NormalUser();
    }
}
