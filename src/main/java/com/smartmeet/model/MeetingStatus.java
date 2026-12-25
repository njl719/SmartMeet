package com.smartmeet.model;

/**
 * Lifecycle state of a recorded meeting.
 */
public enum MeetingStatus {
    RECORDING("录制中"),
    FINISHED("已完成"),
    FAILED("异常结束");

    private final String label;

    MeetingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static MeetingStatus fromString(String value) {
        if (value == null) {
            return FINISHED;
        }
        for (MeetingStatus status : values()) {
            if (status.name().equalsIgnoreCase(value.trim())) {
                return status;
            }
        }
        return FINISHED;
    }
}
