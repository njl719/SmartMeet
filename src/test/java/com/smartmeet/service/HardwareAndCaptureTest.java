package com.smartmeet.service;

import com.smartmeet.TestDatabaseSupport;
import com.smartmeet.config.AppConfig;
import com.smartmeet.config.DataSourceManager;
import com.smartmeet.dao.MeetingDao;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MeetingRecord;
import com.smartmeet.model.MeetingStatus;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.model.UserType;
import com.smartmeet.service.hardware.CaptureMode;
import com.smartmeet.service.hardware.CaptureRequest;
import com.smartmeet.service.hardware.DeviceInventory;
import com.smartmeet.service.hardware.FfmpegCaptureService;
import com.smartmeet.service.hardware.FfmpegDeviceProbe;
import com.smartmeet.service.hardware.HardwareProbe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HardwareAndCaptureTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() throws SQLException {
        TestDatabaseSupport.initFreshH2Database();
        AppConfig.getInstance().set("capture.outputDir", tempDir.toString());
    }

    @AfterEach
    void tearDown() {
        DataSourceManager.getInstance().close();
    }

    @Test
    void parseDshowDevicesSupportsLegacyAndModernFfmpegFormats() {
        String ffmpeg6Output = ""
                + "[dshow @ 000001] \"Integrated Webcam\" (video)\n"
                + "[dshow @ 000001]   Alternative name \"@device_pnp_camera\"\n"
                + "[dshow @ 000001] \"Microphone Array (Realtek)\" (audio)\n"
                + "[dshow @ 000001]   Alternative name \"@device_cm_mic\"\n";

        FfmpegDeviceProbe.ParsedDevices modern = FfmpegDeviceProbe.parseDshowDevices(ffmpeg6Output);
        assertEquals(List.of("Integrated Webcam"), modern.videoDevices);
        assertEquals(List.of("Microphone Array (Realtek)"), modern.audioDevices);

        String legacyOutput = ""
                + "[dshow @ 000002] DirectShow video devices\n"
                + "[dshow @ 000002]  \"USB HD Camera\"\n"
                + "[dshow @ 000002]     Alternative name \"@device_cam_legacy\"\n"
                + "[dshow @ 000002] DirectShow audio devices\n"
                + "[dshow @ 000002]  \"Headset Mic\"\n";

        FfmpegDeviceProbe.ParsedDevices legacy = FfmpegDeviceProbe.parseDshowDevices(legacyOutput);
        assertEquals(List.of("USB HD Camera"), legacy.videoDevices);
        assertEquals(List.of("Headset Mic"), legacy.audioDevices);
    }

    @Test
    void deviceInventoryResolvesGracefulFallbackModes() {
        DeviceInventory full = new DeviceInventory(true, "6.1", List.of("Cam1"), List.of("Mic1"));
        assertEquals(CaptureMode.SCREEN_CAM_MIC, full.resolveMode(true, true));
        assertEquals(CaptureMode.SCREEN_MIC, full.resolveMode(false, true));
        assertEquals(CaptureMode.SCREEN_CAM_SILENT, full.resolveMode(true, false));
        assertEquals(CaptureMode.SCREEN_SILENT, full.resolveMode(false, false));

        DeviceInventory noHardware = new DeviceInventory(true, "6.1", Collections.emptyList(), Collections.emptyList());
        assertEquals(CaptureMode.SCREEN_SILENT, noHardware.resolveMode(true, true));

        DeviceInventory noFfmpeg = new DeviceInventory(false, "", Collections.emptyList(), Collections.emptyList());
        assertEquals(CaptureMode.SIMULATED_FALLBACK, noFfmpeg.resolveMode(true, true));
    }

    @Test
    void buildFfmpegCommandCreatesValidDualOutputPipeline() {
        CaptureRequest req = new CaptureRequest("MT001", CaptureMode.SCREEN_CAM_MIC, "Cam1", "Mic1", true, 15);
        Path mp4 = tempDir.resolve("MT001.mp4");
        Path wav = tempDir.resolve("MT001.wav");

        List<String> cmd = FfmpegCaptureService.buildFfmpegCommand("ffmpeg", req, mp4, wav);
        assertTrue(cmd.contains("gdigrab"));
        assertTrue(cmd.contains("video=Cam1"));
        assertTrue(cmd.contains("audio=Mic1"));
        assertTrue(cmd.contains("+faststart"));
        assertTrue(cmd.contains("pcm_s16le"));
        assertTrue(cmd.contains(mp4.toAbsolutePath().toString()));
        assertTrue(cmd.contains(wav.toAbsolutePath().toString()));

        CaptureRequest silentReq = new CaptureRequest("MT002", CaptureMode.SCREEN_SILENT, null, null, false, 15);
        List<String> silentCmd = FfmpegCaptureService.buildFfmpegCommand("ffmpeg", silentReq, mp4, wav);
        assertTrue(silentCmd.contains("lavfi"));
        assertTrue(silentCmd.stream().anyMatch(s -> s.contains("anullsrc")));
    }

    @Test
    void simulatedFallbackGeneratesValidWavAndPersistsMeetingRecord() throws Exception {
        AuthService auth = new AuthService();
        AbstractUser host = auth.register("charlie", "123456", "查理", "13700002222", UserType.VIP, MembershipTier.MONTHLY);

        HardwareProbe mockUnavailableProbe = () -> new DeviceInventory(false, "", Collections.emptyList(), Collections.emptyList());
        MeetingService meetingService = new MeetingService(new MeetingDao(), mockUnavailableProbe,
                new FfmpegCaptureService(AppConfig.getInstance()), AppConfig.getInstance());

        MeetingService.ActiveMeeting active = meetingService.startMeeting(host, "降级演示会议", true, true, null, null);
        assertEquals(CaptureMode.SIMULATED_FALLBACK, active.getCaptureMode());
        assertTrue(meetingService.isRecording());

        MeetingService.MeetingFinishResult finish = meetingService.stopMeeting(active.getRecord().getId());
        MeetingRecord saved = finish.getRecord();
        assertFalse(meetingService.isRecording());
        assertEquals(MeetingStatus.FINISHED, saved.getStatus());
        assertNotNull(saved.getAudioPath());

        Path wavPath = Path.of(saved.getAudioPath());
        assertTrue(Files.exists(wavPath));
        byte[] header = Files.readAllBytes(wavPath);
        assertTrue(header.length > 44);
        assertEquals("RIFF", new String(header, 0, 4, StandardCharsets.US_ASCII));
        assertEquals("WAVE", new String(header, 8, 4, StandardCharsets.US_ASCII));
    }
}
