package com.smartmeet.service.hardware;

import com.smartmeet.config.AppConfig;
import javafx.application.Platform;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Streams live webcam frames via FFmpeg DirectShow MJPEG pipe when the meeting studio is idle.
 * Enforces single-owner DirectShow teardown before recording starts so Windows never reports Device Busy.
 */
public class CameraPreviewService {
    private static final Logger log = LoggerFactory.getLogger(CameraPreviewService.class);
    private static final long DSHOW_RELEASE_GRACE_MS = 180L;
    public static final String SYNTHETIC_CAMERA_PROP = "smartmeet.snapshot.syntheticCamera";

    private static final AtomicReference<CameraPreviewService> ACTIVE_OWNER = new AtomicReference<>();

    public enum CameraPreviewState {
        STARTING,
        LIVE,
        NO_DEVICE,
        STOPPED,
        ERROR
    }

    private final AppConfig config;
    private final Object processLock = new Object();
    private final AtomicLong generation = new AtomicLong(0);
    private final ExecutorService lifecycleExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "camera-preview-lifecycle");
        t.setDaemon(true);
        return t;
    });

    private volatile boolean running;
    private volatile Process ffmpegProcess;
    private Thread frameReaderThread;
    private Thread stderrDrainerThread;
    private volatile String activeDevice;

    public CameraPreviewService(AppConfig config) {
        this.config = config != null ? config : AppConfig.getInstance();
    }

    public CameraPreviewService() {
        this(AppConfig.getInstance());
    }

    /**
     * Builds the FFmpeg CLI arguments for low-latency DirectShow MJPEG webcam preview.
     */
    public static List<String> buildPreviewCommand(String ffmpegExecutable, String cameraDevice, int fps) {
        int clampedFps = Math.max(5, Math.min(fps, 24));
        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpegExecutable);
        cmd.add("-nostdin");
        cmd.add("-hide_banner");
        cmd.add("-loglevel");
        cmd.add("warning");
        cmd.add("-f");
        cmd.add("dshow");
        cmd.add("-rtbufsize");
        cmd.add("64M");
        cmd.add("-i");
        cmd.add("video=" + cameraDevice);
        cmd.add("-vf");
        cmd.add("fps=" + clampedFps + ",scale=640:-2");
        cmd.add("-f");
        cmd.add("image2pipe");
        cmd.add("-vcodec");
        cmd.add("mjpeg");
        cmd.add("-q:v");
        cmd.add("5");
        cmd.add("-an");
        cmd.add("pipe:1");
        return cmd;
    }

    /**
     * Starts live webcam preview asynchronously so the JavaFX Application Thread never blocks.
     * When {@code -Dsmartmeet.snapshot.syntheticCamera=true} is set (for static documentation snapshots),
     * skips opening the physical DirectShow webcam and delivers a clean symmetrical studio silhouette frame.
     */
    public void startPreview(String cameraDevice, int fps,
                             Consumer<Image> frameConsumer,
                             Consumer<CameraPreviewState> stateConsumer) {
        long myGen = generation.incrementAndGet();
        if (frameConsumer == null) {
            notifyState(stateConsumer, CameraPreviewState.NO_DEVICE);
            stopPreviewAsync();
            return;
        }
        if (Boolean.getBoolean(SYNTHETIC_CAMERA_PROP)) {
            running = false;
            Process proc = ffmpegProcess;
            if (proc != null && proc.isAlive()) {
                proc.destroy();
            }
            lifecycleExecutor.execute(() -> {
                synchronized (processLock) {
                    stopCurrentProcessLocked(false);
                }
            });
            runOnFx(() -> {
                if (generation.get() == myGen) {
                    Image synthetic = createSyntheticStudioPreviewImage();
                    frameConsumer.accept(synthetic);
                    if (stateConsumer != null) {
                        stateConsumer.accept(CameraPreviewState.LIVE);
                    }
                }
            });
            return;
        }
        if (cameraDevice == null || cameraDevice.isBlank()) {
            notifyState(stateConsumer, CameraPreviewState.NO_DEVICE);
            stopPreviewAsync();
            return;
        }

        notifyState(stateConsumer, CameraPreviewState.STARTING);
        lifecycleExecutor.execute(() -> {
            if (generation.get() != myGen) {
                return;
            }
            // Ensure no other CameraPreviewService in the JVM holds the exclusive DirectShow device.
            CameraPreviewService previous = ACTIVE_OWNER.getAndSet(this);
            if (previous != null && previous != this) {
                previous.stopPreviewAndWait();
            }

            synchronized (processLock) {
                if (generation.get() != myGen) {
                    return;
                }
                stopCurrentProcessLocked(true);
                if (generation.get() != myGen) {
                    return;
                }
                launchPreviewLocked(myGen, cameraDevice, fps, frameConsumer, stateConsumer);
            }
        });
    }

    /**
     * Requests non-blocking teardown of the live webcam preview (safe for UI toggles).
     */
    public void stopPreviewAsync() {
        generation.incrementAndGet();
        running = false;
        Process proc = ffmpegProcess;
        if (proc != null && proc.isAlive()) {
            proc.destroy();
        }
        lifecycleExecutor.execute(() -> {
            synchronized (processLock) {
                stopCurrentProcessLocked(false);
            }
        });
    }

    /**
     * Synchronously stops the webcam preview process and waits for DirectShow device release.
     * MUST be called from a background thread before starting FFmpeg recording.
     */
    public void stopPreviewAndWait() {
        generation.incrementAndGet();
        running = false;
        Process proc = ffmpegProcess;
        if (proc != null && proc.isAlive()) {
            proc.destroy();
        }
        synchronized (processLock) {
            stopCurrentProcessLocked(true);
            ACTIVE_OWNER.compareAndSet(this, null);
        }
    }

    /**
     * Final cleanup when the MeetingRoomPane is closed or the application shuts down.
     */
    public void shutdown() {
        stopPreviewAndWait();
        lifecycleExecutor.shutdownNow();
    }

    public boolean isRunning() {
        return running && ffmpegProcess != null && ffmpegProcess.isAlive();
    }

    public String getActiveDevice() {
        return activeDevice;
    }

    private void launchPreviewLocked(long myGen, String cameraDevice, int fps,
                                     Consumer<Image> frameConsumer,
                                     Consumer<CameraPreviewState> stateConsumer) {
        List<String> command = buildPreviewCommand(config.getFfmpegPath(), cameraDevice, fps);
        log.info("Starting live webcam preview for '{}'", cameraDevice);

        Process process;
        try {
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(false);
            process = pb.start();
        } catch (IOException | RuntimeException ex) {
            log.warn("Could not start FFmpeg camera preview for '{}': {}", cameraDevice, ex.getMessage());
            notifyState(stateConsumer, CameraPreviewState.ERROR);
            return;
        }

        ffmpegProcess = process;
        activeDevice = cameraDevice;
        running = true;

        StringBuilder errTail = new StringBuilder();
        stderrDrainerThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (errTail.length() < 600) {
                        if (errTail.length() > 0) {
                            errTail.append(" | ");
                        }
                        errTail.append(line.trim());
                    }
                }
            } catch (IOException ignored) {
                // Stream closed during teardown
            }
        }, "cam-preview-stderr");
        stderrDrainerThread.setDaemon(true);
        stderrDrainerThread.start();

        AtomicReference<Image> latestFrame = new AtomicReference<>();
        AtomicBoolean dispatchPending = new AtomicBoolean(false);
        AtomicBoolean firstFrameSeen = new AtomicBoolean(false);

        frameReaderThread = new Thread(() -> {
            try {
                MjpegStreamReader.readFrames(
                        process.getInputStream(),
                        () -> running && generation.get() == myGen && process.isAlive(),
                        jpegBytes -> {
                            Image img = MjpegStreamReader.decodeFxImage(jpegBytes);
                            if (img == null) {
                                return;
                            }
                            if (firstFrameSeen.compareAndSet(false, true)) {
                                notifyState(stateConsumer, CameraPreviewState.LIVE);
                            }
                            latestFrame.set(img);
                            if (dispatchPending.compareAndSet(false, true)) {
                                runOnFx(() -> {
                                    dispatchPending.set(false);
                                    Image fresh = latestFrame.getAndSet(null);
                                    if (fresh != null && running && generation.get() == myGen) {
                                        frameConsumer.accept(fresh);
                                    }
                                });
                            }
                        }
                );
            } catch (IOException ex) {
                if (running && generation.get() == myGen) {
                    log.debug("Camera preview stream ended: {}", ex.getMessage());
                }
            } finally {
                if (running && generation.get() == myGen) {
                    running = false;
                    if (!firstFrameSeen.get()) {
                        log.warn("Camera preview exited without frames for '{}': {}", cameraDevice, errTail);
                        notifyState(stateConsumer, CameraPreviewState.ERROR);
                    } else {
                        notifyState(stateConsumer, CameraPreviewState.STOPPED);
                    }
                }
            }
        }, "cam-preview-reader");
        frameReaderThread.setDaemon(true);
        frameReaderThread.start();
    }

    private void stopCurrentProcessLocked(boolean waitReleaseGrace) {
        running = false;
        Process proc = ffmpegProcess;
        ffmpegProcess = null;
        activeDevice = null;

        boolean hadProcess = proc != null;
        if (proc != null) {
            try {
                if (proc.isAlive()) {
                    proc.destroy();
                    if (!proc.waitFor(1200, TimeUnit.MILLISECONDS)) {
                        proc.destroyForcibly();
                        proc.waitFor(800, TimeUnit.MILLISECONDS);
                    }
                }
            } catch (InterruptedException ex) {
                proc.destroyForcibly();
                Thread.currentThread().interrupt();
            }
        }

        joinQuietly(frameReaderThread, 500);
        frameReaderThread = null;
        joinQuietly(stderrDrainerThread, 300);
        stderrDrainerThread = null;

        if (hadProcess && waitReleaseGrace) {
            try {
                Thread.sleep(DSHOW_RELEASE_GRACE_MS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Generates a clean, text-free, symmetrical 640x360 dark-studio presenter silhouette frame
     * exclusively for static PPT documentation snapshots ({@code -Dsmartmeet.snapshot.syntheticCamera=true}).
     */
    public static Image createSyntheticStudioPreviewImage() {
        double w = 640.0;
        double h = 360.0;
        Canvas canvas = new Canvas(w, h);
        GraphicsContext g = canvas.getGraphicsContext2D();

        LinearGradient bg = new LinearGradient(
                0, 0.2, 1, 0.8, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#312720")),
                new Stop(0.55, Color.web("#1C1612")),
                new Stop(1.0, Color.web("#120F0D"))
        );
        g.setFill(bg);
        g.fillRect(0, 0, w, h);

        // Luminous Roman Afternoon soft key-light glow (zero gridlines, zero corner crosshairs)
        RadialGradient halo = new RadialGradient(
                0, 0, 0.46, 0.36, 0.56, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.rgb(250, 241, 225, 0.14)),
                new Stop(0.36, Color.rgb(217, 123, 84, 0.16)),
                new Stop(0.75, Color.rgb(94, 107, 71, 0.06)),
                new Stop(1.0, Color.rgb(28, 22, 18, 0.0))
        );
        g.setFill(halo);
        g.fillRect(0, 0, w, h);

        double cx = w / 2.0;
        LinearGradient torsoFill = new LinearGradient(
                0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#443B34")),
                new Stop(1.0, Color.web("#231D19"))
        );
        g.setFill(torsoFill);
        g.fillOval(cx - 126, 218, 252, 200);
        g.setStroke(Color.rgb(250, 241, 225, 0.24));
        g.setLineWidth(1.6);
        g.strokeArc(cx - 126, 218, 252, 200, 18, 144, ArcType.OPEN);

        LinearGradient headFill = new LinearGradient(
                0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#564B42")),
                new Stop(1.0, Color.web("#2D2520"))
        );
        g.setFill(headFill);
        g.fillOval(cx - 56, 86, 112, 116);
        g.setStroke(Color.rgb(250, 241, 225, 0.30));
        g.setLineWidth(1.6);
        g.strokeOval(cx - 56, 86, 112, 116);

        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.web("#1C1612"));
        WritableImage snapshot = new WritableImage((int) w, (int) h);
        canvas.snapshot(sp, snapshot);
        return snapshot;
    }

    private static void joinQuietly(Thread thread, long millis) {
        if (thread != null && thread.isAlive() && thread != Thread.currentThread()) {
            try {
                thread.join(millis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static void notifyState(Consumer<CameraPreviewState> stateConsumer, CameraPreviewState state) {
        if (stateConsumer == null) {
            return;
        }
        runOnFx(() -> stateConsumer.accept(state));
    }

    private static void runOnFx(Runnable task) {
        try {
            if (Platform.isFxApplicationThread()) {
                task.run();
            } else {
                Platform.runLater(task);
            }
        } catch (IllegalStateException ignored) {
            // Headless unit test without JavaFX runtime initialized
        }
    }
}
