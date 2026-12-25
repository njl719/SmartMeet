package com.smartmeet.service;

import com.smartmeet.config.AppConfig;
import com.smartmeet.dao.UserDao;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.model.UserFactory;
import com.smartmeet.model.UserType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Handles user registration, authentication, logout, and initial demo seeding.
 */
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserDao userDao;
    private final AppConfig config;
    private final SessionContext sessionContext;

    public AuthService(UserDao userDao, AppConfig config, SessionContext sessionContext) {
        this.userDao = userDao;
        this.config = config;
        this.sessionContext = sessionContext;
    }

    public AuthService() {
        this(new UserDao(), AppConfig.getInstance(), SessionContext.getInstance());
    }

    public AbstractUser register(String username, String rawPassword, String memberName,
                                 String contact, UserType userType, MembershipTier initialTier) {
        String cleanUser = requireNotBlank(username, "登录账号不能为空");
        if (cleanUser.length() < 3) {
            throw new IllegalArgumentException("登录账号长度至少 3 个字符");
        }
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new IllegalArgumentException("登录密码长度至少 6 位");
        }
        String cleanName = requireNotBlank(memberName, "会员名称不能为空");
        String cleanContact = requireNotBlank(contact, "联系方式不能为空");

        if (userDao.findByUsername(cleanUser).isPresent()) {
            throw new IllegalArgumentException("账号已存在：" + cleanUser);
        }

        UserType resolvedType = userType == null ? UserType.NORMAL : userType;
        MembershipTier resolvedTier = initialTier == null ? MembershipTier.NONE : initialTier;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startTime = null;
        LocalDateTime endTime = null;

        if (resolvedTier != MembershipTier.NONE) {
            int days = resolvedTier.resolveDays(config.getYearlyDays());
            startTime = now;
            endTime = now.plusDays(days);
            if (resolvedType == UserType.NORMAL) {
                resolvedType = UserType.VIP;
            }
        } else if (resolvedType == UserType.VIP) {
            resolvedTier = MembershipTier.MONTHLY;
            startTime = now;
            endTime = now.plusDays(MembershipTier.MONTHLY.getDefaultDays());
        }

        AbstractUser user = UserFactory.create(resolvedType, endTime);
        user.setUsername(cleanUser);
        user.setPasswordHash(PasswordHasher.hash(rawPassword));
        user.setMemberName(cleanName);
        user.setContact(cleanContact);
        user.setUserType(resolvedType);
        user.setMembershipTier(resolvedTier);
        user.setMemberStartTime(startTime);
        user.setMemberEndTime(endTime);
        user.setCreatedAt(now);

        userDao.insert(user);
        log.info("Registered new user '{}' (type={}, tier={})", cleanUser, resolvedType, resolvedTier);
        return user;
    }

    public AbstractUser login(String username, String rawPassword) {
        String cleanUser = requireNotBlank(username, "请输入账号");
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new IllegalArgumentException("请输入密码");
        }
        Optional<AbstractUser> opt = userDao.findByUsername(cleanUser);
        if (opt.isEmpty() || !PasswordHasher.verify(rawPassword, opt.get().getPasswordHash())) {
            throw new IllegalArgumentException("账号或密码不正确");
        }
        AbstractUser user = opt.get();
        sessionContext.setCurrentUser(user);
        log.info("User '{}' logged in as {}", user.getUsername(), user.getDisplayBadge());
        return user;
    }

    public void logout() {
        AbstractUser current = sessionContext.getCurrentUser();
        if (current != null) {
            log.info("User '{}' logged out", current.getUsername());
        }
        sessionContext.clear();
    }

    public AbstractUser refreshCurrentUser() {
        AbstractUser current = sessionContext.getCurrentUser();
        if (current == null || current.getId() == null) {
            return null;
        }
        AbstractUser fresh = userDao.findById(current.getId()).orElse(current);
        sessionContext.setCurrentUser(fresh);
        return fresh;
    }

    public void seedDefaultAccountsIfEmpty() {
        if (userDao.countUsers() > 0) {
            return;
        }
        register("admin", "123456", "系统管理员", "admin@smartmeet.local", UserType.ADMIN, MembershipTier.YEARLY);
        register("demo", "123456", "演示普通用户", "13800138000", UserType.NORMAL, MembershipTier.NONE);
        log.info("Seeded default demo accounts: admin/123456 and demo/123456");
    }

    private static String requireNotBlank(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
