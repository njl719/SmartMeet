package com.smartmeet.ui;

import com.smartmeet.config.AppConfig;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.model.UserType;
import com.smartmeet.service.AuthService;
import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.util.List;
import java.util.function.Consumer;

/**
 * Login and Registration screen implementing coursework modules 1 and 2.
 */
public class LoginView extends BorderPane {

    private final AuthService authService;
    private final Consumer<AbstractUser> onLoginSuccess;

    public LoginView(AuthService authService, Consumer<AbstractUser> onLoginSuccess) {
        this.authService = authService;
        this.onLoginSuccess = onLoginSuccess;
        buildLayout();
    }

    private void buildLayout() {
        // Left Studio Showcase Panel layered over procedural ambient dot-grid + noise grain canvas
        VBox artContent = new VBox(13);
        artContent.setPadding(new Insets(26, 36, 22, 38));
        artContent.setAlignment(Pos.TOP_LEFT);

        // Top studio pill (clean tracked eyebrow, zero middle-dot filler)
        javafx.scene.shape.Circle studioDot = UiIcons.dot(3.2, "#C96442");
        HBox studioPill = new HBox(7, studioDot, createLabel("SMARTMEET STUDIO", "login-pill-text"));
        studioPill.getStyleClass().add("login-pill");
        studioPill.setAlignment(Pos.CENTER_LEFT);
        studioPill.setMaxWidth(Region.USE_PREF_SIZE);

        // Brand lockup: geometric vector mark + modern sans wordmark
        StackPane brandMark = UiIcons.createBrandMark(48);
        Label logo = new Label("智会通");
        logo.getStyleClass().add("login-logo");
        Label logoEn = new Label("SmartMeet Desktop");
        logoEn.getStyleClass().add("login-logo-en");
        VBox brandTitles = new VBox(0, logo, logoEn);
        brandTitles.setAlignment(Pos.CENTER_LEFT);

        HBox brandLockup = new HBox(15, brandMark, brandTitles);
        brandLockup.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(brandLockup, new Insets(4, 0, 0, 0));

        Label tagline = new Label("面向桌面端的全链路智能视频会议与 AI 纪要工作室，\n集人像画中画、离线洞察与全局命令台于一体。");
        tagline.getStyleClass().add("login-tagline");
        tagline.setWrapText(true);
        tagline.setLineSpacing(3.5);

        // High-contrast 35mm Cinema showcase card (Roman Afternoon fluted arc glass, zero glowing beam)
        StackPane liveShowcase = buildLiveStudioShowcaseCard();
        VBox.setMargin(liveShowcase, new Insets(8, 0, 0, 0));

        StudioMotion.playLineMaskReveal(logo, 30);
        StudioMotion.playLineMaskReveal(logoEn, 90);
        StudioMotion.playLineMaskReveal(tagline, 140);

        Region artSpacer = new Region();
        VBox.setVgrow(artSpacer, Priority.ALWAYS);

        HBox techStrip = new HBox(6,
                techChip("JavaFX 17"),
                techChip("FFmpeg 7"),
                techChip("Whisper AI"),
                techChip("Ctrl+K"),
                techChip("HikariCP")
        );
        techStrip.setAlignment(Pos.CENTER_LEFT);

        artContent.getChildren().addAll(studioPill, brandLockup, tagline, liveShowcase, artSpacer, techStrip);
        StudioMotion.AmbientBackdropPane backdrop = new StudioMotion.AmbientBackdropPane(true);
        StackPane art = new StackPane(backdrop, artContent);
        art.getStyleClass().add("login-art");
        setCenter(art);

        // Right Auth Surface with clean 50/50 segmented switch
        VBox panel = new VBox(13);
        panel.getStyleClass().add("login-panel");
        panel.setPrefWidth(420);
        panel.setMinWidth(410);
        panel.setPadding(new Insets(28, 34, 24, 34));

        ToggleGroup modeGroup = new ToggleGroup();
        ToggleButton loginTabBtn = new ToggleButton("账号登录");
        loginTabBtn.setToggleGroup(modeGroup);
        loginTabBtn.setSelected(true);
        loginTabBtn.getStyleClass().add("auth-segment-btn");
        loginTabBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(loginTabBtn, Priority.ALWAYS);

        ToggleButton registerTabBtn = new ToggleButton("会议注册");
        registerTabBtn.setToggleGroup(modeGroup);
        registerTabBtn.getStyleClass().add("auth-segment-btn");
        registerTabBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(registerTabBtn, Priority.ALWAYS);

        StackPane segmentBar = StudioMotion.createSlidingSegmentBar(modeGroup, List.of(loginTabBtn, registerTabBtn), 4);

        VBox loginForm = buildLoginForm();
        VBox registerForm = buildRegisterForm(() -> loginTabBtn.setSelected(true));
        registerForm.setVisible(false);
        registerForm.setManaged(false);

        modeGroup.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            if (newToggle == null) {
                if (oldToggle != null) {
                    oldToggle.setSelected(true);
                }
                return;
            }
            boolean showLogin = (newToggle == loginTabBtn);
            loginForm.setVisible(showLogin);
            loginForm.setManaged(showLogin);
            registerForm.setVisible(!showLogin);
            registerForm.setManaged(!showLogin);
        });

        StackPane formStack = new StackPane(loginForm, registerForm);
        formStack.setAlignment(Pos.TOP_LEFT);
        VBox.setVgrow(formStack, Priority.ALWAYS);

        HBox hintBox = new HBox(8,
                UiIcons.stroke(UiIcons.ZAP, 14, "#C96442"),
                createLabel("演示账号：demo / admin，默认密码 123456", "login-hint")
        );
        hintBox.getStyleClass().add("login-hint-box");
        hintBox.setAlignment(Pos.CENTER_LEFT);

        panel.getChildren().addAll(segmentBar, formStack, hintBox);
        setRight(panel);
        StudioMotion.enhanceSubtree(this);
    }

    private StackPane buildLiveStudioShowcaseCard() {
        VBox content = new VBox(12);
        content.setPadding(new Insets(16, 18, 14, 18));

        // Header bar: live dot + status + ticking mono timer
        Circle liveDot = UiIcons.dot(3.2, "#859C68");
        StudioMotion.installPulse(liveDot);
        Label eyebrow = new Label("STUDIO PREVIEW");
        eyebrow.getStyleClass().add("login-showcase-eyebrow");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label timerLbl = new Label("00:14:28");
        timerLbl.getStyleClass().add("login-showcase-timer");
        HBox topRow = new HBox(7, liveDot, eyebrow, sp, timerLbl);
        topRow.setAlignment(Pos.CENTER_LEFT);

        // Live animated 30-bar acoustic Voice waveform (Roman Afternoon palette)
        Canvas waveCanvas = new Canvas(320, 56);
        waveCanvas.setManaged(false);
        Pane waveHolder = new Pane(waveCanvas);
        waveHolder.setMinWidth(0);
        waveHolder.setPrefWidth(0);
        waveHolder.setMaxWidth(Double.MAX_VALUE);
        waveHolder.setMinHeight(56);
        waveHolder.setPrefHeight(56);
        waveHolder.setMaxHeight(56);
        javafx.scene.shape.Rectangle waveClip = new javafx.scene.shape.Rectangle();
        waveClip.widthProperty().bind(waveHolder.widthProperty());
        waveClip.heightProperty().bind(waveHolder.heightProperty());
        waveHolder.setClip(waveClip);

        // Live cycling typewriter AI transcript stream (concise copy, zero truncation at 880x580)
        String[] tags = {"PIP 采集", "WHISPER", "AI 决议"};
        String[] lines = {
                "DirectShow 已接通桌面共享与画中画",
                "本地 Whisper 离线生成结构化纪要",
                "自动提炼待办清单与关键决议时间轴"
        };
        Label tagLbl = new Label(tags[0]);
        tagLbl.getStyleClass().add("login-showcase-tag");
        tagLbl.setMinWidth(Region.USE_PREF_SIZE);

        Label transcriptLbl = new Label(lines[0]);
        transcriptLbl.getStyleClass().add("login-showcase-transcript");
        transcriptLbl.setWrapText(false);

        HBox transcriptRow = new HBox(9, tagLbl, transcriptLbl);
        transcriptRow.setAlignment(Pos.CENTER_LEFT);

        VBox waveBox = new VBox(10, waveHolder, transcriptRow);
        waveBox.getStyleClass().add("login-showcase-wave-box");

        // Divider + 3 crisp capability footer columns
        Region divider = new Region();
        divider.getStyleClass().add("login-showcase-divider");

        HBox caps = new HBox(16,
                showcaseCap(UiIcons.PICTURE_IN_PICTURE, "#D97B54", "画中画采集"),
                showcaseCap(UiIcons.SPARKLES, "#90A674", "离线转写"),
                showcaseCap(UiIcons.COMMAND, "#E2AF6F", "Ctrl+K 命令台")
        );
        caps.setAlignment(Pos.CENTER_LEFT);

        content.getChildren().addAll(topRow, waveBox, divider, caps);

        // Animated 35mm Cinema fluted arc-glass backdrop with pointer refraction lens
        StudioMotion.CinemaGlassController glassCtrl = StudioMotion.createAnimatedCinemaArcGlass(
                16, StudioMotion.PALETTE_ROMAN);
        Pane glassBackdrop = glassCtrl.getPane();
        StackPane card = new StackPane(glassBackdrop, content);
        glassCtrl.attachPointerRefraction(card);
        card.getStyleClass().add("login-showcase-card");
        card.setPadding(Insets.EMPTY);

        // Continuous ~24fps calm voice wave + typewriter + live timer (auto-pauses off-scene)
        final double[] waveTime = new double[]{1.2};
        final int[] secs = new int[]{14 * 60 + 28};
        Runnable drawWave = () -> {
            double w = waveCanvas.getWidth();
            double h = waveCanvas.getHeight();
            if (w < 60 || h < 20) {
                return;
            }
            GraphicsContext g = waveCanvas.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);
            double midY = h / 2.0;
            g.setStroke(Color.rgb(250, 241, 225, 0.08));
            g.setLineWidth(1.0);
            g.strokeLine(0, midY, w, midY);

            int bars = 30;
            double gap = 4.0;
            double padX = 2.0;
            double usableW = Math.max(40.0, w - padX * 2.0);
            double barW = Math.max(3.0, (usableW - gap * (bars - 1)) / bars);
            double totalW = bars * barW + (bars - 1) * gap;
            double startX = (w - totalW) / 2.0;
            double maxHalf = (h - 6.0) / 2.0;
            for (int i = 0; i < bars; i++) {
                double env = Math.sin((i / (double) (bars - 1)) * Math.PI);
                double amp = 0.22 + 0.78 * Math.pow(env, 0.75)
                        * (0.45 + 0.55 * Math.abs(Math.sin(waveTime[0] * 2.1 + i * 0.42)));
                double halfH = Math.max(3.0, amp * maxHalf);
                double x = startX + i * (barW + gap);
                if (i >= 10 && i <= 19) {
                    g.setFill(amp > 0.65 ? Color.web("#E2AF6F") : Color.web("#D97B54"));
                } else if (i % 5 == 0) {
                    g.setFill(Color.web("#859C68", 0.85));
                } else {
                    g.setFill(Color.rgb(250, 241, 225, 0.46));
                }
                g.fillRoundRect(x, midY - halfH, barW, halfH * 2.0, barW, barW);
            }
        };
        waveHolder.widthProperty().addListener((obs, o, n) -> {
            double nw = Math.max(0.0, n.doubleValue());
            if (nw > 20.0 && Math.abs(waveCanvas.getWidth() - nw) > 0.5) {
                waveCanvas.setWidth(nw);
                waveCanvas.relocate(0, 0);
                drawWave.run();
            }
        });
        drawWave.run();

        final long[] lastNs = new long[]{0L};
        AnimationTimer waveTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (lastNs[0] == 0L) {
                    lastNs[0] = now;
                    return;
                }
                double dt = (now - lastNs[0]) / 1_000_000_000.0;
                if (dt < 0.042) {
                    return;
                }
                lastNs[0] = now;
                waveTime[0] += dt;
                drawWave.run();
            }
        };

        final int[] phraseIdx = new int[]{0};
        final int[] charIdx = new int[]{lines[0].length()};
        final int[] holdTicks = new int[]{24};
        Timeline textTicker = new Timeline(new KeyFrame(Duration.millis(85), e -> {
            if (holdTicks[0] > 0) {
                holdTicks[0]--;
                return;
            }
            String full = lines[phraseIdx[0]];
            if (charIdx[0] < full.length()) {
                charIdx[0]++;
                transcriptLbl.setText(full.substring(0, charIdx[0]) + "▍");
            } else {
                transcriptLbl.setText(full);
                phraseIdx[0] = (phraseIdx[0] + 1) % lines.length;
                tagLbl.setText(tags[phraseIdx[0]]);
                charIdx[0] = 0;
                holdTicks[0] = 28;
            }
        }));
        textTicker.setCycleCount(Animation.INDEFINITE);

        Timeline clockTicker = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            secs[0]++;
            int hh = secs[0] / 3600;
            int mm = (secs[0] % 3600) / 60;
            int ss = secs[0] % 60;
            timerLbl.setText(String.format("%02d:%02d:%02d", hh, mm, ss));
        }));
        clockTicker.setCycleCount(Animation.INDEFINITE);

        card.sceneProperty().addListener((obs, oldS, newS) -> {
            if (newS != null) {
                drawWave.run();
                waveTimer.start();
                textTicker.play();
                clockTicker.play();
            } else {
                waveTimer.stop();
                textTicker.stop();
                clockTicker.stop();
                lastNs[0] = 0L;
            }
        });

        return card;
    }

    private HBox showcaseCap(String iconPath, String colorHex, String label) {
        Label l = new Label(label);
        l.getStyleClass().add("login-showcase-foot");
        l.setMinWidth(Region.USE_PREF_SIZE);
        HBox item = new HBox(6, UiIcons.stroke(iconPath, 13, colorHex, 1.6), l);
        item.setAlignment(Pos.CENTER_LEFT);
        return item;
    }

    private VBox buildLoginForm() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(16, 0, 8, 0));

        Label title = new Label("欢迎回来");
        title.getStyleClass().add("login-heading");
        Label sub = new Label("登录智会通账户以进入视频会议室与纪要库");
        sub.getStyleClass().add("muted-text");
        VBox headingBox = new VBox(4, title, sub);
        VBox.setMargin(headingBox, new Insets(0, 0, 8, 0));

        TextField userField = new TextField();
        userField.setPromptText("请输入登录账号（如 demo 或 admin）");

        PasswordField passField = new PasswordField();
        passField.setPromptText("请输入登录密码");

        Label statusLabel = new Label();
        statusLabel.getStyleClass().add("error-text");
        statusLabel.setWrapText(true);
        statusLabel.visibleProperty().bind(statusLabel.textProperty().isNotEmpty());
        statusLabel.managedProperty().bind(statusLabel.visibleProperty());

        Button loginBtn = new Button("登录系统");
        loginBtn.getStyleClass().add("btn-primary");
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        loginBtn.setPrefHeight(40);
        StudioMotion.installLiquidGlassButton(loginBtn, 3.2);
        VBox.setMargin(loginBtn, new Insets(4, 0, 0, 0));

        Runnable doLogin = () -> {
            statusLabel.setText("");
            try {
                AbstractUser user = authService.login(userField.getText(), passField.getText());
                onLoginSuccess.accept(user);
            } catch (Exception ex) {
                statusLabel.setText(ex.getMessage());
            }
        };

        loginBtn.setOnAction(e -> doLogin.run());
        userField.setOnAction(e -> {
            if (passField.getText().isEmpty()) {
                passField.requestFocus();
            } else {
                doLogin.run();
            }
        });
        passField.setOnAction(e -> doLogin.run());

        // Quick demo fill buttons for live defense
        Label quickLabel = new Label("快捷演示填入");
        quickLabel.getStyleClass().add("dim-text");
        VBox.setMargin(quickLabel, new Insets(6, 0, 0, 0));

        Button fillDemoBtn = new Button("普通用户 demo");
        fillDemoBtn.getStyleClass().add("btn-secondary");
        fillDemoBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(fillDemoBtn, Priority.ALWAYS);
        fillDemoBtn.setOnAction(e -> {
            userField.setText("demo");
            passField.setText("123456");
        });

        Button fillAdminBtn = new Button("管理员 admin");
        fillAdminBtn.getStyleClass().add("btn-secondary");
        fillAdminBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(fillAdminBtn, Priority.ALWAYS);
        fillAdminBtn.setOnAction(e -> {
            userField.setText("admin");
            passField.setText("123456");
        });

        HBox quickRow = new HBox(10, fillDemoBtn, fillAdminBtn);

        box.getChildren().addAll(
                headingBox,
                fieldBlock("登录账号", userField),
                fieldBlock("登录密码", passField),
                statusLabel,
                loginBtn,
                quickLabel,
                quickRow
        );
        return box;
    }

    private VBox buildRegisterForm(Runnable onRegisteredSwitchToLogin) {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14, 0, 8, 0));

        Label title = new Label("创建新账户");
        title.getStyleClass().add("login-heading");
        Label sub = new Label("填写会员档案，信息将实时持久化至 MySQL 数据库");
        sub.getStyleClass().add("muted-text");
        VBox headingBox = new VBox(3, title, sub);
        VBox.setMargin(headingBox, new Insets(0, 0, 4, 0));

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        grid.getColumnConstraints().addAll(c1, c2);

        TextField usernameField = new TextField();
        usernameField.setPromptText("至少 3 位账号");

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("至少 6 位密码");

        TextField memberNameField = new TextField();
        memberNameField.setPromptText("例如：张三");

        TextField contactField = new TextField();
        contactField.setPromptText("手机号或邮箱");

        ComboBox<UserType> typeBox = new ComboBox<>();
        typeBox.getItems().addAll(UserType.NORMAL, UserType.VIP);
        typeBox.setValue(UserType.NORMAL);
        typeBox.setMaxWidth(Double.MAX_VALUE);
        typeBox.setConverter(new StringConverter<UserType>() {
            @Override
            public String toString(UserType t) {
                return t == null ? "" : t.getLabel();
            }

            @Override
            public UserType fromString(String s) {
                return UserType.NORMAL;
            }
        });

        int yearlyDays = AppConfig.getInstance().getYearlyDays();
        ComboBox<MembershipTier> tierBox = new ComboBox<>();
        tierBox.getItems().addAll(MembershipTier.NONE, MembershipTier.MONTHLY, MembershipTier.QUARTERLY, MembershipTier.YEARLY);
        tierBox.setValue(MembershipTier.NONE);
        tierBox.setMaxWidth(Double.MAX_VALUE);
        tierBox.setConverter(new StringConverter<MembershipTier>() {
            @Override
            public String toString(MembershipTier tier) {
                if (tier == null || tier == MembershipTier.NONE) {
                    return "暂不开通";
                }
                return tier.getDisplayName() + " (" + tier.resolveDays(yearlyDays) + "天)";
            }

            @Override
            public MembershipTier fromString(String s) {
                return MembershipTier.NONE;
            }
        });

        typeBox.setOnAction(e -> {
            if (typeBox.getValue() == UserType.VIP && tierBox.getValue() == MembershipTier.NONE) {
                tierBox.setValue(MembershipTier.MONTHLY);
            } else if (typeBox.getValue() == UserType.NORMAL) {
                tierBox.setValue(MembershipTier.NONE);
            }
        });

        grid.add(fieldBlock("登录账号 *", usernameField), 0, 0);
        grid.add(fieldBlock("登录密码 *", passwordField), 1, 0);
        grid.add(fieldBlock("会员名称 *", memberNameField), 0, 1);
        grid.add(fieldBlock("联系方式 *", contactField), 1, 1);
        grid.add(fieldBlock("用户类型", typeBox), 0, 2);
        grid.add(fieldBlock("会员时长", tierBox), 1, 2);

        Label feedbackLabel = new Label();
        feedbackLabel.setWrapText(true);
        feedbackLabel.visibleProperty().bind(feedbackLabel.textProperty().isNotEmpty());
        feedbackLabel.managedProperty().bind(feedbackLabel.visibleProperty());

        Button regBtn = new Button("提交注册并保存至数据库");
        regBtn.getStyleClass().add("btn-success");
        regBtn.setMaxWidth(Double.MAX_VALUE);
        regBtn.setPrefHeight(40);
        VBox.setMargin(regBtn, new Insets(4, 0, 0, 0));
        regBtn.setOnAction(e -> {
            feedbackLabel.setText("");
            try {
                AbstractUser created = authService.register(
                        usernameField.getText(),
                        passwordField.getText(),
                        memberNameField.getText(),
                        contactField.getText(),
                        typeBox.getValue(),
                        tierBox.getValue()
                );
                UiDialogs.showInfo("注册成功",
                        "账号 [" + created.getUsername() + "] 已成功提交数据库！\n"
                                + "当前身份：" + created.getDisplayBadge() + "\n"
                                + "请返回登录页进入系统。");
                usernameField.clear();
                passwordField.clear();
                memberNameField.clear();
                contactField.clear();
                onRegisteredSwitchToLogin.run();
            } catch (Exception ex) {
                if (!feedbackLabel.getStyleClass().contains("error-text")) {
                    feedbackLabel.getStyleClass().add("error-text");
                }
                feedbackLabel.setText(ex.getMessage());
            }
        });

        box.getChildren().addAll(headingBox, grid, feedbackLabel, regBtn);
        return box;
    }

    private static VBox fieldBlock(String labelText, Node field) {
        Label lbl = new Label(labelText);
        lbl.getStyleClass().add("field-label");
        VBox block = new VBox(6, lbl, field);
        return block;
    }

    private static Label createLabel(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        l.setWrapText(true);
        return l;
    }

    private static Label techChip(String text) {
        Label chip = new Label(text);
        chip.getStyleClass().add("login-tech-chip");
        chip.setMinWidth(Region.USE_PREF_SIZE);
        return chip;
    }
}
