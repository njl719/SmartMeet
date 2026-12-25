package com.smartmeet.service.analysis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pipeline stage detecting actionable follow-up tasks from transcript prose,
 * inferring responsible owners and priority levels while deduplicating live bookmark tasks.
 */
public final class ActionItemExtractor implements InsightExtractionStage {

    private static final List<String> ACTION_SIGNALS = Arrays.asList(
            "需要", "负责", "完成", "安排", "提交", "修复", "跟进", "确认",
            "落实", "推进", "准备", "整理", "对接", "排查", "补充", "核对",
            "发布", "联调", "演示", "优化", "重构", "待办",
            "todo", "fixme", "action item", "follow up", "assign", "deliver", "deadline"
    );

    private static final List<String> HIGH_PRIORITY_SIGNALS = Arrays.asList(
            "紧急", "立即", "务必", "必须", "尽快", "优先", "重点", "阻塞", "截止",
            "今天", "明天", "周三前", "周四前", "周五前", "答辩", "p0", "urgent", "asap", "blocker"
    );

    private static final List<String> MEDIUM_PRIORITY_SIGNALS = Arrays.asList(
            "负责", "完成", "提交", "修复", "联调", "跟进", "确认", "安排", "上线", "todo", "待办"
    );

    private static final Pattern AT_OWNER_PATTERN = Pattern.compile("@([A-Za-z0-9_\\u4e00-\\u9fa5]{2,12})");
    private static final Pattern BY_OWNER_PATTERN = Pattern.compile(
            "(?:由|指派给|分配给|交给)([\\u4e00-\\u9fa5]{2,4}|[A-Za-z][A-Za-z0-9_]{1,12})(?:负责|跟进|完成|处理|推进|提交|修复|对接|落实)"
    );
    private static final Pattern PREFIX_OWNER_PATTERN = Pattern.compile(
            "(?:^|[，,；;：:\\s])([\\u4e00-\\u9fa5]{2,4}(?:组|团队)?|[A-Za-z][A-Za-z0-9_]{2,12})(?:负责|跟进|主导|牵头|提交|修复)"
    );

    private static final Set<String> NON_OWNER_WORDS = new HashSet<>(Arrays.asList(
            "我们", "你们", "他们", "大家", "各位", "系统", "会议", "项目", "本次", "此次", "随后",
            "接着", "然后", "今天", "明天", "本周", "下周", "周一", "周二", "周三", "周四", "周五",
            "周六", "周日", "上午", "下午", "晚上", "需要", "确认", "完成", "已经", "可以", "必须",
            "务必", "直接", "自动", "默认", "本地", "离线", "现场", "重新", "继续", "尽快", "同步",
            "优先", "全面", "重点", "相关", "具体", "各自", "分别", "进一步", "下一阶段", "下阶段"
    ));

    private final int maxActionItems;

    public ActionItemExtractor() {
        this(10);
    }

    public ActionItemExtractor(int maxActionItems) {
        this.maxActionItems = Math.max(1, maxActionItems);
    }

    @Override
    public String getStageName() {
        return "ActionItemExtractor";
    }

    @Override
    public void extract(AnalysisContext context, MeetingInsightReport.Builder builder) {
        Set<String> existingNormalized = new HashSet<>();
        for (MeetingInsightReport.ActionItem item : builder.currentActionItems()) {
            existingNormalized.add(normalizeKey(item.getDescription()));
        }

        for (String sentence : context.getBodySentences()) {
            if (builder.currentActionItems().size() >= maxActionItems) {
                break;
            }
            if (isSystemNotice(sentence)) {
                continue;
            }
            if (!hasActionSignal(sentence)) {
                continue;
            }
            for (String clause : splitMultiOwnerClauses(sentence)) {
                if (builder.currentActionItems().size() >= maxActionItems) {
                    break;
                }
                if (!hasActionSignal(clause)) {
                    continue;
                }
                String norm = normalizeKey(clause);
                if (isDuplicate(norm, existingNormalized)) {
                    continue;
                }
                existingNormalized.add(norm);
                builder.addActionItem(new MeetingInsightReport.ActionItem(
                        clause,
                        inferOwner(clause),
                        inferPriority(clause),
                        null,
                        "语义提取"
                ));
            }
        }
    }

    private static List<String> splitMultiOwnerClauses(String sentence) {
        String[] parts = sentence.split("[；;]|(?<=[，,])\\s*(?=(?:由|指派给|分配给|@))");
        if (parts.length <= 1) {
            return Arrays.asList(sentence);
        }
        java.util.List<String> valid = new java.util.ArrayList<>();
        for (String part : parts) {
            String clean = part.replaceAll("^[，,\\s]+|[，,\\s]+$", "").trim();
            if (clean.length() >= 6 && hasActionSignal(clean)) {
                valid.add(clean);
            }
        }
        return valid.isEmpty() ? Arrays.asList(sentence) : valid;
    }

    public static boolean hasActionSignal(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String signal : ACTION_SIGNALS) {
            if (lower.contains(signal)) {
                return true;
            }
        }
        return false;
    }

    public static String inferOwner(String text) {
        if (text == null || text.isBlank()) {
            return "待指派";
        }
        Matcher at = AT_OWNER_PATTERN.matcher(text);
        if (at.find() && isValidOwner(at.group(1))) {
            return at.group(1);
        }
        Matcher by = BY_OWNER_PATTERN.matcher(text);
        if (by.find() && isValidOwner(by.group(1))) {
            return by.group(1);
        }
        Matcher prefix = PREFIX_OWNER_PATTERN.matcher(text);
        if (prefix.find() && isValidOwner(prefix.group(1))) {
            return prefix.group(1);
        }
        return "待指派";
    }

    public static MeetingInsightReport.Priority inferPriority(String text) {
        if (text == null || text.isBlank()) {
            return MeetingInsightReport.Priority.NORMAL;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String sig : HIGH_PRIORITY_SIGNALS) {
            if (lower.contains(sig)) {
                return MeetingInsightReport.Priority.HIGH;
            }
        }
        for (String sig : MEDIUM_PRIORITY_SIGNALS) {
            if (lower.contains(sig)) {
                return MeetingInsightReport.Priority.MEDIUM;
            }
        }
        return MeetingInsightReport.Priority.NORMAL;
    }

    private static boolean isValidOwner(String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        String trimmed = candidate.trim();
        if (trimmed.length() < 2 || trimmed.length() > 10) {
            return false;
        }
        if (NON_OWNER_WORDS.contains(trimmed)) {
            return false;
        }
        for (String bad : NON_OWNER_WORDS) {
            if (trimmed.startsWith(bad) || trimmed.endsWith("前") || trimmed.endsWith("后") || trimmed.endsWith("时")) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSystemNotice(String sentence) {
        return sentence.contains("【系统提示】") || sentence.contains("【自动转录待完成】");
    }

    private static String normalizeKey(String text) {
        return text.replaceAll("[\\s\\p{Punct}，。！？：；、“”‘’（）()\\[\\]]+", "").toLowerCase(Locale.ROOT);
    }

    private static boolean isDuplicate(String norm, Set<String> existing) {
        if (existing.contains(norm)) {
            return true;
        }
        for (String prev : existing) {
            if (prev.length() >= 8 && norm.length() >= 8 && (prev.contains(norm) || norm.contains(prev))) {
                return true;
            }
        }
        return false;
    }
}
