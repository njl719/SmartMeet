package com.smartmeet.ui;

import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

/**
 * Crisp 24x24 Lucide-style SVG vector icon factory and brand primitives
 * for the SmartMeet Warm Editorial desktop interface.
 */
public final class UiIcons {

    // Core navigation & workspace icons (24x24 viewBox stroke paths)
    public static final String VIDEO = "M23 7l-7 5 7 5V7z M3 5h11a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z";
    public static final String FILE_TEXT = "M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z M14 2v6h6 M16 13H8 M16 17H8 M10 9H8";
    public static final String HISTORY = "M3 12a9 9 0 1 0 3-6.7L3 8 M3 3v5h5 M12 7v5l3 2";
    public static final String CROWN = "M2 18h20l-2-11-5 5-3-7-3 7-5-5-2 11z M4 21h16";
    public static final String SHIELD = "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z M9 12l2 2 4-4";
    public static final String LOGOUT = "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4 M16 17l5-5-5-5 M21 12H9";

    // Studio & hardware icons
    public static final String MONITOR = "M2 5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5z M8 21h8 M12 17v4";
    public static final String CAMERA = "M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z M12 17a4 4 0 1 0 0-8 4 4 0 0 0 0 8z";
    public static final String MIC = "M12 1a3 3 0 0 0-3 3v8a3 3 0 0 0 6 0V4a3 3 0 0 0-3-3z M19 10v2a7 7 0 0 1-14 0v-2 M12 19v4 M8 23h8";
    public static final String REFRESH = "M21 2v6h-6 M3 12a9 9 0 0 1 15-6.7L21 8 M3 22v-6h6 M21 12a9 9 0 0 1-15 6.7L3 16";
    public static final String SLIDERS = "M4 21v-7 M4 10V3 M12 21v-9 M12 8V3 M20 21v-5 M20 12V3 M1 14h6 M9 8h6 M17 16h6";
    public static final String CLOCK = "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M12 6v6l4 2";
    public static final String SPARKLES = "M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9L12 3z M19 16l.8 2.2L22 19l-2.2.8L19 22l-.8-2.2L16 19l2.2-.8L19 16z";
    public static final String ZAP = "M13 2L3 14h9l-1 8 10-12h-9l1-8z";

    // Action & modal icons
    public static final String RECORD_CIRCLE = "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z";
    public static final String STOP_SQUARE = "M6 6h12v12H6z";
    public static final String SEARCH = "M11 3a8 8 0 1 0 0 16 8 8 0 0 0 0-16z M21 21l-4.35-4.35";
    public static final String EDIT = "M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7 M18.5 2.5a2.12 2.12 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z";
    public static final String DOWNLOAD = "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4 M7 10l5 5 5-5 M12 15V3";
    public static final String PLAY = "M6 4l14 8-14 8V4z";
    public static final String VOLUME = "M11 5L6 9H2v6h4l5 4V5z M15.54 8.46a5 5 0 0 1 0 7.07 M19.07 4.93a10 10 0 0 1 0 14.14";
    public static final String FOLDER = "M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z";
    public static final String CHECK = "M20 6L9 17l-5-5";
    public static final String USERS = "M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2 M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M23 21v-2a4 4 0 0 0-3-3.87 M16 3.13a4 4 0 0 1 0 7.75";
    public static final String COIN = "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M12 6v12 M15 9.5a3 2.5 0 0 0-6 0c0 2 6 1.5 6 4a3 2.5 0 0 1-6 0";
    public static final String INFO_CIRCLE = "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M12 16v-4 M12 8h.01";
    public static final String ALERT_TRIANGLE = "M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z M12 9v4 M12 17h.01";
    public static final String X_CIRCLE = "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M15 9l-6 6 M9 9l6 6";
    public static final String HELP_CIRCLE = "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3 M12 17h.01";

