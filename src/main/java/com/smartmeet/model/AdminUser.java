package com.smartmeet.model;

import com.smartmeet.config.AppConfig;

/**
 * Administrator account with full meeting privileges and management dashboard access.
 */
public class AdminUser extends AbstractUser {

    @Override
    public int getMaxMeetingMinutes(AppConfig config) {
        return config.getVipMeetingLimitMinutes();
    }

    @Override
    public String getDisplayBadge() {
        return "系统管理员";
    }

    @Override
    public boolean canAccessAdminPanel() {
        return true;
    }

    @Override
    public boolean canUseHighDefinitionCapture() {
        return true;
    }
}
