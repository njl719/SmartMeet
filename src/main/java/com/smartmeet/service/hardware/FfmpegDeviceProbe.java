package com.smartmeet.service.hardware;

import com.smartmeet.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Probes local FFmpeg availability and Windows DirectShow camera/microphone devices.
 */
public class FfmpegDeviceProbe implements HardwareProbe {
    private static final Logger log = LoggerFactory.getLogger(FfmpegDeviceProbe.class);
    private static final Pattern QUOTED_NAME = Pattern.compile("\"([^\"]+)\"");

    private final AppConfig config;

    public FfmpegDeviceProbe(AppConfig config) {
        this.config = config;
    }

    public FfmpegDeviceProbe() {
        this(AppConfig.getInstance());
    }

    @Override
    public DeviceInventory probe() {
        String ffmpeg = config.getFfmpegPath();
        String versionLine = readVersionLine(ffmpeg);
        if (versionLine == null) {
            log.warn("FFmpeg executable '{}' is unavailable; fallback mode will be used", ffmpeg);
            return new DeviceInventory(false, "", Collections.emptyList(), Collections.emptyList());
        }
        String rawDevices = runDshowList(ffmpeg);
        ParsedDevices parsed = parseDshowDevices(rawDevices);
        log.info("Detected FFmpeg ({}), cameras={}, microphones={}",
                versionLine, parsed.videoDevices.size(), parsed.audioDevices.size());
        return new DeviceInventory(true, versionLine, parsed.videoDevices, parsed.audioDevices);
    }

    /**
     * Parses FFmpeg DirectShow output across both legacy section headers and FFmpeg 6/7 inline tags.
     */
    public static ParsedDevices parseDshowDevices(String output) {
        List<String> videos = new ArrayList<>();
        List<String> audios = new ArrayList<>();
        if (output == null || output.isEmpty()) {
            return new ParsedDevices(videos, audios);
        }

        String section = "";
        String[] lines = output.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.contains("Alternative name")) {
                continue;
            }
            if (trimmed.contains("DirectShow video devices")) {
                section = "video";
                continue;
            }
            if (trimmed.contains("DirectShow audio devices")) {
                section = "audio";
                continue;
            }
            Matcher matcher = QUOTED_NAME.matcher(trimmed);
            if (!matcher.find()) {
                continue;
            }
            String deviceName = matcher.group(1).trim();
            if (deviceName.isEmpty()) {
                continue;
            }
            if (trimmed.endsWith("(video)") || trimmed.contains(") (video)")) {
                if (!videos.contains(deviceName)) {
                    videos.add(deviceName);
                }
            } else if (trimmed.endsWith("(audio)") || trimmed.contains(") (audio)")) {
                if (!audios.contains(deviceName)) {
                    audios.add(deviceName);
                }
            } else if ("video".equals(section)) {
                if (!videos.contains(deviceName)) {
                    videos.add(deviceName);
                }
            } else if ("audio".equals(section)) {
                if (!audios.contains(deviceName)) {
                    audios.add(deviceName);
                }
            }
        }
        return new ParsedDevices(videos, audios);
    }

    private String readVersionLine(String ffmpeg) {
        try {
            Process proc = new ProcessBuilder(ffmpeg, "-version")
                    .redirectErrorStream(true)
                    .start();
            String firstLine = null;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                firstLine = reader.readLine();
            }
            boolean finished = proc.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
            }
            return proc.exitValue() == 0 && firstLine != null ? firstLine.trim() : null;
        } catch (IOException | InterruptedException | IllegalThreadStateException e) {
            return null;
        }
    }

    private String runDshowList(String ffmpeg) {
        StringBuilder sb = new StringBuilder();
        try {
            Process proc = new ProcessBuilder(ffmpeg, "-list_devices", "true", "-f", "dshow", "-i", "dummy")
                    .redirectErrorStream(true)
                    .start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            proc.waitFor(6, TimeUnit.SECONDS);
        } catch (IOException | InterruptedException e) {
            log.warn("Failed to enumerate dshow devices: {}", e.getMessage());
        }
        return sb.toString();
    }

    public static final class ParsedDevices {
        public final List<String> videoDevices;
        public final List<String> audioDevices;

        public ParsedDevices(List<String> videoDevices, List<String> audioDevices) {
            this.videoDevices = videoDevices;
            this.audioDevices = audioDevices;
        }
    }
}
