package com.smartmeet.service;

import com.smartmeet.config.AppConfig;
import com.smartmeet.dao.MinutesDao;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MeetingMinutes;
import com.smartmeet.model.MeetingRecord;
import com.smartmeet.service.analysis.AnalysisContext;
import com.smartmeet.service.analysis.HtmlReportExporter;
import com.smartmeet.service.analysis.MeetingInsightReport;
import com.smartmeet.service.analysis.MinutesAnalyzer;
import com.smartmeet.service.analysis.StructuredMinutesExtractor;
import com.smartmeet.service.transcription.TranscriptionFactory;
import com.smartmeet.service.transcription.TranscriptionResult;
import com.smartmeet.service.transcription.TranscriptionStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Manages meeting minutes transcription, persistence, structured AI analysis,
 * live bookmark merging, keyword highlighting search, and MD/TXT/HTML export.
 */
public class MinutesService {
    private static final Logger log = LoggerFactory.getLogger(MinutesService.class);
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final String BOOKMARKS_SECTION_HEADER = "【会议实时打点】";

    private final MinutesDao minutesDao;
    private final AppConfig config;
    private final MinutesAnalyzer minutesAnalyzer;
    private final HtmlReportExporter htmlReportExporter;

    public MinutesService(MinutesDao minutesDao, AppConfig config, MinutesAnalyzer minutesAnalyzer) {
        this.minutesDao = minutesDao;
        this.config = config;
        this.minutesAnalyzer = minutesAnalyzer != null ? minutesAnalyzer : new StructuredMinutesExtractor();
        this.htmlReportExporter = new HtmlReportExporter();
    }

    public MinutesService(MinutesDao minutesDao, AppConfig config) {
        this(minutesDao, config, new StructuredMinutesExtractor());
    }

    public MinutesService() {
        this(new MinutesDao(), AppConfig.getInstance(), new StructuredMinutesExtractor());
    }

    public MinutesAnalyzer getMinutesAnalyzer() {
        return minutesAnalyzer;
    }

    public MeetingInsightReport analyzeMinutes(MeetingMinutes minutes) {
        return minutesAnalyzer.analyze(minutes);
    }

    public MinutesTranscriptionOutcome transcribeAndSave(MeetingRecord meeting, String modeOverride) throws IOException {
        return transcribeAndSave(meeting, modeOverride, Collections.emptyList());
    }

    public MinutesTranscriptionOutcome transcribeAndSave(MeetingRecord meeting, String modeOverride,
                                                         List<String> bookmarkLines) throws IOException {
        TranscriptionStrategy strategy = (modeOverride != null && !modeOverride.isBlank())
                ? TranscriptionFactory.createByMode(modeOverride, config)
                : TranscriptionFactory.create(config);
        return transcribeAndSave(meeting, strategy, bookmarkLines);
    }

    public MinutesTranscriptionOutcome transcribeAndSave(MeetingRecord meeting, TranscriptionStrategy strategy) throws IOException {
        return transcribeAndSave(meeting, strategy, Collections.emptyList());
    }

