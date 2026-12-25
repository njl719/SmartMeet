package com.smartmeet.ui;

import com.smartmeet.config.AppConfig;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MeetingRecord;
import com.smartmeet.model.MeetingStatus;
import com.smartmeet.service.MeetingService;
import com.smartmeet.service.MembershipService;
import com.smartmeet.service.MinutesService;
import com.smartmeet.service.SessionContext;
import com.smartmeet.service.hardware.AudioLevelMeterService;
import com.smartmeet.service.hardware.CameraPreviewService;
import com.smartmeet.service.hardware.CaptureMode;
import com.smartmeet.service.hardware.DeviceInventory;
import com.smartmeet.service.hardware.LiveCameraFrameBus;
import com.smartmeet.service.hardware.MeetingBookmark;
import com.smartmeet.service.hardware.MjpegStreamReader;
import com.smartmeet.service.hardware.ScreenPreviewService;
import com.smartmeet.service.hardware.StudioViewMode;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.effect.SepiaTone;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Clean 35mm Cinema video meeting room featuring live FFmpeg DirectShow webcam preview,
 * 3 studio view modes (PiP / Camera Main / Screen Only), 3 film-graded camera look presets
 * (Natural / Roman Afternoon Warm / Soft Portrait Bokeh), calm fluted-glass idle canvas
 * (zero gridlines, crosshairs, or corner telemetry readouts), light editorial caption bar,
 * draggable corner-snap PiP, real-time PCM VU meter, timestamped bookmarks, and live
 * in-meeting AI minutes draft preview.
 */
public class MeetingRoomPane extends BorderPane {
    private static final Logger log = LoggerFactory.getLogger(MeetingRoomPane.class);
    private static final double PIP_MARGIN = 12.0;
    private static final int CAMERA_PREVIEW_FPS = 15;

    private enum PipCorner {
        BOTTOM_RIGHT,
        BOTTOM_LEFT,
        TOP_RIGHT,
        TOP_LEFT
    }

    private enum CameraLook {
        NATURAL("原画", "原画自然色彩，无滤镜修饰", "#BEB9AC"),
        WARM_FILM("暖纸", "罗马午后 35mm 调色：暖象牙高光、陶土中调与低饱和橄榄暗部", "#D97B54"),
        SOFT_PORTRAIT("柔焦", "银盐柔焦虚化：光学景深背景柔化与轻盈暗角", "#9CB8C6");

        final String label;
        final String tooltip;
        final String swatchHex;

        CameraLook(String label, String tooltip, String swatchHex) {
            this.label = label;
            this.tooltip = tooltip;
            this.swatchHex = swatchHex;
        }
    }

    private static final class CaptionCue {
        final String zh;
        final String en;
        final String[] keywords;

        CaptionCue(String zh, String en, String... keywords) {
            this.zh = zh;
            this.en = en;
            this.keywords = keywords;
        }
    }

    private static final CaptionCue[] DEMO_CAPTIONS = {
            new CaptionCue(
                    "单进程 DirectShow 分流管道已就绪，同步输出人像预览与高清录像。",
                    "Single-process DirectShow split pipe ready: live portrait preview & HD recording.",
                    "DirectShow", "分流管道"
            ),
            new CaptionCue(
                    "基于 AbstractUser 多态分发，自动解锁单次 120 分钟与高清录制权限。",
                    "Polymorphic AbstractUser dispatch unlocks 120-min HD capture for active VIP.",
                    "多态", "权限引擎"
            ),
            new CaptionCue(
                    "默认启用本地 faster-whisper 离线引擎，断网环境仍可稳定生成中文纪要。",
                    "Local faster-whisper runs fully offline to transcribe Chinese minutes reliably.",
                    "Whisper", "离线转写"
            ),
            new CaptionCue(
                    "实时声波仪与一键打点自动关联时间戳，会后无缝并入智能洞察时间轴。",
                    "Live PCM meter and one-click bookmarks merge directly into the insight timeline.",
                    "声波仪", "时间轴"
            ),
            new CaptionCue(
                    "五级硬件采集降级保护已开启，外设缺失或占用时自动切换纯录屏兜底。",
                    "Five-level capture fallback stays armed for zero-crash recording without devices.",
                    "降级保护", "容灾"
            ),
            new CaptionCue(
                    "支持 120 天课件口径与 365 天自然年切换，续费严格顺延绝不吞天数。",
                    "Switch between 120-day course and 365-day calendar tiers with additive renewal.",
                    "顺延计费", "会员"
            )
    };

    private final MeetingService meetingService;
    private final MinutesService minutesService;
    private final Consumer<Long> onMinutesReady;
    private final Runnable onOpenMinutes;
    private final ScreenPreviewService previewService = new ScreenPreviewService();
    private final CameraPreviewService cameraPreviewService = new CameraPreviewService();
    private final AudioLevelMeterService audioMeterService = new AudioLevelMeterService();

    // Inspector inputs
    private final TextField titleField = new TextField();
    private final ComboBox<String> camCombo = new ComboBox<>();
    private final ComboBox<String> micCombo = new ComboBox<>();
    private final ComboBox<String> whisperModeCombo = new ComboBox<>();

    // Bottom dock toggles
    private final ToggleButton previewToggle = new ToggleButton("屏幕共享");
    private final ToggleButton camToggle = new ToggleButton("摄像头");
    private final ToggleButton micToggle = new ToggleButton("麦克风");

    // Studio view mode switcher, camera look presets & mirror flip
    private final ToggleGroup viewModeGroup = new ToggleGroup();
    private final ToggleButton modePipBtn = new ToggleButton("画中画");
    private final ToggleButton modeCamMainBtn = new ToggleButton("人像主视角");
    private final ToggleButton modeScreenOnlyBtn = new ToggleButton("纯屏幕");
    private final ToggleGroup lookGroup = new ToggleGroup();
    private final ToggleButton lookNaturalBtn = new ToggleButton(CameraLook.NATURAL.label);
    private final ToggleButton lookWarmBtn = new ToggleButton(CameraLook.WARM_FILM.label);
    private final ToggleButton lookSoftBtn = new ToggleButton(CameraLook.SOFT_PORTRAIT.label);
    private final ToggleButton mirrorToggle = new ToggleButton("镜像");

    // Top status pill & countdown (single unified status, zero duplicate badges)
    private final Label recBadge = new Label("REC 录制中");
    private final ProgressIndicator busySpinner = new ProgressIndicator();
    private final HBox telemetryPill = new HBox(6);
    private final Circle telemetryDot = UiIcons.dot(3.5, "#C96442");
    private final Label telemetryLabel = new Label("正在探测摄像头...");
    private final double[] smoothedVuBars = new double[AudioLevelMeterService.BAR_COUNT];
    private final Label captureModeBadge = new Label("策略探测中...");
    private final Label countdownLabel = new Label("00:00:00");

    // Animated 35mm Cinema fluted arc-glass stage controller (supports live light sweep + 3 cinema palettes)
    private final StackPane videoViewport = new StackPane();
    private final StudioMotion.CinemaGlassController cinemaGlassCtrl = StudioMotion.createAnimatedCinemaArcGlass(
            12, StudioMotion.PALETTE_ROMAN);
    private final Pane cinemaIdleBackdrop = cinemaGlassCtrl.getPane();
    private final HBox cinemaSwatchBar = new HBox(7);
    private final VBox previewPlaceholderBox = new VBox(12);
    private final Label placeholderTitleLabel = new Label("视频会议画布已就绪");
    private final Label placeholderSubLabel = new Label("右下角实时接通本人摄像头，点击“开始会议并录制”同步采集桌面");
    private final ImageView screenImageView = new ImageView();
    private final ImageView cameraMainBlurBackdrop = new ImageView();
    private final ImageView cameraMainImageView = new ImageView();
    private final Region cameraMainWarmVignette = new Region();
    private final HBox cameraMainOverlayPill = new HBox(6);
    private final Label cameraMainOverlayText = new Label("LIVE · 自拍镜像");

    // Draggable corner-snap PiP card
    private final StackPane pipCard = new StackPane();
    private final ImageView pipBlurBackdrop = new ImageView();
    private final ImageView pipImageView = new ImageView();
    private final Region pipWarmVignette = new Region();
    private final VBox pipFallbackBox = new VBox(4);
    private final Label pipFallbackLabel = new Label("正在接通摄像头...");
    private final Label pipLiveBadge = new Label("LIVE");
    private final Label pipFooterHint = new Label("镜像");
    private PipCorner pipCorner = PipCorner.BOTTOM_RIGHT;
    private double pipWidth = 216.0;
    private double pipHeight = 122.0;
    private double pipDragAnchorX;
    private double pipDragAnchorY;
    private boolean pipDragging;

    // Live bilingual caption stream bar
    private final HBox captionModePill = new HBox(5);
    private final Circle captionModeDot = UiIcons.dot(3.0, "#C96442");
    private final Label captionModeText = new Label("演示字幕");
    private final Label captionZhLabel = new Label();
    private final Label captionEnLabel = new Label();
    private final Label captionTimeLabel = new Label("00:00");
    private final ToggleButton captionStreamToggle = new ToggleButton("演示流");
    private final Button captionClearBtn = new Button("清空");
    private Timeline captionTimeline;
    private int captionIndex = 0;
    private int captionElapsedSec = 0;
    private boolean captionCleared = false;

    // Live audio waveform / VU meter
    private final Canvas micVuCanvas = new Canvas(240, 44);
    private final Label micVuStatusLabel = new Label("初始化");
    private AudioLevelMeterService.AudioMeterSnapshot lastAudioSnapshot =
            AudioLevelMeterService.AudioMeterSnapshot.flat(AudioLevelMeterService.AudioMeterState.STANDBY);

    // Live timestamped key-moment bookmarking ("一键打点")
    private final List<MeetingBookmark> liveBookmarks = new ArrayList<>();
    private final TextField bookmarkNoteField = new TextField();
    private final Label bookmarkCountLabel = new Label("0 条");
    private final Button clearBookmarksBtn = new Button("清空");
    private final VBox bookmarkListBox = new VBox(6);
    private final ScrollPane bookmarkScrollPane = new ScrollPane();

    // Live In-Meeting AI Minutes Draft preview card
    private final Label liveDraftCountPill = new Label("实时草稿");
    private final Label liveDraftSummaryLabel = new Label();
    private final HBox liveDraftKeywordsRow = new HBox(4);

    // Diagnostics & primary action buttons
    private final Label hardwareStatusLabel = new Label("正在初始化硬件探测...");
    private final Label statusFooterLabel = new Label("会议结束后自动封装 MP4/WAV、合并实时打点并调用 Whisper 生成智能纪要。");
    private final Button startBtn = new Button("开始会议并录制");
    private final Button stopBtn = new Button("结束并生成纪要");
    private final Button refreshHwBtn = new Button("刷新");

    // Runtime state
    private StudioViewMode currentViewMode = StudioViewMode.PIP;
    private CameraLook currentCameraLook = CameraLook.NATURAL;
    private DeviceInventory lastInventory;
    private boolean updatingDeviceCombos;
    private boolean cameraLiveActive;
    private final Object captureLock = new Object();
    private volatile MeetingService.ActiveMeeting activeMeeting;
    private volatile boolean closed;
    private Timeline meetingCountdownTimer;
    private long remainingMeetingSeconds;
    private long allowedMeetingSeconds;
    private boolean blinkState;

    // Coalescing consumer for live webcam frames arriving from FfmpegCaptureService's split MJPEG pipe
    private final AtomicReference<Image> pendingRecordingCamFrame = new AtomicReference<>();
    private final AtomicBoolean recordingCamDispatchScheduled = new AtomicBoolean(false);
    private final Consumer<byte[]> recordingCameraConsumer = jpegBytes -> {
        if (closed || activeMeeting == null) {
            return;
        }
        Image fxImg = MjpegStreamReader.decodeFxImage(jpegBytes);
        if (fxImg == null) {
            return;
        }
        pendingRecordingCamFrame.set(fxImg);
        if (recordingCamDispatchScheduled.compareAndSet(false, true)) {
            Platform.runLater(() -> {
                recordingCamDispatchScheduled.set(false);
                Image fresh = pendingRecordingCamFrame.getAndSet(null);
                if (fresh != null && !closed && activeMeeting != null) {
                    onCameraFrameReceived(fresh, true);
                }
            });
        }
    };

    public MeetingRoomPane(MeetingService meetingService, MinutesService minutesService, Consumer<Long> onMinutesReady) {
        this(meetingService, minutesService, onMinutesReady, null);
    }

