package com.smartmeet.ui;

import com.smartmeet.config.AppConfig;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.UserType;
import com.smartmeet.service.AuthService;
import com.smartmeet.service.MeetingService;
import com.smartmeet.service.MembershipService;
import com.smartmeet.service.MinutesService;
import com.smartmeet.service.SessionContext;
import com.smartmeet.service.transcription.TranscriptionFactory;
import com.smartmeet.service.transcription.TranscriptionStrategy;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Primary desktop shell with Warm Editorial navigation rail, global Ctrl+K Command Palette,
 * live membership countdown header, and dynamic role-aware views.
 */
public class MainDashboardView extends StackPane {

    private final AuthService authService;
    private final MembershipService membershipService;
    private final MeetingService meetingService;
    private final MinutesService minutesService;
    private final Runnable onLogout;

    private final BorderPane shellRoot = new BorderPane();
    private final BorderPane contentShell = new BorderPane();
    private final StudioMotion.AmbientBackdropPane workspaceBackdrop = new StudioMotion.AmbientBackdropPane(false);
    private final Region navActiveBar = new Region();
    private final javafx.scene.layout.Pane navRailOverlay = new javafx.scene.layout.Pane();
    private Button currentActiveNavBtn;

    private final Label pageTitleLabel = new Label();
    private final Label pageSubtitleLabel = new Label();
    private final Map<Button, String[]> pageMeta = new HashMap<>();
    private final Map<Button, String> navIconPaths = new HashMap<>();

    private static final Map<String, String> PAGE_SUBTITLES = Map.of(
            "视频会议室", "屏幕共享、人像画中画、声波仪与实时打点",
            "纪要与检索", "AI 智能洞察、可交互待办与多词高亮检索",
            "历史与回放", "媒体资产总览、本地回放与 Whisper 重转录",
            "会员充值中心", "多态权益引擎、顺延时间轴模拟与充值流水",
            "管理员看板", "可视化经营驾驶舱、OOP 透视与会员调控");

    private final Label badgeLabel = new Label();
    private final Label quotaLabel = new Label();
    private final Label membershipCountdownLabel = new Label();

    private final StackPane avatarHolder = new StackPane();
    private final Label sidebarUserName = new Label();
    private final Label sidebarUserHandle = new Label();

    private final List<Button> navButtons = new ArrayList<>();
    private Button navMeetingBtn;
    private Button navMinutesBtn;
    private Button navHistoryBtn;
    private Button navMembershipBtn;
    private Button navAdminBtn;

    private MeetingRoomPane meetingRoomPane;
    private MinutesPane minutesPane;
    private HistoryPane historyPane;
    private MembershipPane membershipPane;
    private AdminPane adminPane;
    private Node activePane;

    private CommandPaletteOverlay commandPalette;
    private Timeline membershipTicker;

    private final EventHandler<KeyEvent> sceneKeyFilter = this::handleGlobalKeyEvent;

    public MainDashboardView(AuthService authService, MembershipService membershipService,
                             MeetingService meetingService, MinutesService minutesService,
                             Runnable onLogout) {
        this.authService = authService;
        this.membershipService = membershipService;
        this.meetingService = meetingService;
        this.minutesService = minutesService;
        this.onLogout = onLogout;

        initSubPanes();
        buildShell();
        initCommandPalette();
        attachGlobalShortcutHook();
        refreshHeaderState();
        startMembershipTicker();
        switchToPane(meetingRoomPane, navMeetingBtn);
    }

    private void initSubPanes() {
        minutesPane = new MinutesPane(minutesService);
        meetingRoomPane = new MeetingRoomPane(meetingService, minutesService, meetingId -> {
            minutesPane.selectMeetingId(meetingId);
            switchToPane(minutesPane, navMinutesBtn);
        }, this::navigateToMinutes);
        historyPane = new HistoryPane(meetingService, minutesService, meetingId -> {
            minutesPane.selectMeetingId(meetingId);
            switchToPane(minutesPane, navMinutesBtn);
        });
        membershipPane = new MembershipPane(authService, membershipService, () -> {
            refreshHeaderState();
            meetingRoomPane.resetCountdownDisplay();
        });
        adminPane = new AdminPane(membershipService, () -> {
            authService.refreshCurrentUser();
            refreshHeaderState();
            meetingRoomPane.resetCountdownDisplay();
        });
    }

