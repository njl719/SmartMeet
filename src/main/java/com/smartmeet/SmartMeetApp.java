package com.smartmeet;

import com.smartmeet.config.AppConfig;
import com.smartmeet.config.DataSourceManager;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.service.AuthService;
import com.smartmeet.service.MeetingService;
import com.smartmeet.service.MembershipService;
import com.smartmeet.service.MinutesService;
import com.smartmeet.ui.LoginView;
import com.smartmeet.ui.MainDashboardView;
import com.smartmeet.ui.StudioWindowFrame;
import com.smartmeet.ui.UiDialogs;
import com.smartmeet.ui.UiIcons;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;

/**
 * Main JavaFX Application orchestrating window lifecycle and top-level navigation.
 */
public class SmartMeetApp extends Application {
    private static final Logger log = LoggerFactory.getLogger(SmartMeetApp.class);

    private Stage primaryStage;
    private StudioWindowFrame windowFrame;
    private AuthService authService;
    private MembershipService membershipService;
    private MeetingService meetingService;
    private MinutesService minutesService;
    private MainDashboardView activeDashboard;

    public static void launchApp(String[] args) {
        launch(SmartMeetApp.class, args);
    }

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        this.primaryStage.initStyle(StageStyle.UNDECORATED);
        this.primaryStage.setTitle("智会通 SmartMeet - 智能视频会议与纪要系统");
        this.primaryStage.getIcons().setAll(UiIcons.createAppWindowIcon());
        this.primaryStage.setOnCloseRequest(event -> {
            if (meetingService != null && meetingService.isRecording()) {
                boolean confirm = UiDialogs.confirm(
                        "正在录制中",
                        "当前有正在录制的会议，关闭窗口将自动停止录制并保存文件，是否继续退出？"
                );
                if (!confirm) {
                    event.consume();
                }
            }
        });

        this.authService = new AuthService();
        this.membershipService = new MembershipService();
        this.meetingService = new MeetingService();
        this.minutesService = new MinutesService();

        this.windowFrame = new StudioWindowFrame(primaryStage, "智会通 SmartMeet");
        Scene scene = new Scene(windowFrame, 960, 620, Color.web("#FAF9F5"));
        applyStylesheet(scene);
        primaryStage.setScene(scene);

        initDatabaseSafely();
        showLoginScreen();
        stage.show();
    }

    private void initDatabaseSafely() {
        try {
            DataSourceManager.getInstance().initDefaultPool(AppConfig.getInstance());
            authService.seedDefaultAccountsIfEmpty();
        } catch (Exception e) {
            log.error("Database initialization failed", e);
            UiDialogs.showError(
                    "数据库连接失败",
                    "无法连接 MySQL 数据库，请确认 MySQL80 服务已启动、已执行 sql/init_schema.sql，并核对 config/config.properties 中的账号密码。\n\n详情：" + e.getMessage()
            );
        }
    }

    public void showLoginScreen() {
        if (activeDashboard != null) {
            activeDashboard.shutdown();
            activeDashboard = null;
        }
        LoginView loginView = new LoginView(authService, this::onLoginSuccess);
        windowFrame.setContent(loginView, "登录与注册");
        windowFrame.configureWindowBounds(960, 620, 880, 580);
    }

    private void onLoginSuccess(AbstractUser user) {
        activeDashboard = new MainDashboardView(
                authService,
                membershipService,
                meetingService,
                minutesService,
                this::onLogout
        );
        windowFrame.setContent(activeDashboard, "智能视频会议与纪要工作室");
        windowFrame.configureWindowBounds(1260, 780, 1120, 700);
    }

    private void onLogout() {
        authService.logout();
        showLoginScreen();
    }

    private void applyStylesheet(Scene scene) {
        URL css = getClass().getResource("/styles/smartmeet.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
    }

    @Override
    public void stop() {
        if (activeDashboard != null) {
            activeDashboard.shutdown();
        }
        DataSourceManager.getInstance().close();
        Platform.exit();
    }
}
