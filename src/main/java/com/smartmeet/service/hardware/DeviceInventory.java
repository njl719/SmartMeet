package com.smartmeet.service.hardware;

import java.util.Collections;
import java.util.List;

/**
 * Immutable snapshot of detected FFmpeg runtime and local DirectShow capture hardware.
 */
public final class DeviceInventory {
    private final boolean ffmpegAvailable;
    private final String ffmpegVersion;
    private final List<String> videoDevices;
    private final List<String> audioDevices;

    public DeviceInventory(boolean ffmpegAvailable, String ffmpegVersion,
                           List<String> videoDevices, List<String> audioDevices) {
        this.ffmpegAvailable = ffmpegAvailable;
        this.ffmpegVersion = ffmpegVersion == null ? "" : ffmpegVersion;
        this.videoDevices = videoDevices == null ? Collections.emptyList() : Collections.unmodifiableList(videoDevices);
        this.audioDevices = audioDevices == null ? Collections.emptyList() : Collections.unmodifiableList(audioDevices);
    }

    public boolean isFfmpegAvailable() {
        return ffmpegAvailable;
    }

    public String getFfmpegVersion() {
        return ffmpegVersion;
    }

    public List<String> getVideoDevices() {
        return videoDevices;
    }

    public List<String> getAudioDevices() {
        return audioDevices;
    }

    public boolean hasVideoDevice() {
        return !videoDevices.isEmpty();
    }

    public boolean hasAudioDevice() {
        return !audioDevices.isEmpty();
    }

    public CaptureMode resolveMode(boolean wantCamera, boolean wantMic) {
        if (!ffmpegAvailable) {
            return CaptureMode.SIMULATED_FALLBACK;
        }
        boolean useCam = wantCamera && hasVideoDevice();
        boolean useMic = wantMic && hasAudioDevice();
        if (useCam && useMic) {
            return CaptureMode.SCREEN_CAM_MIC;
        }
        if (useMic) {
            return CaptureMode.SCREEN_MIC;
        }
        if (useCam) {
            return CaptureMode.SCREEN_CAM_SILENT;
        }
        return CaptureMode.SCREEN_SILENT;
    }
}
