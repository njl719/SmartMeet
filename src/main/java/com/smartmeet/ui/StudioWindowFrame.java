package com.smartmeet.ui;

import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import java.util.List;

/**
 * Custom Warm Editorial frameless window chrome supporting smooth title-bar dragging,
 * double-click maximize/restore within screen visual bounds (preserving the OS taskbar),
 * drag-from-maximized proportional restore, and 8-directional anti-jitter resizing.
 */
public class StudioWindowFrame extends BorderPane {

    public static final double TITLE_BAR_HEIGHT = 34.0;
    public static final double RESIZE_MARGIN = 6.0;
    private static final double DRAG_RESTORE_THRESHOLD = 4.0;
    private static final double DEFAULT_CONTROLS_WIDTH = 134.0;

    enum ResizeDir {
        NONE(null),
        N(Cursor.N_RESIZE),
        S(Cursor.S_RESIZE),
        E(Cursor.E_RESIZE),
        W(Cursor.W_RESIZE),
        NE(Cursor.NE_RESIZE),
        NW(Cursor.NW_RESIZE),
        SE(Cursor.SE_RESIZE),
        SW(Cursor.SW_RESIZE);

        private final Cursor cursor;

        ResizeDir(Cursor cursor) {
            this.cursor = cursor;
        }

        Cursor toCursor() {
            return cursor;
        }
    }

    static final class WindowBounds {
        final double x;
        final double y;
        final double width;
        final double height;

