package com.smartmeet.service;

import com.smartmeet.config.AppConfig;
import com.smartmeet.dao.MeetingDao;
import com.smartmeet.dao.MinutesDao;
import com.smartmeet.dao.OrderDao;
import com.smartmeet.dao.UserDao;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MembershipOrder;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.model.SystemStats;
import com.smartmeet.model.UserType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Manages membership time calculation, simulated recharge persistence, and admin governance.
 */
public class MembershipService {
    private static final Logger log = LoggerFactory.getLogger(MembershipService.class);
    private static final DateTimeFormatter ORDER_TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final UserDao userDao;
    private final OrderDao orderDao;
    private final MeetingDao meetingDao;
    private final MinutesDao minutesDao;
    private final AppConfig config;

    public MembershipService(UserDao userDao, OrderDao orderDao, MeetingDao meetingDao,
                             MinutesDao minutesDao, AppConfig config) {
        this.userDao = userDao;
        this.orderDao = orderDao;
        this.meetingDao = meetingDao;
        this.minutesDao = minutesDao;
        this.config = config;
    }

    public MembershipService() {
        this(new UserDao(), new OrderDao(), new MeetingDao(), new MinutesDao(), AppConfig.getInstance());
    }

    /**
     * Pure calculation of updated membership expiration time:
     * extends existing active expiration or starts fresh from now if expired/unset.
     */
    public LocalDateTime calculateNewEndTime(LocalDateTime currentEndTime, int daysToAdd, LocalDateTime now) {
        if (daysToAdd <= 0) {
            throw new IllegalArgumentException("充值天数必须大于 0");
        }
        LocalDateTime base = (currentEndTime != null && currentEndTime.isAfter(now)) ? currentEndTime : now;
        return base.plusDays(daysToAdd);
    }

    public RechargeResult recharge(long userId, MembershipTier plan, Integer yearlyDaysOverride) {
        if (plan == null || plan == MembershipTier.NONE) {
            throw new IllegalArgumentException("请选择有效的会员套餐");
        }
        AbstractUser user = userDao.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在: id=" + userId));

        int yearlyDays = yearlyDaysOverride != null && yearlyDaysOverride > 0
                ? yearlyDaysOverride
                : config.getYearlyDays();
        int daysToAdd = plan.resolveDays(yearlyDays);
        LocalDateTime now = LocalDateTime.now();

        boolean currentlyActive = user.isMembershipActive(now);
        LocalDateTime newStart = (currentlyActive && user.getMemberStartTime() != null)
                ? user.getMemberStartTime()
                : now;
        LocalDateTime newEnd = calculateNewEndTime(user.getMemberEndTime(), daysToAdd, now);
        UserType targetType = user.getUserType() == UserType.ADMIN ? UserType.ADMIN : UserType.VIP;

        userDao.updateMembership(userId, targetType, plan, newStart, newEnd);

        MembershipOrder order = new MembershipOrder();
        order.setOrderNo(generateOrderNo(now));
        order.setUserId(userId);
        order.setUsername(user.getUsername());
        order.setPlanCode(plan);
        order.setDaysAdded(daysToAdd);
        order.setAmount(plan.getPrice());
        order.setPayChannel("SIMULATED");
        order.setCreatedAt(now);
        orderDao.insert(order);

        AbstractUser refreshed = userDao.findById(userId).orElse(user);
        log.info("User '{}' recharged {} (+{} days), new expiration: {}",
                refreshed.getUsername(), plan.name(), daysToAdd, newEnd);
        return new RechargeResult(refreshed, order);
    }

    public AbstractUser adjustMembershipByAdmin(long targetUserId, UserType targetType,
                                                MembershipTier targetTier, int addDays) {
        AbstractUser user = userDao.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("目标用户不存在: id=" + targetUserId));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = user.getMemberStartTime();
        LocalDateTime end = user.getMemberEndTime();

        if (targetType == UserType.NORMAL && addDays <= 0) {
            targetTier = MembershipTier.NONE;
            end = now.minusSeconds(1);
        } else if (addDays > 0) {
            if (!user.isMembershipActive(now) || start == null) {
                start = now;
            }
            end = calculateNewEndTime(end, addDays, now);
            if (targetTier == null || targetTier == MembershipTier.NONE) {
                targetTier = MembershipTier.MONTHLY;
            }
            if (targetType == UserType.NORMAL) {
                targetType = UserType.VIP;
            }
        }

        userDao.updateMembership(targetUserId, targetType, targetTier, start, end);
        return userDao.findById(targetUserId).orElse(user);
    }

    public List<MembershipOrder> getUserOrders(long userId) {
        return orderDao.findByUserId(userId);
    }

    public List<MembershipOrder> getAllOrders() {
        return orderDao.findAll();
    }

    public List<AbstractUser> getAllUsers() {
        return userDao.findAll();
    }

    public SystemStats getSystemStats() {
        LocalDateTime now = LocalDateTime.now();
        return new SystemStats(
                userDao.countUsers(),
                userDao.countActiveVip(now),
                meetingDao.countMeetings(),
                minutesDao.countMinutes(),
                orderDao.sumRevenue()
        );
    }

    public static String formatMembershipCountdown(long remainingSeconds) {
        if (remainingSeconds <= 0) {
            return "未开通 / 已过期";
        }
        long days = remainingSeconds / 86400;
        long hours = (remainingSeconds % 86400) / 3600;
        long minutes = (remainingSeconds % 3600) / 60;
        long seconds = remainingSeconds % 60;
        return String.format("%d天 %02d:%02d:%02d", days, hours, minutes, seconds);
    }

    public static String formatMeetingCountdown(long remainingSeconds) {
        long clamped = Math.max(0L, remainingSeconds);
        long hours = clamped / 3600;
        long minutes = (clamped % 3600) / 60;
        long seconds = clamped % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }

    private static String generateOrderNo(LocalDateTime now) {
        int rand = ThreadLocalRandom.current().nextInt(1000, 10000);
        return "SM" + now.format(ORDER_TS_FMT) + rand;
    }

    public static final class RechargeResult {
        private final AbstractUser updatedUser;
        private final MembershipOrder order;

        public RechargeResult(AbstractUser updatedUser, MembershipOrder order) {
            this.updatedUser = updatedUser;
            this.order = order;
        }

        public AbstractUser getUpdatedUser() {
            return updatedUser;
        }

        public MembershipOrder getOrder() {
            return order;
        }
    }
}
