package com.smartmeet.service.hardware;

import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.AWTException;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Provides live desktop screen sharing frames for JavaFX ImageView preview.
 */
public class ScreenPreviewService {
    private static final Logger log = LoggerFactory.getLogger(ScreenPreviewService.class);

    private ScheduledExecutorService executor;
    private ScheduledFuture<?> captureTask;
    private volatile boolean active;

    public synchronized void startPreview(int fps, Consumer<Image> frameConsumer) {
        stopPreview();
        int clampedFps = Math.max(1, Math.min(fps, 12));
        long periodMs = 1000L / clampedFps;

        Robot robot;
        Rectangle screenRect;
        try {
            robot = new Robot();
            screenRect = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
        } catch (AWTException | RuntimeException e) {
            log.warn("Desktop screen preview unavailable in current environment: {}", e.getMessage());
            return;
        }

        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "screen-preview-worker");
            t.setDaemon(true);
            return t;
        });
        active = true;

        captureTask = executor.scheduleAtFixedRate(() -> {
            if (!active) {
                return;
            }
            try {
                BufferedImage shot = robot.createScreenCapture(screenRect);
                Image fxImage = SwingFXUtils.toFXImage(shot, null);
                Platform.runLater(() -> frameConsumer.accept(fxImage));
            } catch (RuntimeException ex) {
                log.debug("Screen preview frame skipped: {}", ex.getMessage());
            }
        }, 0, periodMs, TimeUnit.MILLISECONDS);
    }

    public synchronized void stopPreview() {
        active = false;
        if (captureTask != null) {
            captureTask.cancel(true);
            captureTask = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    public boolean isActive() {
        return active;
    }
}
