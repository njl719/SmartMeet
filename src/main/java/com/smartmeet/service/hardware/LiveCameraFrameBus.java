package com.smartmeet.service.hardware;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Thread-safe bridge forwarding live webcam JPEG frames from an active FFmpeg recording process
 * to the MeetingRoom studio viewport without opening the DirectShow device twice.
 */
public final class LiveCameraFrameBus {
    private static final Logger log = LoggerFactory.getLogger(LiveCameraFrameBus.class);
    private static final AtomicReference<Consumer<byte[]>> RECORDING_CONSUMER = new AtomicReference<>();

    private LiveCameraFrameBus() {
    }

    public static void registerRecordingCameraConsumer(Consumer<byte[]> consumer) {
        RECORDING_CONSUMER.set(consumer);
    }

    public static void clearRecordingCameraConsumer(Consumer<byte[]> consumer) {
        if (consumer == null) {
            RECORDING_CONSUMER.set(null);
        } else {
            RECORDING_CONSUMER.compareAndSet(consumer, null);
        }
    }

    public static boolean hasActiveConsumer() {
        return RECORDING_CONSUMER.get() != null;
    }

    public static void publishFrame(byte[] jpegBytes) {
        Consumer<byte[]> consumer = RECORDING_CONSUMER.get();
        if (consumer == null || jpegBytes == null || jpegBytes.length == 0) {
            return;
        }
        try {
            consumer.accept(jpegBytes);
        } catch (RuntimeException ex) {
            log.debug("Live recording camera frame listener threw exception: {}", ex.getMessage());
        }
    }
}
