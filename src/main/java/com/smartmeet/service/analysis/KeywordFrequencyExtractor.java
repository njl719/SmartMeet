package com.smartmeet.service.analysis;

import java.util.Map;

/**
 * Pipeline stage ranking the highest-frequency domain and topic keywords for bar chart visualization.
 */
public final class KeywordFrequencyExtractor implements InsightExtractionStage {

    private final int maxKeywords;

    public KeywordFrequencyExtractor() {
        this(8);
    }

    public KeywordFrequencyExtractor(int maxKeywords) {
        this.maxKeywords = Math.max(1, maxKeywords);
    }

    @Override
    public String getStageName() {
        return "KeywordFrequencyExtractor";
    }

    @Override
    public void extract(AnalysisContext context, MeetingInsightReport.Builder builder) {
        Map<String, Integer> freq = context.getTokenFrequencies();
        if (freq.isEmpty()) {
            return;
        }
        int maxCount = 1;
        for (Integer count : freq.values()) {
            if (count > maxCount) {
                maxCount = count;
            }
        }
        int added = 0;
        for (Map.Entry<String, Integer> entry : freq.entrySet()) {
            double ratio = (double) entry.getValue() / (double) maxCount;
            builder.addKeywordStat(new MeetingInsightReport.KeywordStat(entry.getKey(), entry.getValue(), ratio));
            added++;
            if (added >= maxKeywords) {
                break;
            }
        }
    }
}