    public MinutesTranscriptionOutcome transcribeAndSave(MeetingRecord meeting, TranscriptionStrategy strategy,
                                                         List<String> bookmarkLines) throws IOException {
        if (meeting == null || meeting.getId() == null) {
            throw new IllegalArgumentException("无效的会议记录");
        }
        Path mediaFile = resolveBestMediaFile(meeting);
        if (mediaFile == null) {
            throw new IOException("该会议缺少可用的音视频文件，无法执行 Whisper 转录。");
        }
        TranscriptionResult result = strategy.transcribe(mediaFile);
        Optional<MeetingMinutes> previous = minutesDao.findByMeetingId(meeting.getId());
        String priorBookmarkSection = null;
        if (previous.isPresent()) {
            if (result.isFallbackUsed() || result.getText() == null || result.getText().isBlank()) {
                return new MinutesTranscriptionOutcome(previous.get(), "未识别到有效语音，原纪要已保留。", true);
            }
            priorBookmarkSection = extractBookmarkSection(previous.get().getContent());
            Path dir = Paths.get(config.getExportOutputDir(), "history");
            Files.createDirectories(dir);
            Path snapshot = Files.createTempFile(dir, "meeting-" + meeting.getId() + "-", ".md");
            exportMinutes(previous.get(), snapshot, ExportFormat.MARKDOWN);
        }

        String finalContent = mergeBookmarksIntoContent(result.getText(), bookmarkLines);
        if ((bookmarkLines == null || bookmarkLines.isEmpty())
                && priorBookmarkSection != null
                && !finalContent.contains(BOOKMARKS_SECTION_HEADER)) {
            finalContent = finalContent.isBlank()
                    ? priorBookmarkSection
                    : finalContent + "\n\n" + priorBookmarkSection;
        }

        MeetingMinutes saved = saveMinutes(meeting.getId(), finalContent, result.getEngineType());
        log.info("Saved meeting minutes for meetingId={} via {}", meeting.getId(), result.getEngineType());
        return new MinutesTranscriptionOutcome(saved, result.getNotice(), result.isFallbackUsed());
    }

    /**
     * Appends live meeting bookmark lines (e.g. {@code [00:14][重点] ...}) cleanly beneath the transcript
     * so they are preserved in persistence and parsed into the structured intelligence timeline.
     */
    public static String mergeBookmarksIntoContent(String transcriptText, List<String> bookmarkLines) {
        String base = transcriptText == null ? "" : transcriptText.trim();
        if (bookmarkLines == null || bookmarkLines.isEmpty()) {
            return base;
        }
        List<String> cleaned = new ArrayList<>();
        for (String line : bookmarkLines) {
            if (line != null && !line.isBlank()) {
                cleaned.add(line.trim());
            }
        }
        if (cleaned.isEmpty()) {
            return base;
        }
        StringBuilder sb = new StringBuilder();
        if (!base.isEmpty()) {
            sb.append(base).append("\n\n");
        }
        sb.append(BOOKMARKS_SECTION_HEADER).append('\n');
        for (int i = 0; i < cleaned.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(cleaned.get(i));
        }
        return sb.toString();
    }

    private static String extractBookmarkSection(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        int idx = content.indexOf(BOOKMARKS_SECTION_HEADER);
        if (idx < 0) {
            return null;
        }
        String section = content.substring(idx).trim();
        return section.isEmpty() ? null : section;
    }

    public MeetingMinutes saveMinutes(long meetingId, String content, String engineType) {
        String cleanContent = content == null ? "" : content.trim();
        MeetingMinutes minutes = new MeetingMinutes();
        minutes.setMeetingId(meetingId);
        minutes.setContent(cleanContent);
        minutes.setEngineType(engineType == null || engineType.isBlank() ? "MANUAL" : engineType);
        minutes.setKeywords(extractKeywords(cleanContent, 6));
        minutesDao.upsert(minutes);
        return minutesDao.findByMeetingId(meetingId).orElse(minutes);
    }

    public Optional<MeetingMinutes> findByMeetingId(long meetingId) {
        return minutesDao.findByMeetingId(meetingId);
    }

    public Set<Long> findMeetingIdsWithMinutes(AbstractUser currentUser) {
        Long scopeUserId = (currentUser != null && currentUser.canAccessAdminPanel())
                ? null
                : (currentUser != null ? currentUser.getId() : null);
        return minutesDao.findMeetingIdsWithMinutes(scopeUserId);
    }

    public List<MeetingMinutes> search(AbstractUser currentUser, String keyword) {
        Long scopeUserId = (currentUser != null && currentUser.canAccessAdminPanel())
                ? null
                : (currentUser != null ? currentUser.getId() : null);
        if (keyword == null || keyword.trim().isEmpty()) {
            return minutesDao.findAll(scopeUserId);
        }
        return minutesDao.searchByKeyword(scopeUserId, keyword.trim());
    }

