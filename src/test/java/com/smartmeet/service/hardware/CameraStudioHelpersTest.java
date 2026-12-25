package com.smartmeet.service.hardware;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class CameraStudioHelpersTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void tearDown() {
        LiveCameraFrameBus.clearRecordingCameraConsumer(null);
    }

    @Test
    void mjpegStreamReaderExtractsMultipleFramesAndResyncsAcrossNoise() throws Exception {
        assertTrue(MjpegStreamReader.extractFrames(null).isEmpty());
        assertTrue(MjpegStreamReader.extractFrames(new byte[]{0x01, 0x02}).isEmpty());

        byte[] frame1 = new byte[]{(byte) 0xFF, (byte) 0xD8, 0x11, 0x22, 0x33, (byte) 0xFF, (byte) 0xD9};
        byte[] frame2 = new byte[]{(byte) 0xFF, (byte) 0xD8, 0x44, (byte) 0xFF, 0x00, 0x55, (byte) 0xFF, (byte) 0xD9};

        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        raw.write(new byte[]{0x00, 0x7A, (byte) 0xFF, 0x01}); // leading noise
        raw.write(frame1);
        raw.write(new byte[]{0x0A, 0x0D}); // inter-frame gap
        raw.write(frame2);
        raw.write(new byte[]{(byte) 0xFF, (byte) 0xD8, 0x77, 0x66}); // incomplete trailing frame

        List<byte[]> extracted = MjpegStreamReader.extractFrames(raw.toByteArray());
        assertEquals(2, extracted.size());
        assertArrayEquals(frame1, extracted.get(0));
        assertArrayEquals(frame2, extracted.get(1));
    }

    @Test
    void cameraPreviewAndRecordingPipeCommandsAreWellFormed() {
        List<String> highFpsCmd = CameraPreviewService.buildPreviewCommand("ffmpeg", "Integrated Camera", 60);
        assertTrue(highFpsCmd.contains("dshow"));
        assertTrue(highFpsCmd.contains("video=Integrated Camera"));
        assertTrue(highFpsCmd.contains("fps=24,scale=640:-2"));
        assertTrue(highFpsCmd.contains("image2pipe"));
        assertTrue(highFpsCmd.contains("mjpeg"));
        assertEquals("pipe:1", highFpsCmd.get(highFpsCmd.size() - 1));

        List<String> lowFpsCmd = CameraPreviewService.buildPreviewCommand("ffmpeg", "USB Cam", 1);
        assertTrue(lowFpsCmd.contains("fps=5,scale=640:-2"));

        Path mp4 = tempDir.resolve("rec.mp4");
        Path wav = tempDir.resolve("rec.wav");
        CaptureRequest camReq = new CaptureRequest("MT-PIPE", CaptureMode.SCREEN_CAM_MIC, "Cam1", "Mic1", true, 15);

        List<String> pipeCmd = FfmpegCaptureService.buildFfmpegCommand("ffmpeg", camReq, mp4, wav, true);
        int fcIdx = pipeCmd.indexOf("-filter_complex");
        assertTrue(fcIdx > 0);
        String fc = pipeCmd.get(fcIdx + 1);
        assertTrue(fc.contains("split=2[cam_rec_in][cam_prev_in]"));
        assertTrue(fc.contains("[cam_prev]"));
        assertTrue(pipeCmd.contains("image2pipe"));
        assertTrue(pipeCmd.contains("pipe:1"));
        assertTrue(pipeCmd.contains(mp4.toAbsolutePath().toString()));
        assertTrue(pipeCmd.contains(wav.toAbsolutePath().toString()));

        // Silent/screen-only mode never emits preview pipe even if flag is true
        CaptureRequest screenOnly = new CaptureRequest("MT-SCR", CaptureMode.SCREEN_SILENT, null, null, false, 15);
        List<String> noPipeCmd = FfmpegCaptureService.buildFfmpegCommand("ffmpeg", screenOnly, mp4, wav, true);
        assertFalse(noPipeCmd.contains("pipe:1"));
        assertFalse(noPipeCmd.contains("image2pipe"));
    }

    @Test
    void audioLevelMeterComputesNormalizedRmsForSilenceAndSignal() {
        assertEquals(0.0, AudioLevelMeterService.computeNormalizedRms(null, 100), 1e-6);
        assertEquals(0.0, AudioLevelMeterService.computeNormalizedRms(new byte[1], 1), 1e-6);
        assertEquals(0.0, AudioLevelMeterService.computeNormalizedRms(new byte[64], 64), 1e-6);

        byte[] quietPcm = buildConstantPcm16Le(128, (short) 1200);
        byte[] loudPcm = buildConstantPcm16Le(128, (short) 24000);

        double quietLevel = AudioLevelMeterService.computeNormalizedRms(quietPcm, quietPcm.length);
        double loudLevel = AudioLevelMeterService.computeNormalizedRms(loudPcm, loudPcm.length);

        assertTrue(quietLevel > 0.0 && quietLevel < 1.0, "Quiet voice should normalize into (0, 1)");
        assertTrue(loudLevel > quietLevel && loudLevel <= 1.0, "Loud signal should exceed quiet signal and stay <= 1");
    }

    @Test
    void meetingBookmarkFormatsTimestampsAndMinutesLines() {
        MeetingBookmark b0 = new MeetingBookmark(-5, MeetingBookmark.BookmarkType.HIGHLIGHT, "   ");
        assertEquals("00:00", b0.formatTimestamp());
        assertEquals("[00:00][重点] 标记关键重点", b0.toMinutesLine());

        MeetingBookmark b1 = new MeetingBookmark(74, MeetingBookmark.BookmarkType.ACTION, "  完成   单测回归  ");
        assertEquals("01:14", b1.formatTimestamp());
        assertEquals("[01:14][待办] 完成 单测回归", b1.toMinutesLine());

        MeetingBookmark b2 = new MeetingBookmark(3665, MeetingBookmark.BookmarkType.DECISION, "采用离线模型");
        assertEquals("01:01:05", b2.formatTimestamp());
        assertEquals("[01:01:05][决议] 采用离线模型", b2.toMinutesLine());

        assertEquals(3, StudioViewMode.values().length);
    }

    @Test
    void liveCameraFrameBusRegistersPublishesAndClearsSafely() {
        assertFalse(LiveCameraFrameBus.hasActiveConsumer());

        List<byte[]> received = new ArrayList<>();
        Consumer<byte[]> consumer = received::add;
        LiveCameraFrameBus.registerRecordingCameraConsumer(consumer);
        assertTrue(LiveCameraFrameBus.hasActiveConsumer());

        byte[] sample = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9};
        LiveCameraFrameBus.publishFrame(sample);
        LiveCameraFrameBus.publishFrame(null);
        LiveCameraFrameBus.publishFrame(new byte[0]);
        assertEquals(1, received.size());
        assertArrayEquals(sample, received.get(0));

        // Throwing consumer must not crash publisher thread
        Consumer<byte[]> faulty = bytes -> {
            throw new IllegalStateException("simulated consumer error");
        };
        LiveCameraFrameBus.registerRecordingCameraConsumer(faulty);
        assertDoesNotThrow(() -> LiveCameraFrameBus.publishFrame(sample));

        // Clearing with mismatched reference leaves current consumer registered
        LiveCameraFrameBus.clearRecordingCameraConsumer(consumer);
        assertTrue(LiveCameraFrameBus.hasActiveConsumer());

        LiveCameraFrameBus.clearRecordingCameraConsumer(faulty);
        assertFalse(LiveCameraFrameBus.hasActiveConsumer());
    }

    private static byte[] buildConstantPcm16Le(int sampleCount, short amplitude) {
        byte[] pcm = new byte[sampleCount * 2];
        for (int i = 0; i < sampleCount; i++) {
            short val = (i % 2 == 0) ? amplitude : (short) -amplitude;
            pcm[i * 2] = (byte) (val & 0xFF);
            pcm[i * 2 + 1] = (byte) ((val >> 8) & 0xFF);
        }
        return pcm;
    }
}
