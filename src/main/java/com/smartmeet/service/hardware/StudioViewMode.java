package com.smartmeet.service.hardware;

/**
 * Studio viewport composition modes for live meeting preview.
 */
public enum StudioViewMode {
    PIP("画中画 (屏幕 + 人像)", "画中画 (屏幕+人像)"),
    CAMERA_MAIN("人像主视角 (摄像头)", "人像主视角 (摄像头)"),
    SCREEN_ONLY("纯净屏幕共享", "纯净屏幕共享");

    private final String displayName;
    private final String compactLabel;

    StudioViewMode(String displayName, String compactLabel) {
        this.displayName = displayName;
        this.compactLabel = compactLabel;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCompactLabel() {
        return compactLabel;
    }
}
