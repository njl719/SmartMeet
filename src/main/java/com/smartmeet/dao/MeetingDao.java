package com.smartmeet.dao;

import com.smartmeet.model.MeetingRecord;
import com.smartmeet.model.MeetingStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * JDBC repository for meeting session records and recorded media file paths.
 */
public class MeetingDao extends BaseDao<MeetingRecord> {

    private static final String BASE_SELECT =
            "SELECT id, meeting_code, host_user_id, title, video_path, audio_path, capture_mode, " +
            "duration_sec, status, started_at, ended_at FROM meetings ";

    private static MeetingRecord mapRow(ResultSet rs) throws SQLException {
        MeetingRecord record = new MeetingRecord();
        record.setId(rs.getLong("id"));
        record.setMeetingCode(rs.getString("meeting_code"));
        record.setHostUserId(rs.getLong("host_user_id"));
        record.setTitle(rs.getString("title"));
        record.setVideoPath(rs.getString("video_path"));
        record.setAudioPath(rs.getString("audio_path"));
        record.setCaptureMode(rs.getString("capture_mode"));
        record.setDurationSec(rs.getInt("duration_sec"));
        record.setStatus(MeetingStatus.fromString(rs.getString("status")));
        record.setStartedAt(toLocalDateTime(rs.getTimestamp("started_at")));
        record.setEndedAt(toLocalDateTime(rs.getTimestamp("ended_at")));
        return record;
    }

    public long insert(MeetingRecord record) {
        String sql = "INSERT INTO meetings (meeting_code, host_user_id, title, video_path, audio_path, " +
                     "capture_mode, duration_sec, status, started_at, ended_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        LocalDateTime startedAt = record.getStartedAt() != null ? record.getStartedAt() : LocalDateTime.now();
        long id = executeInsertAndReturnKey(
                sql,
                record.getMeetingCode(),
                record.getHostUserId(),
                record.getTitle(),
                record.getVideoPath(),
                record.getAudioPath(),
                record.getCaptureMode(),
                record.getDurationSec(),
                record.getStatus().name(),
                startedAt,
                record.getEndedAt()
        );
        record.setId(id);
        record.setStartedAt(startedAt);
        return id;
    }

    public int markCompleted(long meetingId, String videoPath, String audioPath, int durationSec,
                             MeetingStatus status, LocalDateTime endedAt) {
        String sql = "UPDATE meetings SET video_path = ?, audio_path = ?, duration_sec = ?, status = ?, ended_at = ? " +
                     "WHERE id = ?";
        return executeUpdate(sql, videoPath, audioPath, durationSec, status.name(), endedAt, meetingId);
    }

    public Optional<MeetingRecord> findById(long id) {
        return queryOne(BASE_SELECT + "WHERE id = ?", MeetingDao::mapRow, id);
    }

    public List<MeetingRecord> findByHostUserId(long hostUserId) {
        return queryList(BASE_SELECT + "WHERE host_user_id = ? ORDER BY started_at DESC, id DESC",
                MeetingDao::mapRow, hostUserId);
    }

    public List<MeetingRecord> findAll() {
        return queryList(BASE_SELECT + "ORDER BY started_at DESC, id DESC", MeetingDao::mapRow);
    }

    public long countMeetings() {
        Long count = queryScalar("SELECT COUNT(*) FROM meetings", Long.class);
        return count == null ? 0L : count;
    }
}
