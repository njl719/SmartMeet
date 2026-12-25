package com.smartmeet.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CommandPaletteMatcherTest {

    @Test
    void matchesQuerySupportsEmptyMultiTokenAndSubsequenceFuzzyMatching() {
        CommandPaletteOverlay.CommandAction meetingAction = new CommandPaletteOverlay.CommandAction(
                "nav-meeting",
                "工作台导航",
                "视频会议室",
                "屏幕共享、人像画中画、声波仪与实时打点",
                "meeting room camera pip ffmpeg record",
                UiIcons.VIDEO,
                "#818CF8",
                "1",
                () -> { }
        );

        assertTrue(CommandPaletteOverlay.matchesQuery(meetingAction, null));
        assertTrue(CommandPaletteOverlay.matchesQuery(meetingAction, "   "));
        assertTrue(CommandPaletteOverlay.matchesQuery(meetingAction, "会议"));
        assertTrue(CommandPaletteOverlay.matchesQuery(meetingAction, "人像 声波"));
        assertTrue(CommandPaletteOverlay.matchesQuery(meetingAction, "CAMERA PIP"));
        assertTrue(CommandPaletteOverlay.matchesQuery(meetingAction, "mrm")); // subsequence in "meeting room"
        assertFalse(CommandPaletteOverlay.matchesQuery(meetingAction, "会议 不存在指令XYZ"));
        assertFalse(CommandPaletteOverlay.matchesQuery(meetingAction, "zzzz"));
    }

    @Test
    void matchesQueryHandlesNullActionSafely() {
        assertFalse(CommandPaletteOverlay.matchesQuery(null, "test"));
        assertFalse(CommandPaletteOverlay.matchesQuery(null, ""));
    }
}
