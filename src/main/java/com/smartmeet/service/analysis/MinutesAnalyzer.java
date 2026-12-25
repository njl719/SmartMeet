package com.smartmeet.service.analysis;

import com.smartmeet.model.MeetingMinutes;

/**
 * Strategy interface for offline structured intelligence extraction over meeting minutes.
 */
public interface MinutesAnalyzer {

    /**
     * Analyzes a persisted {@link MeetingMinutes} entity.
     */
    MeetingInsightReport analyze(MeetingMinutes minutes);

    /**
     * Analyzes raw meeting title and transcript content directly.
     */
    MeetingInsightReport analyzeText(String title, String content);

    /**
     * Human-readable analyzer engine descriptor.
     */
    String getAnalyzerName();
}
