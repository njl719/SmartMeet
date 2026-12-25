package com.smartmeet.service.hardware;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Immutable timestamped key-moment bookmark created during a live meeting session.
 */
public final class MeetingBookmark {

    public enum BookmarkType {
        HIGHLIGHT("重点", "★", "#FBBF24", "标记关键重点"),
        ACTION("待办", "✓", "#34D399", "标记待办行动项"),
        DECISION("决议", "◆", "#818CF8", "标记关键会议决议");

        private final String label;
        private final String symbol;
        private final String accentHex;
        private final String defaultNote;

        BookmarkType(String label, String symbol, String accentHex, String defaultNote) {
            this.label = label;
            this.symbol = symbol;
            this.accentHex = accentHex;
            this.defaultNote = defaultNote;
        }

        public String getLabel() {
            return label;
        }

        public String getSymbol() {
            return symbol;
        }

        public String getAccentHex() {
            return accentHex;
        }

        public String getDefaultNote() {
            return defaultNote;
        }
    }

    private final long elapsedSeconds;
    private final BookmarkType type;
    private final String note;
    private final LocalDateTime createdAt;

    public MeetingBookmark(long elapsedSeconds, BookmarkType type, String note) {
        this(elapsedSeconds, type, note, LocalDateTime.now());
    }

    public MeetingBookmark(long elapsedSeconds, BookmarkType type, String note, LocalDateTime createdAt) {
        this.elapsedSeconds = Math.max(0L, elapsedSeconds);
        this.type = Objects.requireNonNull(type, "type must not be null");
        String cleaned = note == null ? "" : note.trim().replaceAll("\\s+", " ");
        this.note = cleaned.isEmpty() ? type.getDefaultNote() : cleaned;
        this.createdAt = createdAt != null ? createdAt : LocalDateTime.now();
    }

    public long getElapsedSeconds() {
        return elapsedSeconds;
    }

    public BookmarkType getType() {
        return type;
    }

    public String getNote() {
        return note;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * Formats elapsed seconds as {@code MM:SS} (or {@code HH:MM:SS} at or beyond 1 hour).
     */
    public String formatTimestamp() {
        long hours = elapsedSeconds / 3600L;
        long minutes = (elapsedSeconds % 3600L) / 60L;
        long seconds = elapsedSeconds % 60L;
        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }

    /**
     * Formats this bookmark according to the shared {@code MinutesService} contract:
     * {@code [MM:SS][重点] 文本} / {@code [MM:SS][待办] 文本} / {@code [MM:SS][决议] 文本}.
     */
    public String toMinutesLine() {
        return "[" + formatTimestamp() + "][" + type.getLabel() + "] " + note;
    }

    @Override
    public String toString() {
        return toMinutesLine();
    }
}
