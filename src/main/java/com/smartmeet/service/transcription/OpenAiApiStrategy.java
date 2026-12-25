package com.smartmeet.service.transcription;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmeet.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

/**
 * Cloud OpenAI (or OpenAI-compatible) Whisper API strategy using JDK 11 HttpClient.
 */
public class OpenAiApiStrategy implements TranscriptionStrategy {
    private static final Logger log = LoggerFactory.getLogger(OpenAiApiStrategy.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AppConfig config;
    private final HttpClient httpClient;

    public OpenAiApiStrategy(AppConfig config) {
        this.config = config;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Override
    public String getEngineType() {
        return "OPENAI_API";
    }

    @Override
    public TranscriptionResult transcribe(Path mediaFile) throws IOException {
        if (mediaFile == null || !Files.exists(mediaFile)) {
            throw new IOException("待上传音视频文件不存在: " + mediaFile);
        }
        String apiKey = config.getWhisperApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IOException("尚未配置 whisper.apiKey，请在 config/config.properties 中填入 API Key 或切换回本地 Whisper 模式。");
        }

        String boundary = "----SmartMeetBoundary" + UUID.randomUUID().toString().replace("-", "");
        byte[] body = buildMultipartBody(boundary, mediaFile, config.getWhisperApiModel(), config.getWhisperLanguage());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(config.getWhisperApiUrl()))
                .timeout(Duration.ofMinutes(3))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        try {
            log.info("Sending {} to Whisper API {}", mediaFile.getFileName(), config.getWhisperApiUrl());
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IOException("Whisper API 调用失败 (HTTP " + response.statusCode() + "): " + response.body());
            }
            JsonNode root = MAPPER.readTree(response.body());
            String text = root.path("text").asText("").trim();
            if (text.isEmpty()) {
                return new TranscriptionResult(
                        "【系统提示】云端 Whisper 接口返回为空（可能为静音片段）。",
                        getEngineType(),
                        true,
                        "API 返回空文本。"
                );
            }
            return new TranscriptionResult(text, getEngineType(), false, "OpenAI Whisper API 转录完成。");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Whisper API 请求被中断", e);
        }
    }

    private static byte[] buildMultipartBody(String boundary, Path mediaFile, String model, String language) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String crlf = "\r\n";

        writeField(out, boundary, "model", model, crlf);
        if (language != null && !language.isBlank()) {
            writeField(out, boundary, "language", language, crlf);
        }
        writeField(out, boundary, "response_format", "json", crlf);

        String fileName = mediaFile.getFileName().toString();
        String mimeType = fileName.toLowerCase().endsWith(".mp4") ? "video/mp4" : "audio/wav";
        out.write(("--" + boundary + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"" + crlf)
                .getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Type: " + mimeType + crlf + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(Files.readAllBytes(mediaFile));
        out.write(crlf.getBytes(StandardCharsets.UTF_8));

        out.write(("--" + boundary + "--" + crlf).getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private static void writeField(ByteArrayOutputStream out, String boundary, String name, String value, String crlf) throws IOException {
        out.write(("--" + boundary + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"" + name + "\"" + crlf + crlf).getBytes(StandardCharsets.UTF_8));
        out.write((value + crlf).getBytes(StandardCharsets.UTF_8));
    }
}
