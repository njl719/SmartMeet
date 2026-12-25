package com.smartmeet.service.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable structured intelligence report produced by a {@link MinutesAnalyzer} pipeline.
 * Contains executive summary sentences, inferred action items, decisions/bookmarks timeline,
 * ranked keyword frequencies, and reading quality metrics.
 */
public final class MeetingInsightReport {

    public enum Priority {
        HIGH("高优先级"),
        MEDIUM("中优先级"),
        NORMAL("常规");

        private final String label;

        Priority(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public enum EventType {
        BOOKMARK_HIGHLIGHT("重点打点", "★"),
        BOOKMARK_ACTION("待办打点", "✓"),
        BOOKMARK_DECISION("决议打点", "◆"),
        DECISION("关键决议", "◆"),
        HIGHLIGHT("核心要点", "★");

        private final String label;
        private final String symbol;

        EventType(String label, String symbol) {
            this.label = label;
            this.symbol = symbol;
        }

        public String getLabel() {
            return label;
        }

        public String getSymbol() {
            return symbol;
        }

        public boolean isDecisionLike() {
            return this == BOOKMARK_DECISION || this == DECISION;
        }

        public boolean isBookmark() {
            return this == BOOKMARK_HIGHLIGHT || this == BOOKMARK_ACTION || this == BOOKMARK_DECISION;
        }
    }

    public static final class ActionItem {
        private final String description;
        private final String owner;
        private final Priority priority;
        private final String timestamp;
        private final String sourceTag;

        public ActionItem(String description, String owner, Priority priority, String timestamp, String sourceTag) {
            this.description = description == null ? "" : description.trim();
            this.owner = (owner == null || owner.isBlank()) ? "待指派" : owner.trim();
            this.priority = priority == null ? Priority.NORMAL : priority;
            this.timestamp = (timestamp == null || timestamp.isBlank()) ? null : timestamp.trim();
            this.sourceTag = (sourceTag == null || sourceTag.isBlank()) ? "语义提取" : sourceTag.trim();
        }

        public String getDescription() {
            return description;
        }

        public String getOwner() {
            return owner;
        }

        public Priority getPriority() {
            return priority;
        }

        public String getTimestamp() {
            return timestamp;
        }

        public boolean hasTimestamp() {
            return timestamp != null && !timestamp.isBlank();
        }

        public String getSourceTag() {
            return sourceTag;
        }
    }

    public static final class TimelineEvent {
        private final String timestamp;
        private final EventType type;
        private final String text;
        private final boolean explicitTimestamp;

        public TimelineEvent(String timestamp, EventType type, String text, boolean explicitTimestamp) {
            this.timestamp = timestamp == null ? "" : timestamp.trim();
            this.type = type == null ? EventType.HIGHLIGHT : type;
            this.text = text == null ? "" : text.trim();
            this.explicitTimestamp = explicitTimestamp;
        }

        public String getTimestamp() {
            return timestamp;
        }

        public EventType getType() {
            return type;
        }

        public String getText() {
            return text;
        }

        public boolean isExplicitTimestamp() {
            return explicitTimestamp;
        }
    }

    public static final class KeywordStat {
        private final String keyword;
        private final int count;
        private final double ratio;

        public KeywordStat(String keyword, int count, double ratio) {
            this.keyword = keyword == null ? "" : keyword.trim();
            this.count = Math.max(0, count);
            this.ratio = Math.max(0.0, Math.min(1.0, ratio));
        }

        public String getKeyword() {
            return keyword;
        }

        public int getCount() {
            return count;
        }

        public double getRatio() {
            return ratio;
        }
    }

    private final String meetingTitle;
    private final int characterCount;
    private final int wordCount;
    private final int sentenceCount;
    private final int estimatedReadMinutes;
    private final List<String> executiveSummary;
    private final List<ActionItem> actionItems;
    private final List<TimelineEvent> timelineEvents;
    private final List<KeywordStat> topKeywords;
    private final String analyzerEngine;

    private MeetingInsightReport(Builder builder) {
        this.meetingTitle = builder.meetingTitle == null ? "" : builder.meetingTitle;
        this.characterCount = Math.max(0, builder.characterCount);
        this.wordCount = Math.max(0, builder.wordCount);
        this.sentenceCount = Math.max(0, builder.sentenceCount);
        this.estimatedReadMinutes = Math.max(0, builder.estimatedReadMinutes);
        this.executiveSummary = Collections.unmodifiableList(new ArrayList<>(builder.executiveSummary));
        this.actionItems = Collections.unmodifiableList(new ArrayList<>(builder.actionItems));
        this.timelineEvents = Collections.unmodifiableList(new ArrayList<>(builder.timelineEvents));
        this.topKeywords = Collections.unmodifiableList(new ArrayList<>(builder.topKeywords));
        this.analyzerEngine = builder.analyzerEngine == null ? "SmartMeet Offline Pipeline" : builder.analyzerEngine;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getMeetingTitle() {
        return meetingTitle;
    }

    public int getCharacterCount() {
        return characterCount;
    }

    public int getWordCount() {
        return wordCount;
    }

    public int getSentenceCount() {
        return sentenceCount;
    }

    public int getEstimatedReadMinutes() {
        return estimatedReadMinutes;
    }

    public String getFormattedReadingTime() {
        if (characterCount == 0) {
            return "0 分钟";
        }
        if (wordCount < 140) {
            return "< 1 分钟";
        }
        return estimatedReadMinutes + " 分钟";
    }

    public List<String> getExecutiveSummary() {
        return executiveSummary;
    }

    public List<ActionItem> getActionItems() {
        return actionItems;
    }

    public List<TimelineEvent> getTimelineEvents() {
        return timelineEvents;
    }

    public List<KeywordStat> getTopKeywords() {
        return topKeywords;
    }

    public int getActionItemCount() {
        return actionItems.size();
    }

    public int getDecisionCount() {
        int count = 0;
        for (TimelineEvent event : timelineEvents) {
            if (event.getType().isDecisionLike()) {
                count++;
            }
        }
        return count;
    }

    public int getBookmarkCount() {
        int count = 0;
        for (TimelineEvent event : timelineEvents) {
            if (event.getType().isBookmark()) {
                count++;
            }
        }
        return count;
    }

    public String getAnalyzerEngine() {
        return analyzerEngine;
    }

    public boolean isEmpty() {
        return characterCount == 0;
    }

    public static final class Builder {
        private String meetingTitle = "";
        private int characterCount;
        private int wordCount;
        private int sentenceCount;
        private int estimatedReadMinutes;
        private final List<String> executiveSummary = new ArrayList<>();
        private final List<ActionItem> actionItems = new ArrayList<>();
        private final List<TimelineEvent> timelineEvents = new ArrayList<>();
        private final List<KeywordStat> topKeywords = new ArrayList<>();
        private String analyzerEngine = "SmartMeet Offline Pipeline";

        public Builder meetingTitle(String title) {
            this.meetingTitle = title == null ? "" : title.trim();
            return this;
        }

        public Builder metrics(int characterCount, int wordCount, int sentenceCount, int estimatedReadMinutes) {
            this.characterCount = characterCount;
            this.wordCount = wordCount;
            this.sentenceCount = sentenceCount;
            this.estimatedReadMinutes = estimatedReadMinutes;
            return this;
        }

        public Builder analyzerEngine(String engine) {
            this.analyzerEngine = engine;
            return this;
        }

        public Builder addSummarySentence(String sentence) {
            if (sentence != null && !sentence.isBlank()) {
                this.executiveSummary.add(sentence.trim());
            }
            return this;
        }

        public Builder addActionItem(ActionItem item) {
            if (item != null && !item.getDescription().isBlank()) {
                this.actionItems.add(item);
            }
            return this;
        }

        public Builder addTimelineEvent(TimelineEvent event) {
            if (event != null && !event.getText().isBlank()) {
                this.timelineEvents.add(event);
            }
            return this;
        }

        public Builder addKeywordStat(KeywordStat stat) {
            if (stat != null && !stat.getKeyword().isBlank()) {
                this.topKeywords.add(stat);
            }
            return this;
        }

        public List<ActionItem> currentActionItems() {
            return Collections.unmodifiableList(actionItems);
        }

        public List<TimelineEvent> currentTimelineEvents() {
            return Collections.unmodifiableList(timelineEvents);
        }

        public MeetingInsightReport build() {
            return new MeetingInsightReport(this);
        }
    }
}