    private void buildShell() {
        // Left Warm Editorial Navigation Rail
        VBox sidebar = new VBox();
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(218);
        sidebar.setMinWidth(210);

        StackPane brandMark = UiIcons.createBrandMark(34);
        Label brand = new Label("智会通");
        brand.getStyleClass().add("brand-title");
        Label sub = new Label("SmartMeet Studio");
        sub.getStyleClass().add("brand-sub");
        VBox brandTexts = new VBox(0, brand, sub);
        brandTexts.setAlignment(Pos.CENTER_LEFT);

        HBox brandHeader = new HBox(11, brandMark, brandTexts);
        brandHeader.setAlignment(Pos.CENTER_LEFT);
        brandHeader.setPadding(new Insets(0, 6, 8, 6));

        Label workspaceGroup = new Label("核心工作台");
        workspaceGroup.getStyleClass().add("nav-group-label");

        navMeetingBtn = createNavButton("视频会议室", UiIcons.VIDEO, this::navigateToMeeting);
        navMinutesBtn = createNavButton("纪要与检索", UiIcons.FILE_TEXT, this::navigateToMinutes);
        navHistoryBtn = createNavButton("历史与回放", UiIcons.HISTORY, this::navigateToHistory);
        navMembershipBtn = createNavButton("会员充值中心", UiIcons.CROWN, this::navigateToMembership);

        sidebar.getChildren().addAll(
                brandHeader, workspaceGroup,
                navMeetingBtn, navMinutesBtn, navHistoryBtn, navMembershipBtn
        );

        AbstractUser current = SessionContext.getInstance().getCurrentUser();
        if (current != null && current.canAccessAdminPanel()) {
            Label adminGroup = new Label("系统运维");
            adminGroup.getStyleClass().add("nav-group-label");
            navAdminBtn = createNavButton("管理员看板", UiIcons.SHIELD, this::navigateToAdmin);
            sidebar.getChildren().addAll(adminGroup, navAdminBtn);
        }

        Region navSpacer = new Region();
        VBox.setVgrow(navSpacer, Priority.ALWAYS);

        // Bottom User Profile & Logout Card
        sidebarUserName.getStyleClass().add("sidebar-user-name");
        sidebarUserHandle.getStyleClass().add("sidebar-user-handle");
        VBox userTextCol = new VBox(1, sidebarUserName, sidebarUserHandle);
        userTextCol.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(userTextCol, Priority.ALWAYS);

        HBox profileTop = new HBox(10, avatarHolder, userTextCol);
        profileTop.setAlignment(Pos.CENTER_LEFT);

        Button logoutBtn = new Button("退出登录");
        logoutBtn.setGraphic(UiIcons.stroke(UiIcons.LOGOUT, 14, "#6E6C64"));
        logoutBtn.getStyleClass().add("nav-logout-btn");
        logoutBtn.setMaxWidth(Double.MAX_VALUE);
        logoutBtn.setOnAction(e -> requestLogout());

        VBox profileCard = new VBox(10, profileTop, logoutBtn);
        profileCard.getStyleClass().add("sidebar-profile-card");

        sidebar.getChildren().addAll(navSpacer, profileCard);

        // Animated sliding vertical indicator rail anchored to the left edge of the sidebar
        navActiveBar.getStyleClass().add("nav-active-rail");
        navActiveBar.setPrefSize(3, 22);
        navActiveBar.setMaxSize(3, 22);
        navActiveBar.setManaged(false);
        navActiveBar.setVisible(false);
        navRailOverlay.setMouseTransparent(true);
        navRailOverlay.getChildren().add(navActiveBar);
        sidebar.heightProperty().addListener((o, ov, nv) -> moveNavActiveRail(currentActiveNavBtn, false));

        StackPane sidebarStack = new StackPane(sidebar, navRailOverlay);
        sidebarStack.setPrefWidth(218);
        sidebarStack.setMinWidth(210);
        shellRoot.setLeft(sidebarStack);

        // Top Header Bar
        HBox topBar = new HBox(10);
        topBar.getStyleClass().add("topbar");
        topBar.setAlignment(Pos.CENTER_LEFT);

        pageTitleLabel.getStyleClass().add("page-title");
        pageSubtitleLabel.getStyleClass().add("page-subtitle");
        pageSubtitleLabel.setMinWidth(0);
        VBox pageHead = new VBox(2, pageTitleLabel, pageSubtitleLabel);
        pageHead.setMinWidth(0);

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);

        // Sleek Ctrl+K Global Command Trigger Pill
        Button cmdTriggerBtn = buildCommandTriggerPill();

