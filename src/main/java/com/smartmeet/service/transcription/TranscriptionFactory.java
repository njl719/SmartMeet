package com.smartmeet.service.transcription;

import com.smartmeet.config.AppConfig;

/**
 * Factory pattern creating the configured Whisper transcription strategy.
 */
public final class TranscriptionFactory {

    private TranscriptionFactory() {
    }

    public static TranscriptionStrategy create(AppConfig config) {
        return createByMode(config.getWhisperMode(), config);
    }

    public static TranscriptionStrategy createByMode(String mode, AppConfig config) {
        if ("OPENAI_API".equalsIgnoreCase(mode != null ? mode.trim() : "")) {
            return new OpenAiApiStrategy(config);
        }
        return new LocalWhisperStrategy(config);
    }
}
