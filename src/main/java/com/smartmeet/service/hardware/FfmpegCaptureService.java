package com.smartmeet.service.hardware;

import com.smartmeet.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * FFmpeg-based implementation capturing desktop screen, optional camera overlay,
 * and microphone (or silent fallback) into simultaneous MP4 video and 16kHz WAV audio files.
 */
public class FfmpegCaptureService implements MediaCaptureService {
    private static final Logger log = LoggerFactory.getLogger(FfmpegCaptureService.class);
    private static final int MAX_LOG_LINES = 40;

    private final AppConfig config;
    private Process ffmpegProcess;
    private Thread stderrDrainer;
    private Thread previewPipeReader;
    private volatile boolean previewPipeRunning;
    private final Deque<String> recentLogs = new ArrayDeque<>();
    private CaptureRequest.CaptureSession activeSession;

    public FfmpegCaptureService(AppConfig config) {
        this.config = config;
    }

    public FfmpegCaptureService() {
        this(AppConfig.getInstance());
    }

    @Override
    public synchronized CaptureRequest.CaptureSession startCapture(CaptureRequest request) throws IOException {
        if (activeSession != null) {
            throw new IllegalStateException("已有正在进行的录制任务: " + activeSession.getMeetingCode());
        }
        Path outDir = Paths.get(config.getCaptureOutputDir()).toAbsolutePath();
        Files.createDirectories(outDir);

        String code = request.getMeetingCode();
        Path videoPath = outDir.resolve(code + ".mp4");
        Path audioPath = outDir.resolve(code + ".wav");
        LocalDateTime startedAt = LocalDateTime.now();

        if (request.getCaptureMode() == CaptureMode.SIMULATED_FALLBACK) {
            activeSession = new CaptureRequest.CaptureSession(code, CaptureMode.SIMULATED_FALLBACK, videoPath, audioPath, startedAt);
            log.warn("Starting simulated fallback capture for meeting {}", code);
            return activeSession;
        }

        boolean useCam = (request.getCaptureMode() == CaptureMode.SCREEN_CAM_MIC
                || request.getCaptureMode() == CaptureMode.SCREEN_CAM_SILENT)
                && request.getCameraDevice() != null && !request.getCameraDevice().isBlank();
        boolean usePreviewPipe = useCam && LiveCameraFrameBus.hasActiveConsumer();

        List<String> command = buildFfmpegCommand(config.getFfmpegPath(), request, videoPath, audioPath, usePreviewPipe);
        log.info("Launching FFmpeg command (livePreviewPipe={}): {}", usePreviewPipe, String.join(" ", command));

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(!usePreviewPipe);
        Process process = pb.start();
        ffmpegProcess = process;
        synchronized (recentLogs) {
            recentLogs.clear();
        }

        stderrDrainer = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            usePreviewPipe ? process.getErrorStream() : process.getInputStream(),
                            StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    synchronized (recentLogs) {
                        if (recentLogs.size() >= MAX_LOG_LINES) {
                            recentLogs.removeFirst();
                        }
                        recentLogs.addLast(line);
                    }
                }
            } catch (IOException ignored) {
                // Process stream closed on shutdown
            }
        }, "ffmpeg-log-drainer");
        stderrDrainer.setDaemon(true);
        stderrDrainer.start();

        if (usePreviewPipe) {
            previewPipeRunning = true;
            previewPipeReader = new Thread(() -> {
                try {
                    MjpegStreamReader.readFrames(
                            process.getInputStream(),
                            () -> previewPipeRunning && process.isAlive(),
                            LiveCameraFrameBus::publishFrame
                    );
                } catch (IOException ignored) {
                    // Preview pipe closed cleanly on recording stop
                }
            }, "ffmpeg-cam-preview-pipe");
            previewPipeReader.setDaemon(true);
            previewPipeReader.start();
        } else {
            previewPipeRunning = false;
            previewPipeReader = null;
        }

        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (!Files.exists(audioPath) && System.nanoTime() < deadline && !process.waitFor(100, TimeUnit.MILLISECONDS)) {
                // Start the meeting clock once both output streams are open.
            }
            if (!Files.exists(audioPath) || !process.isAlive()) {
                previewPipeRunning = false;
                process.destroyForcibly();
                stderrDrainer.join(500);
                if (previewPipeReader != null) {
                    previewPipeReader.join(500);
                    previewPipeReader = null;
                }
                ffmpegProcess = null;
                throw new IOException("FFmpeg 启动失败，请检查采集设备和权限。" + getLastLogSummary());
            }
        } catch (InterruptedException ex) {
            previewPipeRunning = false;
            process.destroyForcibly();
            ffmpegProcess = null;
            previewPipeReader = null;
            Thread.currentThread().interrupt();
            throw new IOException("启动录制时操作被中断", ex);
        }

        activeSession = new CaptureRequest.CaptureSession(code, request.getCaptureMode(), videoPath, audioPath, LocalDateTime.now());
        return activeSession;
    }

    @Override
    public synchronized CaptureRequest.CaptureResult stopCapture() throws IOException {
        if (activeSession == null) {
            throw new IllegalStateException("当前没有正在进行的录制任务");
        }
        CaptureRequest.CaptureSession session = activeSession;
        activeSession = null;

        int durationSec = (int) Math.max(1, Duration.between(session.getStartedAt(), LocalDateTime.now()).getSeconds());

        if (session.getMode() == CaptureMode.SIMULATED_FALLBACK) {
            writeSilentWavFile(session.getAudioPath(), Math.min(durationSec, 10));
            return new CaptureRequest.CaptureResult(
                    null,
                    session.getAudioPath(),
                    durationSec,
                    true,
                    "未检测到本机 FFmpeg，已生成仿真 16kHz WAV 音频用于流程演示（安装 FFmpeg 后自动输出完整 MP4）。"
            );
        }

        boolean cleanExit = false;
        if (ffmpegProcess != null) {
            try {
                if (ffmpegProcess.isAlive()) {
                    try (OutputStream stdin = ffmpegProcess.getOutputStream()) {
                        stdin.write("q\n".getBytes(StandardCharsets.UTF_8));
                        stdin.flush();
                    } catch (IOException ex) {
                        log.warn("FFmpeg closed its command pipe before shutdown", ex);
                    }
                }
                if (ffmpegProcess.waitFor(8, TimeUnit.SECONDS)) {
                    cleanExit = ffmpegProcess.exitValue() == 0;
                } else {
                    ffmpegProcess.destroy();
                    if (!ffmpegProcess.waitFor(3, TimeUnit.SECONDS)) {
                        ffmpegProcess.destroyForcibly();
                    }
                }
                stderrDrainer.join(500);
                previewPipeRunning = false;
                if (previewPipeReader != null) {
                    previewPipeReader.join(500);
                    previewPipeReader = null;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                previewPipeRunning = false;
                ffmpegProcess.destroyForcibly();
            } finally {
                previewPipeRunning = false;
                previewPipeReader = null;
                ffmpegProcess = null;
            }
        }

        boolean hasVideo = Files.exists(session.getVideoPath()) && Files.size(session.getVideoPath()) > 0;
        boolean hasAudio = Files.exists(session.getAudioPath()) && Files.size(session.getAudioPath()) > 0;
        boolean success = cleanExit && hasVideo && hasAudio
                && Files.size(session.getAudioPath()) >= Math.max(1, durationSec - 2) * 32000L
                && canDecodeOutputs(session);

        String msg;
        if (success) {
            msg = String.format("录制完成（%s），已保存音视频文件。", session.getMode().getDescription());
        } else {
            msg = "录制异常，未能验证完整的 MP4 和 WAV 文件。FFmpeg 日志: " + getLastLogSummary();
            log.error(msg);
        }
        return new CaptureRequest.CaptureResult(
                hasVideo ? session.getVideoPath() : null,
                hasAudio ? session.getAudioPath() : null,
                durationSec,
                success,
                msg
        );
    }

    // Decode a short sample of each required stream to reject header-only output.
    private boolean canDecodeOutputs(CaptureRequest.CaptureSession session) {
        Process check = null;
        try {
            check = new ProcessBuilder(config.getFfmpegPath(), "-nostdin", "-v", "error",
                    "-xerror", "-abort_on", "empty_output_stream",
                    "-i", session.getVideoPath().toString(), "-i", session.getAudioPath().toString(),
                    "-map", "0:v:0", "-map", "0:a:0", "-map", "1:a:0",
                    "-t", "0.5", "-f", "null", "-")
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            return check.waitFor(8, TimeUnit.SECONDS) && check.exitValue() == 0;
        } catch (IOException ex) {
            log.warn("Cannot verify captured media", ex);
            return false;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            if (check != null && check.isAlive()) {
                check.destroyForcibly();
            }
        }
    }

    @Override
    public synchronized boolean isRecording() {
        return activeSession != null;
    }

    /**
     * Builds the multi-output FFmpeg CLI argument list cleanly for unit testing and execution.
     */
    public static List<String> buildFfmpegCommand(String ffmpegExecutable, CaptureRequest request,
                                                  Path videoOut, Path audioOut) {
        return buildFfmpegCommand(ffmpegExecutable, request, videoOut, audioOut, false);
    }

    /**
     * Builds the FFmpeg CLI argument list, optionally splitting the live DirectShow webcam stream
     * to a low-latency MJPEG stdout pipe ({@code pipe:1}) so the UI displays the user's face during recording
     * without opening the DirectShow device twice.
     */
    public static List<String> buildFfmpegCommand(String ffmpegExecutable, CaptureRequest request,
                                                  Path videoOut, Path audioOut,
                                                  boolean enableCameraPreviewPipe) {
        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpegExecutable);
        cmd.add("-y");

        boolean useCam = (request.getCaptureMode() == CaptureMode.SCREEN_CAM_MIC
                || request.getCaptureMode() == CaptureMode.SCREEN_CAM_SILENT)
                && request.getCameraDevice() != null && !request.getCameraDevice().isBlank();
        boolean useMic = (request.getCaptureMode() == CaptureMode.SCREEN_CAM_MIC
                || request.getCaptureMode() == CaptureMode.SCREEN_MIC)
                && request.getAudioDevice() != null && !request.getAudioDevice().isBlank();
        boolean emitPreviewPipe = useCam && enableCameraPreviewPipe;

        int audioInputIdx = useCam ? 1 : 0;
        if (useCam) {
            cmd.add("-f");
            cmd.add("dshow");
            cmd.addAll(List.of("-probesize","32","-analyzeduration","0","-rtbufsize","64M","-thread_queue_size","16"));
            cmd.add("-i");
            cmd.add("video=" + request.getCameraDevice());

        }

        if (useMic) {
            cmd.addAll(List.of("-audio_buffer_size","100"));
            cmd.add("-f");
            cmd.add("dshow");
            cmd.addAll(List.of("-probesize","32","-analyzeduration","0","-rtbufsize","64M","-thread_queue_size","16"));
            cmd.add("-i");
            cmd.add("audio=" + request.getAudioDevice());
        } else {
            // Bound the synthetic audio clock to real time, including the WAV output.
            cmd.add("-re");
            cmd.add("-f");
            cmd.add("lavfi");
            cmd.add("-i");
            cmd.add("anullsrc=channel_layout=mono:sample_rate=16000");
        }

        // Open the desktop last so hardware initialization cannot stall its first frames.
        cmd.addAll(List.of("-f", "gdigrab", "-probesize", "32", "-analyzeduration", "0",
                "-thread_queue_size", "16", "-framerate", String.valueOf(request.getFps()), "-i", "desktop"));
        String fps = "fps=" + request.getFps();
        String screen = "[" + (audioInputIdx + 1) + ":v]" + fps + ",scale="
                + (request.isHighDefinition() ? "trunc(iw/2)*2:trunc(ih/2)*2" : "1280:-2");
        String filterComplex;
        if (emitPreviewPipe) {
            filterComplex = screen
                    + "[scr];[0:v]split=2[cam_rec_in][cam_prev_in];"
                    + "[cam_rec_in]" + fps + ",scale=" + (request.isHighDefinition() ? 320 : 240) + ":-2[cam];"
                    + "[scr][cam]overlay=W-w-20:H-h-20[v];"
                    + "[cam_prev_in]" + fps + ",scale=640:-2[cam_prev]";
        } else if (useCam) {
            String overlay = "[scr];[0:v]" + fps + ",scale=" + (request.isHighDefinition() ? 320 : 240)
                    + ":-2[cam];[scr][cam]overlay=W-w-20:H-h-20";
            filterComplex = screen + overlay + "[v]";
        } else {
            filterComplex = screen + "[v]";
        }
        cmd.addAll(List.of("-filter_complex", filterComplex));
        String videoMap = "[v]";
        // Output 1: MP4 meeting recording
        cmd.add("-map");
        cmd.add(videoMap);
        cmd.add("-map");
        cmd.add(audioInputIdx + ":a");
        cmd.add("-c:v");
        cmd.add("libx264");
        cmd.add("-preset");
        cmd.add("ultrafast");
        cmd.addAll(List.of("-threads", "4", "-tune", "zerolatency"));
        cmd.add("-pix_fmt");
        cmd.add("yuv420p");
        cmd.add("-c:a");
        cmd.add("aac");
        cmd.add("-movflags");
        cmd.add("+faststart");
        cmd.add(videoOut.toAbsolutePath().toString());

        // Output 2: 16kHz mono PCM WAV audio for Whisper transcription
        cmd.add("-map");
        cmd.add(audioInputIdx + ":a");
        cmd.add("-ac");
        cmd.add("1");
        cmd.add("-ar");
        cmd.add("16000");
        cmd.add("-c:a");
        cmd.add("pcm_s16le");
        cmd.add(audioOut.toAbsolutePath().toString());

        // Output 3 (optional): Live MJPEG webcam preview stream on stdout pipe:1
        if (emitPreviewPipe) {
            cmd.addAll(List.of(
                    "-map", "[cam_prev]",
                    "-f", "image2pipe",
                    "-vcodec", "mjpeg",
                    "-q:v", "5",
                    "-an",
                    "pipe:1"
            ));
        }

        return cmd;
    }

    /**
     * Generates a valid 16kHz 16-bit mono PCM WAV file when FFmpeg is absent.
     */
    public static void writeSilentWavFile(Path path, int seconds) throws IOException {
        int sampleRate = 16000;
        int channels = 1;
        int bitsPerSample = 16;
        int clampedSec = Math.max(1, seconds);
        int dataSize = sampleRate * channels * (bitsPerSample / 8) * clampedSec;
        int byteRate = sampleRate * channels * (bitsPerSample / 8);

        ByteArrayOutputStream baos = new ByteArrayOutputStream(44 + dataSize);
        try (DataOutputStream out = new DataOutputStream(baos)) {
            out.writeBytes("RIFF");
            writeLittleEndianInt(out, 36 + dataSize);
            out.writeBytes("WAVE");
            out.writeBytes("fmt ");
            writeLittleEndianInt(out, 16);
            writeLittleEndianShort(out, (short) 1);
            writeLittleEndianShort(out, (short) channels);
            writeLittleEndianInt(out, sampleRate);
            writeLittleEndianInt(out, byteRate);
            writeLittleEndianShort(out, (short) (channels * (bitsPerSample / 8)));
            writeLittleEndianShort(out, (short) bitsPerSample);
            out.writeBytes("data");
            writeLittleEndianInt(out, dataSize);
            out.write(new byte[dataSize]);
        }
        Files.write(path, baos.toByteArray());
    }

    private static void writeLittleEndianInt(DataOutputStream out, int val) throws IOException {
        out.write(val & 0xFF);
        out.write((val >> 8) & 0xFF);
        out.write((val >> 16) & 0xFF);
        out.write((val >> 24) & 0xFF);
    }

    private static void writeLittleEndianShort(DataOutputStream out, short val) throws IOException {
        out.write(val & 0xFF);
        out.write((val >> 8) & 0xFF);
    }

    private String getLastLogSummary() {
        synchronized (recentLogs) {
            if (recentLogs.isEmpty()) {
                return "(无日志)";
            }
            return String.join(" | ", recentLogs);
        }
    }
}
