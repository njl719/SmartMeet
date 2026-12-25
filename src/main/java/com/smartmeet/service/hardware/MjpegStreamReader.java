package com.smartmeet.service.hardware;

import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Parses concatenated JPEG frames (SOI 0xFFD8 .. EOI 0xFFD9) from an FFmpeg image2pipe MJPEG stream.
 */
public final class MjpegStreamReader {
    private static final int MAX_FRAME_BYTES = 2 * 1024 * 1024;
    private static final int BUFFER_SIZE = 8192;

    private MjpegStreamReader() {
    }

    /**
     * Streams MJPEG frames from {@code in} until EOF or {@code running} becomes false.
     *
     * @return number of complete JPEG frames delivered
     */
    public static int readFrames(InputStream in, BooleanSupplier running, Consumer<byte[]> frameConsumer)
            throws IOException {
        if (in == null || frameConsumer == null) {
            return 0;
        }
        byte[] buffer = new byte[BUFFER_SIZE];
        ByteArrayOutputStream frameBuf = new ByteArrayOutputStream(32 * 1024);
        boolean inFrame = false;
        int prevByte = -1;
        int frameCount = 0;

        int read;
        while ((running == null || running.getAsBoolean()) && (read = in.read(buffer)) != -1) {
            for (int i = 0; i < read; i++) {
                int curr = buffer[i] & 0xFF;
                if (!inFrame) {
                    if (prevByte == 0xFF && curr == 0xD8) {
                        frameBuf.reset();
                        frameBuf.write(0xFF);
                        frameBuf.write(0xD8);
                        inFrame = true;
                        prevByte = -1;
                        continue;
                    }
                    prevByte = curr;
                } else {
                    frameBuf.write(curr);
                    if (prevByte == 0xFF && curr == 0xD9) {
                        byte[] jpeg = frameBuf.toByteArray();
                        frameBuf.reset();
                        inFrame = false;
                        prevByte = -1;
                        frameCount++;
                        frameConsumer.accept(jpeg);
                        if (running != null && !running.getAsBoolean()) {
                            return frameCount;
                        }
                        continue;
                    }
                    if (frameBuf.size() > MAX_FRAME_BYTES) {
                        // Discard malformed or oversized frame cleanly and resync on next SOI.
                        frameBuf.reset();
                        inFrame = false;
                        prevByte = -1;
                        continue;
                    }
                    prevByte = curr;
                }
            }
        }
        return frameCount;
    }

    /**
     * Convenience helper for deterministic parsing and unit testing against in-memory byte arrays.
     */
    public static List<byte[]> extractFrames(byte[] rawBytes) throws IOException {
        List<byte[]> frames = new ArrayList<>();
        if (rawBytes == null || rawBytes.length < 4) {
            return frames;
        }
        readFrames(new ByteArrayInputStream(rawBytes), () -> true, frames::add);
        return frames;
    }

    /**
     * Decodes raw JPEG bytes into a JavaFX {@link Image}. Safe to invoke on background threads.
     *
     * @return decoded image, or {@code null} if invalid
     */
    public static Image decodeFxImage(byte[] jpegBytes) {
        if (jpegBytes == null || jpegBytes.length < 4) {
            return null;
        }
        Image image = new Image(new ByteArrayInputStream(jpegBytes));
        if (image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return null;
        }
        return image;
    }
}
