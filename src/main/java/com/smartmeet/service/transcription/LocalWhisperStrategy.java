package com.smartmeet.service.transcription;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmeet.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Offline Whisper transcription strategy invoking scripts/whisper_transcribe.py via ProcessBuilder.
 */
public class LocalWhisperStrategy implements TranscriptionStrategy {
    private static final Logger log = LoggerFactory.getLogger(LocalWhisperStrategy.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AppConfig config;

    public LocalWhisperStrategy(AppConfig config) {
        this.config = config;
    }

    @Override
    public String getEngineType() {
        return "LOCAL_WHISPER";
    }

    private static FutureTask<String> readAsync(InputStream stream, String threadName) {
        FutureTask<String> task = new FutureTask<>(() -> {
            try (InputStream input = stream) {
                return new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
            }
        });
        Thread thread = new Thread(task, threadName);
        thread.setDaemon(true);
        thread.start();
        return task;
    }

    @Override
    public TranscriptionResult transcribe(Path mediaFile) throws IOException {
        if (mediaFile == null || !Files.exists(mediaFile)) {
            throw new IOException("待转录音视频文件不存在: " + mediaFile);
        }
        Path scriptPath = Paths.get(config.getWhisperLocalScript()).toAbsolutePath();
        if (!Files.exists(scriptPath)) {
            throw new IOException("未找到本地转录脚本: " + scriptPath);
        }

        ProcessBuilder pb = new ProcessBuilder(
                config.getWhisperPythonPath(),
                scriptPath.toString(),
                "--input", mediaFile.toAbsolutePath().toString(),
                "--model", config.getWhisperLocalModel(),
                "--language", config.getWhisperLanguage()
        );
        pb.environment().put("PYTHONIOENCODING", "utf-8");
        pb.environment().put("PYTHONUTF8", "1");

        log.info("Running local Whisper transcription on {}", mediaFile.getFileName());
        Process proc = pb.start();

        // Drain both pipes while waiting so a stalled worker cannot bypass the deadline.
        FutureTask<String> stdout = readAsync(proc.getInputStream(), "whisper-stdout-reader");
        FutureTask<String> stderr = readAsync(proc.getErrorStream(), "whisper-stderr-reader");
        String rawOut;
        try {
            if (!proc.waitFor(5, TimeUnit.MINUTES)) {
                throw new IOException("本地 Whisper 转录超时（超过 5 分钟）");
            }
            rawOut = stdout.get(3, TimeUnit.SECONDS);
            if (rawOut.isEmpty()) {
                throw new IOException("Whisper 脚本无输出，stderr: " + stderr.get(3, TimeUnit.SECONDS));
            }
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("读取 Whisper 输出失败", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("本地 Whisper 转录被中断", e);
        } finally {
            if (proc.isAlive()) {
                proc.destroyForcibly();
            }
        }

        // Parse last JSON line emitted by the script
        String[] lines = rawOut.split("\\r?\\n");
        String jsonLine = lines[lines.length - 1].trim();
        JsonNode root = MAPPER.readTree(jsonLine);

        if (proc.exitValue() != 0 || !root.path("ok").asBoolean(false)) {
            String errMsg = root.path("error").asText("未知转录错误");
            throw new IOException(errMsg);
        }

        String text = root.path("text").asText("").trim();
        String engineLabel = root.path("engine").asText(getEngineType());
        if (engineLabel.length() > 32) {
            engineLabel = getEngineType();
        }
        if (text.isEmpty()) {
            return new TranscriptionResult(
                    "【系统提示】本次会议音轨为静音或未检测到清晰人声，Whisper 未识别到有效语音内容。您可在下方直接编辑补充会议纪要，或重新连接麦克风后再次转录。",
                    engineLabel,
                    true,
                    "未识别到人声，已生成可编辑占位纪要。"
            );
        }
        return new TranscriptionResult(text, engineLabel, false, "本地 Whisper 离线转录完成。");
    }
}
