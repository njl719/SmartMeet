package com.smartmeet.service.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pipeline stage selecting the top 2-3 highest-information sentences as an executive summary
 * using TF keyword-density scoring, structural cue boosts, and redundancy dampening.
 */
public final class ExecutiveSummaryExtractor implements InsightExtractionStage {

    private static final List<String> SUMMARY_CUES = Arrays.asList(
            "本次会议", "会议重点", "今天讨论", "讨论了", "核心", "主要", "决定", "确定",
            "确认", "达成", "通过", "方案", "完成", "目标", "总结", "结论", "评审", "对齐"
    );

    private final int maxSentences;

    public ExecutiveSummaryExtractor() {
        this(3);
    }

    public ExecutiveSummaryExtractor(int maxSentences) {
        this.maxSentences = Math.max(1, maxSentences);
    }

    @Override
    public String getStageName() {
        return "ExecutiveSummaryExtractor";
    }

    @Override
    public void extract(AnalysisContext context, MeetingInsightReport.Builder builder) {
        List<String> sentences = context.getBodySentences();
        if (sentences.isEmpty()) {
            // Fall back to explicit bookmarks if transcript consists purely of live bookmarks
            List<MeetingInsightReport.TimelineEvent> events = builder.currentTimelineEvents();
            int limit = Math.min(maxSentences, events.size());
            for (int i = 0; i < limit; i++) {
                MeetingInsightReport.TimelineEvent ev = events.get(i);
                builder.addSummarySentence("[" + ev.getTimestamp() + "] " + ev.getText());
            }
            return;
        }

        if (sentences.size() <= maxSentences) {
            for (String s : sentences) {
                builder.addSummarySentence(s);
            }
            return;
        }

        Map<String, Integer> freq = context.getTokenFrequencies();
        List<ScoredSentence> scored = new ArrayList<>();
        int total = sentences.size();

        for (int i = 0; i < total; i++) {
            String sentence = sentences.get(i);
            double score = scoreSentence(sentence, i, total, freq);
            Set<String> matchedTokens = collectSentenceTokens(sentence, freq);
            scored.add(new ScoredSentence(i, sentence, score, matchedTokens));
        }

        // Greedy MMR-style selection to maximize information while avoiding near-duplicate sentences
        List<ScoredSentence> selected = new ArrayList<>();
        List<ScoredSentence> remaining = new ArrayList<>(scored);

        while (selected.size() < maxSentences && !remaining.isEmpty()) {
            ScoredSentence best = null;
            double bestAdjusted = Double.NEGATIVE_INFINITY;
            for (ScoredSentence cand : remaining) {
                double overlapPenalty = maxJaccardOverlap(cand.tokens, selected) * 0.45;
                double adjusted = cand.baseScore * (1.0 - overlapPenalty);
                if (adjusted > bestAdjusted) {
                    bestAdjusted = adjusted;
                    best = cand;
                }
            }
            if (best == null) {
                break;
            }
            selected.add(best);
            remaining.remove(best);
        }

        // Restore chronological meeting order
        selected.sort(Comparator.comparingInt(s -> s.index));
        for (ScoredSentence s : selected) {
            builder.addSummarySentence(s.text);
        }
    }

    private static double scoreSentence(String sentence, int index, int total, Map<String, Integer> freq) {
        String lower = sentence.toLowerCase(Locale.ROOT);
        double keywordSum = 0.0;
        int matched = 0;
        for (Map.Entry<String, Integer> entry : freq.entrySet()) {
            String kw = entry.getKey();
            if (lower.contains(kw.toLowerCase(Locale.ROOT))) {
                keywordSum += Math.log1p(entry.getValue()) * (kw.length() >= 3 ? 1.25 : 1.0);
                matched++;
            }
        }
        // Length normalization so medium-dense informative sentences beat tiny fragments or huge paragraphs
        double lengthFactor = Math.sqrt(Math.max(12, sentence.length()));
        double density = (keywordSum + matched * 0.35) / (lengthFactor * 0.28);

        double positionBoost = 0.0;
        if (index == 0) {
            positionBoost += 0.55;
        } else if (index == total - 1) {
            positionBoost += 0.35;
        }
        if (sentence.length() < 14) {
            positionBoost -= 0.45;
        }

        double cueBoost = 0.0;
        for (String cue : SUMMARY_CUES) {
            if (sentence.contains(cue)) {
                cueBoost += 0.45;
            }
        }
        cueBoost = Math.min(cueBoost, 1.8);

        // Penalize system placeholder notices slightly when real sentences also exist
        double boilerplatePenalty = (sentence.contains("系统提示") || sentence.contains("自动转录待完成")) ? -1.5 : 0.0;

        return density + positionBoost + cueBoost + boilerplatePenalty;
    }

    private static Set<String> collectSentenceTokens(String sentence, Map<String, Integer> freq) {
        Set<String> set = new HashSet<>();
        String lower = sentence.toLowerCase(Locale.ROOT);
        for (String kw : freq.keySet()) {
            if (lower.contains(kw.toLowerCase(Locale.ROOT))) {
                set.add(kw.toLowerCase(Locale.ROOT));
            }
        }
        return set;
    }

    private static double maxJaccardOverlap(Set<String> candidate, List<ScoredSentence> selected) {
        if (candidate.isEmpty() || selected.isEmpty()) {
            return 0.0;
        }
        double max = 0.0;
        for (ScoredSentence s : selected) {
            if (s.tokens.isEmpty()) {
                continue;
            }
            int inter = 0;
            for (String tok : candidate) {
                if (s.tokens.contains(tok)) {
                    inter++;
                }
            }
            int union = candidate.size() + s.tokens.size() - inter;
            if (union > 0) {
                double jaccard = (double) inter / (double) union;
                if (jaccard > max) {
                    max = jaccard;
                }
            }
        }
        return max;
    }

    private static final class ScoredSentence {
        final int index;
        final String text;
        final double baseScore;
        final Set<String> tokens;

        ScoredSentence(int index, String text, double baseScore, Set<String> tokens) {
            this.index = index;
            this.text = text;
            this.baseScore = baseScore;
            this.tokens = tokens;
        }
    }
}
