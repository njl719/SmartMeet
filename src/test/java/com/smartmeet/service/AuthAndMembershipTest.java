package com.smartmeet.service;

import com.smartmeet.TestDatabaseSupport;
import com.smartmeet.config.AppConfig;
import com.smartmeet.config.DataSourceManager;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.AdminUser;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.model.NormalUser;
import com.smartmeet.model.SystemStats;
import com.smartmeet.model.UserType;
import com.smartmeet.model.VipUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class AuthAndMembershipTest {

    private AuthService authService;
    private MembershipService membershipService;
    private AppConfig config;

    @BeforeEach
    void setUp() throws SQLException {
        TestDatabaseSupport.initFreshH2Database();
        SessionContext.getInstance().clear();
        config = AppConfig.getInstance();
        config.setYearlyDays(120);
        authService = new AuthService();
        membershipService = new MembershipService();
    }

    @AfterEach
    void tearDown() {
        SessionContext.getInstance().clear();
        DataSourceManager.getInstance().close();
    }

    @Test
    void passwordHasherShouldUseRandomSaltAndVerifyCorrectly() {
        String h1 = PasswordHasher.hash("secret123");
        String h2 = PasswordHasher.hash("secret123");
        assertNotEquals(h1, h2);
        assertTrue(PasswordHasher.verify("secret123", h1));
        assertTrue(PasswordHasher.verify("secret123", h2));
        assertFalse(PasswordHasher.verify("wrongPass", h1));
    }

    @Test
    void registerLoginAndPolymorphicCapabilities() {
        AbstractUser normal = authService.register("alice", "123456", "爱丽丝", "13900001111", UserType.NORMAL, MembershipTier.NONE);
        assertInstanceOf(NormalUser.class, normal);
        assertEquals(15, normal.getMaxMeetingMinutes(config));
        assertFalse(normal.canUseHighDefinitionCapture());
        assertFalse(normal.canAccessAdminPanel());

        assertThrows(IllegalArgumentException.class, () ->
                authService.register("alice", "123456", "重复", "13900001111", UserType.NORMAL, MembershipTier.NONE));

        AbstractUser logged = authService.login("alice", "123456");
        assertEquals("alice", logged.getUsername());
        assertTrue(SessionContext.getInstance().isLoggedIn());

        assertThrows(IllegalArgumentException.class, () -> authService.login("alice", "badpwd"));

        authService.logout();
        assertFalse(SessionContext.getInstance().isLoggedIn());
    }

    @Test
    void membershipTimeCalculationExtendsActiveAndResetsExpired() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 13, 10, 0, 0);
        LocalDateTime activeEnd = now.plusDays(10);
        LocalDateTime expiredEnd = now.minusDays(5);

        assertEquals(now.plusDays(40), membershipService.calculateNewEndTime(activeEnd, 30, now));
        assertEquals(now.plusDays(30), membershipService.calculateNewEndTime(expiredEnd, 30, now));
        assertEquals(now.plusDays(90), membershipService.calculateNewEndTime(null, 90, now));
    }

    @Test
    void rechargeSupportsCoursework120DaysAnd365DaysToggleAndPersistsOrders() {
        AbstractUser user = authService.register("bob", "123456", "鲍勃", "bob@test.com", UserType.NORMAL, MembershipTier.NONE);

        // Monthly recharge (+30 days) promotes NormalUser -> VipUser
        MembershipService.RechargeResult r1 = membershipService.recharge(user.getId(), MembershipTier.MONTHLY, 120);
        assertInstanceOf(VipUser.class, r1.getUpdatedUser());
        assertEquals(30, r1.getOrder().getDaysAdded());
        assertEquals(120, r1.getUpdatedUser().getMaxMeetingMinutes(config));
        assertTrue(r1.getUpdatedUser().canUseHighDefinitionCapture());

        // Yearly recharge with coursework 120-day rule extends continuously
        MembershipService.RechargeResult r2 = membershipService.recharge(user.getId(), MembershipTier.YEARLY, 120);
        assertEquals(120, r2.getOrder().getDaysAdded());

        // Yearly recharge with 365-day rule
        MembershipService.RechargeResult r3 = membershipService.recharge(user.getId(), MembershipTier.YEARLY, 365);
        assertEquals(365, r3.getOrder().getDaysAdded());
        assertEquals(3, membershipService.getUserOrders(user.getId()).size());

        // Admin seeding and stats check
        AbstractUser admin = authService.register("rootadmin", "123456", "超管", "admin@test.com", UserType.ADMIN, MembershipTier.YEARLY);
        assertInstanceOf(AdminUser.class, admin);
        assertTrue(admin.canAccessAdminPanel());

        SystemStats stats = membershipService.getSystemStats();
        assertEquals(2, stats.getTotalUsers());
        assertEquals(1, stats.getActiveVipUsers());
        assertEquals(new BigDecimal("427.00"), stats.getTotalRevenue());
    }

    @Test
    void countdownFormattingWorksForBoundaryValues() {
        assertEquals("未开通 / 已过期", MembershipService.formatMembershipCountdown(0));
        assertEquals("2天 01:01:05", MembershipService.formatMembershipCountdown(2 * 86400 + 3665));
        assertEquals("00:15:00", MembershipService.formatMeetingCountdown(900));
        assertEquals("00:00:00", MembershipService.formatMeetingCountdown(-10));
    }
}
