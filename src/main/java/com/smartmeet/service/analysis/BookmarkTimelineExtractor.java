package com.smartmeet.service.analysis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pipeline stage extracting explicit timestamped live meeting bookmarks such as
 * {@code [00:14][重点] ...}, {@code [01:08][待办] ...}, and {@code [02:35][决议] ...}
 * into the structured timeline and (for action bookmarks) interactive action list.
 */
public final class BookmarkTimelineExtractor implements InsightExtractionStage {

    private static final Pattern TAGGED_BOOKMARK = Pattern.compile(
            "^\\s*\\[?(\\d{1,2}:\\d{2}(?::\\d{2})?)\\]?\\s*"
                    + "(?:\\[(重点|待办|决议|备注|高亮|HIGHLIGHT|ACTION|TODO|DECISION)\\]"
                    + "|[★✓◆•\\-]\\s*(重点|待办|决议|备注))\\s*[:：\\-]?\\s*(.+?)\\s*$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern GENERIC_TIMESTAMP_BOOKMARK = Pattern.compile(
            "^\\s*\\[(\\d{1,2}:\\d{2}(?::\\d{2})?)\\]\\s*(.+?)\\s*$"
    );

    @Override
    public String getStageName() {
        return "BookmarkTimelineExtractor";
    }

    @Override
    public void extract(AnalysisContext context, MeetingInsightReport.Builder builder) {
        for (String line : context.getAllLines()) {
            Matcher tagged = TAGGED_BOOKMARK.matcher(line);
            if (tagged.matches()) {
                String timestamp = tagged.group(1);
                String rawTag = tagged.group(2) != null ? tagged.group(2) : tagged.group(3);
                String body = tagged.group(4).trim();
                if (body.isEmpty()) {
                    continue;
                }
                MeetingInsightReport.EventType type = classifyTag(rawTag);
                builder.addTimelineEvent(new MeetingInsightReport.TimelineEvent(timestamp, type, body, true));
                if (type == MeetingInsightReport.EventType.BOOKMARK_ACTION) {
                    builder.addActionItem(new MeetingInsightReport.ActionItem(
                            body,
                            ActionItemExtractor.inferOwner(body),
                            ActionItemExtractor.inferPriority(body),
                            timestamp,
                            "实时打点"
                    ));
                }
                continue;
            }

            Matcher generic = GENERIC_TIMESTAMP_BOOKMARK.matcher(line);
            if (generic.matches()) {
                String timestamp = generic.group(1);
                String body = generic.group(2).trim();
                if (body.isEmpty()) {
                    continue;
                }
                MeetingInsightReport.EventType inferred = inferTypeFromBody(body);
                builder.addTimelineEvent(new MeetingInsightReport.TimelineEvent(timestamp, inferred, body, true));
                if (inferred == MeetingInsightReport.EventType.BOOKMARK_ACTION) {
                    builder.addActionItem(new MeetingInsightReport.ActionItem(
                            body,
                            ActionItemExtractor.inferOwner(body),
                            ActionItemExtractor.inferPriority(body),
                            timestamp,
                            "实时打点"
                    ));
                }
            }
        }
    }

    private static MeetingInsightReport.EventType classifyTag(String rawTag) {
        if (rawTag == null) {
            return MeetingInsightReport.EventType.BOOKMARK_HIGHLIGHT;
        }
        String norm = rawTag.trim().toUpperCase(Locale.ROOT);
        if ("待办".equals(norm) || "ACTION".equals(norm) || "TODO".equals(norm)) {
            return MeetingInsightReport.EventType.BOOKMARK_ACTION;
        }
        if ("决议".equals(norm) || "DECISION".equals(norm)) {
            return MeetingInsightReport.EventType.BOOKMARK_DECISION;
        }
        return MeetingInsightReport.EventType.BOOKMARK_HIGHLIGHT;
    }

    private static MeetingInsightReport.EventType inferTypeFromBody(String body) {
        if (ActionItemExtractor.hasActionSignal(body)) {
            return MeetingInsightReport.EventType.BOOKMARK_ACTION;
        }
        if (DecisionExtractor.hasDecisionSignal(body)) {
            return MeetingInsightReport.EventType.BOOKMARK_DECISION;
        }
        return MeetingInsightReport.EventType.BOOKMARK_HIGHLIGHT;
    }
}
