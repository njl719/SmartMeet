package com.smartmeet.service.analysis;

/**
 * Single-responsibility stage in the composable meeting intelligence extraction pipeline.
 */
public interface InsightExtractionStage {

    /**
     * Descriptive stage name for diagnostics and OOP pipeline inspection.
     */
    String getStageName();

    /**
     * Extracts structured insights from {@code context} and populates {@code builder}.
     */
    void extract(AnalysisContext context, MeetingInsightReport.Builder builder);
}