    // Flagship command palette, analytics, camera PiP & AI insight icons (24x24 viewBox)
    public static final String COMMAND = "M18 3a3 3 0 0 0-3 3v12a3 3 0 0 0 3 3 3 3 0 0 0 3-3 3 3 0 0 0-3-3H6a3 3 0 0 0-3 3 3 3 0 0 0 3 3 3 3 0 0 0 3-3V6a3 3 0 0 0-3-3 3 3 0 0 0-3 3 3 3 0 0 0 3 3h12a3 3 0 0 0 3-3 3 3 0 0 0-3-3z";
    public static final String TERMINAL = "M4 17l6-6-6-6 M12 19h8";
    public static final String CPU = "M4 4h16v16H4z M9 9h6v6H9z M9 1v3 M15 1v3 M9 20v3 M15 20v3 M20 9h3 M20 14h3 M1 9h3 M1 14h3";
    public static final String LAYERS = "M12 2L2 7l10 5 10-5-10-5z M2 17l10 5 10-5 M2 12l10 5 10-5";
    public static final String ACTIVITY = "M22 12h-4l-3 9L9 3l-3 9H2";
    public static final String BOOKMARK = "M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z";
    public static final String BAR_CHART = "M18 20V10 M12 20V4 M6 20v-6";
    public static final String PIE_CHART = "M21.21 15.89A10 10 0 1 1 8 2.83 M22 12A10 10 0 0 0 12 2v10z";
    public static final String CALENDAR = "M3 4h18a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z M16 2v4 M8 2v4 M3 10h18";
    public static final String ARROW_RIGHT = "M5 12h14 M12 5l7 7-7 7";
    public static final String CHECK_SQUARE = "M9 11l3 3L22 4 M21 12v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11";
    public static final String DATABASE = "M12 2c-4.97 0-9 1.34-9 3s4.03 3 9 3 9-1.34 9-3-4.03-3-9-3z M3 5v14c0 1.66 4.03 3 9 3s9-1.34 9-3V5 M3 12c0 1.66 4.03 3 9 3s9-1.34 9-3";
    public static final String FLIP_HORIZONTAL = "M8 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h3 M16 3h3a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-3 M12 20v2 M12 14v2 M12 8v2 M12 2v2";
    public static final String PICTURE_IN_PICTURE = "M2 4a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3 M2 16a2 2 0 0 0 2 2h5 M12 11h8a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1h-8a1 1 0 0 1-1-1v-6a1 1 0 0 1 1-1z";
    public static final String GLOBE = "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M2 12h20 M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z";
    public static final String STAR = "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z";
    public static final String FLAG = "M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z M4 22v-7";
    public static final String CODE = "M16 18l6-6-6-6 M8 6l-6 6 6 6";

    // Frameless desktop window chrome icons (24x24 viewBox)
    public static final String WIN_MINIMIZE = "M5 12h14";
    public static final String WIN_MAXIMIZE = "M5 5h14v14H5z";
    public static final String WIN_RESTORE = "M8 8V5a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-3 M4 9a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V9z";
    public static final String WIN_CLOSE = "M6 6l12 12 M18 6L6 18";

    private static Image cachedWindowIcon;
    private static Image cachedSmallIcon;

    private UiIcons() {
    }

    private static Image loadIconResource(String path) {
        try {
            java.io.InputStream in = UiIcons.class.getResourceAsStream(path);
            if (in != null) {
                try (java.io.InputStream stream = in) {
                    return new Image(stream);
                }
            }
        } catch (Exception ignored) {
            // Fall through to geometric fallback if resource packaging differs
        }
        return null;
    }

    public static StackPane stroke(String svgPathData, double size, String colorHex) {
        return stroke(svgPathData, size, colorHex, 1.9);
    }

    public static StackPane stroke(String svgPathData, double size, String colorHex, double strokeWidth) {
        SVGPath path = new SVGPath();
        path.setContent(svgPathData);
        path.setFill(Color.TRANSPARENT);
        path.setStroke(Color.web(colorHex));
        path.setStrokeWidth(strokeWidth);
        path.setStrokeLineCap(StrokeLineCap.ROUND);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);

