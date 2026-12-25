package com.smartmeet.dao;

import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.model.UserFactory;
import com.smartmeet.model.UserType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * JDBC repository for user registration, authentication, and membership status updates.
 */
public class UserDao extends BaseDao<AbstractUser> {

    private static final String BASE_SELECT =
            "SELECT id, username, password_hash, member_name, contact, user_type, membership_tier, " +
            "member_start_time, member_end_time, created_at, updated_at FROM users ";

    private static final RowMapper<AbstractUser> MAPPER = UserDao::mapRow;

    private static AbstractUser mapRow(ResultSet rs) throws SQLException {
        UserType userType = UserType.fromString(rs.getString("user_type"));
        LocalDateTime endTime = toLocalDateTime(rs.getTimestamp("member_end_time"));
        AbstractUser user = UserFactory.create(userType, endTime);
        user.setId(rs.getLong("id"));
        user.setUsername(rs.getString("username"));
        user.setPasswordHash(rs.getString("password_hash"));
        user.setMemberName(rs.getString("member_name"));
        user.setContact(rs.getString("contact"));
        user.setUserType(userType);
        user.setMembershipTier(MembershipTier.fromString(rs.getString("membership_tier")));
        user.setMemberStartTime(toLocalDateTime(rs.getTimestamp("member_start_time")));
        user.setMemberEndTime(endTime);
        user.setCreatedAt(toLocalDateTime(rs.getTimestamp("created_at")));
        user.setUpdatedAt(toLocalDateTime(rs.getTimestamp("updated_at")));
        return user;
    }

    public long insert(AbstractUser user) {
        String sql = "INSERT INTO users (username, password_hash, member_name, contact, user_type, membership_tier, " +
                     "member_start_time, member_end_time, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        LocalDateTime createdAt = user.getCreatedAt() != null ? user.getCreatedAt() : LocalDateTime.now();
        long id = executeInsertAndReturnKey(
                sql,
                user.getUsername(),
                user.getPasswordHash(),
                user.getMemberName(),
                user.getContact(),
                user.getUserType().name(),
                user.getMembershipTier() != null ? user.getMembershipTier().name() : MembershipTier.NONE.name(),
                user.getMemberStartTime(),
                user.getMemberEndTime(),
                createdAt
        );
        user.setId(id);
        user.setCreatedAt(createdAt);
        return id;
    }

    public Optional<AbstractUser> findByUsername(String username) {
        return queryOne(BASE_SELECT + "WHERE username = ?", MAPPER, username);
    }

    public Optional<AbstractUser> findById(long id) {
        return queryOne(BASE_SELECT + "WHERE id = ?", MAPPER, id);
    }

    public List<AbstractUser> findAll() {
        return queryList(BASE_SELECT + "ORDER BY id DESC", MAPPER);
    }

    public int updateMembership(long userId, UserType userType, MembershipTier tier,
                                LocalDateTime startTime, LocalDateTime endTime) {
        String sql = "UPDATE users SET user_type = ?, membership_tier = ?, member_start_time = ?, " +
                     "member_end_time = ?, updated_at = ? WHERE id = ?";
        return executeUpdate(sql, userType.name(), tier.name(), startTime, endTime, LocalDateTime.now(), userId);
    }

    public long countUsers() {
        Long count = queryScalar("SELECT COUNT(*) FROM users", Long.class);
        return count == null ? 0L : count;
    }

    public long countActiveVip(LocalDateTime now) {
        Long count = queryScalar(
                "SELECT COUNT(*) FROM users WHERE user_type = 'VIP' AND member_end_time > ?",
                Long.class,
                now
        );
        return count == null ? 0L : count;
    }
}
