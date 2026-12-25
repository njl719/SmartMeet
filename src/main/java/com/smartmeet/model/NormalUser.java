package com.smartmeet.model;

import com.smartmeet.config.AppConfig;

/**
 * Standard non-VIP user with limited single-meeting duration.
 */
public class NormalUser extends AbstractUser {

    @Override
    public int getMaxMeetingMinutes(AppConfig config) {
        return config.getNormalMeetingLimitMinutes();
    }

    @Override
    public String getDisplayBadge() {
        return "普通用户";
    }

    @Override
    public boolean canAccessAdminPanel() {
        return false;
    }

    @Override
    public boolean canUseHighDefinitionCapture() {
        return false;
    }
}