    public MeetingRoomPane(MeetingService meetingService, MinutesService minutesService,
                           Consumer<Long> onMinutesReady, Runnable onOpenMinutes) {
        this.meetingService = meetingService;
        this.minutesService = minutesService;
        this.onMinutesReady = onMinutesReady;
        this.onOpenMinutes = onOpenMinutes;
        buildUi();
        renderAudioWaveform(lastAudioSnapshot);
        renderBookmarkList();
        applyCameraLook();
        applyCurrentCaptionCue();
        updateLiveMinutesDraft();
        startCaptionTimeline();
        probeHardwareAsync();
        resetCountdownDisplay();
    }

    private void buildUi() {
        setPadding(new Insets(10, 16, 12, 16));

        // 2-Column Studio Architecture: Cinema Stage (Left) + Studio Inspector (Right)
        HBox studioLayout = new HBox(12);
        studioLayout.setAlignment(Pos.TOP_LEFT);

        VBox stageColumn = buildStageColumn();
        HBox.setHgrow(stageColumn, Priority.ALWAYS);

        VBox inspectorColumn = buildInspectorPanel();

        studioLayout.getChildren().addAll(stageColumn, inspectorColumn);
        setCenter(studioLayout);
    }

    private VBox buildStageColumn() {
        VBox col = new VBox(7);
        col.setMinWidth(0);

        BorderPane stagePane = new BorderPane();
        stagePane.getStyleClass().add("preview-stage");
        stagePane.setMinSize(0, 0);
        stagePane.setPadding(new Insets(10, 12, 12, 12));
        VBox.setVgrow(stagePane, Priority.ALWAYS);

        // Clean light editorial header: Row 1 (single unified status + countdown) + Row 2 (View / Look / Mirror)
        VBox topHeader = new VBox(8);

        recBadge.getStyleClass().add("rec-badge");
        recBadge.setGraphic(UiIcons.dot(3.2, "#FAF9F5"));
        recBadge.setGraphicTextGap(5);
        recBadge.setMinWidth(Region.USE_PREF_SIZE);
        recBadge.setVisible(false);
        recBadge.setManaged(false);

        busySpinner.setMinSize(15, 15);
        busySpinner.setPrefSize(15, 15);
        busySpinner.setMaxSize(15, 15);
        busySpinner.setVisible(false);
        busySpinner.setManaged(false);

        telemetryLabel.getStyleClass().add("stage-hud-text");
        telemetryPill.getStyleClass().add("stage-hud-pill");
        telemetryPill.setAlignment(Pos.CENTER_LEFT);
        telemetryPill.setMinWidth(0);
        telemetryPill.getChildren().addAll(telemetryDot, telemetryLabel);

        HBox hudLeft = new HBox(7, recBadge, busySpinner, telemetryPill);
        hudLeft.setAlignment(Pos.CENTER_LEFT);
        hudLeft.setMinWidth(0);

        Region hudSpacer = new Region();
        HBox.setHgrow(hudSpacer, Priority.ALWAYS);

        Label cdCap = new Label("剩余时长");
        cdCap.getStyleClass().add("dim-text");
        cdCap.setMinWidth(Region.USE_PREF_SIZE);
        countdownLabel.getStyleClass().add("countdown-box");
        countdownLabel.setMinWidth(Region.USE_PREF_SIZE);
        HBox hudRight = new HBox(7, cdCap, countdownLabel);
        hudRight.setAlignment(Pos.CENTER_RIGHT);
        hudRight.setMinWidth(Region.USE_PREF_SIZE);

        HBox hudRow1 = new HBox(8, hudLeft, hudSpacer, hudRight);
        hudRow1.setAlignment(Pos.CENTER_LEFT);

        // Row 2: 3 Live Studio View Modes + 3 Camera Look Presets + Selfie Mirror Toggle
        setupViewModeButton(modePipBtn, StudioViewMode.PIP, UiIcons.PICTURE_IN_PICTURE,
                "画中画：主画面显示桌面共享，悬浮画中画实时显示本人摄像头（支持拖拽贴角）");
        setupViewModeButton(modeCamMainBtn, StudioViewMode.CAMERA_MAIN, UiIcons.CAMERA,
                "人像主视角：本人实时摄像头画面铺满主舞台");
        setupViewModeButton(modeScreenOnlyBtn, StudioViewMode.SCREEN_ONLY, UiIcons.MONITOR,
                "纯屏幕：纯净桌面共享视图，隐藏摄像头画中画悬浮窗");
        modePipBtn.setSelected(true);

        viewModeGroup.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            if (newToggle == null && oldToggle != null) {
                oldToggle.setSelected(true);
                return;
            }
            if (newToggle != null && newToggle.getUserData() instanceof StudioViewMode) {
                currentViewMode = (StudioViewMode) newToggle.getUserData();
                syncViewModeIcons();
                refreshStageComposition();
            }
        });
        syncViewModeIcons();

        StackPane modeSegment = StudioMotion.createSlidingSegmentBar(
                viewModeGroup, List.of(modePipBtn, modeCamMainBtn, modeScreenOnlyBtn), 2);
        modeSegment.setMinWidth(Region.USE_PREF_SIZE);

        setupCameraLookButton(lookNaturalBtn, CameraLook.NATURAL);
        setupCameraLookButton(lookWarmBtn, CameraLook.WARM_FILM);
        setupCameraLookButton(lookSoftBtn, CameraLook.SOFT_PORTRAIT);
        lookNaturalBtn.setSelected(true);

        lookGroup.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            if (newToggle == null && oldToggle != null) {
                oldToggle.setSelected(true);
                return;
            }
            if (newToggle != null && newToggle.getUserData() instanceof CameraLook) {
                currentCameraLook = (CameraLook) newToggle.getUserData();
                applyCameraLook();
            }
        });

        StackPane lookSegment = StudioMotion.createSlidingSegmentBar(
                lookGroup, List.of(lookNaturalBtn, lookWarmBtn, lookSoftBtn), 2);
        lookSegment.setMinWidth(Region.USE_PREF_SIZE);

        Region modeSpacer = new Region();
        HBox.setHgrow(modeSpacer, Priority.ALWAYS);

        mirrorToggle.getStyleClass().add("camera-look-btn");
        mirrorToggle.setSelected(true);
        mirrorToggle.setMinWidth(Region.USE_PREF_SIZE);
        mirrorToggle.setTooltip(new Tooltip("开启自拍镜像翻转（如同 Zoom / 腾讯会议观看自己画面）"));
        mirrorToggle.setOnAction(e -> applyMirrorTransform());

        HBox mirrorWrap = new HBox(mirrorToggle);
        mirrorWrap.getStyleClass().add("segment-group");
        mirrorWrap.setAlignment(Pos.CENTER);
        mirrorWrap.setMinWidth(Region.USE_PREF_SIZE);

        HBox hudRow2 = new HBox(7, modeSegment, modeSpacer, lookSegment, mirrorWrap);
        hudRow2.getStyleClass().add("stage-hud-bar");
        hudRow2.setAlignment(Pos.CENTER_LEFT);
        hudRow2.setPadding(new Insets(0, 0, 2, 0));

        topHeader.getChildren().addAll(hudRow1, hudRow2);
        stagePane.setTop(topHeader);

        // Center Video Viewport (35mm Roman Charcoal rounded frame, zero grid/crosshair/HUD clutter)
        videoViewport.getStyleClass().add("stage-viewport");
        videoViewport.setMinSize(0, 0);
        BorderPane.setMargin(videoViewport, new Insets(8, 0, 0, 0));

        Rectangle viewportClip = new Rectangle();
        viewportClip.setArcWidth(24);
        viewportClip.setArcHeight(24);
        viewportClip.widthProperty().bind(videoViewport.widthProperty());
        viewportClip.heightProperty().bind(videoViewport.heightProperty());
        videoViewport.setClip(viewportClip);

        // Layer 0: Animated 35mm Cinema fluted arc-glass backdrop + pointer refraction lens
        cinemaIdleBackdrop.setMouseTransparent(true);
        cinemaGlassCtrl.attachPointerRefraction(videoViewport);

        // Subtle 3-dot frosted glass Cinema palette switcher (bottom-left of idle stage)
        buildCinemaSwatchBar();
        StackPane.setAlignment(cinemaSwatchBar, Pos.BOTTOM_LEFT);
        StackPane.setMargin(cinemaSwatchBar, new Insets(0, 0, 12, 12));

        // Layer 1: Calm single-aperture placeholder (zero duplicate status chips, zero pulsing rings)
        StackPane innerCircle = new StackPane(UiIcons.stroke(UiIcons.VIDEO, 26, "#D97B54", 1.7));
        innerCircle.getStyleClass().add("stage-ring-inner");
        innerCircle.setMinSize(66, 66);
        innerCircle.setPrefSize(66, 66);
        innerCircle.setMaxSize(66, 66);

        placeholderTitleLabel.getStyleClass().add("placeholder-title");
        placeholderSubLabel.getStyleClass().add("placeholder-text");
        placeholderSubLabel.setWrapText(true);
        placeholderSubLabel.setAlignment(Pos.CENTER);
        placeholderSubLabel.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        placeholderSubLabel.setMaxWidth(360);

        previewPlaceholderBox.setAlignment(Pos.CENTER);
        previewPlaceholderBox.setSpacing(10);
        previewPlaceholderBox.setPadding(new Insets(12, 28, 128, 28));
        previewPlaceholderBox.getChildren().addAll(innerCircle, placeholderTitleLabel, placeholderSubLabel);

        // Layer 1: Live Desktop Screen Preview ImageView
        screenImageView.setPreserveRatio(true);
        screenImageView.setSmooth(true);
        screenImageView.fitWidthProperty().bind(videoViewport.widthProperty().subtract(10));
        screenImageView.fitHeightProperty().bind(videoViewport.heightProperty().subtract(10));
        screenImageView.setVisible(false);

        // Layer 2: Live Main-Stage Camera ImageView + Soft-Portrait Blur Backdrop + Warm Film Vignette
        // Overscan blur backdrop so GaussianBlur never samples transparent borders into dark edge seams
        cameraMainBlurBackdrop.setPreserveRatio(false);
        cameraMainBlurBackdrop.setSmooth(true);
        cameraMainBlurBackdrop.fitWidthProperty().bind(videoViewport.widthProperty().add(44));
        cameraMainBlurBackdrop.fitHeightProperty().bind(videoViewport.heightProperty().add(44));
        cameraMainBlurBackdrop.setEffect(new GaussianBlur(16));
        cameraMainBlurBackdrop.setVisible(false);

        cameraMainImageView.setPreserveRatio(true);
        cameraMainImageView.setSmooth(true);
        cameraMainImageView.fitWidthProperty().bind(videoViewport.widthProperty().subtract(10));
        cameraMainImageView.fitHeightProperty().bind(videoViewport.heightProperty().subtract(10));
        cameraMainImageView.boundsInLocalProperty().addListener((obs, o, n) ->
                updatePortraitFocusMask(cameraMainImageView));
        cameraMainImageView.setVisible(false);

        cameraMainWarmVignette.setMouseTransparent(true);
        cameraMainWarmVignette.setVisible(false);

        cameraMainOverlayText.getStyleClass().add("stage-overlay-text");
        cameraMainOverlayPill.getStyleClass().add("stage-overlay-pill");
        cameraMainOverlayPill.setAlignment(Pos.CENTER_LEFT);
        cameraMainOverlayPill.getChildren().addAll(UiIcons.dot(3.2, "#859C68"), cameraMainOverlayText);
        cameraMainOverlayPill.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        cameraMainOverlayPill.setVisible(false);
        StackPane.setAlignment(cameraMainOverlayPill, Pos.BOTTOM_LEFT);
        StackPane.setMargin(cameraMainOverlayPill, new Insets(0, 0, 12, 12));

        // Layer 3: Draggable & Corner-Snap Rounded Webcam PiP Overlay
        buildPipOverlayCard();
        StackPane.setAlignment(pipCard, Pos.TOP_LEFT);

        videoViewport.getChildren().addAll(
                cinemaIdleBackdrop,
                previewPlaceholderBox,
                cinemaSwatchBar,
                screenImageView,
                cameraMainBlurBackdrop,
                cameraMainImageView,
                cameraMainWarmVignette,
                cameraMainOverlayPill,
                pipCard
        );

        videoViewport.widthProperty().addListener((obs, o, n) -> {
            updatePipBoundsAndPosition(false);
            updatePortraitFocusMask(cameraMainImageView);
        });
        videoViewport.heightProperty().addListener((obs, o, n) -> {
            updatePipBoundsAndPosition(false);
            updatePortraitFocusMask(cameraMainImageView);
        });

        stagePane.setCenter(videoViewport);

        // Live Bilingual Caption Stream Bar (between Cinema Stage & Control Dock)
        HBox captionBar = buildCaptionStreamBar();

        // Bottom Floating Studio Control Dock
        HBox dock = new HBox(5);
        dock.getStyleClass().add("stage-dock");
        dock.setAlignment(Pos.CENTER_LEFT);

        previewToggle.setSelected(true);
        camToggle.setSelected(true);
        micToggle.setSelected(true);

        setupDockLiquidToggle(previewToggle, "屏幕", "#C96442", "开启或关闭屏幕共享采集");
        setupDockLiquidToggle(camToggle, "镜头", "#C96442", "开启或关闭实时摄像头画面");
        setupDockLiquidToggle(micToggle, "麦克风", "#2F6F56", "开启或关闭麦克风收音");

        previewToggle.setOnAction(e -> {
            syncToggleVisuals();
            updateScreenPreviewState();
            refreshStageComposition();
        });
        camToggle.setOnAction(e -> {
            syncToggleVisuals();
            updateResolvedModeBadge();
            syncIdleCameraPreview();
            refreshStageComposition();
        });
        micToggle.setOnAction(e -> {
            syncToggleVisuals();
            updateResolvedModeBadge();
            syncAudioMeterState();
        });
        syncToggleVisuals();
        applyMirrorTransform();

        Region dockSpacer = new Region();
        HBox.setHgrow(dockSpacer, Priority.ALWAYS);

        startBtn.setText("开始录制");
        startBtn.setGraphic(UiIcons.stroke(UiIcons.RECORD_CIRCLE, 14, "#FFFFFF"));
        startBtn.getStyleClass().addAll("btn-primary", "dock-action-btn");
        startBtn.setMinWidth(Region.USE_PREF_SIZE);
        startBtn.setTooltip(new Tooltip("开始会议并同步录制桌面与音视频"));
        StudioMotion.installLiquidGlassButton(startBtn, 3.2);
        startBtn.setOnAction(e -> startMeeting());

        stopBtn.setText("结束纪要");
        stopBtn.setGraphic(UiIcons.stroke(UiIcons.STOP_SQUARE, 13, "#8A887E"));
        stopBtn.getStyleClass().addAll("btn-danger", "dock-action-btn");
        stopBtn.setMinWidth(Region.USE_PREF_SIZE);
        stopBtn.setTooltip(new Tooltip("结束录制并自动调用 Whisper 生成会议纪要"));
        StudioMotion.installLiquidGlassButton(stopBtn, 2.8);
        stopBtn.setDisable(true);
        stopBtn.disabledProperty().addListener((obs, wasDis, isDis) ->
                stopBtn.setGraphic(UiIcons.stroke(UiIcons.STOP_SQUARE, 13, isDis ? "#8A887E" : "#FFFFFF")));
        stopBtn.setOnAction(e -> stopMeetingAndTranscribe(false));

        dock.getChildren().addAll(previewToggle, camToggle, micToggle, dockSpacer, startBtn, stopBtn);

        col.getChildren().addAll(stagePane, captionBar, dock);
        return col;
    }

    private void buildCinemaSwatchBar() {
        cinemaSwatchBar.getStyleClass().add("cinema-swatch-pill");
        cinemaSwatchBar.setAlignment(Pos.CENTER_LEFT);
        cinemaSwatchBar.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        StudioMotion.CinemaPalette[] palettes = {
                StudioMotion.PALETTE_ROMAN,
                StudioMotion.PALETTE_ARRAKIS,
                StudioMotion.PALETTE_NORDIC
        };
        List<Button> swatchButtons = new ArrayList<>();
        for (int i = 0; i < palettes.length; i++) {
            final int idx = i;
            StudioMotion.CinemaPalette p = palettes[i];
            Button dotBtn = new Button();
            dotBtn.getStyleClass().add("cinema-swatch-btn");
            if (i == 0) {
                dotBtn.getStyleClass().add("cinema-swatch-btn-active");
            }
            Circle c = UiIcons.dot(4.6, p.dotHex);
            dotBtn.setGraphic(c);
            dotBtn.setTooltip(new Tooltip("切换舞台光影：" + p.name));
            dotBtn.setOnAction(e -> {
                for (int j = 0; j < swatchButtons.size(); j++) {
                    swatchButtons.get(j).getStyleClass().remove("cinema-swatch-btn-active");
                }
                dotBtn.getStyleClass().add("cinema-swatch-btn-active");
                cinemaGlassCtrl.switchPalette(p);
            });
            swatchButtons.add(dotBtn);
            cinemaSwatchBar.getChildren().add(dotBtn);
        }
    }

    private void setupDockLiquidToggle(ToggleButton toggle, String shortLabel, String onColorHex, String tip) {
        toggle.setText(shortLabel);
        toggle.getStyleClass().add("dock-toggle");
        toggle.setMinWidth(Region.USE_PREF_SIZE);
        toggle.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        toggle.setGraphicTextGap(6);
        toggle.setGraphic(StudioMotion.createLiquidGlassSwitch(toggle, onColorHex));
        toggle.setTooltip(new Tooltip(tip));
        StudioMotion.installLiquidGlassButton(toggle, 2.2);
    }

    private HBox buildCaptionStreamBar() {
        captionModePill.getStyleClass().add("caption-pill");
        captionModePill.setAlignment(Pos.CENTER_LEFT);
        captionModePill.setMinWidth(Region.USE_PREF_SIZE);
        captionModeText.getStyleClass().add("caption-pill-text");
        captionModePill.getChildren().addAll(captionModeDot, captionModeText);

        Region vRule = new Region();
        vRule.setMinWidth(1);
        vRule.setPrefWidth(1);
        vRule.setMaxWidth(1);
        vRule.setPrefHeight(24);
        vRule.setStyle("-fx-background-color: rgba(20, 20, 19, 0.09);");

        captionZhLabel.getStyleClass().add("caption-zh-text");
        captionZhLabel.setMinWidth(0);
        captionZhLabel.setMaxWidth(Double.MAX_VALUE);

        captionEnLabel.getStyleClass().add("caption-en-text");
        captionEnLabel.setMinWidth(0);
        captionEnLabel.setMaxWidth(Double.MAX_VALUE);

        VBox textCol = new VBox(2, captionZhLabel, captionEnLabel);
        textCol.setAlignment(Pos.CENTER_LEFT);
        textCol.setMinWidth(0);
        HBox.setHgrow(textCol, Priority.ALWAYS);

        captionTimeLabel.getStyleClass().add("caption-time-text");
        captionTimeLabel.setMinWidth(Region.USE_PREF_SIZE);

        captionStreamToggle.getStyleClass().add("caption-ctrl-btn");
        captionStreamToggle.setText("字幕");
        captionStreamToggle.setSelected(true);
        captionStreamToggle.setMinWidth(Region.USE_PREF_SIZE);
        captionStreamToggle.setTooltip(new Tooltip("开启或暂停会中双语字幕演示流"));
        captionStreamToggle.setOnAction(e -> {
            if (captionStreamToggle.isSelected()) {
                captionCleared = false;
                applyCurrentCaptionCue();
            } else {
                syncCaptionBadge();
            }
        });

        captionClearBtn.getStyleClass().add("caption-ctrl-btn");
        captionClearBtn.setMinWidth(Region.USE_PREF_SIZE);
        captionClearBtn.setTooltip(new Tooltip("清空当前字幕显示"));
        captionClearBtn.setOnAction(e -> {
            captionCleared = true;
            captionZhLabel.setText("字幕流已清屏，点击“字幕”或开始录制恢复双语字幕。");
            captionEnLabel.setText("Captions cleared. Re-enable captions or start recording to resume.");
            syncCaptionBadge();
        });

        HBox ctrlRow = new HBox(6, captionTimeLabel, captionStreamToggle, captionClearBtn);
        ctrlRow.setAlignment(Pos.CENTER_RIGHT);
        ctrlRow.setMinWidth(Region.USE_PREF_SIZE);

        HBox bar = new HBox(10, captionModePill, vRule, textCol, ctrlRow);
        bar.getStyleClass().add("caption-stream-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMinHeight(44);
        bar.setPrefHeight(46);
        bar.setMaxHeight(48);
        return bar;
    }

    private void buildPipOverlayCard() {
        pipCard.getStyleClass().add("pip-overlay-frame");
        pipCard.setMinSize(pipWidth, pipHeight);
        pipCard.setPrefSize(pipWidth, pipHeight);
        pipCard.setMaxSize(pipWidth, pipHeight);
        pipCard.setCursor(Cursor.OPEN_HAND);

        // Rounded inner video viewport clipped to match .pip-overlay-frame radius
        StackPane innerMedia = new StackPane();
        innerMedia.setMinSize(0, 0);
        Rectangle innerClip = new Rectangle();
        innerClip.setArcWidth(20);
        innerClip.setArcHeight(20);
        innerClip.widthProperty().bind(innerMedia.widthProperty());
        innerClip.heightProperty().bind(innerMedia.heightProperty());
        innerMedia.setClip(innerClip);

        pipBlurBackdrop.setPreserveRatio(false);
        pipBlurBackdrop.setSmooth(true);
        pipBlurBackdrop.fitWidthProperty().bind(innerMedia.widthProperty().add(32));
        pipBlurBackdrop.fitHeightProperty().bind(innerMedia.heightProperty().add(32));
        pipBlurBackdrop.setEffect(new GaussianBlur(12));
        pipBlurBackdrop.setVisible(false);

        pipImageView.setPreserveRatio(true);
        pipImageView.setSmooth(true);
        pipImageView.fitWidthProperty().bind(innerMedia.widthProperty());
        pipImageView.fitHeightProperty().bind(innerMedia.heightProperty());
        pipImageView.boundsInLocalProperty().addListener((obs, o, n) ->
                updatePortraitFocusMask(pipImageView));

        pipWarmVignette.setMouseTransparent(true);
        pipWarmVignette.setVisible(false);

        pipFallbackLabel.setStyle("-fx-text-fill: #B0AEA5; -fx-font-size: 11px;");
        pipFallbackBox.setAlignment(Pos.CENTER);
        pipFallbackBox.getChildren().addAll(UiIcons.stroke(UiIcons.CAMERA, 20, "#B0AEA5"), pipFallbackLabel);

        // Top overlay: quiet LIVE pill + minimal expand button
        pipLiveBadge.getStyleClass().add("pip-badge-live");
        pipLiveBadge.setGraphic(UiIcons.dot(2.6, "#FAF9F5"));
        pipLiveBadge.setGraphicTextGap(4);
        pipLiveBadge.setMinWidth(Region.USE_PREF_SIZE);

        Button expandCamBtn = new Button("全屏");
        expandCamBtn.setStyle(
                "-fx-background-color: rgba(28, 22, 18, 0.56); -fx-text-fill: #FAF1E1; "
                        + "-fx-font-size: 9.5px; -fx-padding: 2 7 2 7; -fx-background-radius: 999; "
                        + "-fx-border-color: rgba(255,248,238,0.22); -fx-border-radius: 999; -fx-border-width: 1; -fx-cursor: hand;"
        );
        expandCamBtn.setTooltip(new Tooltip("一键切换为人像主视角（也可拖拽本窗口贴合四角）"));
        expandCamBtn.setOnMousePressed(e -> e.consume());
        expandCamBtn.setOnAction(e -> modeCamMainBtn.setSelected(true));

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        HBox pipTopBar = new HBox(4, pipLiveBadge, topSpacer, expandCamBtn);
        pipTopBar.setAlignment(Pos.CENTER_LEFT);
        pipTopBar.setPadding(new Insets(6, 6, 0, 6));
        pipTopBar.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(pipTopBar, Pos.TOP_CENTER);

        // Bottom whisper-quiet tag (drag-to-snap hint moved to tooltip)
        pipFooterHint.setStyle("-fx-text-fill: rgba(250, 241, 225, 0.88); -fx-font-size: 9.5px;");
        HBox pipBottomBar = new HBox(pipFooterHint);
        pipBottomBar.setAlignment(Pos.CENTER_LEFT);
        pipBottomBar.setPadding(new Insets(3, 8, 4, 8));
        pipBottomBar.setStyle("-fx-background-color: linear-gradient(to top, rgba(28, 22, 18, 0.58) 0%, rgba(28, 22, 18, 0.0) 100%);");
        pipBottomBar.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(pipBottomBar, Pos.BOTTOM_CENTER);
        Tooltip.install(pipCard, new Tooltip("可拖拽移动并自动吸附至画面四角"));

        innerMedia.getChildren().addAll(pipFallbackBox, pipBlurBackdrop, pipImageView, pipWarmVignette, pipTopBar, pipBottomBar);
        pipCard.getChildren().add(innerMedia);

        // Draggable + 4-corner magnetic snap interaction
        pipCard.setOnMousePressed(e -> {
            pipDragging = true;
            pipDragAnchorX = e.getSceneX() - pipCard.getTranslateX();
            pipDragAnchorY = e.getSceneY() - pipCard.getTranslateY();
            pipCard.setCursor(Cursor.CLOSED_HAND);
            e.consume();
        });
        pipCard.setOnMouseDragged(e -> {
            if (!pipDragging) {
                return;
            }
            double vw = videoViewport.getWidth();
            double vh = videoViewport.getHeight();
            double maxX = Math.max(PIP_MARGIN, vw - pipWidth - PIP_MARGIN);
            double maxY = Math.max(PIP_MARGIN, vh - pipHeight - PIP_MARGIN);
            double nx = clamp(e.getSceneX() - pipDragAnchorX, PIP_MARGIN, maxX);
            double ny = clamp(e.getSceneY() - pipDragAnchorY, PIP_MARGIN, maxY);
            pipCard.setTranslateX(nx);
            pipCard.setTranslateY(ny);
            e.consume();
        });
        pipCard.setOnMouseReleased(e -> {
            if (!pipDragging) {
                return;
            }
            pipDragging = false;
            pipCard.setCursor(Cursor.OPEN_HAND);
            snapPipToNearestCorner();
            e.consume();
        });
    }

    private void snapPipToNearestCorner() {
        double vw = videoViewport.getWidth();
        double vh = videoViewport.getHeight();
        if (vw <= 0 || vh <= 0) {
            return;
        }
        double centerX = pipCard.getTranslateX() + pipWidth / 2.0;
        double centerY = pipCard.getTranslateY() + pipHeight / 2.0;
        boolean left = centerX < vw / 2.0;
        boolean top = centerY < vh / 2.0;
        if (top && left) {
            pipCorner = PipCorner.TOP_LEFT;
        } else if (top) {
            pipCorner = PipCorner.TOP_RIGHT;
        } else if (left) {
            pipCorner = PipCorner.BOTTOM_LEFT;
        } else {
            pipCorner = PipCorner.BOTTOM_RIGHT;
        }
        updatePipBoundsAndPosition(true);
    }

    private void updatePipBoundsAndPosition(boolean animate) {
        double vw = videoViewport.getWidth();
        double vh = videoViewport.getHeight();
        if (vw <= 40 || vh <= 40) {
            return;
        }
        pipWidth = clamp(Math.round(vw * 0.34), 184.0, 252.0);
        pipHeight = Math.round(pipWidth * 9.0 / 16.0);
        pipCard.setMinSize(pipWidth, pipHeight);
        pipCard.setPrefSize(pipWidth, pipHeight);
        pipCard.setMaxSize(pipWidth, pipHeight);

        double maxX = Math.max(PIP_MARGIN, vw - pipWidth - PIP_MARGIN);
        double maxY = Math.max(PIP_MARGIN, vh - pipHeight - PIP_MARGIN);
        double targetX;
        double targetY;
        switch (pipCorner) {
            case TOP_LEFT:
                targetX = PIP_MARGIN;
                targetY = PIP_MARGIN;
                break;
            case TOP_RIGHT:
                targetX = maxX;
                targetY = PIP_MARGIN;
                break;
            case BOTTOM_LEFT:
                targetX = PIP_MARGIN;
                targetY = maxY;
                break;
            case BOTTOM_RIGHT:
            default:
                targetX = maxX;
                targetY = maxY;
                break;
        }
        updatePortraitFocusMask(pipImageView);

        if (animate) {
            TranslateTransition tt = new TranslateTransition(Duration.millis(170), pipCard);
            tt.setToX(targetX);
            tt.setToY(targetY);
            tt.setInterpolator(Interpolator.EASE_OUT);
            tt.play();
        } else if (!pipDragging) {
            pipCard.setTranslateX(targetX);
            pipCard.setTranslateY(targetY);
        }
    }

    private VBox buildInspectorPanel() {
        VBox panel = new VBox(5);
        panel.getStyleClass().add("inspector-panel");
        panel.setPadding(new Insets(8, 10, 8, 10));
        panel.setPrefWidth(304);
        panel.setMinWidth(286);
        panel.setMaxWidth(320);

        // Panel Header + Refresh Hardware button
        Region headSpacer = new Region();
        HBox.setHgrow(headSpacer, Priority.ALWAYS);

        refreshHwBtn.setGraphic(UiIcons.stroke(UiIcons.REFRESH, 12, "#6E6C64"));
        refreshHwBtn.getStyleClass().addAll("btn-ghost", "btn-compact");
        refreshHwBtn.setTooltip(new Tooltip("重新扫描本地 DirectShow 摄像头与麦克风端口"));
        refreshHwBtn.setOnAction(e -> probeHardwareAsync());

        HBox head = new HBox(7,
                UiIcons.stroke(UiIcons.SLIDERS, 15, "#C96442"),
                createLabel("会议与采集控制台", "section-title"),
                headSpacer,
                refreshHwBtn
        );
        head.setAlignment(Pos.CENTER_LEFT);

        // Compact 4-row aligned studio configuration form
        titleField.setPromptText("输入会议主题，如：需求评审会");
        titleField.setText("面向对象课程项目周例会");
        titleField.setStyle("-fx-padding: 4 9 4 9; -fx-font-size: 11.5px;");
        titleField.setMinWidth(0);
        titleField.textProperty().addListener((obs, o, n) -> updateLiveMinutesDraft());

        whisperModeCombo.getItems().addAll("LOCAL_WHISPER", "OPENAI_API");
        whisperModeCombo.setValue(AppConfig.getInstance().getWhisperMode());
        whisperModeCombo.getStyleClass().add("studio-combo");
        whisperModeCombo.setMaxWidth(Double.MAX_VALUE);
        whisperModeCombo.setMinWidth(0);
        whisperModeCombo.setConverter(new StringConverter<String>() {
            @Override
            public String toString(String mode) {
                if ("LOCAL_WHISPER".equals(mode)) {
                    return "Local Whisper（本地离线）";
                }
                if ("OPENAI_API".equals(mode)) {
                    return "OpenAI Whisper API（云端）";
                }
                return mode == null ? "" : mode;
            }

            @Override
            public String fromString(String s) {
                return "LOCAL_WHISPER";
            }
        });

        camCombo.getStyleClass().add("studio-combo");
        camCombo.setMaxWidth(Double.MAX_VALUE);
        camCombo.setMinWidth(0);
        camCombo.setPromptText("未检测到摄像头");
        camCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (!updatingDeviceCombos && activeMeeting == null) {
                syncIdleCameraPreview();
            }
        });

        micCombo.getStyleClass().add("studio-combo");
        micCombo.setMaxWidth(Double.MAX_VALUE);
        micCombo.setMinWidth(0);
        micCombo.setPromptText("未检测到麦克风");
        micCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (!updatingDeviceCombos) {
                syncAudioMeterState();
            }
        });

        VBox formBlock = new VBox(3,
                buildCompactFormRow("主题", titleField),
                buildCompactFormRow("引擎", whisperModeCombo),
                buildCompactFormRow("视频", camCombo),
                buildCompactFormRow("音频", micCombo)
        );

        // Live Microphone Audio Waveform / VU Meter Card
        VBox vuCard = buildAudioVuCard();
        StudioMotion.installSpotlightSurface(vuCard, 9);

        // Live Meeting Key-Moment Bookmarking ("一键打点") Card
        VBox bookmarkCard = buildBookmarkCard();
        StudioMotion.installSpotlightSurface(bookmarkCard, 10);
        VBox.setVgrow(bookmarkCard, Priority.ALWAYS);

        // Live In-Meeting AI Minutes Draft Preview Card ("会中即时纪要")
        VBox liveDraftCard = buildLiveMinutesDraftCard();
        StudioMotion.installSpotlightSurface(liveDraftCard, 10);

        // Compact Live Hardware Diagnostics Footer
        captureModeBadge.getStyleClass().addAll("chip-indigo", "media-pill");
        captureModeBadge.setMinWidth(Region.USE_PREF_SIZE);

        Label diagTitle = createLabel("硬件诊断", "sub-heading");
        diagTitle.setMinWidth(Region.USE_PREF_SIZE);

        Region diagHeadSpacer = new Region();
        HBox.setHgrow(diagHeadSpacer, Priority.ALWAYS);
        HBox diagHead = new HBox(6,
                UiIcons.dot(3.5, "#4D7380"),
                diagTitle,
                diagHeadSpacer,
                captureModeBadge
        );
        diagHead.setAlignment(Pos.CENTER_LEFT);

        hardwareStatusLabel.getStyleClass().add("muted-text");
        hardwareStatusLabel.setStyle("-fx-font-size: 10.5px;");
        hardwareStatusLabel.setWrapText(false);
        hardwareStatusLabel.setMaxWidth(Double.MAX_VALUE);

        statusFooterLabel.getStyleClass().add("dim-text");
        statusFooterLabel.setStyle("-fx-font-size: 10px;");
        statusFooterLabel.setWrapText(false);
        statusFooterLabel.setMaxWidth(Double.MAX_VALUE);

        VBox diagBox = new VBox(2, diagHead, hardwareStatusLabel, statusFooterLabel);
        diagBox.getStyleClass().add("diag-box");
        diagBox.setPadding(new Insets(5, 9, 5, 9));

        panel.getChildren().addAll(head, formBlock, vuCard, bookmarkCard, liveDraftCard, diagBox);
        return panel;
    }

    private VBox buildLiveMinutesDraftCard() {
        liveDraftCountPill.getStyleClass().addAll("chip-indigo", "media-pill");
        liveDraftCountPill.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button openMinutesBtn = new Button("转全文");
        openMinutesBtn.getStyleClass().add("live-draft-link");
        openMinutesBtn.setGraphic(UiIcons.stroke(UiIcons.ARROW_RIGHT, 11, "#B35334", 1.7));
        openMinutesBtn.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        openMinutesBtn.setGraphicTextGap(2);
        openMinutesBtn.setMinWidth(Region.USE_PREF_SIZE);
        openMinutesBtn.setTooltip(new Tooltip("跳转到“纪要与检索”查看完整 AI 智能洞察与 HTML 简报"));
        openMinutesBtn.setOnAction(e -> {
            if (onOpenMinutes != null) {
                onOpenMinutes.run();
            }
        });

        HBox header = new HBox(5,
                UiIcons.stroke(UiIcons.SPARKLES, 12, "#C96442", 1.7),
                createLabel("会中即时纪要", "sub-heading"),
                liveDraftCountPill,
                spacer,
                openMinutesBtn
        );
        header.setAlignment(Pos.CENTER_LEFT);

        liveDraftSummaryLabel.getStyleClass().add("live-draft-summary");
        liveDraftSummaryLabel.setWrapText(true);
        liveDraftSummaryLabel.setMaxHeight(32);

        liveDraftKeywordsRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(4, header, liveDraftSummaryLabel, liveDraftKeywordsRow);
        card.getStyleClass().add("live-draft-card");
        card.setMinHeight(Region.USE_PREF_SIZE);
        return card;
    }

    private HBox buildCompactFormRow(String labelText, Region control) {
        Label lbl = createLabel(labelText, "field-label");
        lbl.setStyle("-fx-font-size: 12px; -fx-text-fill: #6E6C64;");
        lbl.setMinWidth(32);
        lbl.setPrefWidth(32);
        HBox.setHgrow(control, Priority.ALWAYS);
        HBox row = new HBox(8, lbl, control);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private VBox buildAudioVuCard() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        micVuStatusLabel.getStyleClass().addAll("chip-slate", "media-pill");
        micVuStatusLabel.setMinWidth(Region.USE_PREF_SIZE);

        HBox header = new HBox(6,
                UiIcons.stroke(UiIcons.ACTIVITY, 13, "#4D7380"),
                createLabel("麦克风实时声波仪", "sub-heading"),
                spacer,
                micVuStatusLabel
        );
        header.setAlignment(Pos.CENTER_LEFT);

        StackPane canvasHolder = new StackPane(micVuCanvas);
        canvasHolder.setMinSize(0, 26);
        canvasHolder.setPrefHeight(28);
        canvasHolder.setMaxHeight(30);
        micVuCanvas.setHeight(28);
        canvasHolder.setStyle("-fx-background-color: #F3F1EA; -fx-background-radius: 6; -fx-border-color: rgba(20, 20, 19, 0.08); -fx-border-radius: 6; -fx-border-width: 1;");
        canvasHolder.widthProperty().addListener((obs, oldW, newW) -> {
            double w = Math.max(120.0, newW.doubleValue());
            if (Math.abs(micVuCanvas.getWidth() - w) >= 1.0) {
                micVuCanvas.setWidth(w);
                renderAudioWaveform(lastAudioSnapshot);
            }
        });

        VBox card = new VBox(3, header, canvasHolder);
        card.getStyleClass().add("vu-meter-box");
        card.setPadding(new Insets(5, 9, 5, 9));
        return card;
    }

    private VBox buildBookmarkCard() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        bookmarkCountLabel.getStyleClass().addAll("chip-amber", "media-pill");
        bookmarkCountLabel.setMinWidth(Region.USE_PREF_SIZE);

        clearBookmarksBtn.getStyleClass().add("btn-ghost");
        clearBookmarksBtn.setStyle("-fx-padding: 2 7 2 7; -fx-font-size: 10.5px;");
        clearBookmarksBtn.setDisable(true);
        clearBookmarksBtn.setOnAction(e -> {
            liveBookmarks.clear();
            renderBookmarkList();
        });

        HBox header = new HBox(6,
                UiIcons.stroke(UiIcons.BOOKMARK, 13, "#A6721F"),
                createLabel("会议一键打点", "sub-heading"),
                bookmarkCountLabel,
                spacer,
                clearBookmarksBtn
        );
        header.setAlignment(Pos.CENTER_LEFT);

        bookmarkNoteField.setPromptText("可选备注（按 Enter 或点下方标签打点）");
        bookmarkNoteField.setStyle("-fx-padding: 3 8 3 8; -fx-font-size: 11px;");
        bookmarkNoteField.setOnAction(e -> addBookmark(MeetingBookmark.BookmarkType.HIGHLIGHT));

        Button tagHighlight = createBookmarkTagButton("重点", UiIcons.STAR, "#7E5109", "rgba(126,81,9,0.28)",
                MeetingBookmark.BookmarkType.HIGHLIGHT);
        Button tagAction = createBookmarkTagButton("待办", UiIcons.CHECK_SQUARE, "#2F6F56", "rgba(47,111,86,0.28)",
                MeetingBookmark.BookmarkType.ACTION);
        Button tagDecision = createBookmarkTagButton("决议", UiIcons.FLAG, "#B35334", "rgba(201,100,66,0.28)",
                MeetingBookmark.BookmarkType.DECISION);

        HBox tagRow = new HBox(5, tagHighlight, tagAction, tagDecision);
        tagRow.setAlignment(Pos.CENTER_LEFT);

        bookmarkListBox.setSpacing(3);
        bookmarkListBox.setPadding(new Insets(1, 1, 1, 1));
        bookmarkScrollPane.setContent(bookmarkListBox);
        bookmarkScrollPane.setFitToWidth(true);
        bookmarkScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        bookmarkScrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        bookmarkScrollPane.setMinHeight(50);
        bookmarkScrollPane.setPrefHeight(58);
        VBox.setVgrow(bookmarkScrollPane, Priority.ALWAYS);

        VBox card = new VBox(4, header, bookmarkNoteField, tagRow, bookmarkScrollPane);
        card.getStyleClass().add("bookmark-bar");
        card.setPadding(new Insets(5, 9, 5, 9));
        return card;
    }

    private Button createBookmarkTagButton(String text, String iconPath, String textHex, String borderRgba,
                                           MeetingBookmark.BookmarkType type) {
        Button btn = new Button(text);
        btn.setGraphic(UiIcons.stroke(iconPath, 12, textHex, 1.55));
        btn.setGraphicTextGap(4);
        btn.getStyleClass().add("bookmark-tag-btn");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setMinWidth(0);
        btn.setStyle("-fx-text-fill: " + textHex + "; -fx-border-color: " + borderRgba + "; -fx-padding: 3 5 3 5; -fx-font-size: 11px;");
        HBox.setHgrow(btn, Priority.ALWAYS);
        btn.setOnAction(e -> addBookmark(type));
        return btn;
    }

    private void addBookmark(MeetingBookmark.BookmarkType type) {
        long elapsed = computeCurrentElapsedSeconds();
        String note = bookmarkNoteField.getText();
        MeetingBookmark bm = new MeetingBookmark(elapsed, type, note);
        liveBookmarks.add(bm);
        bookmarkNoteField.clear();
        renderBookmarkList();
        Platform.runLater(() -> bookmarkScrollPane.setVvalue(1.0));
        statusFooterLabel.setText("已添加 [" + bm.formatTimestamp() + "] " + type.getLabel() + "，会后写入纪要。");
        statusFooterLabel.setTooltip(new Tooltip("[" + bm.formatTimestamp() + "] " + type.getSymbol() + " " + type.getLabel()
                + " · 结束会议后自动合并进 AI 纪要时间轴"));
    }

    private long computeCurrentElapsedSeconds() {
        if (activeMeeting == null) {
            return 0L;
        }
        return Math.max(0L, allowedMeetingSeconds - remainingMeetingSeconds);
    }

    private void renderBookmarkList() {
        bookmarkListBox.getChildren().clear();
        bookmarkCountLabel.setText(liveBookmarks.size() + " 条");
        clearBookmarksBtn.setDisable(liveBookmarks.isEmpty());
        updateLiveMinutesDraft();

        if (liveBookmarks.isEmpty()) {
            Label empty = new Label("点击上方标签实时打点，会议结束后自动合并进 AI 智能洞察时间轴。");
            empty.getStyleClass().add("dim-text");
            empty.setStyle("-fx-font-size: 11px;");
            empty.setWrapText(true);
            bookmarkListBox.getChildren().add(empty);
            return;
        }

        for (int i = 0; i < liveBookmarks.size(); i++) {
            final int index = i;
            MeetingBookmark bm = liveBookmarks.get(i);

            Label tsChip = new Label(bm.formatTimestamp());
            tsChip.getStyleClass().add("bookmark-time-chip");
            tsChip.setStyle("-fx-padding: 1 4 1 4; -fx-font-size: 9.5px;");
            tsChip.setMinWidth(Region.USE_PREF_SIZE);

            Label typeText = new Label(bm.getType().getLabel());
            typeText.setStyle("-fx-text-fill: " + bm.getType().getAccentHex()
                    + "; -fx-font-size: 10px; -fx-font-weight: bold;");
            HBox typePill = new HBox(3, UiIcons.dot(2.6, bm.getType().getAccentHex()), typeText);
            typePill.setAlignment(Pos.CENTER_LEFT);
            typePill.setMinWidth(Region.USE_PREF_SIZE);

            Label noteLbl = new Label(bm.getNote());
            noteLbl.setStyle("-fx-text-fill: #2A2926; -fx-font-size: 11px;");
            noteLbl.setMinWidth(0);
            noteLbl.setMaxWidth(Double.MAX_VALUE);
            noteLbl.setTooltip(new Tooltip(bm.toMinutesLine()));
            HBox.setHgrow(noteLbl, Priority.ALWAYS);

            Button removeBtn = new Button("×");
            removeBtn.setStyle(
                    "-fx-background-color: transparent; -fx-text-fill: #8A887E; -fx-font-size: 11.5px; "
                            + "-fx-padding: 0 3 0 3; -fx-cursor: hand;"
            );
            removeBtn.setMinWidth(Region.USE_PREF_SIZE);
            removeBtn.setOnAction(e -> {
                if (index < liveBookmarks.size()) {
                    liveBookmarks.remove(index);
                    renderBookmarkList();
                }
            });

            HBox row = new HBox(4, tsChip, typePill, noteLbl, removeBtn);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(2, 4, 2, 4));
            row.setStyle("-fx-background-color: rgba(20, 20, 19, 0.035); -fx-background-radius: 6;");
            bookmarkListBox.getChildren().add(row);
        }
    }

    private void setupViewModeButton(ToggleButton btn, StudioViewMode mode, String iconPath, String tooltipText) {
        btn.getStyleClass().add("studio-mode-btn");
        btn.setToggleGroup(viewModeGroup);
        btn.setUserData(mode);
        btn.setMinWidth(Region.USE_PREF_SIZE);
        btn.setTooltip(new Tooltip(tooltipText));
        btn.setGraphic(UiIcons.stroke(iconPath, 13, "#6E6C64"));
    }

    private void syncViewModeIcons() {
        updateModeIcon(modePipBtn, UiIcons.PICTURE_IN_PICTURE);
        updateModeIcon(modeCamMainBtn, UiIcons.CAMERA);
        updateModeIcon(modeScreenOnlyBtn, UiIcons.MONITOR);
    }

    private void updateModeIcon(ToggleButton btn, String iconPath) {
        btn.setGraphic(UiIcons.stroke(iconPath, 13, btn.isSelected() ? "#141413" : "#6E6C64"));
    }

    private void setupCameraLookButton(ToggleButton btn, CameraLook look) {
        btn.getStyleClass().add("camera-look-btn");
        btn.setToggleGroup(lookGroup);
        btn.setUserData(look);
        btn.setGraphic(UiIcons.dot(3.2, look.swatchHex));
        btn.setGraphicTextGap(4);
        btn.setMinWidth(Region.USE_PREF_SIZE);
        btn.setTooltip(new Tooltip(look.tooltip));
    }

    private void applyCameraLook() {
        boolean warm = currentCameraLook == CameraLook.WARM_FILM;
        boolean soft = currentCameraLook == CameraLook.SOFT_PORTRAIT;

        if (warm) {
            // Roman Afternoon #09 film grading: zero hue-shift (prevents 8-bit HSV contour banding on dark shadows)
            pipImageView.setEffect(buildWarmFilmEffect());
            cameraMainImageView.setEffect(buildWarmFilmEffect());
            GaussianBlur mainBlur = new GaussianBlur(16);
            mainBlur.setInput(buildWarmFilmEffect());
            cameraMainBlurBackdrop.setEffect(mainBlur);
            GaussianBlur pipBlur = new GaussianBlur(12);
            pipBlur.setInput(buildWarmFilmEffect());
            pipBlurBackdrop.setEffect(pipBlur);

            pipImageView.setClip(null);
            cameraMainImageView.setClip(null);
            pipBlurBackdrop.setVisible(false);
            cameraMainBlurBackdrop.setVisible(cameraMainImageView.isVisible());

            String warmStyle = "-fx-background-color: linear-gradient(from 0% 25% to 100% 75%, "
                    + "rgba(250,241,225,0.12) 0%, rgba(217,123,84,0.08) 48%, "
                    + "rgba(94,107,71,0.08) 82%, rgba(28,22,18,0.22) 100%);";
            pipWarmVignette.setStyle(warmStyle);
            cameraMainWarmVignette.setStyle(warmStyle);
            pipWarmVignette.setVisible(true);
            cameraMainWarmVignette.setVisible(cameraMainImageView.isVisible());
        } else if (soft) {
            // Silver Gelatin / Parisian Dawn optical veil: soft luminous center, gentle cool-tinted shadow edge
            pipImageView.setEffect(buildSoftFocusEffect());
            cameraMainImageView.setEffect(buildSoftFocusEffect());
            GaussianBlur mainBlur = new GaussianBlur(16);
            mainBlur.setInput(buildSoftFocusEffect());
            cameraMainBlurBackdrop.setEffect(mainBlur);
            GaussianBlur pipBlur = new GaussianBlur(12);
            pipBlur.setInput(buildSoftFocusEffect());
            pipBlurBackdrop.setEffect(pipBlur);

            String softStyle = "-fx-background-color: radial-gradient(center 50% 46%, radius 78%, "
                    + "rgba(248,242,236,0.11) 0%, rgba(156,184,198,0.05) 58%, rgba(23,28,36,0.24) 100%);";
            pipWarmVignette.setStyle(softStyle);
            cameraMainWarmVignette.setStyle(softStyle);
            pipWarmVignette.setVisible(true);
            cameraMainWarmVignette.setVisible(cameraMainImageView.isVisible());

            pipBlurBackdrop.setVisible(cameraLiveActive && pipImageView.getImage() != null);
            cameraMainBlurBackdrop.setVisible(cameraMainImageView.isVisible());
            updatePortraitFocusMask(pipImageView);
            updatePortraitFocusMask(cameraMainImageView);
        } else {
            pipImageView.setEffect(null);
            cameraMainImageView.setEffect(null);
            cameraMainBlurBackdrop.setEffect(new GaussianBlur(16));
            pipBlurBackdrop.setEffect(new GaussianBlur(12));
            pipImageView.setClip(null);
            cameraMainImageView.setClip(null);
            pipBlurBackdrop.setVisible(false);
            cameraMainBlurBackdrop.setVisible(cameraMainImageView.isVisible());
            pipWarmVignette.setVisible(false);
            cameraMainWarmVignette.setVisible(false);
        }
        applyMirrorTransform();
    }

    private static ColorAdjust buildWarmFilmEffect() {
        SepiaTone sepia = new SepiaTone(0.22);
        ColorAdjust grade = new ColorAdjust();
        grade.setInput(sepia);
        grade.setContrast(0.04);
        grade.setSaturation(-0.08);
        grade.setBrightness(0.03);
        return grade;
    }

    private static ColorAdjust buildSoftFocusEffect() {
        ColorAdjust softLift = new ColorAdjust();
        softLift.setBrightness(0.055);
        softLift.setContrast(0.04);
        softLift.setSaturation(-0.20);
        return softLift;
    }

    private void updatePortraitFocusMask(ImageView target) {
        if (currentCameraLook != CameraLook.SOFT_PORTRAIT) {
            target.setClip(null);
            return;
        }
        javafx.geometry.Bounds b = target.getBoundsInLocal();
        double w = b.getWidth();
        double h = b.getHeight();
        if (w <= 20 || h <= 20) {
            return;
        }
        Rectangle mask = new Rectangle(b.getMinX(), b.getMinY(), w, h);
        mask.setFill(new RadialGradient(
                0, 0, 0.5, 0.45, 0.58, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.rgb(255, 255, 255, 1.0)),
                new Stop(0.68, Color.rgb(255, 255, 255, 1.0)),
                new Stop(0.90, Color.rgb(255, 255, 255, 0.58)),
                new Stop(1.0, Color.rgb(255, 255, 255, 0.24))
        ));
        target.setClip(mask);
    }

    private void startCaptionTimeline() {
        stopCaptionTimeline();
        captionTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (closed) {
                return;
            }
            captionElapsedSec++;
            if (captionCleared || !captionStreamToggle.isSelected()) {
                return;
            }
            if (captionElapsedSec % 5 == 0) {
                captionIndex = (captionIndex + 1) % DEMO_CAPTIONS.length;
                applyCurrentCaptionCue();
                updateLiveMinutesDraft();
            } else {
                captionTimeLabel.setText(formatMmSs(activeMeeting != null ? computeCurrentElapsedSeconds() : captionElapsedSec));
            }
        }));
        captionTimeline.setCycleCount(Timeline.INDEFINITE);
        captionTimeline.play();
    }

    private void stopCaptionTimeline() {
        if (captionTimeline != null) {
            captionTimeline.stop();
            captionTimeline = null;
        }
    }

    private void applyCurrentCaptionCue() {
        if (captionCleared) {
            return;
        }
        CaptionCue cue = DEMO_CAPTIONS[captionIndex % DEMO_CAPTIONS.length];
        captionZhLabel.setText(cue.zh);
        captionEnLabel.setText(cue.en);
        captionTimeLabel.setText(formatMmSs(activeMeeting != null ? computeCurrentElapsedSeconds() : captionElapsedSec));
        syncCaptionBadge();
    }

    private void syncCaptionBadge() {
        captionModePill.getStyleClass().removeAll("caption-pill-live", "caption-pill-paused");
        boolean recording = activeMeeting != null;
        if (captionCleared || !captionStreamToggle.isSelected()) {
            captionModePill.getStyleClass().add("caption-pill-paused");
            captionModeDot.setFill(Color.web("#87867F"));
            captionModeText.setText(captionCleared ? "已清屏" : "已暂停");
        } else if (recording) {
            captionModePill.getStyleClass().add("caption-pill-live");
            captionModeDot.setFill(Color.web("#2F6F56"));
            captionModeText.setText("实时字幕");
        } else {
            captionModeDot.setFill(Color.web("#C96442"));
            captionModeText.setText("演示字幕");
        }
    }

    private void updateLiveMinutesDraft() {
        String title = titleField.getText() == null ? "" : titleField.getText().trim();
        int bmCount = liveBookmarks.size();
        liveDraftCountPill.setText(bmCount > 0 ? (bmCount + " 条打点") : "实时草稿");

        StringBuilder summary = new StringBuilder();
        if (bmCount > 0) {
            MeetingBookmark latest = liveBookmarks.get(bmCount - 1);
            summary.append("最新[").append(latest.formatTimestamp()).append("] ")
                    .append(latest.getType().getLabel()).append("：")
                    .append(latest.getNote());
            if (bmCount >= 2) {
                MeetingBookmark prev = liveBookmarks.get(bmCount - 2);
                summary.append("；另含 ").append(prev.getType().getLabel()).append("“")
                        .append(prev.getNote()).append("”");
            }
        } else {
            CaptionCue cue = DEMO_CAPTIONS[captionIndex % DEMO_CAPTIONS.length];
            summary.append(title.isEmpty() ? "" : ("主题「" + title + "」· ")).append(cue.zh);
        }
        liveDraftSummaryLabel.setText(summary.toString());
        liveDraftSummaryLabel.setTooltip(new Tooltip(summary.toString()));

        Set<String> keywords = new LinkedHashSet<>();
        if (title.contains("课程") || title.contains("OOP") || title.contains("面向对象")) {
            keywords.add("OOP多态");
        }
        for (int i = bmCount - 1; i >= 0 && keywords.size() < 2; i--) {
            String note = liveBookmarks.get(i).getNote();
            if (note.contains("摄像头") || note.contains("画中画")) {
                keywords.add("画中画");
            } else if (note.contains("单测") || note.contains("JUnit")) {
                keywords.add("单测回归");
            } else if (note.contains("Whisper")) {
                keywords.add("Whisper");
            } else {
                keywords.add(liveBookmarks.get(i).getType().getLabel());
            }
        }
        CaptionCue cue = DEMO_CAPTIONS[captionIndex % DEMO_CAPTIONS.length];
        for (String kw : cue.keywords) {
            if (keywords.size() < 3) {
                keywords.add(kw.length() > 10 ? kw.substring(0, 10) : kw);
            }
        }

        liveDraftKeywordsRow.getChildren().clear();
        for (String kw : keywords) {
            Label chip = new Label("# " + kw);
            chip.getStyleClass().add("live-draft-chip");
            chip.setMinWidth(Region.USE_PREF_SIZE);
            liveDraftKeywordsRow.getChildren().add(chip);
        }
    }

    private static String formatMmSs(long totalSec) {
        long s = Math.max(0L, totalSec);
        long mm = s / 60L;
        long ss = s % 60L;
        return String.format("%02d:%02d", mm, ss);
    }

    private void applyMirrorTransform() {
        boolean mirrored = mirrorToggle.isSelected();
        double scale = mirrored ? -1.0 : 1.0;
        pipImageView.setScaleX(scale);
        pipBlurBackdrop.setScaleX(scale);
        cameraMainImageView.setScaleX(scale);
        cameraMainBlurBackdrop.setScaleX(scale);
        mirrorToggle.setGraphic(UiIcons.stroke(UiIcons.FLIP_HORIZONTAL, 12, mirrored ? "#141413" : "#6E6C64"));
        String lookSuffix = currentCameraLook == CameraLook.NATURAL ? "" : (" · " + currentCameraLook.label);
        pipFooterHint.setText((mirrored ? "镜像" : "原视") + lookSuffix);
        cameraMainOverlayText.setText((cameraLiveActive ? "LIVE · " : "摄像头 · ")
                + (mirrored ? "自拍镜像" : "原始视角") + lookSuffix);
    }

    private void syncToggleVisuals() {
        // Liquid Glass Toggle Switches handle their own spring-animated ON/OFF visual states.
    }

    private void setRecordingUiState(boolean recording) {
        telemetryPill.setVisible(!recording);
        telemetryPill.setManaged(!recording);
        recBadge.setVisible(recording);
        recBadge.setManaged(recording);
        recBadge.setOpacity(1.0);
    }

    private void setBusyState(boolean busy) {
        busySpinner.setVisible(busy);
        busySpinner.setManaged(busy);
    }

    private void setHardwareControlsLocked(boolean locked) {
        camCombo.setDisable(locked);
        micCombo.setDisable(locked);
        refreshHwBtn.setDisable(locked);
        camToggle.setDisable(locked);
        micToggle.setDisable(locked);
    }

    public void resetCountdownDisplay() {
        AbstractUser user = SessionContext.getInstance().getCurrentUser();
        if (user == null || activeMeeting != null) {
            return;
        }
        int minutes = user.getMaxMeetingMinutes(AppConfig.getInstance());
        allowedMeetingSeconds = minutes * 60L;
        remainingMeetingSeconds = allowedMeetingSeconds;
        countdownLabel.setText(MembershipService.formatMeetingCountdown(remainingMeetingSeconds));
        countdownLabel.getStyleClass().remove("countdown-warn");
    }

    private void probeHardwareAsync() {
        hardwareStatusLabel.setText("正在探测 FFmpeg 及本地 DirectShow 摄像头/麦克风端口...");
        updateTelemetryPill("#C96442", "正在探测硬件端口...");
        Task<DeviceInventory> task = new Task<DeviceInventory>() {
            @Override
            protected DeviceInventory call() {
                return meetingService.probeHardware();
            }
        };
        task.setOnSucceeded(e -> {
            if (closed) {
                return;
            }
            lastInventory = task.getValue();
            updatingDeviceCombos = true;
            try {
                String prevCam = camCombo.getValue();
                camCombo.getItems().setAll(lastInventory.getVideoDevices());
                if (prevCam != null && lastInventory.getVideoDevices().contains(prevCam)) {
                    camCombo.setValue(prevCam);
                } else if (!lastInventory.getVideoDevices().isEmpty()) {
                    camCombo.getSelectionModel().selectFirst();
                }

                String prevMic = micCombo.getValue();
                micCombo.getItems().setAll(lastInventory.getAudioDevices());
                if (prevMic != null && lastInventory.getAudioDevices().contains(prevMic)) {
                    micCombo.setValue(prevMic);
                } else if (!lastInventory.getAudioDevices().isEmpty()) {
                    micCombo.getSelectionModel().selectFirst();
                }
            } finally {
                updatingDeviceCombos = false;
            }

            String ffState = lastInventory.isFfmpegAvailable()
                    ? formatFfmpegSummary(lastInventory.getFfmpegVersion())
                    : "未检测到 FFmpeg（仿真降级）";
            hardwareStatusLabel.setText(String.format("%s · 摄像头 %d · 麦克风 %d",
                    ffState, lastInventory.getVideoDevices().size(), lastInventory.getAudioDevices().size()));
            updateResolvedModeBadge();
            syncIdleCameraPreview();
            syncAudioMeterState();
            refreshStageComposition();
        });
        task.setOnFailed(e -> {
            hardwareStatusLabel.setText("硬件探测异常: " + task.getException().getMessage());
            updateTelemetryPill("#A6721F", "降级纯录屏");
            refreshStageComposition();
        });
        Thread t = new Thread(task, "hw-probe-worker");
        t.setDaemon(true);
        t.start();
    }

    private void updateResolvedModeBadge() {
        if (lastInventory == null) {
            return;
        }
        CaptureMode mode = lastInventory.resolveMode(camToggle.isSelected(), micToggle.isSelected());
        captureModeBadge.setText(formatCompactCaptureMode(mode));
        captureModeBadge.setTooltip(new Tooltip("当前采集策略：" + mode.getDescription()));
    }

    private static String formatCompactCaptureMode(CaptureMode mode) {
        switch (mode) {
            case SCREEN_CAM_MIC:
                return "屏幕+摄像头+麦";
            case SCREEN_MIC:
                return "屏幕+麦克风";
            case SCREEN_CAM_SILENT:
                return "屏幕+摄像头";
            case SCREEN_SILENT:
                return "纯屏幕录屏";
            case SIMULATED_FALLBACK:
            default:
                return "仿真降级";
        }
    }

    private void updateTelemetryPill(String dotHex, String text) {
        StudioMotion.morphStatusPill(telemetryPill, telemetryDot, telemetryLabel, dotHex, text);
    }

    private boolean isCameraHardwareReady() {
        return lastInventory != null
                && lastInventory.isFfmpegAvailable()
                && lastInventory.hasVideoDevice()
                && camCombo.getValue() != null
                && !camCombo.getValue().isBlank();
    }

    private void syncIdleCameraPreview() {
        if (closed || activeMeeting != null) {
            return;
        }
        if (!camToggle.isSelected()) {
            cameraLiveActive = false;
            cameraPreviewService.stopPreviewAsync();
            clearCameraImages();
            updateTelemetryPill("#A6721F", "降级纯录屏 · 摄像头已关");
            pipFallbackLabel.setText("摄像头已关闭");
            refreshStageComposition();
            return;
        }
        boolean syntheticSnapshot = Boolean.getBoolean(CameraPreviewService.SYNTHETIC_CAMERA_PROP);
        if (!syntheticSnapshot && !isCameraHardwareReady()) {
            cameraLiveActive = false;
            cameraPreviewService.stopPreviewAsync();
            clearCameraImages();
            updateTelemetryPill("#A6721F", "降级纯录屏 · 无摄像头");
            pipFallbackLabel.setText("未检测到摄像头");
            refreshStageComposition();
            return;
        }

        String camName = camCombo.getValue();
        pipFallbackLabel.setText("正在接通摄像头...");
        updateTelemetryPill("#C96442", "正在接通摄像头...");
        cameraPreviewService.startPreview(
                camName,
                CAMERA_PREVIEW_FPS,
                img -> onCameraFrameReceived(img, false),
                this::onIdleCameraStateChanged
        );
    }

    private void onIdleCameraStateChanged(CameraPreviewService.CameraPreviewState state) {
        if (closed || activeMeeting != null) {
            return;
        }
        switch (state) {
            case STARTING:
                updateTelemetryPill("#C96442", "正在接通摄像头...");
                pipLiveBadge.setText("连接中");
                break;
            case LIVE:
                cameraLiveActive = true;
                pipLiveBadge.setText("LIVE");
                updateTelemetryPill("#5E6B47", "摄像头已就绪");
                applyMirrorTransform();
                refreshStageComposition();
                break;
            case NO_DEVICE:
                cameraLiveActive = false;
                clearCameraImages();
                updateTelemetryPill("#A6721F", "降级纯录屏 · 无摄像头");
                pipFallbackLabel.setText("未检测到摄像头");
                refreshStageComposition();
                break;
            case ERROR:
                cameraLiveActive = false;
                clearCameraImages();
                updateTelemetryPill("#A6721F", "降级纯录屏 · 设备占用");
                pipFallbackLabel.setText("摄像头暂不可用");
                refreshStageComposition();
                break;
            case STOPPED:
            default:
                if (!camToggle.isSelected()) {
                    cameraLiveActive = false;
                    clearCameraImages();
                    updateTelemetryPill("#A6721F", "降级纯录屏 · 摄像头已关");
                }
                refreshStageComposition();
                break;
        }
    }

    private void onCameraFrameReceived(Image fxImg, boolean fromRecordingPipe) {
        if (closed) {
            return;
        }
        pipImageView.setImage(fxImg);
        pipBlurBackdrop.setImage(fxImg);
        cameraMainImageView.setImage(fxImg);
        cameraMainBlurBackdrop.setImage(fxImg);
        pipFallbackBox.setVisible(false);
        if (currentCameraLook == CameraLook.SOFT_PORTRAIT) {
            pipBlurBackdrop.setVisible(true);
        }
        if (!cameraLiveActive) {
            cameraLiveActive = true;
            pipLiveBadge.setText("LIVE");
            updateTelemetryPill("#5E6B47", fromRecordingPipe
                    ? "摄像头已就绪 · 录制中"
                    : "摄像头已就绪");
            applyMirrorTransform();
            refreshStageComposition();
        }
    }

    private void clearCameraImages() {
        pipImageView.setImage(null);
        pipBlurBackdrop.setImage(null);
        cameraMainImageView.setImage(null);
        cameraMainBlurBackdrop.setImage(null);
        pipBlurBackdrop.setVisible(false);
        cameraMainBlurBackdrop.setVisible(false);
        pipFallbackBox.setVisible(true);
    }

    private void refreshStageComposition() {
        boolean recording = activeMeeting != null;
        boolean hasScreenFrame = recording && previewToggle.isSelected() && screenImageView.getImage() != null;
        boolean camEnabledAndReady = camToggle.isSelected() && (cameraLiveActive || isCameraHardwareReady());

        if (currentViewMode == StudioViewMode.CAMERA_MAIN) {
            screenImageView.setVisible(false);
            pipCard.setVisible(false);
            pipCard.setManaged(false);

            boolean showMainCam = cameraLiveActive && cameraMainImageView.getImage() != null;
            cameraMainImageView.setVisible(showMainCam);
            cameraMainBlurBackdrop.setVisible(showMainCam);
            cameraMainWarmVignette.setVisible(showMainCam && currentCameraLook != CameraLook.NATURAL);
            cameraMainOverlayPill.setVisible(showMainCam);
            cinemaIdleBackdrop.setVisible(!showMainCam);
            cinemaSwatchBar.setVisible(!showMainCam);
            previewPlaceholderBox.setVisible(!showMainCam);
            if (!showMainCam) {
                placeholderTitleLabel.setText(camToggle.isSelected() ? "人像主视角等待接通" : "摄像头已关闭");
                placeholderSubLabel.setText(camToggle.isSelected()
                        ? "未检测到摄像头或正在连接，系统已自动保持降级保护。"
                        : "点击底部“摄像头”开启人像画面，或切换至“纯屏幕”。");
            }
            return;
        }

        if (currentViewMode == StudioViewMode.SCREEN_ONLY) {
            cameraMainImageView.setVisible(false);
            cameraMainBlurBackdrop.setVisible(false);
            cameraMainWarmVignette.setVisible(false);
            cameraMainOverlayPill.setVisible(false);
            pipCard.setVisible(false);
            pipCard.setManaged(false);

            screenImageView.setVisible(hasScreenFrame);
            cinemaIdleBackdrop.setVisible(!hasScreenFrame);
            cinemaSwatchBar.setVisible(!hasScreenFrame);
            previewPlaceholderBox.setVisible(!hasScreenFrame);
            if (!hasScreenFrame) {
                placeholderTitleLabel.setText("纯净屏幕共享模式已就绪");
                placeholderSubLabel.setText(recording
                        ? "点击底部“屏幕共享”恢复实时桌面画面预览。"
                        : "点击下方“开始会议并录制”，启动桌面与音频采集。");
            }
            return;
        }

        // StudioViewMode.PIP (Default)
        cameraMainImageView.setVisible(false);
        cameraMainBlurBackdrop.setVisible(false);
        cameraMainWarmVignette.setVisible(false);
        cameraMainOverlayPill.setVisible(false);

        screenImageView.setVisible(hasScreenFrame);
        cinemaIdleBackdrop.setVisible(!hasScreenFrame);
        cinemaSwatchBar.setVisible(!hasScreenFrame);
        previewPlaceholderBox.setVisible(!hasScreenFrame);
        if (!hasScreenFrame) {
            placeholderTitleLabel.setText(recording ? "屏幕预览已暂停" : "双路画中画工作台已就绪");
            placeholderSubLabel.setText(camEnabledAndReady
                    ? "本人摄像头已接通右下角悬浮窗，开始录制后主画布同步呈现桌面"
                    : "当前处于降级纯录屏策略，点击下方“开始会议并录制”启动采集");
        }

        boolean showPip = camEnabledAndReady;
        pipCard.setVisible(showPip);
        pipCard.setManaged(showPip);
        if (showPip) {
            updatePipBoundsAndPosition(false);
        }
    }

    private void syncAudioMeterState() {
        if (closed) {
            return;
        }
        if (!micToggle.isSelected()) {
            audioMeterService.stop();
            lastAudioSnapshot = AudioLevelMeterService.AudioMeterSnapshot.flat(AudioLevelMeterService.AudioMeterState.MUTED);
            updateMicVuBadge("已静音", "chip-slate");
            renderAudioWaveform(lastAudioSnapshot);
            return;
        }
        updateMicVuBadge("收音监听", "chip-emerald");
        audioMeterService.start(micCombo.getValue(), snap -> {
            if (closed) {
                return;
            }
            lastAudioSnapshot = snap;
            if (snap.getState() == AudioLevelMeterService.AudioMeterState.ACTIVE) {
                int pct = (int) Math.round(snap.getLevel() * 100);
                updateMicVuBadge(pct > 82 ? "高音量" : "收音正常", pct > 82 ? "chip-amber" : "chip-emerald");
            } else if (snap.getState() == AudioLevelMeterService.AudioMeterState.STANDBY) {
                updateMicVuBadge("音频待命", "chip-amber");
            } else {
                updateMicVuBadge("已静音", "chip-slate");
            }
            renderAudioWaveform(snap);
        });
    }

    private void updateMicVuBadge(String text, String chipClass) {
        micVuStatusLabel.setText(text);
        micVuStatusLabel.getStyleClass().removeAll("chip-emerald", "chip-amber", "chip-slate", "chip-indigo");
        micVuStatusLabel.getStyleClass().add(chipClass);
    }

    private void renderAudioWaveform(AudioLevelMeterService.AudioMeterSnapshot snap) {
        double w = micVuCanvas.getWidth();
        double h = micVuCanvas.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        GraphicsContext g = micVuCanvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);

        // Roman Afternoon warm parchment VU track & hairline center axis
        g.setFill(Color.web("#F3F1EA"));
        g.fillRoundRect(0, 0, w, h, 6, 6);

        double midY = h / 2.0;
        g.setStroke(Color.rgb(20, 20, 19, 0.08));
        g.setLineWidth(1.0);
        g.strokeLine(8, midY, w - 8, midY);

        double[] bars = snap != null ? snap.getBars() : new double[AudioLevelMeterService.BAR_COUNT];
        int count = bars.length;
        double padX = 10.0;
        double usableW = Math.max(20.0, w - padX * 2);
        double gap = 3.0;
        double barW = Math.max(3.0, (usableW - gap * (count - 1)) / count);
        double maxHalfH = (h - 10.0) / 2.0;

        boolean active = snap != null && snap.getState() == AudioLevelMeterService.AudioMeterState.ACTIVE;
        for (int i = 0; i < count; i++) {
            double rawV = active ? Math.max(0.0, Math.min(1.0, bars[i])) : 0.0;
            // Damped exponential smoothing for fluid Voice waveform motion (Libraries.dev Voice style)
            double prev = i < smoothedVuBars.length ? smoothedVuBars[i] : 0.0;
            double smooth = active ? (prev * 0.56 + rawV * 0.44) : (prev * 0.65);
            if (i < smoothedVuBars.length) {
                smoothedVuBars[i] = smooth;
            }
            double curvedV = active ? Math.pow(smooth, 0.72) : 0.0;
            // Subtle warm studio floor wave so meter clearly looks alive even in quiet rooms
            double floorEnv = Math.sin((i / (double) Math.max(1, count - 1)) * Math.PI);
            double liveFloor = active
                    ? (3.2 + 5.2 * floorEnv * (0.45 + 0.55 * Math.abs(Math.sin(i * 0.58 + System.currentTimeMillis() / 360.0))))
                    : (2.4 + 2.2 * Math.abs(Math.sin(i * 0.62)));
            double barHalfH = active ? Math.max(liveFloor, curvedV * maxHalfH) : liveFloor;
            double x = padX + i * (barW + gap);
            double y = midY - barHalfH;

            Color fill;
            if (!active) {
                fill = Color.web("#D5D1C5");
            } else if (rawV > 0.80) {
                fill = Color.web("#B23532");
            } else if (rawV > 0.55) {
                fill = Color.web("#D97B54");
            } else if (rawV > 0.22 || (i >= count / 3 && i <= count * 2 / 3)) {
                fill = Color.web("#5E6B47");
            } else {
                fill = Color.web("#C96442");
            }
            g.setFill(fill);
            g.fillRoundRect(x, y, barW, barHalfH * 2.0, 2.5, 2.5);
        }

        // Bottom thin peak-hold meter strip
        if (active && snap.getPeak() > 0.02) {
            double peakW = usableW * Math.min(1.0, snap.getPeak());
            g.setFill(snap.getPeak() > 0.80 ? Color.web("#B53333", 0.78) : Color.web("#4D7380", 0.65));
            g.fillRoundRect(padX, h - 3.5, peakW, 2.0, 2.0, 2.0);
        }
    }

    private void updateScreenPreviewState() {
        if (previewToggle.isSelected() && !stopBtn.isDisabled() && activeMeeting != null) {
            previewService.startPreview(5, img -> {
                if (!closed && activeMeeting != null && previewToggle.isSelected()) {
                    screenImageView.setImage(img);
                    refreshStageComposition();
                }
            });
        } else if (!previewToggle.isSelected()) {
            previewService.stopPreview();
            screenImageView.setImage(null);
            refreshStageComposition();
        }
    }

    private void startMeeting() {
        AbstractUser current = SessionContext.getInstance().getCurrentUser();
        if (current == null) {
            UiDialogs.showWarn("未登录", "请先登录后再发起会议。");
            return;
        }
        String meetingTitle = titleField.getText();
        boolean wantCam = camToggle.isSelected();
        boolean wantMic = micToggle.isSelected();
        String camName = camCombo.getValue();
        String micName = micCombo.getValue();

        startBtn.setDisable(true);
        setHardwareControlsLocked(true);
        setBusyState(true);
        updateTelemetryPill("#C96442", wantCam ? "切换单进程双路推流..." : "正在启动纯录屏采集...");
        statusFooterLabel.setText("正在平滑移交 DirectShow 摄像头句柄并启动 FFmpeg 音视频双录...");

        Task<MeetingService.ActiveMeeting> startTask = new Task<MeetingService.ActiveMeeting>() {
            @Override
            protected MeetingService.ActiveMeeting call() throws Exception {
                synchronized (captureLock) {
                    if (closed) {
                        return null;
                    }
                    // Release idle DirectShow camera lock BEFORE launching FFmpeg recorder (zero Device Busy!).
                    cameraPreviewService.stopPreviewAndWait();
                    if (wantCam) {
                        LiveCameraFrameBus.registerRecordingCameraConsumer(recordingCameraConsumer);
                    } else {
                        LiveCameraFrameBus.clearRecordingCameraConsumer(recordingCameraConsumer);
                    }
                    try {
                        activeMeeting = meetingService.startMeeting(current, meetingTitle, wantCam, wantMic, camName, micName);
                        return activeMeeting;
                    } catch (Exception ex) {
                        LiveCameraFrameBus.clearRecordingCameraConsumer(recordingCameraConsumer);
                        throw ex;
                    }
                }
            }
        };

        startTask.setOnSucceeded(e -> {
            if (closed || activeMeeting == null) {
                return;
            }
            setBusyState(false);
            stopBtn.setDisable(false);
            setRecordingUiState(true);
            syncCaptionBadge();
            allowedMeetingSeconds = activeMeeting.getAllowedMinutes() * 60L;
            remainingMeetingSeconds = allowedMeetingSeconds;
            startCountdownTimeline();

            CaptureMode actualMode = activeMeeting.getCaptureMode();
            boolean camInRecording = actualMode == CaptureMode.SCREEN_CAM_MIC
                    || actualMode == CaptureMode.SCREEN_CAM_SILENT;
            if (!camInRecording) {
                LiveCameraFrameBus.clearRecordingCameraConsumer(recordingCameraConsumer);
                cameraLiveActive = false;
                clearCameraImages();
                updateTelemetryPill("#A6721F", "降级纯录屏 · 录制中");
            } else {
                updateTelemetryPill("#2F6F56", "摄像头实时画面已接通 · 录制中");
            }

            if (previewToggle.isSelected()) {
                previewService.startPreview(5, img -> {
                    if (!closed && activeMeeting != null && previewToggle.isSelected()) {
                        screenImageView.setImage(img);
                        refreshStageComposition();
                    }
                });
            }
            refreshStageComposition();
            statusFooterLabel.setText("会议 [" + activeMeeting.getRecord().getMeetingCode() + "] 录制中 · 模式: "
                    + actualMode.getDescription() + "（上限 " + activeMeeting.getAllowedMinutes() + " 分钟）。");
        });

        startTask.setOnFailed(e -> {
            if (closed) {
                return;
            }
            LiveCameraFrameBus.clearRecordingCameraConsumer(recordingCameraConsumer);
            setBusyState(false);
            startBtn.setDisable(false);
            setHardwareControlsLocked(false);
            Throwable ex = startTask.getException();
            statusFooterLabel.setText("启动会议失败: " + ex.getMessage());
            syncIdleCameraPreview();
            UiDialogs.showError("会议启动失败", ex.getMessage());
        });

        Thread t = new Thread(startTask, "meeting-start-worker");
        t.setDaemon(true);
        t.start();
    }

    private void startCountdownTimeline() {
        stopCountdownTimeline();
        countdownLabel.setText(MembershipService.formatMeetingCountdown(remainingMeetingSeconds));
        countdownLabel.getStyleClass().remove("countdown-warn");

        meetingCountdownTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            remainingMeetingSeconds = Math.max(0, remainingMeetingSeconds - 1);
            countdownLabel.setText(MembershipService.formatMeetingCountdown(remainingMeetingSeconds));
            blinkState = !blinkState;
            recBadge.setOpacity(blinkState ? 1.0 : 0.45);
            if (remainingMeetingSeconds <= 60 && !countdownLabel.getStyleClass().contains("countdown-warn")) {
                countdownLabel.getStyleClass().add("countdown-warn");
            }
            if (remainingMeetingSeconds == 0) {
                stopCountdownTimeline();
                stopMeetingAndTranscribe(true);
            }
        }));
        meetingCountdownTimer.setCycleCount(Timeline.INDEFINITE);
        meetingCountdownTimer.play();
    }

    private void stopCountdownTimeline() {
        if (meetingCountdownTimer != null) {
            meetingCountdownTimer.stop();
            meetingCountdownTimer = null;
        }
    }

    private void stopMeetingAndTranscribe(boolean autoTriggeredByTimeout) {
        if (activeMeeting == null) {
            return;
        }
        long meetingId = activeMeeting.getRecord().getId();
        String chosenWhisperMode = whisperModeCombo.getValue();

        // Snapshot all timestamped live bookmarks to persist into the generated meeting minutes.
        List<String> bookmarkLines = new ArrayList<>();
        for (MeetingBookmark bm : liveBookmarks) {
            bookmarkLines.add(bm.toMinutesLine());
        }

        stopCountdownTimeline();
        previewService.stopPreview();
        screenImageView.setImage(null);
        setRecordingUiState(false);
        stopBtn.setDisable(true);
        setBusyState(true);
        statusFooterLabel.setText(autoTriggeredByTimeout
                ? "会议倒计时结束，正在保存音视频、合并实时打点并执行 Whisper 转录..."
                : "正在停止 FFmpeg 录制、封装 MP4/WAV 并调用 Whisper 生成智能会议纪要...");

        Task<StopAndTranscribeOutcome> finishTask = new Task<StopAndTranscribeOutcome>() {
            @Override
            protected StopAndTranscribeOutcome call() throws Exception {
                MeetingService.MeetingFinishResult finishRes;
                synchronized (captureLock) {
                    if (closed) {
                        return null;
                    }
                    try {
                        finishRes = meetingService.stopMeeting(meetingId);
                    } finally {
                        LiveCameraFrameBus.clearRecordingCameraConsumer(recordingCameraConsumer);
                    }
                }
                MeetingRecord record = finishRes.getRecord();
                if (record.getStatus() != MeetingStatus.FINISHED) {
                    throw new IllegalStateException("录制未成功，未生成会议纪要。" + finishRes.getMessage());
                }
                String transcriptMsg;
                try {
                    MinutesService.MinutesTranscriptionOutcome outcome =
                            minutesService.transcribeAndSave(record, chosenWhisperMode, bookmarkLines);
                    transcriptMsg = outcome.getNotice();
                } catch (Exception transcribeEx) {
                    String basePlaceholder = "【自动转录待完成】" + transcribeEx.getMessage()
                            + "\n\n您可安装 faster-whisper 或配置 API Key 后，在“历史与回放”中点击“重新 Whisper 转录”，或直接在此编辑保存会议纪要。";
                    String merged = MinutesService.mergeBookmarksIntoContent(basePlaceholder, bookmarkLines);
                    minutesService.saveMinutes(record.getId(), merged, chosenWhisperMode + "_PENDING");
                    transcriptMsg = "录制文件已保存，但自动转录提示：" + transcribeEx.getMessage();
                }
                return new StopAndTranscribeOutcome(finishRes, transcriptMsg, bookmarkLines.size());
            }
        };

        finishTask.setOnSucceeded(e -> {
            if (closed) {
                return;
            }
            activeMeeting = null;
            setBusyState(false);
            startBtn.setDisable(false);
            setHardwareControlsLocked(false);
            resetCountdownDisplay();

            liveBookmarks.clear();
            renderBookmarkList();
            syncCaptionBadge();
            syncIdleCameraPreview();
            refreshStageComposition();

            StopAndTranscribeOutcome res = finishTask.getValue();
            if (res == null) {
                return;
            }
            MeetingRecord rec = res.finishResult.getRecord();
            statusFooterLabel.setText("会议 [" + rec.getMeetingCode() + "] 已保存（时长 " + rec.getDurationSec() + " 秒）。"
                    + res.transcriptMessage);

            String bookmarkSummary = res.bookmarkCount > 0
                    ? "\n实时打点：已合并 " + res.bookmarkCount + " 条时间轴打点至 AI 纪要"
                    : "";
            UiDialogs.showInfo("会议已结束",
                    "会议编号：" + rec.getMeetingCode() + "\n"
                            + "实际时长：" + rec.getDurationSec() + " 秒\n"
                            + "视频文件：" + (rec.getVideoPath() != null ? rec.getVideoPath() : "无（降级模式）") + "\n"
                            + "音频文件：" + (rec.getAudioPath() != null ? rec.getAudioPath() : "无")
                            + bookmarkSummary + "\n\n"
                            + "纪要状态：" + res.transcriptMessage);

            if (onMinutesReady != null) {
                onMinutesReady.accept(rec.getId());
            }
        });

        finishTask.setOnFailed(e -> {
            if (closed) {
                return;
            }
            activeMeeting = null;
            setBusyState(false);
            startBtn.setDisable(false);
            setHardwareControlsLocked(false);
            resetCountdownDisplay();
            syncIdleCameraPreview();
            refreshStageComposition();

            Throwable ex = finishTask.getException();
            statusFooterLabel.setText("结束会议异常: " + ex.getMessage());
            UiDialogs.showError("结束会议失败", ex.getMessage());
        });

        Thread t = new Thread(finishTask, "meeting-stop-worker");
        t.setDaemon(true);
        t.start();
    }

    public void shutdown() {
        closed = true;
        cinemaGlassCtrl.stop();
        stopCountdownTimeline();
        stopCaptionTimeline();
        previewService.stopPreview();
        audioMeterService.stop();
        LiveCameraFrameBus.clearRecordingCameraConsumer(recordingCameraConsumer);
        cameraPreviewService.shutdown();
        synchronized (captureLock) {
            if (activeMeeting != null && meetingService.isRecording()) {
                try {
                    MeetingService.MeetingFinishResult result = meetingService.stopMeeting(activeMeeting.getRecord().getId());
                    if (result.getRecord().getStatus() != MeetingStatus.FINISHED) {
                        log.error("Recording failed during shutdown: {}", result.getMessage());
                    }
                } catch (Exception ex) {
                    log.error("Could not finalize the recording during shutdown", ex);
                }
            }
            activeMeeting = null;
        }
    }

    private static double clamp(double val, double min, double max) {
        return Math.max(min, Math.min(max, val));
    }

    private static String formatFfmpegSummary(String rawVersion) {
        if (rawVersion == null || rawVersion.isBlank()) {
            return "FFmpeg 就绪";
        }
        String trimmed = rawVersion.trim();
        String lower = trimmed.toLowerCase();
        if (lower.startsWith("ffmpeg version ")) {
            String rest = trimmed.substring("ffmpeg version ".length()).trim();
            int sp = rest.indexOf(' ');
            String token = sp > 0 ? rest.substring(0, sp) : rest;
            int dash = token.indexOf('-');
            if (dash > 0) {
                token = token.substring(0, dash);
            }
            return "FFmpeg " + token + " 就绪";
        }
        return trimmed.length() > 24 ? "FFmpeg 就绪 (" + trimmed.substring(0, 21) + "...)" : "FFmpeg 就绪 (" + trimmed + ")";
    }

    private static Label createLabel(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        return l;
    }

    private static final class StopAndTranscribeOutcome {
        final MeetingService.MeetingFinishResult finishResult;
        final String transcriptMessage;
        final int bookmarkCount;

        StopAndTranscribeOutcome(MeetingService.MeetingFinishResult finishResult,
                                 String transcriptMessage, int bookmarkCount) {
            this.finishResult = finishResult;
            this.transcriptMessage = transcriptMessage;
            this.bookmarkCount = bookmarkCount;
        }
    }
}