        // Privilege & Quota Pill
        badgeLabel.setMinWidth(Region.USE_PREF_SIZE);
        quotaLabel.getStyleClass().add("header-quota-text");
        quotaLabel.setMinWidth(Region.USE_PREF_SIZE);
        HBox quotaPill = new HBox(8, badgeLabel, quotaLabel);
        quotaPill.getStyleClass().add("header-pill");
        quotaPill.setAlignment(Pos.CENTER_LEFT);
        quotaPill.setMinWidth(Region.USE_PREF_SIZE);

        // Live Membership Countdown Dark-Ink Dynamic Island Pill
        Circle islandDot = UiIcons.dot(3.2, "#C96442");
        StudioMotion.installPulse(islandDot);
        Label cdCaption = new Label("有效期");
        cdCaption.getStyleClass().add("ink-island-caption");
        cdCaption.setMinWidth(Region.USE_PREF_SIZE);
        membershipCountdownLabel.getStyleClass().add("topbar-countdown");
        membershipCountdownLabel.setMinWidth(Region.USE_PREF_SIZE);

        HBox clockPill = new HBox(7,
                islandDot,
                cdCaption,
                membershipCountdownLabel);
        clockPill.getStyleClass().add("ink-island-pill");
        clockPill.setAlignment(Pos.CENTER_LEFT);
        clockPill.setMinWidth(Region.USE_PREF_SIZE);

        topBar.getChildren().addAll(pageHead, topSpacer, cmdTriggerBtn, quotaPill, clockPill);
        contentShell.setTop(topBar);
        contentShell.getStyleClass().add("workspace-content-shell");
        StackPane workspaceLayer = new StackPane(workspaceBackdrop, contentShell);
        shellRoot.setCenter(workspaceLayer);

