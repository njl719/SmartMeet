package com.smartmeet.service;

import com.smartmeet.TestDatabaseSupport;
import com.smartmeet.config.AppConfig;
import com.smartmeet.config.DataSourceManager;
import com.smartmeet.dao.MeetingDao;
import com.smartmeet.dao.MinutesDao;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MeetingMinutes;
import com.smartmeet.model.MeetingRecord;
import com.smartmeet.model.MeetingStatus;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.model.UserType;
import com.smartmeet.service.transcription.LocalWhisperStrategy;
import com.smartmeet.service.transcription.OpenAiApiStrategy;
import com.smartmeet.service.transcription.TranscriptionFactory;
import com.smartmeet.service.transcription.TranscriptionResult;
import com.smartmeet.service.transcription.TranscriptionStrategy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MinutesAndTranscriptionTest {

    @TempDir
    Path tempDir;

    private AuthService authService;
    private MeetingDao meetingDao;
    private MinutesService minutesService;

    @BeforeEach
    void setUp() throws SQLException {
        TestDatabaseSupport.initFreshH2Database();
        authService = new AuthService();
        meetingDao = new MeetingDao();
        minutesService = new MinutesService(new MinutesDao(), AppConfig.getInstance());
    }

    @AfterEach
    void tearDown() {
        DataSourceManager.getInstance().close();
    }

    @Test
    void factorySwitchesBetweenLocalWhisperAndOpenAiApiStrategies() {
        AppConfig cfg = AppConfig.getInstance();
        assertInstanceOf(LocalWhisperStrategy.class, TranscriptionFactory.createByMode("LOCAL_WHISPER", cfg));
        assertInstanceOf(OpenAiApiStrategy.class, TranscriptionFactory.createByMode("OPENAI_API", cfg));
    }

    @Test
    void transcribePersistSearchHighlightAndExportFlow() throws Exception {
        AbstractUser user = authService.register("david", "123456", "大卫", "david@test.com", UserType.NORMAL, MembershipTier.NONE);
        AbstractUser admin = authService.register("boss", "123456", "管理员", "boss@test.com", UserType.ADMIN, MembershipTier.YEARLY);

        Path dummyWav = tempDir.resolve("demo.wav");
        Files.writeString(dummyWav, "dummy-audio");

        MeetingRecord rec = new MeetingRecord();
        rec.setMeetingCode("MT20261213001");
        rec.setHostUserId(user.getId());
        rec.setTitle("版本发布进度对齐会");
        rec.setAudioPath(dummyWav.toString());
        rec.setCaptureMode("SCREEN_MIC");
        rec.setDurationSec(180);
        rec.setStatus(MeetingStatus.FINISHED);
        rec.setStartedAt(LocalDateTime.now());
        meetingDao.insert(rec);

        TranscriptionStrategy stubStrategy = new TranscriptionStrategy() {
            @Override
            public String getEngineType() {
                return "LOCAL_WHISPER";
            }

            @Override
            public TranscriptionResult transcribe(Path mediaFile) {
                return new TranscriptionResult(
                        "本次会议重点讨论核心模块架构重构，确认周三前完成 FFmpeg 采集与 Whisper 纪要联调，周五进行版本演示评审。",
                        "faster-whisper(base/cpu)",
                        false,
                        "测试转录成功"
                );
            }
        };

        MinutesService.MinutesTranscriptionOutcome outcome = minutesService.transcribeAndSave(rec, stubStrategy);
        assertFalse(outcome.isFallbackUsed());
        assertNotNull(outcome.getMinutes().getId());
        assertFalse(outcome.getMinutes().getKeywords().isBlank());

        // Keyword search hits
        List<MeetingMinutes> hits = minutesService.search(user, "Whisper");
        assertEquals(1, hits.size());
        assertEquals("MT20261213001", hits.get(0).getMeetingCode());

        assertEquals(1, minutesService.search(user, "架构 评审").size());
        assertTrue(minutesService.search(user, "面向对象 不存在XYZ").isEmpty());
        assertTrue(minutesService.search(user, "%").isEmpty());
        assertTrue(minutesService.search(user, "_").isEmpty());

        // Admin sees global minutes
        assertEquals(1, minutesService.search(admin, "评审").size());
        assertEquals(0, minutesService.search(user, "不存在的关键字XYZ").size());

        // Highlight spans split multi-term matches accurately
        List<MinutesService.TextSpan> spans = MinutesService.splitHighlightSpans(
                "使用 FFmpeg 录制并通过 Whisper 生成纪要", "ffmpeg whisper");
        long highlightedCount = spans.stream().filter(MinutesService.TextSpan::isHighlighted).count();
        assertEquals(2, highlightedCount);

        // Snippet centers around hit
        String snippet = MinutesService.buildSnippet(outcome.getMinutes().getContent(), "Whisper", 10);
        assertTrue(snippet.contains("Whisper"));

        // Export Markdown & TXT
        Path mdFile = minutesService.exportMinutes(hits.get(0), tempDir.resolve("out.md"), MinutesService.ExportFormat.MARKDOWN);
        Path txtFile = minutesService.exportMinutes(hits.get(0), tempDir.resolve("out.txt"), MinutesService.ExportFormat.TXT);
        String mdText = Files.readString(mdFile, StandardCharsets.UTF_8);
        String txtText = Files.readString(txtFile, StandardCharsets.UTF_8);
        assertTrue(mdText.contains("# 版本发布进度对齐会"));
        assertTrue(mdText.contains("Whisper"));
        assertTrue(txtText.contains("会议编号: MT20261213001"));
    }
}