        WindowBounds(double x, double y, double width, double height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    private final Stage stage;
    private final HBox titleBar = new HBox();
    private final Label titleLabel = new Label();
    private final Label sepLabel = new Label("·");
    private final Label subtitleLabel = new Label();
    private final HBox controlsBox = new HBox();
    private final Button minBtn = new Button();
    private final Button maxBtn = new Button();
    private final Button closeBtn = new Button();

    private boolean maximized;
    private double restoreX;
    private double restoreY;
    private double restoreWidth = 1260;
    private double restoreHeight = 780;

    // Title bar drag state
    private boolean dragging;
    private boolean dragStartedMaximized;
    private double dragOffsetX;
    private double dragOffsetY;
    private double dragStartScreenX;
    private double dragStartScreenY;
    private double dragClickSceneX;
    private double dragClickSceneY;

    // Edge/corner resize state
    private boolean resizing;
    private ResizeDir activeResizeDir = ResizeDir.NONE;
    private double resizeStartScreenX;
    private double resizeStartScreenY;
    private double resizeStartX;
    private double resizeStartY;
    private double resizeStartW;
    private double resizeStartH;
    private boolean cursorOverridden;

    // Scene-level resize filters
    private final EventHandler<MouseEvent> onSceneMouseMoved = this::handleResizeMouseMoved;
    private final EventHandler<MouseEvent> onSceneMouseExited = this::handleResizeMouseExited;
    private final EventHandler<MouseEvent> onSceneMousePressed = this::handleResizeMousePressed;
    private final EventHandler<MouseEvent> onSceneMouseDragged = this::handleResizeMouseDragged;
    private final EventHandler<MouseEvent> onSceneMouseReleased = this::handleResizeMouseReleased;

    public StudioWindowFrame(Stage stage, String appTitle) {
        this.stage = stage;
        getStyleClass().add("studio-window-frame");
        buildTitleBar(appTitle);
        setTop(titleBar);

        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) {
                detachResizeFilters(oldScene);
            }
            if (newScene != null) {
                attachResizeFilters(newScene);
            }
        });
    }

    private void buildTitleBar(String appTitle) {
        titleBar.getStyleClass().add("window-titlebar");
        titleBar.setAlignment(Pos.CENTER_LEFT);
        titleBar.setMinHeight(TITLE_BAR_HEIGHT);
        titleBar.setPrefHeight(TITLE_BAR_HEIGHT);
        titleBar.setMaxHeight(TITLE_BAR_HEIGHT);

        StackPane miniBrand = UiIcons.createBrandMark(18);
        titleLabel.setText(appTitle);
        titleLabel.getStyleClass().add("window-title");
        sepLabel.getStyleClass().add("window-sep");
        subtitleLabel.getStyleClass().add("window-subtitle");

        HBox brandZone = new HBox(8, miniBrand, titleLabel, sepLabel, subtitleLabel);
        brandZone.setAlignment(Pos.CENTER_LEFT);
        brandZone.setPadding(new Insets(0, 0, 0, 12));
        brandZone.setMouseTransparent(true);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        configureWindowButton(minBtn, UiIcons.WIN_MINIMIZE, 11, 1.8, "最小化", false);
        minBtn.setOnAction(e -> {
            if (stage != null) {
                stage.setIconified(true);
            }
        });

        configureWindowButton(maxBtn, UiIcons.WIN_MAXIMIZE, 10.5, 1.6, "最大化", false);
        maxBtn.setOnAction(e -> toggleMaximize());

        configureWindowButton(closeBtn, UiIcons.WIN_CLOSE, 11, 1.8, "关闭", true);
        closeBtn.setOnAction(e -> requestClose());

        controlsBox.setAlignment(Pos.CENTER_RIGHT);
        controlsBox.getChildren().addAll(minBtn, maxBtn, closeBtn);

        titleBar.getChildren().addAll(brandZone, spacer, controlsBox);
        installTitleBarDragHandlers();
    }

    private void configureWindowButton(Button btn, String svgPath, double iconSize, double strokeWidth,
                                       String tooltipText, boolean isClose) {
        btn.getStyleClass().add("window-ctrl-btn");
        if (isClose) {
            btn.getStyleClass().add("window-close-btn");
        }
        btn.setFocusTraversable(false);
        btn.setMinSize(isClose ? 46 : 44, TITLE_BAR_HEIGHT);
        btn.setPrefSize(isClose ? 46 : 44, TITLE_BAR_HEIGHT);
        btn.setMaxSize(isClose ? 46 : 44, TITLE_BAR_HEIGHT);
        btn.setGraphic(UiIcons.cssStroke(svgPath, iconSize, "window-ctrl-icon", strokeWidth));
        btn.setTooltip(new Tooltip(tooltipText));
    }

    private void installTitleBarDragHandlers() {
        titleBar.setOnMousePressed(e -> {
            if (stage == null || e.getButton() != MouseButton.PRIMARY || isInsideControls(e.getTarget())) {
                return;
            }
            if (e.getClickCount() == 2) {
                dragging = false;
                dragStartedMaximized = false;
                toggleMaximize();
                e.consume();
                return;
            }
            dragging = true;
            dragStartedMaximized = maximized;
            dragStartScreenX = e.getScreenX();
            dragStartScreenY = e.getScreenY();
            dragClickSceneX = e.getSceneX();
            dragClickSceneY = e.getSceneY();
            dragOffsetX = e.getScreenX() - stage.getX();
            dragOffsetY = e.getScreenY() - stage.getY();
        });

        titleBar.setOnMouseDragged(e -> {
            if (stage == null || !dragging || resizing) {
                return;
            }
            if (dragStartedMaximized && maximized) {
                double moved = Math.hypot(e.getScreenX() - dragStartScreenX, e.getScreenY() - dragStartScreenY);
                if (moved < DRAG_RESTORE_THRESHOLD) {
                    return;
                }
                restoreFromMaximizedDrag(e.getScreenX(), e.getScreenY());
                return;
            }
            stage.setX(e.getScreenX() - dragOffsetX);
            stage.setY(e.getScreenY() - dragOffsetY);
        });

        titleBar.setOnMouseReleased(e -> {
            dragging = false;
            dragStartedMaximized = false;
        });
    }

    private void restoreFromMaximizedDrag(double screenX, double screenY) {
        double currentW = Math.max(1.0, stage.getWidth());
        double ratio = Math.max(0.10, Math.min(0.90, dragClickSceneX / currentW));

        double targetW = Math.max(stage.getMinWidth(), restoreWidth);
        double targetH = Math.max(stage.getMinHeight(), restoreHeight);
        Rectangle2D vb = resolveActiveScreen().getVisualBounds();
        targetW = Math.min(targetW, vb.getWidth());
        targetH = Math.min(targetH, vb.getHeight());

        double newX = screenX - targetW * ratio;
        double newY = Math.max(vb.getMinY(), screenY - Math.min(dragClickSceneY, TITLE_BAR_HEIGHT - 4));

        maximized = false;
        updateMaximizeVisuals();
        stage.setWidth(targetW);
        stage.setHeight(targetH);
        stage.setX(newX);
        stage.setY(newY);

        dragOffsetX = screenX - newX;
        dragOffsetY = screenY - newY;
        dragStartedMaximized = false;
    }

    /**
     * Switches workspace content and subtitle without recreating the frame or Scene.
     */
    public void setContent(Node content, String subtitle) {
        setCenter(content);
        boolean hasSubtitle = subtitle != null && !subtitle.isBlank();
        subtitleLabel.setText(hasSubtitle ? subtitle : "");
        sepLabel.setVisible(hasSubtitle);
        sepLabel.setManaged(hasSubtitle);
        subtitleLabel.setVisible(hasSubtitle);
        subtitleLabel.setManaged(hasSubtitle);
    }

    /**
     * Resets maximized state, updates minimum bounds, sizes the window safely within
     * the active screen's visual bounds, and centers it.
     */
    public void configureWindowBounds(double prefW, double prefH, double minW, double minH) {
        maximized = false;
        updateMaximizeVisuals();
        if (stage == null) {
            return;
        }
        Rectangle2D vb = resolveActiveScreen().getVisualBounds();
        double effMinW = Math.min(minW, vb.getWidth());
        double effMinH = Math.min(minH, vb.getHeight());
        WindowBounds bounds = computeCenteredBounds(vb, prefW, prefH, effMinW, effMinH);

        // Update min constraints BEFORE resizing so shrinking (Dashboard -> Login) is never clamped.
        stage.setMinWidth(effMinW);
        stage.setMinHeight(effMinH);
        stage.setWidth(bounds.width);
        stage.setHeight(bounds.height);
        stage.setX(bounds.x);
        stage.setY(bounds.y);

        restoreX = bounds.x;
        restoreY = bounds.y;
        restoreWidth = bounds.width;
        restoreHeight = bounds.height;
    }

    public boolean isWindowMaximized() {
        return maximized;
    }

    public void toggleMaximize() {
        if (stage == null) {
            return;
        }
        if (maximized) {
            maximized = false;
            updateMaximizeVisuals();
            double w = Math.max(stage.getMinWidth(), restoreWidth);
            double h = Math.max(stage.getMinHeight(), restoreHeight);
            stage.setX(restoreX);
            stage.setY(restoreY);
            stage.setWidth(w);
            stage.setHeight(h);
        } else {
            restoreX = stage.getX();
            restoreY = stage.getY();
            restoreWidth = stage.getWidth();
            restoreHeight = stage.getHeight();

            Rectangle2D vb = resolveActiveScreen().getVisualBounds();
            maximized = true;
            updateMaximizeVisuals();
            resetResizeCursor(getScene());
            stage.setX(vb.getMinX());
            stage.setY(vb.getMinY());
            stage.setWidth(vb.getWidth());
            stage.setHeight(vb.getHeight());
        }
    }

    public void requestClose() {
        if (stage == null) {
            return;
        }
        WindowEvent closeEvent = new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST);
        stage.fireEvent(closeEvent);
        if (!closeEvent.isConsumed()) {
            stage.close();
        }
    }

    private void updateMaximizeVisuals() {
        if (maximized) {
            if (!getStyleClass().contains("studio-window-maximized")) {
                getStyleClass().add("studio-window-maximized");
            }
            maxBtn.setGraphic(UiIcons.cssStroke(UiIcons.WIN_RESTORE, 11, "window-ctrl-icon", 1.6));
            maxBtn.setTooltip(new Tooltip("向下还原"));
        } else {
            getStyleClass().remove("studio-window-maximized");
            maxBtn.setGraphic(UiIcons.cssStroke(UiIcons.WIN_MAXIMIZE, 10.5, "window-ctrl-icon", 1.6));
            maxBtn.setTooltip(new Tooltip("最大化"));
        }
    }

    private Screen resolveActiveScreen() {
        if (stage != null && stage.isShowing() && !Double.isNaN(stage.getX()) && !Double.isNaN(stage.getWidth())) {
            double cx = stage.getX() + stage.getWidth() / 2.0;
            double cy = stage.getY() + stage.getHeight() / 2.0;
            List<Screen> hits = Screen.getScreensForRectangle(cx, cy, 1, 1);
            if (!hits.isEmpty()) {
                return hits.get(0);
            }
        }
        return Screen.getPrimary();
    }

    private boolean isInsideControls(Object eventTarget) {
        if (!(eventTarget instanceof Node)) {
            return false;
        }
        Node cur = (Node) eventTarget;
        while (cur != null) {
            if (cur == controlsBox) {
                return true;
            }
            cur = cur.getParent();
        }
        return false;
    }

    private void attachResizeFilters(Scene scene) {
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, onSceneMouseMoved);
        scene.addEventFilter(MouseEvent.MOUSE_EXITED, onSceneMouseExited);
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, onSceneMousePressed);
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, onSceneMouseDragged);
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, onSceneMouseReleased);
    }

    private void detachResizeFilters(Scene scene) {
        scene.removeEventFilter(MouseEvent.MOUSE_MOVED, onSceneMouseMoved);
        scene.removeEventFilter(MouseEvent.MOUSE_EXITED, onSceneMouseExited);
        scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, onSceneMousePressed);
        scene.removeEventFilter(MouseEvent.MOUSE_DRAGGED, onSceneMouseDragged);
        scene.removeEventFilter(MouseEvent.MOUSE_RELEASED, onSceneMouseReleased);
        resetResizeCursor(scene);
    }

    private double resolveControlsLeftX(double sceneWidth) {
        double controlsW = controlsBox.getWidth() > 0 ? controlsBox.getWidth() : DEFAULT_CONTROLS_WIDTH;
        return sceneWidth - controlsW;
    }

    private void handleResizeMouseMoved(MouseEvent e) {
        Scene scene = getScene();
        if (stage == null || scene == null || resizing) {
            return;
        }
        ResizeDir dir = detectResizeDirection(
                e.getSceneX(), e.getSceneY(),
                scene.getWidth(), scene.getHeight(),
                RESIZE_MARGIN, resolveControlsLeftX(scene.getWidth()),
                TITLE_BAR_HEIGHT, maximized
        );
        if (dir == ResizeDir.NONE) {
            resetResizeCursor(scene);
        } else {
            scene.setCursor(dir.toCursor());
            cursorOverridden = true;
        }
    }

    private void handleResizeMouseExited(MouseEvent e) {
        if (!resizing) {
            resetResizeCursor(getScene());
        }
    }

    private void handleResizeMousePressed(MouseEvent e) {
        Scene scene = getScene();
        if (stage == null || scene == null || e.getButton() != MouseButton.PRIMARY || maximized) {
            return;
        }
        ResizeDir dir = detectResizeDirection(
                e.getSceneX(), e.getSceneY(),
                scene.getWidth(), scene.getHeight(),
                RESIZE_MARGIN, resolveControlsLeftX(scene.getWidth()),
                TITLE_BAR_HEIGHT, false
        );
        if (dir == ResizeDir.NONE) {
            return;
        }
        resizing = true;
        activeResizeDir = dir;
        resizeStartScreenX = e.getScreenX();
        resizeStartScreenY = e.getScreenY();
        resizeStartX = stage.getX();
        resizeStartY = stage.getY();
        resizeStartW = stage.getWidth();
        resizeStartH = stage.getHeight();
        scene.setCursor(dir.toCursor());
        cursorOverridden = true;
        e.consume();
    }

    private void handleResizeMouseDragged(MouseEvent e) {
        if (stage == null || !resizing || activeResizeDir == ResizeDir.NONE) {
            return;
        }
        double dx = e.getScreenX() - resizeStartScreenX;
        double dy = e.getScreenY() - resizeStartScreenY;
        double minW = Math.max(200.0, stage.getMinWidth());
        double minH = Math.max(160.0, stage.getMinHeight());

        WindowBounds next = computeResizeBounds(
                activeResizeDir,
                resizeStartX, resizeStartY, resizeStartW, resizeStartH,
                dx, dy, minW, minH
        );
        stage.setX(next.x);
        stage.setY(next.y);
        stage.setWidth(next.width);
        stage.setHeight(next.height);
        e.consume();
    }

    private void handleResizeMouseReleased(MouseEvent e) {
        if (!resizing) {
            return;
        }
        resizing = false;
        activeResizeDir = ResizeDir.NONE;
        resetResizeCursor(getScene());
        e.consume();
    }

    private void resetResizeCursor(Scene scene) {
        if (cursorOverridden && scene != null) {
            scene.setCursor(null);
            cursorOverridden = false;
        }
    }

    /**
     * Pure geometry helper detecting 8-directional window resize zones while honoring
     * Fitts's Law over the top-right window control buttons.
     */
    static ResizeDir detectResizeDirection(double sceneX, double sceneY,
                                           double sceneW, double sceneH,
                                           double margin, double controlsLeftX,
                                           double titleBarHeight, boolean maximized) {
        if (maximized || sceneW <= 0 || sceneH <= 0) {
            return ResizeDir.NONE;
        }
        if (sceneY >= 0 && sceneY <= titleBarHeight && sceneX >= controlsLeftX) {
            return ResizeDir.NONE;
        }
        boolean left = sceneX >= 0 && sceneX < margin;
        boolean right = sceneX <= sceneW && sceneX >= sceneW - margin;
        boolean top = sceneY >= 0 && sceneY < margin;
        boolean bottom = sceneY <= sceneH && sceneY >= sceneH - margin;

        if (left && top) {
            return ResizeDir.NW;
        }
        if (right && top) {
            return ResizeDir.NE;
        }
        if (left && bottom) {
            return ResizeDir.SW;
        }
        if (right && bottom) {
            return ResizeDir.SE;
        }
        if (left) {
            return ResizeDir.W;
        }
        if (right) {
            return ResizeDir.E;
        }
        if (top) {
            return ResizeDir.N;
        }
        if (bottom) {
            return ResizeDir.S;
        }
        return ResizeDir.NONE;
    }

    /**
     * Computes resized stage bounds with anti-jitter anchor clamping on West/North edges.
     */
    static WindowBounds computeResizeBounds(ResizeDir dir,
                                            double startX, double startY,
                                            double startW, double startH,
                                            double dx, double dy,
                                            double minW, double minH) {
        double x = startX;
        double y = startY;
        double w = startW;
        double h = startH;

        if (dir == ResizeDir.E || dir == ResizeDir.NE || dir == ResizeDir.SE) {
            w = Math.max(minW, startW + dx);
        }
        if (dir == ResizeDir.S || dir == ResizeDir.SE || dir == ResizeDir.SW) {
            h = Math.max(minH, startH + dy);
        }
        if (dir == ResizeDir.W || dir == ResizeDir.NW || dir == ResizeDir.SW) {
            w = Math.max(minW, startW - dx);
            x = startX + (startW - w);
        }
        if (dir == ResizeDir.N || dir == ResizeDir.NE || dir == ResizeDir.NW) {
            h = Math.max(minH, startH - dy);
            y = startY + (startH - h);
        }
        return new WindowBounds(x, y, w, h);
    }

    /**
     * Computes centered bounds clamped inside the given screen's visual area.
     */
    static WindowBounds computeCenteredBounds(Rectangle2D visualBounds,
                                              double prefW, double prefH,
                                              double minW, double minH) {
        double effMinW = Math.min(minW, visualBounds.getWidth());
        double effMinH = Math.min(minH, visualBounds.getHeight());
        double w = Math.max(effMinW, Math.min(prefW, visualBounds.getWidth() - 16.0));
        double h = Math.max(effMinH, Math.min(prefH, visualBounds.getHeight() - 16.0));
        double x = visualBounds.getMinX() + (visualBounds.getWidth() - w) / 2.0;
        double y = visualBounds.getMinY() + (visualBounds.getHeight() - h) / 2.0;
        return new WindowBounds(x, y, w, h);
    }
}
