package com.smartmeet.model;

import com.smartmeet.config.AppConfig;

import java.time.LocalDateTime;

/**
 * Paid VIP member with extended meeting duration and HD capture privileges.
 * Falls back to normal privileges automatically if membership has expired.
 */
public class VipUser extends AbstractUser {

    @Override
    public int getMaxMeetingMinutes(AppConfig config) {
        if (isMembershipActive(LocalDateTime.now())) {
            return config.getVipMeetingLimitMinutes();
        }
        return config.getNormalMeetingLimitMinutes();
    }

    @Override
    public String getDisplayBadge() {
        if (isMembershipActive(LocalDateTime.now())) {
            MembershipTier tier = getMembershipTier();
            return tier != null && tier != MembershipTier.NONE ? tier.getDisplayName() : "VIP会员";
        }
        return "VIP会员(已过期)";
    }

    @Override
    public boolean canAccessAdminPanel() {
        return false;
    }

    @Override
    public boolean canUseHighDefinitionCapture() {
        return isMembershipActive(LocalDateTime.now());
    }
}