        getChildren().add(shellRoot);
        StudioMotion.enhanceSubtree(shellRoot);
    }

    private Button buildCommandTriggerPill() {
        Label text = new Label("快捷命令");
        text.getStyleClass().add("cmd-trigger-text");
        text.setMinWidth(Region.USE_PREF_SIZE);

        Label kbd = new Label("Ctrl+K");
        kbd.getStyleClass().add("kbd-cap");
        kbd.setMinWidth(Region.USE_PREF_SIZE);

        HBox inner = new HBox(7, UiIcons.stroke(UiIcons.SEARCH, 13, "#C96442"), text, kbd);
        inner.setAlignment(Pos.CENTER_LEFT);

        Button btn = new Button();
        btn.setGraphic(inner);
        btn.getStyleClass().add("cmd-trigger-btn");
        btn.setFocusTraversable(false);
        btn.setMinWidth(Region.USE_PREF_SIZE);
        btn.setOnAction(e -> openCommandPalette());
        return btn;
    }

    private void initCommandPalette() {
        commandPalette = new CommandPaletteOverlay(buildPaletteCommands());
        getChildren().add(commandPalette);
    }

    private List<CommandPaletteOverlay.CommandAction> buildPaletteCommands() {
        List<CommandPaletteOverlay.CommandAction> cmds = new ArrayList<>();
        cmds.add(new CommandPaletteOverlay.CommandAction(
                "nav-meeting", "工作台导航", "视频会议室",
                "屏幕共享、人像画中画、声波仪监测与一键打点",
                "meeting video camera pip screen 会议 视频 摄像头 画中画 录屏 hy",
                UiIcons.VIDEO, "#C96442", "G M", this::navigateToMeeting
        ));
        cmds.add(new CommandPaletteOverlay.CommandAction(
                "nav-minutes", "工作台导航", "纪要与检索",
                "AI 智能洞察摘要、可交互待办清单与多词高亮检索",
                "minutes ai whisper search insight 纪要 洞察 检索 摘要 待办 jy",
                UiIcons.FILE_TEXT, "#2F6F56", "G N", this::navigateToMinutes
        ));
        cmds.add(new CommandPaletteOverlay.CommandAction(
                "nav-history", "工作台导航", "历史与回放",
                "媒体资产统计、本地 MP4/WAV 播放与 Whisper 重转录",
                "history playback mp4 wav archive 历史 回放 媒体 重转录 ls",
                UiIcons.HISTORY, "#4D7380", "G H", this::navigateToHistory
        ));
        cmds.add(new CommandPaletteOverlay.CommandAction(
                "nav-membership", "工作台导航", "会员充值中心",
                "可视化续费顺延时间轴模拟、120/365 天口径切换与模拟流水",
                "membership vip recharge timeline plan 会员 充值 续费 顺延 套餐 hy",
                UiIcons.CROWN, "#A6721F", "G V", this::navigateToMembership
        ));

        AbstractUser current = SessionContext.getInstance().getCurrentUser();
        if (current != null && current.canAccessAdminPanel()) {
            cmds.add(new CommandPaletteOverlay.CommandAction(
                    "nav-admin", "工作台导航", "管理员看板",
                    "自定义 Canvas 业务图表、OOP 运行时透视与用户权益调控",
                    "admin dashboard chart kpi oop 管理员 看板 图表 驾驶舱 运维 gl",
                    UiIcons.SHIELD, "#7A6855", "G A", this::navigateToAdmin
            ));
        }

        cmds.add(new CommandPaletteOverlay.CommandAction(
                "act-start-meeting", "快捷操作", "快速跳转会议录制工作台",
                "立即切换至视频会议室并校准单次会议时长配额",
                "record start quick studio 开始 录制 会议室 lz",
                UiIcons.RECORD_CIRCLE, "#B53333", "R", () -> {
                    navigateToMeeting();
                    meetingRoomPane.resetCountdownDisplay();
                }
        ));
        cmds.add(new CommandPaletteOverlay.CommandAction(
                "act-refresh", "快捷操作", "刷新当前视图数据",
                "重新同步当前会话权益、倒计时与数据库最新记录",
                "refresh reload sync 刷新 同步 更新 sx",
                UiIcons.REFRESH, "#4D7380", "Ctrl+R", this::refreshActiveView
        ));
        // Quick-open interactive Brand & Design System Showcase in browser (defense bonus!)
        cmds.add(new CommandPaletteOverlay.CommandAction(
                "act-brand-showcase", "系统架构透视", "打开品牌图标与设计规范页",
                "在浏览器中打开交互式 SVG 图标结构拆解与瑞士编辑风设计令牌页",
                "brand icon design system showcase svg html 品牌 图标 设计 规范 展示",
                UiIcons.GLOBE, "#C96442", "B", this::openBrandShowcase
        ));
        cmds.add(new CommandPaletteOverlay.CommandAction(
                "act-oop-inspector", "系统架构透视", "打开 OOP 运行时多态与架构透视",
                "实时查看当前多态实例类、HikariCP 连接池与 Whisper 策略对象",
                "oop polymorphism architecture runtime strategy hikari 多态 架构 透视 策略",
                UiIcons.LAYERS, "#B35334", "Alt+O", this::showOopRuntimeInspector
        ));
        cmds.add(new CommandPaletteOverlay.CommandAction(
                "act-logout", "账户会话", "退出当前账号",
                "安全检查录制状态并返回登录注册页面",
                "logout exit signout 退出 登录 切换账号 tc",
                UiIcons.LOGOUT, "#A9382B", "Esc", this::requestLogout
        ));
        return cmds;
    }

    private void attachGlobalShortcutHook() {
        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) {
                oldScene.removeEventFilter(KeyEvent.KEY_PRESSED, sceneKeyFilter);
            }
            if (newScene != null) {
                newScene.addEventFilter(KeyEvent.KEY_PRESSED, sceneKeyFilter);
            }
        });
    }

    private void handleGlobalKeyEvent(KeyEvent e) {
        if ((e.isControlDown() || e.isMetaDown()) && e.getCode() == KeyCode.K) {
            if (commandPalette.isOpen()) {
                commandPalette.close();
            } else {
                openCommandPalette();
            }
            e.consume();
        } else if (e.getCode() == KeyCode.ESCAPE && commandPalette.isOpen()) {
            commandPalette.close();
            e.consume();
        }
    }

    public void openCommandPalette() {
        commandPalette.setCommands(buildPaletteCommands());
        commandPalette.open();
    }

    public void openCommandPalette(String initialQuery) {
        commandPalette.setCommands(buildPaletteCommands());
        commandPalette.openWithQuery(initialQuery);
    }

    public void closeCommandPalette() {
        if (commandPalette != null) {
            commandPalette.close();
        }
    }

    public boolean isCommandPaletteOpen() {
        return commandPalette != null && commandPalette.isOpen();
    }

    private void navigateToMeeting() {
        switchToPane(meetingRoomPane, navMeetingBtn);
    }

    private void navigateToMinutes() {
        minutesPane.refreshData();
        switchToPane(minutesPane, navMinutesBtn);
    }

    private void navigateToHistory() {
        historyPane.refreshData();
        switchToPane(historyPane, navHistoryBtn);
    }

    private void navigateToMembership() {
        membershipPane.refreshData();
        switchToPane(membershipPane, navMembershipBtn);
    }

    private void navigateToAdmin() {
        if (navAdminBtn != null) {
            adminPane.refreshData();
            switchToPane(adminPane, navAdminBtn);
        }
    }

    private void refreshActiveView() {
        authService.refreshCurrentUser();
        refreshHeaderState();
        if (activePane == minutesPane) {
            minutesPane.refreshData();
        } else if (activePane == historyPane) {
            historyPane.refreshData();
        } else if (activePane == membershipPane) {
            membershipPane.refreshData();
        } else if (activePane == adminPane) {
            adminPane.refreshData();
        } else if (activePane == meetingRoomPane) {
            meetingRoomPane.resetCountdownDisplay();
        }
    }

    private void openBrandShowcase() {
        java.nio.file.Path p = java.nio.file.Paths.get("docs", "brand_showcase.html").toAbsolutePath();
        UiDialogs.openLocalFile(p.toString(), "未找到品牌与设计规范展示页：docs/brand_showcase.html");
    }

    private void showOopRuntimeInspector() {
        AbstractUser user = SessionContext.getInstance().getCurrentUser();
        AppConfig cfg = AppConfig.getInstance();
        TranscriptionStrategy strategy = TranscriptionFactory.create(cfg);
        String poolInfo = AdminPane.detectActivePoolLabel();

        StringBuilder sb = new StringBuilder();
        if (user != null) {
            sb.append("【1. 面向对象多态会话 (AbstractUser)】\n");
            sb.append("  • 运行时实体类：").append(user.getClass().getName()).append("\n");
            sb.append("  • 身份徽章输出：").append(user.getDisplayBadge()).append("\n");
            sb.append("  • 单次会议配额：").append(user.getMaxMeetingMinutes(cfg)).append(" 分钟\n");
            sb.append("  • 高清采集权限：").append(user.canUseHighDefinitionCapture() ? "已解锁 (HD 1080p)" : "标清限制 (SD 720p)").append("\n");
            sb.append("  • 管理员权限位：").append(user.canAccessAdminPanel() ? "允许访问管理员驾驶舱" : "普通工作台权限").append("\n\n");
        }
        sb.append("【2. 策略与工厂模式 (TranscriptionStrategy)】\n");
        sb.append("  • 当前转录策略：").append(strategy.getClass().getSimpleName())
                .append(" (").append(strategy.getEngineType()).append(")\n");
        sb.append("  • 配置运行模式：").append(cfg.getWhisperMode()).append(" · 年卡口径 ").append(cfg.getYearlyDays()).append(" 天\n\n");
        sb.append("【3. 单例数据源与连接池 (DataSourceManager)】\n");
        sb.append("  • 活跃连接池：").append(poolInfo).append("\n");
        sb.append("  • 单例配置器：AppConfig (Double-Checked Locking)");

        UiDialogs.showInfo("OOP 运行时架构实时透视", sb.toString());
    }

    private void requestLogout() {
        if (meetingService.isRecording()) {
            boolean confirm = UiDialogs.confirm("正在录制中", "当前有正在录制的会议，退出登录将自动停止录制并保存文件，是否继续？");
            if (!confirm) {
                return;
            }
        }
        shutdown();
        onLogout.run();
    }

    private Button createNavButton(String text, String iconPath, Runnable action) {
        Button btn = new Button(text);
        btn.setGraphic(UiIcons.stroke(iconPath, 16, "#6E6C64"));
        btn.getStyleClass().add("nav-btn");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setOnAction(e -> action.run());
        pageMeta.put(btn, new String[]{text, PAGE_SUBTITLES.getOrDefault(text, "")});
        navIconPaths.put(btn, iconPath);
        navButtons.add(btn);
        return btn;
    }

    private void switchToPane(Node pane, Button activeButton) {
        activePane = pane;
        currentActiveNavBtn = activeButton;
        contentShell.setCenter(pane);
        if (pane instanceof javafx.scene.Parent) {
            StudioMotion.enhanceSubtree((javafx.scene.Parent) pane);
        }
        StudioMotion.playPageEntrance(pane);
        for (Button btn : navButtons) {
            btn.getStyleClass().remove("nav-btn-active");
            String iconPath = navIconPaths.get(btn);
            if (iconPath != null) {
                btn.setGraphic(UiIcons.stroke(iconPath, 16, "#6E6C64"));
            }
        }
        if (activeButton != null) {
            if (!activeButton.getStyleClass().contains("nav-btn-active")) {
                activeButton.getStyleClass().add("nav-btn-active");
            }
            String iconPath = navIconPaths.get(activeButton);
            if (iconPath != null) {
                activeButton.setGraphic(UiIcons.stroke(iconPath, 16, "#B35334"));
            }
            javafx.application.Platform.runLater(() -> moveNavActiveRail(activeButton, true));
        }
        String[] meta = activeButton == null ? null : pageMeta.get(activeButton);
        if (meta != null) {
            pageTitleLabel.setText(meta[0]);
            pageSubtitleLabel.setText(meta[1]);
            StudioMotion.playLineMaskReveal(pageTitleLabel, 0);
        }
    }

    private void moveNavActiveRail(Button targetBtn, boolean animate) {
        if (targetBtn == null || targetBtn.getScene() == null || targetBtn.getHeight() <= 0) {
            return;
        }
        javafx.geometry.Bounds targetInOverlay = navRailOverlay.sceneToLocal(targetBtn.localToScene(targetBtn.getBoundsInLocal()));
        if (targetInOverlay == null) {
            return;
        }
        double targetY = targetInOverlay.getMinY() + (targetInOverlay.getHeight() - 22.0) / 2.0;
        navActiveBar.setLayoutX(10.0);
        if (!navActiveBar.isVisible() || !animate) {
            navActiveBar.setLayoutY(targetY);
            navActiveBar.setVisible(true);
            return;
        }
        javafx.animation.Timeline slide = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(Duration.millis(240),
                        new javafx.animation.KeyValue(navActiveBar.layoutYProperty(), targetY, StudioMotion.EASE_SWISS))
        );
        slide.play();
    }

    private void refreshHeaderState() {
        AbstractUser user = SessionContext.getInstance().getCurrentUser();
        if (user == null) {
            return;
        }
        sidebarUserName.setText(user.getMemberName());
        sidebarUserHandle.setText("@" + user.getUsername());

        badgeLabel.setText(user.getDisplayBadge());
        badgeLabel.getStyleClass().removeAll("badge-admin", "badge-vip", "badge-normal");

        String avatarStyle;
        if (user.getUserType() == UserType.ADMIN) {
            badgeLabel.getStyleClass().add("badge-admin");
            avatarStyle = "avatar-admin";
        } else if (user.isMembershipActive(LocalDateTime.now())) {
            badgeLabel.getStyleClass().add("badge-vip");
            avatarStyle = "avatar-vip";
        } else {
            badgeLabel.getStyleClass().add("badge-normal");
            avatarStyle = "avatar-normal";
        }
        avatarHolder.getChildren().setAll(UiIcons.createAvatar(user.getMemberName(), avatarStyle, 34));

        quotaLabel.setText(user.getMaxMeetingMinutes(AppConfig.getInstance()) + " 分钟 · "
                + (user.canUseHighDefinitionCapture() ? "HD 高清" : "SD 标清"));
        updateMembershipCountdownText();
    }

    private void startMembershipTicker() {
        stopMembershipTicker();
        membershipTicker = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateMembershipCountdownText()));
        membershipTicker.setCycleCount(Timeline.INDEFINITE);
        membershipTicker.play();
    }

    private void stopMembershipTicker() {
        if (membershipTicker != null) {
            membershipTicker.stop();
            membershipTicker = null;
        }
    }

    private void updateMembershipCountdownText() {
        AbstractUser user = SessionContext.getInstance().getCurrentUser();
        if (user == null) {
            membershipCountdownLabel.setText("-");
            return;
        }
        long sec = user.getRemainingMembershipSeconds(LocalDateTime.now());
        membershipCountdownLabel.setText(MembershipService.formatMembershipCountdown(sec));
        membershipCountdownLabel.getStyleClass().removeAll("topbar-countdown", "topbar-countdown-muted");
        membershipCountdownLabel.getStyleClass().add(sec > 0 ? "topbar-countdown" : "topbar-countdown-muted");
        if (membershipPane != null) {
            membershipPane.updateLiveCountdown();
        }
    }

    public void shutdown() {
        Scene sc = getScene();
        if (sc != null) {
            sc.removeEventFilter(KeyEvent.KEY_PRESSED, sceneKeyFilter);
        }
        stopMembershipTicker();
        if (meetingRoomPane != null) {
            meetingRoomPane.shutdown();
        }
    }
}
