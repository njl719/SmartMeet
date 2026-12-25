package com.smartmeet;

/**
 * Non-Application main launcher to avoid JavaFX runtime module check issues on classpath launch.
 */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        SmartMeetApp.launchApp(args);
    }
}