    /**
     * Splits content into normal and highlighted spans for JavaFX TextFlow rendering.
     */
    public static List<TextSpan> splitHighlightSpans(String text, String keyword) {
        List<TextSpan> spans = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return spans;
        }
        if (keyword == null || keyword.trim().isEmpty()) {
            spans.add(new TextSpan(text, false));
            return spans;
        }

        String[] terms = keyword.trim().split("\\s+");
        String patternStr = java.util.Arrays.stream(terms)
                .filter(s -> !s.isEmpty())
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
        if (patternStr.isEmpty()) {
            spans.add(new TextSpan(text, false));
            return spans;
        }

        Pattern p = Pattern.compile(patternStr, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        Matcher m = p.matcher(text);
        int cursor = 0;
        while (m.find()) {
            if (m.start() > cursor) {
                spans.add(new TextSpan(text.substring(cursor, m.start()), false));
            }
            spans.add(new TextSpan(text.substring(m.start(), m.end()), true));
            cursor = m.end();
        }
        if (cursor < text.length()) {
            spans.add(new TextSpan(text.substring(cursor), false));
        }
        return spans;
    }

    /**
     * Produces a short preview snippet centered around the first keyword hit.
     */
    public static String buildSnippet(String content, String keyword, int radius) {
        if (content == null || content.isEmpty()) {
            return "";
        }
        String singleLine = content.replaceAll("\\s+", " ").trim();
        if (keyword == null || keyword.trim().isEmpty()) {
            int maxLen = Math.max(20, radius * 2);
            return singleLine.length() <= maxLen ? singleLine : singleLine.substring(0, maxLen) + "...";
        }
        String firstTerm = keyword.trim().split("\\s+")[0];
        int idx = singleLine.toLowerCase(Locale.ROOT).indexOf(firstTerm.toLowerCase(Locale.ROOT));
        if (idx < 0) {
            int maxLen = Math.max(20, radius * 2);
            return singleLine.length() <= maxLen ? singleLine : singleLine.substring(0, maxLen) + "...";
        }
        int start = Math.max(0, idx - radius);
        int end = Math.min(singleLine.length(), idx + firstTerm.length() + radius);
        String prefix = start > 0 ? "..." : "";
        String suffix = end < singleLine.length() ? "..." : "";
        return prefix + singleLine.substring(start, end) + suffix;
    }

    /**
     * Offline bilingual keyword extraction powered by {@link AnalysisContext} for database indexing
     * and quick tag browsing.
     */
    public static String extractKeywords(String text, int maxKeywords) {
        if (text == null || text.isBlank() || maxKeywords <= 0) {
            return "";
        }
        Map<String, Integer> freq = AnalysisContext.computeTokenFrequencies(text);
        Set<String> picked = new HashSet<>();
        List<String> result = new ArrayList<>();
        for (String key : freq.keySet()) {
            if (picked.add(key.toLowerCase(Locale.ROOT))) {
                result.add(key);
            }
            if (result.size() >= maxKeywords) {
                break;
            }
        }
        return String.join(", ", result);
    }

    public Path exportMinutes(MeetingMinutes minutes, Path targetFile, ExportFormat format) throws IOException {
        if (minutes == null) {
            throw new IllegalArgumentException("请选择要导出的会议纪要");
        }
        ExportFormat safeFormat = format == null ? ExportFormat.MARKDOWN : format;
        Path dest = targetFile;
        if (dest == null) {
            Path dir = Paths.get(config.getExportOutputDir()).toAbsolutePath();
            Files.createDirectories(dir);
            String baseName = (minutes.getMeetingCode() != null ? minutes.getMeetingCode() : "minutes_" + minutes.getMeetingId());
            dest = dir.resolve(baseName + safeFormat.getExtension());
        } else if (dest.getParent() != null) {
            Files.createDirectories(dest.getParent());
        }

        String formatted;
        if (safeFormat == ExportFormat.HTML) {
            MeetingInsightReport report = analyzeMinutes(minutes);
            formatted = htmlReportExporter.render(minutes, report);
        } else if (safeFormat == ExportFormat.MARKDOWN) {
            formatted = renderMarkdown(minutes);
        } else {
            formatted = renderPlainText(minutes);
        }
        Files.writeString(dest, formatted, StandardCharsets.UTF_8);
        return dest;
    }

