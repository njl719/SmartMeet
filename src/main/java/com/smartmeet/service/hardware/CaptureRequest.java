package com.smartmeet.service.hardware;

import java.nio.file.Path;
import java.time.LocalDateTime;

/**
 * Parameter object and lifecycle records for media capture sessions.
 */
public final class CaptureRequest {
    private final String meetingCode;
    private final CaptureMode captureMode;
    private final String cameraDevice;
    private final String audioDevice;
    private final boolean highDefinition;
    private final int fps;

    public CaptureRequest(String meetingCode, CaptureMode captureMode, String cameraDevice,
                          String audioDevice, boolean highDefinition, int fps) {
        this.meetingCode = meetingCode;
        this.captureMode = captureMode;
        this.cameraDevice = cameraDevice;
        this.audioDevice = audioDevice;
        this.highDefinition = highDefinition;
        this.fps = fps > 0 ? fps : 15;
    }

    public String getMeetingCode() {
        return meetingCode;
    }

    public CaptureMode getCaptureMode() {
        return captureMode;
    }

    public String getCameraDevice() {
        return cameraDevice;
    }

    public String getAudioDevice() {
        return audioDevice;
    }

    public boolean isHighDefinition() {
        return highDefinition;
    }

    public int getFps() {
        return fps;
    }

    public static final class CaptureSession {
        private final String meetingCode;
        private final CaptureMode mode;
        private final Path videoPath;
        private final Path audioPath;
        private final LocalDateTime startedAt;

        public CaptureSession(String meetingCode, CaptureMode mode, Path videoPath, Path audioPath, LocalDateTime startedAt) {
            this.meetingCode = meetingCode;
            this.mode = mode;
            this.videoPath = videoPath;
            this.audioPath = audioPath;
            this.startedAt = startedAt;
        }

        public String getMeetingCode() {
            return meetingCode;
        }

        public CaptureMode getMode() {
            return mode;
        }

        public Path getVideoPath() {
            return videoPath;
        }

        public Path getAudioPath() {
            return audioPath;
        }

        public LocalDateTime getStartedAt() {
            return startedAt;
        }
    }

    public static final class CaptureResult {
        private final Path videoPath;
        private final Path audioPath;
        private final int durationSec;
        private final boolean success;
        private final String message;

        public CaptureResult(Path videoPath, Path audioPath, int durationSec, boolean success, String message) {
            this.videoPath = videoPath;
            this.audioPath = audioPath;
            this.durationSec = durationSec;
            this.success = success;
            this.message = message;
        }

        public Path getVideoPath() {
            return videoPath;
        }

        public Path getAudioPath() {
            return audioPath;
        }

        public int getDurationSec() {
            return durationSec;
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }
    }
}
