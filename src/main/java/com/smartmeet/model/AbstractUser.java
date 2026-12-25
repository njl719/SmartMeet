package com.smartmeet.model;

import com.smartmeet.config.AppConfig;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Abstract base entity representing a SmartMeet system user.
 * Subclasses override polymorphic capability methods according to role and membership status.
 */
public abstract class AbstractUser {
    private Long id;
    private String username;
    private String passwordHash;
    private String memberName;
    private String contact;
    private UserType userType;
    private MembershipTier membershipTier;
    private LocalDateTime memberStartTime;
    private LocalDateTime memberEndTime;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public abstract int getMaxMeetingMinutes(AppConfig config);

    public abstract String getDisplayBadge();

    public abstract boolean canAccessAdminPanel();

    public abstract boolean canUseHighDefinitionCapture();

    public boolean isMembershipActive(LocalDateTime now) {
        if (memberEndTime == null) {
            return false;
        }
        return memberEndTime.isAfter(now);
    }

    public long getRemainingMembershipSeconds(LocalDateTime now) {
        if (memberEndTime == null || !memberEndTime.isAfter(now)) {
            return 0L;
        }
        return Duration.between(now, memberEndTime).getSeconds();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getMemberName() {
        return memberName;
    }

    public void setMemberName(String memberName) {
        this.memberName = memberName;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public UserType getUserType() {
        return userType;
    }

    public void setUserType(UserType userType) {
        this.userType = userType;
    }

    public MembershipTier getMembershipTier() {
        return membershipTier;
    }

    public void setMembershipTier(MembershipTier membershipTier) {
        this.membershipTier = membershipTier;
    }

    public LocalDateTime getMemberStartTime() {
        return memberStartTime;
    }

    public void setMemberStartTime(LocalDateTime memberStartTime) {
        this.memberStartTime = memberStartTime;
    }

    public LocalDateTime getMemberEndTime() {
        return memberEndTime;
    }

    public void setMemberEndTime(LocalDateTime memberEndTime) {
        this.memberEndTime = memberEndTime;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
