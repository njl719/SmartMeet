package com.smartmeet.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;

/**
 * Utility dialogs and desktop file launch helpers for JavaFX views.
 */
public final class UiDialogs {

    private UiDialogs() {
    }

    static Alert styledAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.initStyle(StageStyle.UNDECORATED);
        Window owner = findActiveWindow();
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setGraphic(null);

        DialogPane pane = alert.getDialogPane();
        URL css = UiDialogs.class.getResource("/styles/smartmeet.css");
        if (css != null) {
            pane.getStylesheets().add(css.toExternalForm());
        }
        pane.getStyleClass().add("smart-dialog");
        pane.setGraphic(null);

        // Custom flat warm-editorial vector badge replacing legacy Modena 3D glossy bubble graphics
        String iconPath;
        String iconColor;
        String badgeClass;
        String chromeCategory;
        if (type == Alert.AlertType.WARNING) {
            iconPath = UiIcons.ALERT_TRIANGLE;
            iconColor = "#A6721F";
            badgeClass = "dialog-icon-amber";
            chromeCategory = "操作提示";
        } else if (type == Alert.AlertType.ERROR) {
            iconPath = UiIcons.X_CIRCLE;
            iconColor = "#B53333";
            badgeClass = "dialog-icon-rose";
            chromeCategory = "错误提示";
        } else if (type == Alert.AlertType.CONFIRMATION) {
            iconPath = UiIcons.HELP_CIRCLE;
            iconColor = "#C96442";
            badgeClass = "dialog-icon-indigo";
            chromeCategory = "操作确认";
        } else {
            iconPath = UiIcons.INFO_CIRCLE;
            iconColor = "#2F6F56";
            badgeClass = "dialog-icon-emerald";
            chromeCategory = "系统通知";
        }

        HBox dialogTitleBar = buildDialogTitleBar(alert, pane, chromeCategory);

        StackPane iconBadge = new StackPane(UiIcons.stroke(iconPath, 20, iconColor, 2.0));
        iconBadge.getStyleClass().addAll("dialog-icon-badge", badgeClass);

        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("dialog-title-text");
        titleLbl.setWrapText(true);

        Label bodyLbl = new Label(message);
        bodyLbl.getStyleClass().add("dialog-body-text");
        bodyLbl.setWrapText(true);
        bodyLbl.setMinHeight(Region.USE_PREF_SIZE);

        VBox textCol = new VBox(6, titleLbl, bodyLbl);
        textCol.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(textCol, Priority.ALWAYS);

        HBox body = new HBox(14, iconBadge, textCol);
        body.getStyleClass().add("dialog-body-box");
        body.setPadding(new Insets(20, 22, 18, 22));
        body.setAlignment(Pos.TOP_LEFT);
        body.setPrefWidth(430);
        body.setMaxWidth(520);

        VBox contentContainer = new VBox(dialogTitleBar, body);
        pane.setContent(contentContainer);
        pane.setMinWidth(440);
        pane.setMaxWidth(540);
        pane.setMinHeight(Region.USE_PREF_SIZE);

