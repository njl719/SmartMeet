package com.smartmeet.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Thread-safe singleton configuration loader for SmartMeet.
 */
public final class AppConfig {
    private static final Logger log = LoggerFactory.getLogger(AppConfig.class);
    private static final Path DEFAULT_CONFIG_PATH = Paths.get("config", "config.properties");
    private static volatile AppConfig instance;

    private final Properties props = new Properties();

    private AppConfig() {
        loadFromFile(DEFAULT_CONFIG_PATH);
    }

    public static AppConfig getInstance() {
        if (instance == null) {
            synchronized (AppConfig.class) {
                if (instance == null) {
                    instance = new AppConfig();
                }
            }
        }
        return instance;
    }

    public synchronized void loadFromFile(Path path) {
        if (Files.exists(path)) {
            try (InputStream in = Files.newInputStream(path)) {
                props.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                log.info("Loaded configuration from {}", path.toAbsolutePath());
            } catch (IOException e) {
                log.warn("Failed to read config file {}, using defaults: {}", path, e.getMessage());
            }
        } else {
            log.info("Config file {} not found, using built-in defaults", path);
        }
    }

    public synchronized String get(String key, String defaultValue) {
        return props.getProperty(key, defaultValue).trim();
    }

    public synchronized int getInt(String key, int defaultValue) {
        String val = props.getProperty(key);
        if (val == null || val.trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public synchronized void set(String key, String value) {
        props.setProperty(key, value);
    }

    public String getDbUrl() {
        return get("db.url", "jdbc:mysql://localhost:3306/smart_meet?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true");
    }

    public String getDbUsername() {
        return get("db.username", "root");
    }

    public String getDbPassword() {
        return get("db.password", "123456");
    }

    public int getDbPoolMaxSize() {
        return getInt("db.pool.maxSize", 10);
    }

    public int getYearlyDays() {
        return getInt("membership.yearlyDays", 120);
    }

    public void setYearlyDays(int days) {
        set("membership.yearlyDays", String.valueOf(days));
    }

    public int getNormalMeetingLimitMinutes() {
        return getInt("membership.normalMeetingLimitMinutes", 15);
    }

    public int getVipMeetingLimitMinutes() {
        return getInt("membership.vipMeetingLimitMinutes", 120);
    }

    public String getFfmpegPath() {
        return get("ffmpeg.path", "ffmpeg");
    }

    public String getCaptureOutputDir() {
        return get("capture.outputDir", "recordings");
    }

    public int getCaptureFps() {
        return getInt("capture.fps", 15);
    }

    public String getWhisperMode() {
        return get("whisper.mode", "LOCAL_WHISPER");
    }

    public void setWhisperMode(String mode) {
        set("whisper.mode", mode);
    }

    public String getWhisperPythonPath() {
        return get("whisper.pythonPath", "python");
    }

    public String getWhisperLocalScript() {
        return get("whisper.localScript", "scripts/whisper_transcribe.py");
    }

    public String getWhisperLocalModel() {
        return get("whisper.localModel", "base");
    }

    public String getWhisperLanguage() {
        return get("whisper.language", "zh");
    }

    public String getWhisperApiUrl() {
        return get("whisper.apiUrl", "https://api.openai.com/v1/audio/transcriptions");
    }

    public String getWhisperApiKey() {
        return get("whisper.apiKey", "");
    }

    public String getWhisperApiModel() {
        return get("whisper.apiModel", "whisper-1");
    }

    public String getExportOutputDir() {
        return get("export.outputDir", "exports");
    }
}
