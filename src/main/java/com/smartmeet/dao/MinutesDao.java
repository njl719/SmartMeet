package com.smartmeet.dao;

import com.smartmeet.model.MeetingMinutes;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * JDBC repository for transcribed meeting minutes and keyword search.
 */
public class MinutesDao extends BaseDao<MeetingMinutes> {

    private static final String JOINED_SELECT =
            "SELECT mm.id, mm.meeting_id, mm.content, mm.engine_type, mm.keywords, mm.created_at, mm.updated_at, " +
            "m.meeting_code, m.title AS meeting_title, m.video_path, m.audio_path, m.started_at AS meeting_started_at " +
            "FROM meeting_minutes mm JOIN meetings m ON mm.meeting_id = m.id ";

    private static MeetingMinutes mapRow(ResultSet rs) throws SQLException {
        MeetingMinutes minutes = new MeetingMinutes();
        minutes.setId(rs.getLong("id"));
        minutes.setMeetingId(rs.getLong("meeting_id"));
        minutes.setContent(rs.getString("content"));
        minutes.setEngineType(rs.getString("engine_type"));
        minutes.setKeywords(rs.getString("keywords"));
        minutes.setCreatedAt(toLocalDateTime(rs.getTimestamp("created_at")));
        minutes.setUpdatedAt(toLocalDateTime(rs.getTimestamp("updated_at")));
        minutes.setMeetingCode(rs.getString("meeting_code"));
        minutes.setMeetingTitle(rs.getString("meeting_title"));
        minutes.setVideoPath(rs.getString("video_path"));
        minutes.setAudioPath(rs.getString("audio_path"));
        minutes.setMeetingStartedAt(toLocalDateTime(rs.getTimestamp("meeting_started_at")));
        return minutes;
    }

    public long upsert(MeetingMinutes minutes) {
        Optional<MeetingMinutes> existing = findByMeetingId(minutes.getMeetingId());
        LocalDateTime now = LocalDateTime.now();
        if (existing.isPresent()) {
            String updateSql = "UPDATE meeting_minutes SET content = ?, engine_type = ?, keywords = ?, updated_at = ? " +
                               "WHERE meeting_id = ?";
            executeUpdate(updateSql, minutes.getContent(), minutes.getEngineType(), minutes.getKeywords(),
                    now, minutes.getMeetingId());
            minutes.setId(existing.get().getId());
            minutes.setUpdatedAt(now);
            return minutes.getId();
        }
        String insertSql = "INSERT INTO meeting_minutes (meeting_id, content, engine_type, keywords, created_at, updated_at) " +
                           "VALUES (?, ?, ?, ?, ?, ?)";
        long id = executeInsertAndReturnKey(
                insertSql,
                minutes.getMeetingId(),
                minutes.getContent(),
                minutes.getEngineType(),
                minutes.getKeywords(),
                now,
                now
        );
        minutes.setId(id);
        minutes.setCreatedAt(now);
        minutes.setUpdatedAt(now);
        return id;
    }

    public Optional<MeetingMinutes> findByMeetingId(long meetingId) {
        return queryOne(JOINED_SELECT + "WHERE mm.meeting_id = ?", MinutesDao::mapRow, meetingId);
    }

    public List<MeetingMinutes> searchByKeyword(Long hostUserIdOrNull, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return findAll(hostUserIdOrNull);
        }
        StringBuilder sql = new StringBuilder(JOINED_SELECT).append("WHERE ");
        List<Object> params = new ArrayList<>();
        if (hostUserIdOrNull != null) {
            sql.append("m.host_user_id = ? AND ");
            params.add(hostUserIdOrNull);
        }
        // Require every literal term, allowing the terms to occur in different fields.
        String[] terms = keyword.trim().split("\\s+");
        for (int i = 0; i < terms.length; i++) {
            if (i > 0) {
                sql.append(" AND ");
            }
            sql.append("(mm.content LIKE ? ESCAPE '!' OR mm.keywords LIKE ? ESCAPE '!' OR m.title LIKE ? ESCAPE '!')");
            String pattern = "%" + terms[i].replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }
        sql.append(" ORDER BY mm.updated_at DESC, mm.id DESC");
        return queryList(sql.toString(), MinutesDao::mapRow, params.toArray());
    }

    public List<MeetingMinutes> findAll(Long hostUserIdOrNull) {
        if (hostUserIdOrNull != null) {
            return queryList(JOINED_SELECT + "WHERE m.host_user_id = ? ORDER BY mm.updated_at DESC, mm.id DESC",
                    MinutesDao::mapRow, hostUserIdOrNull);
        }
        return queryList(JOINED_SELECT + "ORDER BY mm.updated_at DESC, mm.id DESC", MinutesDao::mapRow);
    }

    public long countMinutes() {
        Long count = queryScalar("SELECT COUNT(*) FROM meeting_minutes", Long.class);
        return count == null ? 0L : count;
    }

    /**
     * Returns the set of meeting IDs that already have persisted minutes (scoped to host if non-null).
     */
    public Set<Long> findMeetingIdsWithMinutes(Long hostUserIdOrNull) {
        String sql = hostUserIdOrNull != null
                ? "SELECT mm.meeting_id FROM meeting_minutes mm JOIN meetings m ON mm.meeting_id = m.id WHERE m.host_user_id = ?"
                : "SELECT meeting_id FROM meeting_minutes";
        Set<Long> ids = new HashSet<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (hostUserIdOrNull != null) {
                bindParameters(ps, hostUserIdOrNull);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }
            return ids;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to query meeting IDs with minutes", e);
        }
    }
}