        alert.setOnShowing(e -> {
            Scene sc = pane.getScene();
            if (sc != null) {
                sc.setFill(Color.web("#FAF9F5"));
                if (sc.getWindow() instanceof Stage) {
                    ((Stage) sc.getWindow()).getIcons().setAll(UiIcons.createAppWindowIcon());
                }
            }
        });
        return alert;
    }

    private static HBox buildDialogTitleBar(Alert alert, DialogPane pane, String categoryLabel) {
        HBox bar = new HBox();
        bar.getStyleClass().add("dialog-titlebar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMinHeight(34);
        bar.setPrefHeight(34);
        bar.setMaxHeight(34);

        Label headerText = new Label("智会通 SmartMeet · " + categoryLabel);
        headerText.getStyleClass().add("dialog-chrome-title");
        HBox left = new HBox(8, UiIcons.createBrandMark(16), headerText);
        left.setAlignment(Pos.CENTER_LEFT);
        left.setPadding(new Insets(0, 0, 0, 12));
        left.setMouseTransparent(true);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button closeBtn = new Button();
        closeBtn.getStyleClass().addAll("window-ctrl-btn", "window-close-btn");
        closeBtn.setFocusTraversable(false);
        closeBtn.setMinSize(40, 34);
        closeBtn.setPrefSize(40, 34);
        closeBtn.setMaxSize(40, 34);
        closeBtn.setGraphic(UiIcons.cssStroke(UiIcons.WIN_CLOSE, 10, "window-ctrl-icon", 1.8));
        closeBtn.setOnAction(e -> {
            ButtonType fallback = alert.getButtonTypes().contains(ButtonType.CANCEL)
                    ? ButtonType.CANCEL
                    : (alert.getButtonTypes().isEmpty() ? ButtonType.CLOSE : alert.getButtonTypes().get(0));
            alert.setResult(fallback);
            alert.close();
        });

        bar.getChildren().addAll(left, spacer, closeBtn);

        final double[] dragOffset = new double[2];
        final boolean[] dragging = new boolean[1];
        bar.setOnMousePressed(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getTarget() != closeBtn
                    && pane.getScene() != null && pane.getScene().getWindow() != null) {
                Window w = pane.getScene().getWindow();
                dragOffset[0] = e.getScreenX() - w.getX();
                dragOffset[1] = e.getScreenY() - w.getY();
                dragging[0] = true;
            }
        });
        bar.setOnMouseDragged(e -> {
            if (dragging[0] && e.getButton() == MouseButton.PRIMARY
                    && pane.getScene() != null && pane.getScene().getWindow() != null) {
                Window w = pane.getScene().getWindow();
                w.setX(e.getScreenX() - dragOffset[0]);
                w.setY(e.getScreenY() - dragOffset[1]);
            }
        });
        bar.setOnMouseReleased(e -> dragging[0] = false);
        return bar;
    }

    private static Window findActiveWindow() {
        Window fallback = null;
        for (Window w : Window.getWindows()) {
            if (w.isShowing()) {
                if (w.isFocused()) {
                    return w;
                }
                if (fallback == null) {
                    fallback = w;
                }
            }
        }
        return fallback;
    }

    public static void showInfo(String title, String message) {
        styledAlert(Alert.AlertType.INFORMATION, title, message).showAndWait();
    }

    public static void showWarn(String title, String message) {
        styledAlert(Alert.AlertType.WARNING, title, message).showAndWait();
    }

    public static void showError(String title, String message) {
        styledAlert(Alert.AlertType.ERROR, title, message).showAndWait();
    }

    public static boolean confirm(String title, String message) {
        Optional<ButtonType> res = styledAlert(Alert.AlertType.CONFIRMATION, title, message).showAndWait();
        return res.isPresent() && res.get() == ButtonType.OK;
    }

    public static void openLocalFile(String pathStr, String missingHint) {
        if (pathStr == null || pathStr.isBlank()) {
            showWarn("文件不存在", missingHint);
            return;
        }
        Path p = Paths.get(pathStr);
        if (!Files.exists(p)) {
            showWarn("文件不存在", missingHint + "\n路径：" + p.toAbsolutePath());
            return;
        }
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(p.toFile());
            } else {
                showInfo("文件路径", "请手动打开文件：" + p.toAbsolutePath());
            }
        } catch (IOException e) {
            showError("打开失败", "无法调用系统播放器打开文件：" + e.getMessage());
        }
    }

    public static void openParentFolder(String pathStr) {
        if (pathStr == null || pathStr.isBlank()) {
            showWarn("目录不可用", "未找到对应媒体文件路径。");
            return;
        }
        File f = Paths.get(pathStr).toAbsolutePath().toFile();
        File dir = f.isDirectory() ? f : f.getParentFile();
        if (dir == null || !dir.exists()) {
            showWarn("目录不存在", "目录尚未创建：" + pathStr);
            return;
        }
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(dir);
            }
        } catch (IOException e) {
            showError("打开目录失败", e.getMessage());
        }
    }
}
