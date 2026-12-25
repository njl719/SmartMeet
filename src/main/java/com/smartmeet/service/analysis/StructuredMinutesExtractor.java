package com.smartmeet.service.analysis;

import com.smartmeet.model.MeetingMinutes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Default offline structured meeting intelligence pipeline composing independent
 * {@link InsightExtractionStage} strategies (Bookmarks -> Keywords -> Summary -> Actions -> Decisions).
 */
public class StructuredMinutesExtractor implements MinutesAnalyzer {

    private static final String ENGINE_NAME = "SmartMeet Offline Intelligence Pipeline";

    private final List<InsightExtractionStage> stages;

    public StructuredMinutesExtractor() {
        this(Arrays.asList(
                new BookmarkTimelineExtractor(),
                new KeywordFrequencyExtractor(8),
                new ExecutiveSummaryExtractor(3),
                new ActionItemExtractor(10),
                new DecisionExtractor(8)
        ));
    }

    public StructuredMinutesExtractor(List<InsightExtractionStage> stages) {
        if (stages == null || stages.isEmpty()) {
            throw new IllegalArgumentException("At least one InsightExtractionStage is required");
        }
        this.stages = Collections.unmodifiableList(new ArrayList<>(stages));
    }

    @Override
    public MeetingInsightReport analyze(MeetingMinutes minutes) {
        if (minutes == null) {
            return analyzeText("", "");
        }
        return analyzeText(minutes.getMeetingTitle(), minutes.getContent());
    }

    @Override
    public MeetingInsightReport analyzeText(String title, String content) {
        AnalysisContext context = AnalysisContext.from(title, content);
        MeetingInsightReport.Builder builder = MeetingInsightReport.builder()
                .meetingTitle(context.getTitle())
                .metrics(
                        context.getCharacterCount(),
                        context.getWordCount(),
                        context.getBodySentences().size(),
                        context.estimateReadMinutes()
                )
                .analyzerEngine(ENGINE_NAME);

        for (InsightExtractionStage stage : stages) {
            stage.extract(context, builder);
        }
        return builder.build();
    }

    @Override
    public String getAnalyzerName() {
        return ENGINE_NAME;
    }

    public List<InsightExtractionStage> getStages() {
        return stages;
    }
}
