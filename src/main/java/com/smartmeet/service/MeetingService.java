package com.smartmeet.service;

import com.smartmeet.config.AppConfig;
import com.smartmeet.dao.MeetingDao;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MeetingRecord;
import com.smartmeet.model.MeetingStatus;
import com.smartmeet.service.hardware.CaptureMode;
import com.smartmeet.service.hardware.CaptureRequest;
import com.smartmeet.service.hardware.DeviceInventory;
import com.smartmeet.service.hardware.FfmpegCaptureService;
import com.smartmeet.service.hardware.FfmpegDeviceProbe;
import com.smartmeet.service.hardware.HardwareProbe;
import com.smartmeet.service.hardware.MediaCaptureService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Coordinates meeting lifecycle, hardware capture orchestration, and database persistence.
 */
public class MeetingService {
    private static final Logger log = LoggerFactory.getLogger(MeetingService.class);
    private static final DateTimeFormatter CODE_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final MeetingDao meetingDao;
    private final HardwareProbe hardwareProbe;
    private final MediaCaptureService captureService;
    private final AppConfig config;

    public MeetingService(MeetingDao meetingDao, HardwareProbe hardwareProbe,
                          MediaCaptureService captureService, AppConfig config) {
        this.meetingDao = meetingDao;
        this.hardwareProbe = hardwareProbe;
        this.captureService = captureService;
        this.config = config;
    }

    public MeetingService() {
        this(new MeetingDao(), new FfmpegDeviceProbe(), new FfmpegCaptureService(), AppConfig.getInstance());
    }

    public DeviceInventory probeHardware() {
        return hardwareProbe.probe();
    }

    public ActiveMeeting startMeeting(AbstractUser host, String title, boolean wantCamera,
                                      boolean wantMic, String preferredCam, String preferredMic) throws IOException {
        if (host == null || host.getId() == null) {
            throw new IllegalStateException("请先登录系统");
        }
        String cleanTitle = (title == null || title.isBlank()) ? "未命名视频会议" : title.trim();
        DeviceInventory inventory = hardwareProbe.probe();
        CaptureMode resolvedMode = inventory.resolveMode(wantCamera, wantMic);

        String cam = (preferredCam != null && !preferredCam.isBlank())
                ? preferredCam
                : (inventory.hasVideoDevice() ? inventory.getVideoDevices().get(0) : null);
        String mic = (preferredMic != null && !preferredMic.isBlank())
                ? preferredMic
                : (inventory.hasAudioDevice() ? inventory.getAudioDevices().get(0) : null);

        String meetingCode = "MT" + LocalDateTime.now().format(CODE_FMT) + ThreadLocalRandom.current().nextInt(100, 1000);

        CaptureRequest req = new CaptureRequest(
                meetingCode,
                resolvedMode,
                cam,
                mic,
                host.canUseHighDefinitionCapture(),
                config.getCaptureFps()
        );
        CaptureRequest.CaptureSession session = captureService.startCapture(req);

        MeetingRecord record = new MeetingRecord();
        record.setMeetingCode(meetingCode);
        record.setHostUserId(host.getId());
        record.setTitle(cleanTitle);
        record.setVideoPath(session.getVideoPath() != null ? session.getVideoPath().toString() : null);
        record.setAudioPath(session.getAudioPath() != null ? session.getAudioPath().toString() : null);
        record.setCaptureMode(resolvedMode.name());
        record.setDurationSec(0);
        record.setStatus(MeetingStatus.RECORDING);
        record.setStartedAt(session.getStartedAt());
        try {
            meetingDao.insert(record);
        } catch (RuntimeException failure) {
            // A failed insert leaves no meeting ID with which the UI can stop capture.
            try {
                captureService.stopCapture();
            } catch (IOException | RuntimeException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }

        log.info("Started meeting {} (mode={}, maxMinutes={})",
                meetingCode, resolvedMode, host.getMaxMeetingMinutes(config));
        return new ActiveMeeting(record, session, resolvedMode, host.getMaxMeetingMinutes(config));
    }

    public MeetingFinishResult stopMeeting(long meetingId) throws IOException {
        CaptureRequest.CaptureResult captureResult = captureService.stopCapture();
        MeetingStatus status = captureResult.isSuccess() ? MeetingStatus.FINISHED : MeetingStatus.FAILED;
        LocalDateTime endedAt = LocalDateTime.now();

        String videoStr = captureResult.getVideoPath() != null ? captureResult.getVideoPath().toString() : null;
        String audioStr = captureResult.getAudioPath() != null ? captureResult.getAudioPath().toString() : null;

        meetingDao.markCompleted(meetingId, videoStr, audioStr, captureResult.getDurationSec(), status, endedAt);
        MeetingRecord updated = meetingDao.findById(meetingId)
                .orElseThrow(() -> new IllegalStateException("找不到会议记录: id=" + meetingId));

        log.info("Stopped meeting {} (status={}, duration={}s)",
                updated.getMeetingCode(), status, captureResult.getDurationSec());
        return new MeetingFinishResult(updated, captureResult.getMessage());
    }

    public boolean isRecording() {
        return captureService.isRecording();
    }

    public List<MeetingRecord> listMeetings(AbstractUser currentUser) {
        if (currentUser != null && currentUser.canAccessAdminPanel()) {
            return meetingDao.findAll();
        }
        return meetingDao.findByHostUserId(currentUser.getId());
    }

    public static final class ActiveMeeting {
        private final MeetingRecord record;
        private final CaptureRequest.CaptureSession session;
        private final CaptureMode captureMode;
        private final int allowedMinutes;

        public ActiveMeeting(MeetingRecord record, CaptureRequest.CaptureSession session,
                             CaptureMode captureMode, int allowedMinutes) {
            this.record = record;
            this.session = session;
            this.captureMode = captureMode;
            this.allowedMinutes = allowedMinutes;
        }

        public MeetingRecord getRecord() {
            return record;
        }

        public CaptureRequest.CaptureSession getSession() {
            return session;
        }

        public CaptureMode getCaptureMode() {
            return captureMode;
        }

        public int getAllowedMinutes() {
            return allowedMinutes;
        }
    }

    public static final class MeetingFinishResult {
        private final MeetingRecord record;
        private final String message;

        public MeetingFinishResult(MeetingRecord record, String message) {
            this.record = record;
            this.message = message;
        }

        public MeetingRecord getRecord() {
            return record;
        }

        public String getMessage() {
            return message;
        }
    }
}
