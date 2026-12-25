package com.smartmeet.service.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pre-processed immutable analysis context shared across all {@link InsightExtractionStage} components.
 * Performs offline Chinese + English sentence segmentation, bookmark separation, reading-time estimation,
 * and lexicon-assisted bilingual token frequency computation with zero external NLP dependencies.
 */
public final class AnalysisContext {

    private static final Pattern ASCII_TOKEN_PATTERN = Pattern.compile("[A-Za-z][A-Za-z0-9_+#.-]{1,24}");
    private static final Pattern CJK_RUN_PATTERN = Pattern.compile("[\\u4e00-\\u9fa5]{2,}");
    private static final Pattern BOOKMARK_HEADER_PATTERN = Pattern.compile(
            "^\\s*[【\\[]?(?:会议实时打点|实时打点|会议打点记录|Live Bookmarks)[】\\]]?\\s*[:：]?\\s*$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EXPLICIT_BOOKMARK_LINE = Pattern.compile(
            "^\\s*(?:\\[?\\d{1,2}:\\d{2}(?::\\d{2})?\\]?)\\s*(?:\\[(?:重点|待办|决议|备注|高亮|HIGHLIGHT|ACTION|TODO|DECISION)\\]|[★✓◆•\\-])?.*$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TIMESTAMP_PREFIX = Pattern.compile("^\\s*\\[?\\d{1,2}:\\d{2}(?::\\d{2})?\\]?\\s*");
    private static final Pattern SENTENCE_SPLIT = Pattern.compile("[。！？!?\\r\\n]+|(?<=\\.)\\s+(?=[A-Z\\u4e00-\\u9fa5])");

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "我们", "你们", "他们", "大家", "这个", "那个", "这些", "那些", "然后", "因为", "所以",
            "可以", "需要", "进行", "已经", "依然", "今天", "明天", "昨天", "本次", "此次", "当前",
            "相关", "主要", "具体", "基本", "方面", "情况", "时候", "问题不大", "没有", "不是", "就是",
            "还是", "或者", "以及", "并且", "同时", "此外", "随后", "接着", "最后", "首先", "其次",
            "系统提示", "会议实时打点", "实时打点", "自动转录待完成", "重点", "待办", "决议", "备注",
            "关于", "通过", "基于", "针对", "其中", "如果", "虽然", "但是", "避免", "一下", "一些",
            "什么", "怎么", "如何", "是否", "应该", "能够", "正在", "将把", "用于", "作为", "对于",
            "负责", "完成", "确认", "提交", "跟进", "决定", "确定", "安排", "讨论", "开始", "结束",
            "使用", "支持", "实现", "处理", "一致", "同意", "不能", "必须", "务必", "确保", "直接",
            "周一", "周二", "周三", "周四", "周五", "周六", "周日", "本周", "下周", "上午", "下午",
            "the", "and", "for", "with", "that", "this", "from", "have", "will", "are", "was",
            "were", "been", "being", "into", "onto", "about", "after", "before", "should", "could",
            "would", "there", "their", "them", "they", "your", "ours", "also", "just", "only", "very",
            "todo", "note", "http", "https"
    ));

    private static final String CJK_SPLIT_CHARS =
            "的了在是和与对将把从到为以及或但而并也都就才会可能要被给让向由按于中上下前后内外时里等该此其这那个种次条项已未不无非所各每再仍还更最很较太只仅即若如因故则便且着过";
    private static final String BIGRAM_NOISE_CHARS = "责周前后一二三四五六七八九十百千万某本此绝可需由跟提完确决";

    /**
     * Curated Chinese meeting & software engineering domain lexicon sorted longest-first for greedy matching.
     */
    private static final List<String> DOMAIN_LEXICON;

    static {
        List<String> terms = new ArrayList<>(Arrays.asList(
                // 4-char domain & meeting terms
                "会议纪要", "视频会议", "屏幕共享", "离线转写", "离线转录", "语音转写", "语音转录",
                "实时打点", "会员顺延", "顺延算法", "会员权限", "权限控制", "会员充值", "架构重构",
                "架构设计", "面向对象", "多态设计", "策略模式", "工厂模式", "设计模式", "核心模块",
                "连接池", "测试用例", "单元测试", "集成测试", "接口联调", "性能优化", "界面优化",
                "答辩演示", "期末答辩", "现场答辩", "版本发布", "需求评审", "风险评估", "进度对齐",
                "任务分工", "交付节点", "代码审查", "系统部署", "降级策略", "音频采集", "视频录制",
                "全文检索", "关键词检索", "高亮检索", "报告导出", "核心摘要", "关键决议", "行动项",
                "到期时间", "剩余天数", "重新起算", "默认开启", "默认启用", "课程设计", "项目周例会",
                "数据可视化", "画中画", "自拍镜像", "实时预览", "声波仪", "命令面板", "管理员看板",
                // 3-char domain terms
                "摄像头", "麦克风", "数据库", "可视化", "时间轴", "关键词", "准确率", "稳定性",
                "兼容性", "工作台", "客户端", "服务端", "排行榜", "里程碑", "优先级", "满意度",
                // 2-char domain terms
                "会员", "顺延", "算法", "架构", "重构", "联调", "答辩", "演示", "采集", "录制",
                "转录", "转写", "纪要", "检索", "高亮", "导出", "测试", "部署", "评审", "方案",
                "接口", "模块", "优化", "修复", "上线", "设计", "进度", "权限", "订单", "充值",
                "到期", "天数", "断网", "离线", "云端", "硬件", "降级", "静音", "打点", "预算",
                "客户", "产品", "前端", "后端", "模型", "数据", "安全", "文档", "计划", "目标",
                "问题", "风险", "周期", "需求", "封装", "多态", "继承", "回放", "音轨", "画质",
                "同步", "异步", "缓存", "并发", "性能", "异常", "日志", "配置", "备份", "升级",
                "排期", "交付", "验收", "周报", "例会", "复盘", "对齐"
        ));
        terms.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        DOMAIN_LEXICON = Collections.unmodifiableList(terms);
    }

    private final String title;
    private final String rawContent;
    private final List<String> allLines;
    private final List<String> bodySentences;
    private final Map<String, Integer> tokenFrequencies;
    private final int characterCount;
    private final int wordCount;

    private AnalysisContext(String title, String rawContent, List<String> allLines,
                            List<String> bodySentences, Map<String, Integer> tokenFrequencies,
                            int characterCount, int wordCount) {
        this.title = title;
        this.rawContent = rawContent;
        this.allLines = Collections.unmodifiableList(allLines);
        this.bodySentences = Collections.unmodifiableList(bodySentences);
        this.tokenFrequencies = Collections.unmodifiableMap(tokenFrequencies);
        this.characterCount = characterCount;
        this.wordCount = wordCount;
    }

    public static AnalysisContext from(String title, String content) {
        String safeTitle = title == null ? "" : title.trim();
        String safeContent = content == null ? "" : content.trim();

        List<String> allLines = new ArrayList<>();
        StringBuilder proseBuilder = new StringBuilder();
        boolean inBookmarkBlock = false;

        if (!safeContent.isEmpty()) {
            String[] lines = safeContent.split("\\r?\\n");
            for (String rawLine : lines) {
                String trimmed = rawLine.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                allLines.add(trimmed);
                if (BOOKMARK_HEADER_PATTERN.matcher(trimmed).matches()) {
                    inBookmarkBlock = true;
                    continue;
                }
                if (inBookmarkBlock && TIMESTAMP_PREFIX.matcher(trimmed).find()) {
                    continue;
                }
                if (isExplicitBookmarkLine(trimmed)) {
                    continue;
                }
                inBookmarkBlock = false;
                if (proseBuilder.length() > 0) {
                    proseBuilder.append('\n');
                }
                proseBuilder.append(trimmed);
            }
        }

        List<String> sentences = splitIntoSentences(proseBuilder.toString());
        Map<String, Integer> tokenFreq = computeTokenFrequencies(safeContent);
        int charCount = countNonWhitespaceChars(safeContent);
        int wordCount = countBilingualWords(safeContent);

        return new AnalysisContext(safeTitle, safeContent, allLines, sentences, tokenFreq, charCount, wordCount);
    }

    private static boolean isExplicitBookmarkLine(String trimmed) {
        return TIMESTAMP_PREFIX.matcher(trimmed).find() && EXPLICIT_BOOKMARK_LINE.matcher(trimmed).matches();
    }

    private static List<String> splitIntoSentences(String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return result;
        }
        String[] parts = SENTENCE_SPLIT.split(text);
        for (String part : parts) {
            String clean = part.trim()
                    .replaceFirst("^[-*•·\\d]+[.)、\\s]+", "")
                    .trim();
            if (clean.length() >= 4) {
                result.add(clean);
            }
        }
        return result;
    }

    /**
     * Computes ranked bilingual token frequencies from meeting transcript text.
     */
    public static Map<String, Integer> computeTokenFrequencies(String text) {
        if (text == null || text.isBlank()) {
            return Collections.emptyMap();
        }
        // Strip bookmark bracket tags and owner assignment mentions ("由某某负责/跟进...") before counting keywords
        String cleaned = text
                .replaceAll("\\[\\d{1,2}:\\d{2}(?::\\d{2})?\\]", " ")
                .replaceAll("\\[(?:重点|待办|决议|备注|高亮|HIGHLIGHT|ACTION|TODO|DECISION)\\]", " ")
                .replaceAll("【(?:会议实时打点|实时打点|系统提示|自动转录待完成)】", " ")
                .replaceAll("由[\\u4e00-\\u9fa5]{2,4}(?=负责|跟进|完成|确认|提交|推进|核验|牵头)", " ");

        Map<String, Integer> counts = new HashMap<>();
        Map<String, String> canonicalCase = new HashMap<>();

        // 1. Extract ASCII / technical tokens (case-insensitive merge, keep first/uppercase form)
        Matcher asciiMatcher = ASCII_TOKEN_PATTERN.matcher(cleaned);
        while (asciiMatcher.find()) {
            String token = asciiMatcher.group().replaceAll("[.,;:]+$", "");
            if (token.length() < 2) {
                continue;
            }
            String lower = token.toLowerCase(Locale.ROOT);
            if (STOP_WORDS.contains(lower)) {
                continue;
            }
            canonicalCase.merge(lower, token, AnalysisContext::preferRichCase);
            counts.merge(lower, 1, Integer::sum);
        }

        // 2. Extract Chinese domain lexicon matches + segmented chunks
        Matcher cjkMatcher = CJK_RUN_PATTERN.matcher(cleaned);
        List<String> residualFragments = new ArrayList<>();
        while (cjkMatcher.find()) {
            String run = cjkMatcher.group();
            extractChineseRun(run, counts, canonicalCase, residualFragments);
        }

        // 3. Consensus bigram mining for out-of-lexicon Chinese domain terms appearing >= 2 times
        if (!residualFragments.isEmpty()) {
            Map<String, Integer> bigramFreq = new HashMap<>();
            for (String frag : residualFragments) {
                if (frag.length() >= 2 && frag.length() <= 4 && !STOP_WORDS.contains(frag)) {
                    canonicalCase.putIfAbsent(frag, frag);
                    counts.merge(frag, 1, Integer::sum);
                } else if (frag.length() > 4) {
                    for (int i = 0; i <= frag.length() - 2; i++) {
                        String bg = frag.substring(i, i + 2);
                        if (!STOP_WORDS.contains(bg) && !containsBigramNoise(bg)) {
                            bigramFreq.merge(bg, 1, Integer::sum);
                        }
                    }
                }
            }
            for (Map.Entry<String, Integer> entry : bigramFreq.entrySet()) {
                if (entry.getValue() >= 2 && !counts.containsKey(entry.getKey())) {
                    canonicalCase.putIfAbsent(entry.getKey(), entry.getKey());
                    counts.put(entry.getKey(), entry.getValue());
                }
            }
        }

        // Sort deterministically by frequency descending, then lexicon priority / length / key
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> {
            int cmp = Integer.compare(b.getValue(), a.getValue());
            if (cmp != 0) {
                return cmp;
            }
            String ka = canonicalCase.getOrDefault(a.getKey(), a.getKey());
            String kb = canonicalCase.getOrDefault(b.getKey(), b.getKey());
            boolean aAscii = isAscii(ka);
            boolean bAscii = isAscii(kb);
            if (aAscii != bAscii) {
                return aAscii ? -1 : 1;
            }
            int lenCmp = Integer.compare(kb.length(), ka.length());
            return lenCmp != 0 ? lenCmp : ka.compareTo(kb);
        });

        Map<String, Integer> ordered = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : sorted) {
            String display = canonicalCase.getOrDefault(entry.getKey(), entry.getKey());
            ordered.put(display, entry.getValue());
        }
        return ordered;
    }

    private static void extractChineseRun(String run, Map<String, Integer> counts,
                                          Map<String, String> canonicalCase,
                                          List<String> residualFragments) {
        int pos = 0;
        int len = run.length();
        StringBuilder unmatched = new StringBuilder();

        while (pos < len) {
            String matchedTerm = null;
            for (String term : DOMAIN_LEXICON) {
                if (run.startsWith(term, pos)) {
                    matchedTerm = term;
                    break;
                }
            }
            if (matchedTerm != null) {
                flushResidual(unmatched, residualFragments);
                if (!STOP_WORDS.contains(matchedTerm)) {
                    canonicalCase.putIfAbsent(matchedTerm, matchedTerm);
                    counts.merge(matchedTerm, 1, Integer::sum);
                }
                pos += matchedTerm.length();
            } else {
                char ch = run.charAt(pos);
                if (CJK_SPLIT_CHARS.indexOf(ch) >= 0) {
                    flushResidual(unmatched, residualFragments);
                } else {
                    unmatched.append(ch);
                }
                pos++;
            }
        }
        flushResidual(unmatched, residualFragments);
    }

    private static void flushResidual(StringBuilder buf, List<String> out) {
        if (buf.length() >= 2) {
            out.add(buf.toString());
        }
        buf.setLength(0);
    }

    private static String preferRichCase(String existing, String candidate) {
        int existingUpper = countUpper(existing);
        int candidateUpper = countUpper(candidate);
        return candidateUpper > existingUpper ? candidate : existing;
    }

    private static int countUpper(String s) {
        int u = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isUpperCase(s.charAt(i))) {
                u++;
            }
        }
        return u;
    }

    private static boolean containsBigramNoise(String bg) {
        for (int i = 0; i < bg.length(); i++) {
            if (BIGRAM_NOISE_CHARS.indexOf(bg.charAt(i)) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAscii(String s) {
        return !s.isEmpty() && s.charAt(0) < 128;
    }

    private static int countNonWhitespaceChars(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isWhitespace(text.charAt(i))) {
                count++;
            }
        }
        return count;
    }

    private static int countBilingualWords(String text) {
        int cjkChars = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u4e00' && c <= '\u9fa5') {
                cjkChars++;
            }
        }
        int asciiWords = 0;
        Matcher m = ASCII_TOKEN_PATTERN.matcher(text);
        while (m.find()) {
            asciiWords++;
        }
        return cjkChars + asciiWords;
    }

    public String getTitle() {
        return title;
    }

    public String getRawContent() {
        return rawContent;
    }

    public List<String> getAllLines() {
        return allLines;
    }

    public List<String> getBodySentences() {
        return bodySentences;
    }

    public Map<String, Integer> getTokenFrequencies() {
        return tokenFrequencies;
    }

    public int getCharacterCount() {
        return characterCount;
    }

    public int getWordCount() {
        return wordCount;
    }

    public int estimateReadMinutes() {
        if (characterCount == 0) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(wordCount / 260.0));
    }
}
