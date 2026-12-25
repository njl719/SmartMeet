package com.smartmeet.service.hardware;

import javafx.application.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Samples live microphone PCM audio amplitude via javax.sound.sampled.TargetDataLine
 * to drive the MeetingRoom audio waveform / VU meter canvas with graceful standby fallback.
 */
public class AudioLevelMeterService {
    private static final Logger log = LoggerFactory.getLogger(AudioLevelMeterService.class);
    public static final int BAR_COUNT = 26;
    private static final float SAMPLE_RATE = 16000.0f;
    private static final int CHUNK_BYTES = 1280; // 40ms at 16kHz 16-bit mono (~25 Hz)

    public enum AudioMeterState {
        ACTIVE,
        MUTED,
        STANDBY
    }

    public static final class AudioMeterSnapshot {
        private final double level;
        private final double peak;
        private final double[] bars;
        private final AudioMeterState state;

        public AudioMeterSnapshot(double level, double peak, double[] bars, AudioMeterState state) {
            this.level = level;
            this.peak = peak;
            this.bars = bars;
            this.state = state;
        }

        public double getLevel() {
            return level;
        }

        public double getPeak() {
            return peak;
        }

        public double[] getBars() {
            return bars;
        }

        public AudioMeterState getState() {
            return state;
        }

        public static AudioMeterSnapshot flat(AudioMeterState state) {
            return new AudioMeterSnapshot(0.0, 0.0, new double[BAR_COUNT], state);
        }
    }

    private final Object lineLock = new Object();
    private volatile boolean running;
    private TargetDataLine activeLine;
    private Thread captureThread;

    /**
     * Computes perceptual normalized RMS amplitude in [0.0, 1.0] from 16-bit signed little-endian PCM bytes.
     */
    public static double computeNormalizedRms(byte[] pcm16Le, int length) {
        if (pcm16Le == null || length < 2) {
            return 0.0;
        }
        int validLen = Math.min(length, pcm16Le.length) & ~1;
        if (validLen < 2) {
            return 0.0;
        }
        double sumSquares = 0.0;
        int samples = validLen / 2;
        for (int i = 0; i < validLen; i += 2) {
            int low = pcm16Le[i] & 0xFF;
            int high = pcm16Le[i + 1];
            short sample = (short) ((high << 8) | low);
            double norm = sample / 32768.0;
            sumSquares += norm * norm;
        }
        double rms = Math.sqrt(sumSquares / samples);
        if (rms <= 1e-6) {
            return 0.0;
        }
        // Apply gentle perceptual lift so normal speaking voice fills ~35%-85% of the VU meter cleanly.
        double boosted = Math.pow(Math.min(1.0, rms * 5.2), 0.65);
        return Math.max(0.0, Math.min(1.0, boosted));
    }

    /**
     * Starts live microphone amplitude monitoring; falls back cleanly to STANDBY if unavailable.
     */
    public synchronized void start(String preferredMicName, Consumer<AudioMeterSnapshot> snapshotConsumer) {
        stop();
        if (snapshotConsumer == null) {
            return;
        }
        running = true;
        captureThread = new Thread(() -> runLoop(preferredMicName, snapshotConsumer), "mic-vu-meter-worker");
        captureThread.setDaemon(true);
        captureThread.start();
    }

