package com.smartmeet.service.analysis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pipeline stage identifying key decisions and conclusions from transcript prose
 * and appending them alongside explicit live bookmarks in the structured timeline.
 */
public final class DecisionExtractor implements InsightExtractionStage {

    private static final List<String> DECISION_SIGNALS = Arrays.asList(
            "决定", "确定", "达成", "通过", "方案", "采用", "拍板", "一致同意",
            "最终选择", "默认开启", "默认启用", "正式上线", "决议", "结论", "原则上",
            "重新起算", "基础上顺延", "确认",
            "decided", "approved", "agreed", "adopt", "confirmed", "conclusion"
    );

    private final int maxProseDecisions;

    public DecisionExtractor() {
        this(8);
    }

    public DecisionExtractor(int maxProseDecisions) {
        this.maxProseDecisions = Math.max(1, maxProseDecisions);
    }

    @Override
    public String getStageName() {
        return "DecisionExtractor";
    }

    @Override
    public void extract(AnalysisContext context, MeetingInsightReport.Builder builder) {
        Set<String> seen = new HashSet<>();
        for (MeetingInsightReport.TimelineEvent existing : builder.currentTimelineEvents()) {
            seen.add(normalizeKey(existing.getText()));
        }

        int ordinal = 0;
        for (String sentence : context.getBodySentences()) {
            if (ordinal >= maxProseDecisions) {
                break;
            }
            if (sentence.contains("【系统提示】") || sentence.contains("【自动转录待完成】")) {
                continue;
            }
            if (!hasDecisionSignal(sentence)) {
                continue;
            }
            String norm = normalizeKey(sentence);
            if (isDuplicate(norm, seen)) {
                continue;
            }
            seen.add(norm);
            ordinal++;
            String label = String.format("决议 %02d", ordinal);
            builder.addTimelineEvent(new MeetingInsightReport.TimelineEvent(
                    label,
                    MeetingInsightReport.EventType.DECISION,
                    sentence,
                    false
            ));
        }
    }

    public static boolean hasDecisionSignal(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String sig : DECISION_SIGNALS) {
            if (lower.contains(sig)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeKey(String text) {
        return text.replaceAll("[\\s\\p{Punct}，。！？：；、“”‘’（）()\\[\\]]+", "").toLowerCase(Locale.ROOT);
    }

    private static boolean isDuplicate(String norm, Set<String> seen) {
        if (seen.contains(norm)) {
            return true;
        }
        for (String prev : seen) {
            if (prev.length() >= 8 && norm.length() >= 8 && (prev.contains(norm) || norm.contains(prev))) {
                return true;
            }
        }
        return false;
    }
}
