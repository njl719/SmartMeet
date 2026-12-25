package com.smartmeet.service.hardware;

/**
 * Resolved hardware capture modes supporting automatic graceful fallback.
 */
public enum CaptureMode {
    SCREEN_CAM_MIC("屏幕共享 + 摄像头 + 麦克风"),
    SCREEN_MIC("屏幕共享 + 麦克风"),
    SCREEN_CAM_SILENT("屏幕共享 + 摄像头(静音轨)"),
    SCREEN_SILENT("纯屏幕共享(静音轨降级)"),
    SIMULATED_FALLBACK("内置仿真降级(未检测到FFmpeg)");

    private final String description;

    CaptureMode(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
