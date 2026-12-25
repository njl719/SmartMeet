package com.smartmeet.service.transcription;

/**
 * Result returned by a TranscriptionStrategy implementation.
 */
public final class TranscriptionResult {
    private final String text;
    private final String engineType;
    private final boolean fallbackUsed;
    private final String notice;

    public TranscriptionResult(String text, String engineType, boolean fallbackUsed, String notice) {
        this.text = text == null ? "" : text;
        this.engineType = engineType == null ? "UNKNOWN" : engineType;
        this.fallbackUsed = fallbackUsed;
        this.notice = notice == null ? "" : notice;
    }

    public String getText() {
        return text;
    }

    public String getEngineType() {
        return engineType;
    }

    public boolean isFallbackUsed() {
        return fallbackUsed;
    }

    public String getNotice() {
        return notice;
    }
}