    public synchronized void stop() {
        running = false;
        synchronized (lineLock) {
            if (activeLine != null) {
                try {
                    activeLine.stop();
                } catch (RuntimeException ignored) {
                    // Best effort stop
                }
                try {
                    activeLine.close();
                } catch (RuntimeException ignored) {
                    // Best effort close
                }
                activeLine = null;
            }
        }
        if (captureThread != null && captureThread.isAlive() && captureThread != Thread.currentThread()) {
            captureThread.interrupt();
            try {
                captureThread.join(400);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        captureThread = null;
    }

    public boolean isRunning() {
        return running;
    }

    private void runLoop(String preferredMicName, Consumer<AudioMeterSnapshot> snapshotConsumer) {
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        TargetDataLine line = openTargetLine(format, preferredMicName);
        if (line == null) {
            dispatchSnapshot(snapshotConsumer, AudioMeterSnapshot.flat(AudioMeterState.STANDBY));
            return;
        }

        synchronized (lineLock) {
            if (!running) {
                closeQuietly(line);
                return;
            }
            activeLine = line;
        }

        double[] history = new double[BAR_COUNT];
        double smoothed = 0.0;
        double peak = 0.0;
        byte[] buffer = new byte[CHUNK_BYTES];
        AtomicReference<AudioMeterSnapshot> pending = new AtomicReference<>();
        AtomicBoolean scheduled = new AtomicBoolean(false);

        try {
            line.start();
            while (running && !Thread.currentThread().isInterrupted()) {
                int read = line.read(buffer, 0, buffer.length);
                if (read <= 0) {
                    continue;
                }
                double rawLevel = computeNormalizedRms(buffer, read);
                smoothed = rawLevel > smoothed
                        ? smoothed * 0.35 + rawLevel * 0.65
                        : smoothed * 0.72 + rawLevel * 0.28;
                peak = Math.max(smoothed, peak * 0.94);

                System.arraycopy(history, 1, history, 0, BAR_COUNT - 1);
                history[BAR_COUNT - 1] = smoothed;

                AudioMeterSnapshot snap = new AudioMeterSnapshot(
                        smoothed,
                        peak,
                        Arrays.copyOf(history, BAR_COUNT),
                        AudioMeterState.ACTIVE
                );
                pending.set(snap);
                if (scheduled.compareAndSet(false, true)) {
                    dispatchFx(() -> {
                        scheduled.set(false);
                        AudioMeterSnapshot latest = pending.getAndSet(null);
                        if (latest != null && running) {
                            snapshotConsumer.accept(latest);
                        }
                    });
                }
            }
        } catch (RuntimeException ex) {
            if (running) {
                log.debug("Microphone VU meter switched to standby: {}", ex.getMessage());
                dispatchSnapshot(snapshotConsumer, AudioMeterSnapshot.flat(AudioMeterState.STANDBY));
            }
        } finally {
            synchronized (lineLock) {
                if (activeLine == line) {
                    activeLine = null;
                }
            }
            closeQuietly(line);
        }
    }

    private static TargetDataLine openTargetLine(AudioFormat format, String preferredMicName) {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        // 1. Try matching the user-selected microphone device name when available.
        if (preferredMicName != null && !preferredMicName.isBlank()) {
            String targetLower = preferredMicName.trim().toLowerCase(Locale.ROOT);
            String shortToken = targetLower.length() > 10 ? targetLower.substring(0, 10) : targetLower;
            try {
                for (Mixer.Info mixerInfo : AudioSystem.getMixerInfo()) {
                    String mixerName = mixerInfo.getName() == null ? "" : mixerInfo.getName().toLowerCase(Locale.ROOT);
                    if (!mixerName.contains(shortToken) && !targetLower.contains(mixerName)) {
                        continue;
                    }
                    Mixer mixer = AudioSystem.getMixer(mixerInfo);
                    if (mixer.isLineSupported(info)) {
                        try {
                            TargetDataLine line = (TargetDataLine) mixer.getLine(info);
                            line.open(format, CHUNK_BYTES * 4);
                            return line;
                        } catch (LineUnavailableException | SecurityException | IllegalArgumentException ignored) {
                            // Fall through to default audio capture line
                        }
                    }
                }
            } catch (RuntimeException ignored) {
                // Fall through to default capture line
            }
        }

        // 2. Fallback to the system default microphone capture line.
        try {
            if (AudioSystem.isLineSupported(info)) {
                TargetDataLine line = (TargetDataLine) AudioSystem.getLine(info);
                line.open(format, CHUNK_BYTES * 4);
                return line;
            }
        } catch (LineUnavailableException | RuntimeException ex) {
            log.debug("No live audio TargetDataLine available: {}", ex.getMessage());
        }
        return null;
    }

    private static void closeQuietly(TargetDataLine line) {
        if (line == null) {
            return;
        }
        try {
            line.stop();
        } catch (RuntimeException ignored) {
        }
        try {
            line.close();
        } catch (RuntimeException ignored) {
        }
    }

    private static void dispatchSnapshot(Consumer<AudioMeterSnapshot> consumer, AudioMeterSnapshot snapshot) {
        dispatchFx(() -> consumer.accept(snapshot));
    }

    private static void dispatchFx(Runnable task) {
        try {
            if (Platform.isFxApplicationThread()) {
                task.run();
            } else {
                Platform.runLater(task);
            }
        } catch (IllegalStateException ignored) {
            // Headless unit test without JavaFX toolkit
        }
    }
}