        return buildStrokeHolder(path, size);
    }

    /**
     * Builds a CSS-styled SVG icon whose stroke color can react dynamically to parent hover states.
     */
    public static StackPane cssStroke(String svgPathData, double size, String styleClass, double strokeWidth) {
        SVGPath path = new SVGPath();
        path.setContent(svgPathData);
        path.setFill(Color.TRANSPARENT);
        path.setStrokeWidth(strokeWidth);
        path.setStrokeLineCap(StrokeLineCap.ROUND);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        path.getStyleClass().add(styleClass);
        return buildStrokeHolder(path, size);
    }

    private static StackPane buildStrokeHolder(SVGPath path, double size) {
        Rectangle bounds = new Rectangle(0, 0, 24, 24);
        bounds.setFill(Color.TRANSPARENT);
        bounds.setStroke(Color.TRANSPARENT);

        Group raw = new Group(bounds, path);
        double scale = size / 24.0;
        raw.getTransforms().add(new Scale(scale, scale));

        StackPane holder = new StackPane(new Group(raw));
        holder.setMinSize(size, size);
        holder.setPrefSize(size, size);
        holder.setMaxSize(size, size);
        holder.setAlignment(Pos.CENTER);
        holder.setMouseTransparent(true);
        return holder;
    }

    public static Circle dot(double radius, String colorHex) {
        Circle c = new Circle(radius, Color.web(colorHex));
        c.setMouseTransparent(true);
        return c;
    }

    /**
     * Renders the bespoke SmartMeet editorial app icon (dialogue bubble, folded page,
     * 4-blade camera iris, and 3 acoustic voice bars) at exact optical sharpness.
     */
    public static StackPane createBrandMark(double size) {
        StackPane badge = new StackPane();
        badge.getStyleClass().add(size <= 22 ? "brand-mark-mini" : "brand-mark");
        badge.setMinSize(size, size);
        badge.setPrefSize(size, size);
        badge.setMaxSize(size, size);
        badge.setAlignment(Pos.CENTER);

        Image iconImg = (size <= 24) ? getSmallBrandIcon() : createAppWindowIcon();
        if (iconImg != null) {
            ImageView iv = new ImageView(iconImg);
            iv.setPreserveRatio(true);
            iv.setSmooth(true);
            iv.setFitWidth(size);
            iv.setFitHeight(size);
            badge.getChildren().add(iv);
        } else {
            String prism = "M5 8.5L12 4.5l7 4v7l-7 4-7-4v-7z M12 12l7-3.5 M12 12v7.5 M12 12L5 8.5";
            badge.getChildren().add(stroke(prism, size * 0.58, "#FFFFFF", size <= 22 ? 2.2 : 2.0));
        }
        return badge;
    }

    private static Image getSmallBrandIcon() {
        if (cachedSmallIcon == null) {
            cachedSmallIcon = loadIconResource("/images/smartmeet_icon_32.png");
            if (cachedSmallIcon == null) {
                cachedSmallIcon = createAppWindowIcon();
            }
        }
        return cachedSmallIcon;
    }

    /**
     * Loads the crisp 256x256 transparent RGBA SmartMeet brand icon for window title bars and taskbar.
     */
    public static Image createAppWindowIcon() {
        if (cachedWindowIcon != null) {
            return cachedWindowIcon;
        }
        Image loaded = loadIconResource("/images/smartmeet_icon.png");
        if (loaded != null) {
            cachedWindowIcon = loaded;
            return cachedWindowIcon;
        }
        double size = 64;
        Canvas canvas = new Canvas(size, size);
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setFill(Color.web("#C96442"));
        g.fillRoundRect(4, 4, 56, 56, 16, 16);
        g.setFill(Color.web("#FAF9F5"));
        g.fillRoundRect(16, 16, 32, 32, 10, 10);
        g.setFill(Color.web("#C96442"));
        g.fillOval(23, 23, 18, 18);
        g.setFill(Color.web("#141413"));
        g.fillRoundRect(27, 29, 2.5, 6, 1.25, 1.25);
        g.fillRoundRect(30.75, 26, 2.5, 12, 1.25, 1.25);
        g.fillRoundRect(34.5, 29, 2.5, 6, 1.25, 1.25);

        javafx.scene.SnapshotParameters sp = new javafx.scene.SnapshotParameters();
        sp.setFill(Color.TRANSPARENT);
        WritableImage img = new WritableImage(64, 64);
        canvas.snapshot(sp, img);
        cachedWindowIcon = img;
        return cachedWindowIcon;
    }

    /**
     * Circular user avatar badge showing the first character of the user's name.
     */
    public static StackPane createAvatar(String name, String styleClass, double size) {
        String initial = "U";
        if (name != null && !name.isBlank()) {
            initial = name.trim().substring(0, 1).toUpperCase();
        }
        Label letter = new Label(initial);
        letter.getStyleClass().add("avatar-letter");

        StackPane avatar = new StackPane(letter);
        avatar.getStyleClass().addAll("user-avatar", styleClass);
        avatar.setMinSize(size, size);
        avatar.setPrefSize(size, size);
        avatar.setMaxSize(size, size);
        return avatar;
    }

    /**
     * Smooth, non-blocking entrance fade for workspace view switches.
     */
    public static void playFadeIn(Node node) {
        if (node == null) {
            return;
        }
        node.setOpacity(0.92);
        FadeTransition ft = new FadeTransition(Duration.millis(140), node);
        ft.setFromValue(0.92);
        ft.setToValue(1.0);
        ft.play();
    }
}