    private String renderMarkdown(MeetingMinutes m) {
        String title = m.getMeetingTitle() != null ? m.getMeetingTitle() : "会议纪要";
        String code = m.getMeetingCode() != null ? m.getMeetingCode() : String.valueOf(m.getMeetingId());
        String timeStr = m.getMeetingStartedAt() != null ? m.getMeetingStartedAt().format(TS_FMT) : "-";
        return "# " + title + "\n\n"
                + "- **会议编号**：`" + code + "`\n"
                + "- **会议时间**：" + timeStr + "\n"
                + "- **转录引擎**：" + (m.getEngineType() != null ? m.getEngineType() : "-") + "\n"
                + "- **核心关键词**：" + (m.getKeywords() != null && !m.getKeywords().isBlank() ? m.getKeywords() : "无") + "\n\n"
                + "## 会议纪要正文\n\n"
                + (m.getContent() != null ? m.getContent() : "") + "\n";
    }

    private String renderPlainText(MeetingMinutes m) {
        String title = m.getMeetingTitle() != null ? m.getMeetingTitle() : "会议纪要";
        String code = m.getMeetingCode() != null ? m.getMeetingCode() : String.valueOf(m.getMeetingId());
        String timeStr = m.getMeetingStartedAt() != null ? m.getMeetingStartedAt().format(TS_FMT) : "-";
        return "========================================\n"
                + "会议主题: " + title + "\n"
                + "会议编号: " + code + "\n"
                + "会议时间: " + timeStr + "\n"
                + "转录引擎: " + (m.getEngineType() != null ? m.getEngineType() : "-") + "\n"
                + "关键词:   " + (m.getKeywords() != null ? m.getKeywords() : "无") + "\n"
                + "========================================\n\n"
                + (m.getContent() != null ? m.getContent() : "") + "\n";
    }

    private static Path resolveBestMediaFile(MeetingRecord meeting) {
        if (meeting.getAudioPath() != null && !meeting.getAudioPath().isBlank()) {
            Path audio = Paths.get(meeting.getAudioPath());
            if (Files.exists(audio)) {
                return audio;
            }
        }
        if (meeting.getVideoPath() != null && !meeting.getVideoPath().isBlank()) {
            Path video = Paths.get(meeting.getVideoPath());
            if (Files.exists(video)) {
                return video;
            }
        }
        return null;
    }

    public enum ExportFormat {
        MARKDOWN(".md"),
        TXT(".txt"),
        HTML(".html");

        private final String extension;

        ExportFormat(String extension) {
            this.extension = extension;
        }

        public String getExtension() {
            return extension;
        }
    }

    public static final class TextSpan {
        private final String text;
        private final boolean highlighted;

        public TextSpan(String text, boolean highlighted) {
            this.text = text;
            this.highlighted = highlighted;
        }

        public String getText() {
            return text;
        }

        public boolean isHighlighted() {
            return highlighted;
        }
    }

    public static final class MinutesTranscriptionOutcome {
        private final MeetingMinutes minutes;
        private final String notice;
        private final boolean fallbackUsed;

        public MinutesTranscriptionOutcome(MeetingMinutes minutes, String notice, boolean fallbackUsed) {
            this.minutes = minutes;
            this.notice = notice;
            this.fallbackUsed = fallbackUsed;
        }

        public MeetingMinutes getMinutes() {
            return minutes;
        }

        public String getNotice() {
            return notice;
        }

        public boolean isFallbackUsed() {
            return fallbackUsed;
        }
    }
}
