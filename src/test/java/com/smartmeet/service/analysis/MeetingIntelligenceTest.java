package com.smartmeet.service.analysis;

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
import com.smartmeet.service.AuthService;
import com.smartmeet.service.MinutesService;
import com.smartmeet.service.hardware.MeetingBookmark;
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
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MeetingIntelligenceTest {

    @TempDir
    Path tempDir;

    private AuthService authService;
    private MeetingDao meetingDao;
    private MinutesService minutesService;

    @BeforeEach
    void setUp() throws SQLException {
        TestDatabaseSupport.initFreshH2Database();
        AppConfig.getInstance().set("export.outputDir", tempDir.resolve("exports").toString());
        authService = new AuthService();
        meetingDao = new MeetingDao();
        minutesService = new MinutesService(new MinutesDao(), AppConfig.getInstance());
    }

    @AfterEach
    void tearDown() {
        DataSourceManager.getInstance().close();
    }

    @Test
    void structuredExtractorExtractsSummaryActionsDecisionsBookmarksAndKeywords() {
        String transcript = ""
                + "本次 架构评审与性能复盘会重点复盘了 FFmpeg 摄像头画中画采集与 Whisper 离线转写链路。\n"
                + "团队一致决定采用单进程 DirectShow 管道输出 MP4、WAV 与实时预览帧，避免 Windows 外设独占报错。\n"
                + "由张伟负责周五前完成 FFmpeg 摄像头画中画联调与性能回归；由李娜负责优化前端智能洞察卡片展示。\n"
                + "会议最终确定保留 120 天课件年卡默认口径，同时支持会员中心一键切换 365 天自然年顺延规则。\n"
                + "\n"
                + "【会议实时打点】\n"
                + "[00:14][重点] DirectShow 单进程 split 管道成功消除摄像头占用冲突\n"
                + "[00:42][待办] 由王芳跟进补充 JUnit 5 回归测试并核对 HTML 报告导出\n"
                + "[01:08][决议] 采用本地 faster-whisper 离线引擎作为默认转录通道\n"
                + "[01:02:15][重点] 现场演示增加 Ctrl+K 快捷命令台与 OOP 架构透视";

        StructuredMinutesExtractor extractor = new StructuredMinutesExtractor();
        MeetingInsightReport report = extractor.analyzeText("架构评审与性能复盘会", transcript);

        assertFalse(report.isEmpty());
        assertTrue(report.getCharacterCount() > 100);
        assertTrue(report.getWordCount() > 50);
        assertFalse(report.getExecutiveSummary().isEmpty());
        assertTrue(report.getExecutiveSummary().size() <= 3);

        // Live bookmarks + semantic action items + decisions
        assertEquals(4, report.getBookmarkCount());
        assertTrue(report.getDecisionCount() >= 2);
        assertTrue(report.getActionItemCount() >= 3);

        boolean hasBookmarkAction = report.getActionItems().stream()
                .anyMatch(item -> "00:42".equals(item.getTimestamp()) && "王芳".equals(item.getOwner()));
        assertTrue(hasBookmarkAction, "Expected timestamped action bookmark with inferred owner '王芳'");

        boolean hasNanAction = report.getActionItems().stream()
                .anyMatch(item -> "张伟".equals(item.getOwner())
                        && item.getPriority() == MeetingInsightReport.Priority.HIGH);
        assertTrue(hasNanAction, "Expected high-priority action item assigned to '张伟'");

        boolean hasHourBookmark = report.getTimelineEvents().stream()
                .anyMatch(ev -> "01:02:15".equals(ev.getTimestamp()) && ev.isExplicitTimestamp());
        assertTrue(hasHourBookmark, "Expected HH:MM:SS bookmark parsed cleanly");

        assertFalse(report.getTopKeywords().isEmpty());
        assertTrue(report.getTopKeywords().get(0).getCount() >= 1);
        assertEquals(1.0, report.getTopKeywords().get(0).getRatio(), 0.001);

        // Immutability check
        assertThrows(UnsupportedOperationException.class, () -> report.getActionItems().clear());
        assertThrows(UnsupportedOperationException.class, () -> report.getTimelineEvents().clear());
    }

    @Test
    void emptyAndNullTranscriptProduceSafeEmptyReport() {
        StructuredMinutesExtractor extractor = new StructuredMinutesExtractor();

        MeetingInsightReport nullReport = extractor.analyze(null);
        assertTrue(nullReport.isEmpty());
        assertEquals(0, nullReport.getCharacterCount());
        assertEquals("0 分钟", nullReport.getFormattedReadingTime());
        assertTrue(nullReport.getExecutiveSummary().isEmpty());
        assertTrue(nullReport.getActionItems().isEmpty());
        assertTrue(nullReport.getTimelineEvents().isEmpty());

        MeetingInsightReport blankReport = extractor.analyzeText("空会议", "   \n\t  ");
        assertTrue(blankReport.isEmpty());
        assertEquals("空会议", blankReport.getMeetingTitle());
    }

    @Test
    void mergeBookmarksAndPersistPreservesLiveBookmarksAcrossRetranscription() throws Exception {
        AbstractUser host = authService.register("intel_user", "123456", "洞察用户", "intel@test.com",
                UserType.VIP, MembershipTier.MONTHLY);

        Path wav = tempDir.resolve("meeting.wav");
        Files.writeString(wav, "dummy-wav-content");

        MeetingRecord rec = new MeetingRecord();
        rec.setMeetingCode("MT20261220001");
        rec.setHostUserId(host.getId());
        rec.setTitle("摄像头与 AI 洞察联调会");
        rec.setAudioPath(wav.toString());
        rec.setCaptureMode("SCREEN_CAM_MIC");
        rec.setDurationSec(240);
        rec.setStatus(MeetingStatus.FINISHED);
        rec.setStartedAt(LocalDateTime.now());
        meetingDao.insert(rec);

        List<String> bookmarks = List.of(
                new MeetingBookmark(14, MeetingBookmark.BookmarkType.HIGHLIGHT, "自拍镜像已开启").toMinutesLine(),
                new MeetingBookmark(55, MeetingBookmark.BookmarkType.ACTION, "由李娜完成纪要导出测试").toMinutesLine()
        );

        TranscriptionStrategy firstPass = new TranscriptionStrategy() {
            @Override
            public String getEngineType() {
                return "LOCAL_WHISPER";
            }

            @Override
            public TranscriptionResult transcribe(Path mediaFile) {
                return new TranscriptionResult(
                        "本次联调确认摄像头预览正常，决定采用离线 Whisper 转录。",
                        "faster-whisper(base/cpu)", false, "首次转录成功"
                );
            }
        };

        MinutesService.MinutesTranscriptionOutcome out1 = minutesService.transcribeAndSave(rec, firstPass, bookmarks);
        assertTrue(out1.getMinutes().getContent().contains(MinutesService.BOOKMARKS_SECTION_HEADER));
        assertTrue(out1.getMinutes().getContent().contains("[00:14][重点] 自拍镜像已开启"));
        assertTrue(out1.getMinutes().getContent().contains("[00:55][待办] 由李娜完成纪要导出测试"));

        // Re-transcribing without passing new bookmarks must preserve existing live bookmarks
        TranscriptionStrategy secondPass = new TranscriptionStrategy() {
            @Override
            public String getEngineType() {
                return "OPENAI_API";
            }

            @Override
            public TranscriptionResult transcribe(Path mediaFile) {
                return new TranscriptionResult(
                        "云端重转录文本：最终决定保留五级降级策略并上线可视化报告。",
                        "whisper-1", false, "重转录成功"
                );
            }
        };

        MinutesService.MinutesTranscriptionOutcome out2 = minutesService.transcribeAndSave(rec, secondPass);
        assertTrue(out2.getMinutes().getContent().contains("云端重转录文本"));
        assertTrue(out2.getMinutes().getContent().contains("[00:14][重点] 自拍镜像已开启"));
        assertTrue(out2.getMinutes().getContent().contains("[00:55][待办] 由李娜完成纪要导出测试"));

        assertTrue(minutesService.findMeetingIdsWithMinutes(host).contains(rec.getId()));
    }

    @Test
    void htmlReportExporterProducesSelfContainedEscapedHtmlAndMinutesServiceExportsHtml() throws Exception {
        assertEquals("&lt;script&gt;alert(&quot;x&quot; &amp; &#39;y&#39;)&lt;/script&gt;",
                HtmlReportExporter.escapeHtml("<script>alert(\"x\" & 'y')</script>"));

        MeetingMinutes minutes = new MeetingMinutes();
        minutes.setMeetingId(99L);
        minutes.setMeetingCode("MT-HTML-01");
        minutes.setMeetingTitle("安全测试 <script>alert(1)</script> 会议");
        minutes.setEngineType("LOCAL_WHISPER");
        minutes.setMeetingStartedAt(LocalDateTime.of(2026, 12, 20, 10, 30, 0));
        minutes.setContent(""
                + "本次会议确认上线 HTML 可视化纪要报告，由张伟负责周五前交付正式版本。\n"
                + "会议决定采用离线单文件导出，无需联网即可打印存档。\n\n"
                + "【会议实时打点】\n"
                + "[00:25][决议] 确认输出暗色与打印双主题 HTML 报告");

        Path htmlPath = minutesService.exportMinutes(minutes, tempDir.resolve("brief.html"),
                MinutesService.ExportFormat.HTML);
        assertTrue(Files.exists(htmlPath));
        String html = Files.readString(htmlPath, StandardCharsets.UTF_8);

        assertTrue(html.startsWith("<!DOCTYPE html>"));
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(html.contains("<script>alert(1)</script>"));
        assertTrue(html.contains("MT-HTML-01"));
        assertTrue(html.contains("核心摘要"));
        assertTrue(html.contains("待办行动项清单"));
        assertTrue(html.contains("00:25"));
        assertTrue(html.contains("toggleTheme()"));
    }

    @Test
    void customStagePipelineValidatesEmptyStageList() {
        assertThrows(IllegalArgumentException.class,
                () -> new StructuredMinutesExtractor(Collections.emptyList()));

        InsightExtractionStage customStage = new InsightExtractionStage() {
            @Override
            public String getStageName() {
                return "CustomSummaryStage";
            }

            @Override
            public void extract(AnalysisContext context, MeetingInsightReport.Builder builder) {
                builder.addSummarySentence("自定义策略摘要：" + context.getTitle());
            }
        };

        MinutesAnalyzer customAnalyzer = new StructuredMinutesExtractor(List.of(customStage));
        MeetingInsightReport report = customAnalyzer.analyzeText("策略扩展验证", "测试正文内容。");
        assertEquals(List.of("自定义策略摘要：策略扩展验证"), report.getExecutiveSummary());
    }
}
