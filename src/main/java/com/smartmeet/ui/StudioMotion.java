package com.smartmeet.ui;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineCap;
import javafx.util.Duration;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Unified Warm Editorial & 35mm Cinema motion primitives for SmartMeet JavaFX 17.
 * Synthesizes restrained, quantified aesthetics and motion rules:
 *   - Pure light alternating surfaces (#FAF9F5 / #F3F1EA / #FFFFFF) with zero gridlines/crosshairs
 *   - 35mm Cinema film grading (Roman Afternoon #1C1612 warm shadows, never pure #000000)
 *   - Static fluted arc-glass refraction highlights ("Light in a Line") & inner rim light
 *   - Calm ease-out curve cubic-bezier(0.16, 0.84, 0.32, 1) with zero bounce/neon glow
 *   - Shared-element sliding segment pill & damped tactile press response
 */
public final class StudioMotion {

    /** Swiss editorial physical easing curve matching CSS cubic-bezier(0.16, 1, 0.3, 1). */
    public static final Interpolator EASE_SWISS = Interpolator.SPLINE(0.16, 1.0, 0.3, 1.0);

    /** 35mm Cinema ease-out curve matching CINEMA_GRADIENTS_SPEC cubic-bezier(0.16, 0.84, 0.32, 1). */
    public static final Interpolator EASE_CINEMA = Interpolator.SPLINE(0.16, 0.84, 0.32, 1.0);

    private static final String MOTION_INSTALLED_KEY = "smartmeet.motion.installed";
    private static final String CARD_HOVER_INSTALLED_KEY = "smartmeet.card.hover.installed";
    private static final String SPOTLIGHT_INSTALLED_KEY = "smartmeet.spotlight.installed";
    private static final String BORDER_BEAM_INSTALLED_KEY = "smartmeet.borderbeam.installed";
    private static final String COUNTER_VALUE_KEY = "smartmeet.counter.value";
    private static final String COUNTER_TIMELINE_KEY = "smartmeet.counter.timeline";

    private static final String TACTILE_BUTTON_CLASSES =
            "btn-primary btn-danger btn-success btn-secondary btn-ghost nav-logout-btn "
                    + "cmd-trigger-btn dock-toggle studio-mode-btn sim-plan-tab bookmark-tag-btn "
                    + "auth-segment-btn sliding-seg-btn";
    private static final String[] LIFT_CARD_CLASSES = {
            "kpi-card", "plan-card", "plan-card-highlight", "feature-tile"
    };

    private static Image cachedPaperGrain;

    private StudioMotion() {
    }

    /**
     * Generates a delicate 180x180 monochrome fine film grain tile (35mm Cinema static grain).
     */
    public static Image getGrainTile() {
        if (cachedPaperGrain != null) {
            return cachedPaperGrain;
        }
        int size = 180;
        WritableImage img = new WritableImage(size, size);
        PixelWriter pw = img.getPixelWriter();
        Random rng = new Random(20261220L);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                // Monochrome subtle speckle matching R-G correlated film grain
                int v = rng.nextBoolean() ? 248 : 34;
                double alpha = 0.006 + rng.nextDouble() * 0.010;
                pw.setColor(x, y, Color.rgb(v, v - (v > 100 ? 4 : 6), v - (v > 100 ? 10 : 8), alpha));
            }
        }
        cachedPaperGrain = img;
        return cachedPaperGrain;
    }

    /**
     * Clean warm parchment backdrop with soft Roman Afternoon daylight wash and
     * whisper-fine static grain. Deliberately free of dot-grids, wave stripes, or rings.
     */
    public static final class AmbientBackdropPane extends Pane {
        private final Canvas canvas = new Canvas();
        private final boolean showcaseMode;

        public AmbientBackdropPane(boolean showcaseMode) {
            this.showcaseMode = showcaseMode;
            setMouseTransparent(true);
            setManaged(true);
            getChildren().add(canvas);
        }

        @Override
        protected void layoutChildren() {
            double w = Math.max(0, getWidth());
            double h = Math.max(0, getHeight());
            if (w <= 0 || h <= 0) {
                return;
            }
            if (Math.abs(canvas.getWidth() - w) > 0.5 || Math.abs(canvas.getHeight() - h) > 0.5) {
                canvas.setWidth(w);
                canvas.setHeight(h);
                redraw(w, h);
            }
        }

        private void redraw(double w, double h) {
            GraphicsContext g = canvas.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);

            // Soft horizontal-to-diagonal warm light falloff (alternates smoothly with #FFFFFF cards)
            LinearGradient base = new LinearGradient(0, 0, 1, 0.85, true, CycleMethod.NO_CYCLE,
                    new Stop(0.0, Color.web(showcaseMode ? "#FAF7F0" : "#FAF9F5")),
                    new Stop(0.58, Color.web(showcaseMode ? "#F5F1E7" : "#F7F5EE")),
                    new Stop(1.0, Color.web(showcaseMode ? "#EFECE2" : "#F3F1EA")));
            g.setFill(base);
            g.fillRect(0, 0, w, h);

            // Single diffused Roman Afternoon warm key-light (zero neon halo)
            RadialGradient sunWash = new RadialGradient(0, 0,
                    showcaseMode ? 0.14 : 0.88, showcaseMode ? 0.10 : 0.04,
                    showcaseMode ? 0.82 : 0.55, true, CycleMethod.NO_CYCLE,
                    new Stop(0.0, Color.rgb(217, 123, 84, showcaseMode ? 0.105 : 0.045)),
                    new Stop(0.55, Color.rgb(250, 241, 225, showcaseMode ? 0.065 : 0.020)),
                    new Stop(1.0, Color.TRANSPARENT));
            g.setFill(sunWash);
            g.fillRect(0, 0, w, h);

            // Subtle static monochrome paper grain
            Image grain = getGrainTile();
            double gw = grain.getWidth();
            double gh = grain.getHeight();
            for (double y = 0; y < h; y += gh) {
                for (double x = 0; x < w; x += gw) {
                    g.drawImage(grain, x, y);
                }
            }
        }
    }

    /**
     * Exact 35mm Cinema film palette tokens from CINEMA_GRADIENTS_SPEC.md (zero dead #000000).
     */
    public static final class CinemaPalette {
        public final String name;
        public final String leftHex;
        public final String midHex;
        public final String rightHex;
        public final String keyLightHex;
        public final String accentHex;
        public final String dotHex;

        public CinemaPalette(String name, String leftHex, String midHex, String rightHex,
                             String keyLightHex, String accentHex, String dotHex) {
            this.name = name;
            this.leftHex = leftHex;
            this.midHex = midHex;
            this.rightHex = rightHex;
            this.keyLightHex = keyLightHex;
            this.accentHex = accentHex;
            this.dotHex = dotHex;
        }
    }

    public static final CinemaPalette PALETTE_ROMAN = new CinemaPalette(
            "暖陶 · Roman", "#463226", "#231914", "#15100D", "#FAF1E1", "#D97B54", "#D97B54");
    public static final CinemaPalette PALETTE_ARRAKIS = new CinemaPalette(
            "琥珀 · Arrakis", "#4B3723", "#2A1C12", "#17110C", "#FAF0DC", "#E2AF6F", "#E2AF6F");
    public static final CinemaPalette PALETTE_NORDIC = new CinemaPalette(
            "凛冬 · Nordic", "#283D46", "#16242A", "#0D1519", "#EFF4F6", "#9CB8C6", "#9CB8C6");

    /**
     * Handle for driving animated fluted-glass light sweeps, cursor refraction, and 4-phase palette transitions.
     */
    public static final class CinemaGlassController {
        private final Pane holder;
        private final Canvas canvas;
        private final double cornerRadius;
        private final AnimationTimer timer;
        private CinemaPalette fromPalette;
        private CinemaPalette toPalette;
        private double paletteBlend = 1.0; // 0 -> 1 crossfade
        private double sweepProgress = 0.42; // p: 0 -> 1 single scalar across fluted ribs
        private double holdRemaining = 0.0;
        private boolean sweeping = true;
        private double pointerX = -1.0;
        private double pointerY = -1.0;
        private double pointerStrength = 0.0;
        private double pointerTarget = 0.0;
        private long lastNs = 0L;
        private boolean stopped = false;

        CinemaGlassController(Pane holder, Canvas canvas, double cornerRadius, CinemaPalette initial) {
            this.holder = holder;
            this.canvas = canvas;
            this.cornerRadius = cornerRadius;
            this.fromPalette = initial;
            this.toPalette = initial;

            this.timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (stopped) {
                        return;
                    }
                    if (lastNs == 0L) {
                        lastNs = now;
                        return;
                    }
                    double dt = Math.min(0.05, (now - lastNs) / 1_000_000_000.0);
                    if (dt < 0.028) {
                        return; // Smooth ~35fps glass shimmer without wasting CPU
                    }
                    lastNs = now;
                    tick(dt);
                }
            };
            holder.sceneProperty().addListener((obs, oldS, newS) -> {
                if (newS != null && !stopped) {
                    lastNs = 0L;
                    timer.start();
                } else {
                    timer.stop();
                    lastNs = 0L;
                }
            });
            if (holder.getScene() != null) {
                timer.start();
            }
        }

        public Pane getPane() {
            return holder;
        }

        public void switchPalette(CinemaPalette next) {
            if (next == null || next == toPalette) {
                triggerSweepNow();
                return;
            }
            fromPalette = blendedPalette();
            toPalette = next;
            paletteBlend = 0.0;
            triggerSweepNow();
        }

        public void triggerSweepNow() {
            sweepProgress = 0.0;
            holdRemaining = 0.0;
            sweeping = true;
            redraw();
        }

        public void setSweepProgressForSnapshot(double p) {
            this.sweepProgress = Math.max(0.0, Math.min(1.0, p));
            this.paletteBlend = 1.0;
            redraw();
        }

        public void attachPointerRefraction(Node target) {
            target.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
                javafx.geometry.Point2D pt = holder.sceneToLocal(target.localToScene(e.getX(), e.getY()));
                if (pt != null) {
                    pointerX = pt.getX();
                    pointerY = pt.getY();
                }
                pointerTarget = 1.0;
            });
            target.addEventHandler(MouseEvent.MOUSE_MOVED, e -> {
                javafx.geometry.Point2D pt = holder.sceneToLocal(target.localToScene(e.getX(), e.getY()));
                if (pt != null) {
                    pointerX = pt.getX();
                    pointerY = pt.getY();
                }
                pointerTarget = 1.0;
            });
            target.addEventHandler(MouseEvent.MOUSE_EXITED, e -> pointerTarget = 0.0);
        }

        public void stop() {
            stopped = true;
            timer.stop();
        }

        private void tick(double dt) {
            if (paletteBlend < 1.0) {
                paletteBlend = Math.min(1.0, paletteBlend + dt / 0.28);
            }
            pointerStrength += (pointerTarget - pointerStrength) * Math.min(1.0, dt * 6.5);
            if (sweeping) {
                sweepProgress += dt / 2.6;
                if (sweepProgress >= 1.0) {
                    sweepProgress = 1.0;
                    sweeping = false;
                    holdRemaining = 1.9;
                }
            } else {
                holdRemaining -= dt;
                if (holdRemaining <= 0.0) {
                    sweepProgress = 0.0;
                    sweeping = true;
                }
            }
            redraw();
        }

        private CinemaPalette blendedPalette() {
            if (paletteBlend >= 0.999) {
                return toPalette;
            }
            double t = EASE_CINEMA.interpolate(0.0, 1.0, paletteBlend);
            return new CinemaPalette(
                    toPalette.name,
                    toHex(Color.web(fromPalette.leftHex).interpolate(Color.web(toPalette.leftHex), t)),
                    toHex(Color.web(fromPalette.midHex).interpolate(Color.web(toPalette.midHex), t)),
                    toHex(Color.web(fromPalette.rightHex).interpolate(Color.web(toPalette.rightHex), t)),
                    toHex(Color.web(fromPalette.keyLightHex).interpolate(Color.web(toPalette.keyLightHex), t)),
                    toHex(Color.web(fromPalette.accentHex).interpolate(Color.web(toPalette.accentHex), t)),
                    toHex(Color.web(fromPalette.dotHex).interpolate(Color.web(toPalette.dotHex), t))
            );
        }

        void redraw() {
            double w = canvas.getWidth();
            double h = canvas.getHeight();
            if (w <= 2 || h <= 2) {
                return;
            }
            CinemaPalette pal = blendedPalette();
            double easedP = EASE_CINEMA.interpolate(0.0, 1.0, sweepProgress);
            drawCinemaArcGlass(canvas.getGraphicsContext2D(), w, h, cornerRadius, pal,
                    easedP, pointerX, pointerY, pointerStrength, sweeping);
        }
    }

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }

    /**
     * Animated 35mm Cinema fluted arc-glass backdrop implementing CINEMA_GRADIENTS_SPEC.md:
     * warm directional gradient (never pure #000000), right-side dark veil,
     * 7 curved fluted glass refraction arcs tightening rightward,
     * silky single-scalar luminous sweep (p: 0 -> 1), pointer refraction lens,
     * delicate 1px warm-white inner highlight rim, and monochrome film grain.
     */
    public static CinemaGlassController createAnimatedCinemaArcGlass(double cornerRadius, CinemaPalette initial) {
        Canvas canvas = new Canvas();
        canvas.setManaged(false);
        canvas.setMouseTransparent(true);

        Rectangle clip = new Rectangle();
        clip.setArcWidth(cornerRadius * 2.0);
        clip.setArcHeight(cornerRadius * 2.0);
        canvas.setClip(clip);

        final CinemaGlassController[] ref = new CinemaGlassController[1];
        Pane holder = new Pane(canvas) {
            @Override
            protected void layoutChildren() {
                double w = Math.max(0, getWidth());
                double h = Math.max(0, getHeight());
                if (w <= 2 || h <= 2) {
                    return;
                }
                if (Math.abs(canvas.getWidth() - w) > 0.5 || Math.abs(canvas.getHeight() - h) > 0.5) {
                    canvas.setWidth(w);
                    canvas.setHeight(h);
                    clip.setWidth(w);
                    clip.setHeight(h);
                    if (ref[0] != null) {
                        ref[0].redraw();
                    }
                }
                canvas.relocate(0, 0);
            }
        };
        holder.setMouseTransparent(true);
        holder.setMinSize(0, 0);
        CinemaGlassController ctrl = new CinemaGlassController(holder, canvas, cornerRadius, initial);
        ref[0] = ctrl;
        return ctrl;
    }

    public static Pane createCinemaArcGlassLayer(double cornerRadius, String leftHex, String midHex, String rightHex) {
        CinemaPalette custom = new CinemaPalette("Custom", leftHex, midHex, rightHex, "#FAF1E1", "#D97B54", "#D97B54");
        return createAnimatedCinemaArcGlass(cornerRadius, custom).getPane();
    }

    private static void drawCinemaArcGlass(GraphicsContext g, double w, double h, double r,
                                           CinemaPalette pal, double easedP,
                                           double pointerX, double pointerY, double pointerStrength,
                                           boolean sweeping) {
        g.clearRect(0, 0, w, h);

        // 1. Horizontal warm-highlight to low-luminance tinted film shadow (no dead black)
        LinearGradient mainGrad = new LinearGradient(0, 0.20, 1, 0.80, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web(pal.leftHex)),
                new Stop(0.50, Color.web(pal.midHex)),
                new Stop(1.0, Color.web(pal.rightHex)));
        g.setFill(mainGrad);
        g.fillRect(0, 0, w, h);

        // 2. Warm key-light diffusion drifting softly across the upper-left quadrant
        double driftX = 0.12 + 0.14 * easedP;
        Color keyCol = Color.web(pal.keyLightHex);
        Color accentCol = Color.web(pal.accentHex);
        RadialGradient warmKey = new RadialGradient(0, 0, driftX, 0.20, 0.72, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.color(keyCol.getRed(), keyCol.getGreen(), keyCol.getBlue(), 0.20)),
                new Stop(0.38, Color.color(accentCol.getRed(), accentCol.getGreen(), accentCol.getBlue(), 0.13)),
                new Stop(0.75, Color.color(accentCol.getRed(), accentCol.getGreen(), accentCol.getBlue(), 0.03)),
                new Stop(1.0, Color.TRANSPARENT));
        g.setFill(warmKey);
        g.fillRect(0, 0, w, h);

        // 3. Soft dark veil over right 34% so curved fluted glass ribs catch depth
        LinearGradient rightVeil = new LinearGradient(0.58, 0, 1.0, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.TRANSPARENT),
                new Stop(1.0, Color.rgb(12, 10, 9, 0.30)));
        g.setFill(rightVeil);
        g.fillRect(0, 0, w, h);

        // 4. Cursor-tracked Apple optical refraction lens inside the glass backdrop
        if (pointerStrength > 0.02 && pointerX >= 0 && pointerY >= 0) {
            double lensR = Math.max(150.0, Math.min(280.0, w * 0.38));
            RadialGradient lens = new RadialGradient(0, 0, pointerX, pointerY, lensR, false, CycleMethod.NO_CYCLE,
                    new Stop(0.0, Color.color(keyCol.getRed(), keyCol.getGreen(), keyCol.getBlue(), 0.20 * pointerStrength)),
                    new Stop(0.45, Color.color(accentCol.getRed(), accentCol.getGreen(), accentCol.getBlue(), 0.11 * pointerStrength)),
                    new Stop(1.0, Color.TRANSPARENT));
            g.setFill(lens);
            g.fillRect(0, 0, w, h);
        }

        // 5. Luminous curved glass sweep band ("Light in a Line") traveling across fluted ribs
        double sweepX = w * (-0.18 + 1.36 * easedP);
        double sweepAlpha = sweeping ? Math.sin(Math.min(1.0, Math.max(0.0, easedP)) * Math.PI) : 0.0;
        double arcRadius = Math.max(h * 1.9, w * 0.95);
        if (sweepAlpha > 0.01) {
            // Soft wide optical bloom accompanying the curved light crest
            g.setStroke(Color.color(accentCol.getRed(), accentCol.getGreen(), accentCol.getBlue(), 0.13 * sweepAlpha));
            g.setLineWidth(54.0);
            strokeFlutedArc(g, sweepX, h, arcRadius);
            g.setStroke(Color.color(keyCol.getRed(), keyCol.getGreen(), keyCol.getBlue(), 0.15 * sweepAlpha));
            g.setLineWidth(18.0);
            strokeFlutedArc(g, sweepX + 2.0, h, arcRadius);
            g.setStroke(Color.color(1.0, 0.98, 0.94, 0.22 * sweepAlpha));
            g.setLineWidth(2.4);
            strokeFlutedArc(g, sweepX + 4.0, h, arcRadius);
        }

        // 6. Right 40% fluted arc glass ribs catching both the sweep & pointer highlight
        double[] stops = {0.585, 0.680, 0.764, 0.834, 0.892, 0.938, 0.974};
        for (int i = 0; i < stops.length; i++) {
            double bottomX = w * stops[i];
            double t = i / (double) (stops.length - 1);
            double distSweep = Math.abs(bottomX - sweepX) / Math.max(1.0, w * 0.12);
            double sweepBoost = sweepAlpha * Math.exp(-distSweep * distSweep) * 0.24;
            double pointerBoost = 0.0;
            if (pointerStrength > 0.02 && pointerX >= 0) {
                double distPtr = Math.abs(bottomX - pointerX) / Math.max(1.0, w * 0.14);
                pointerBoost = pointerStrength * Math.exp(-distPtr * distPtr) * 0.22;
            }
            double brightAlpha = Math.min(0.42, 0.048 + Math.pow(t, 1.3) * 0.11 + sweepBoost + pointerBoost);
            double darkAlpha = 0.14 + t * 0.12;

            // Dark companion refraction edge shifted 2.0px right
            g.setStroke(Color.rgb(10, 8, 7, darkAlpha));
            g.setLineWidth(1.4);
            strokeFlutedArc(g, bottomX + 2.0, h, arcRadius);

            // Specular fluted glass crest
            g.setStroke(Color.rgb(255, 249, 240, brightAlpha));
            g.setLineWidth(1.0 + sweepBoost * 2.0 + pointerBoost * 1.4);
            strokeFlutedArc(g, bottomX, h, arcRadius);
        }

        // 7. Ultra-fine static monochrome film grain
        Image grain = getGrainTile();
        double gw = grain.getWidth();
        double gh = grain.getHeight();
        g.save();
        g.setGlobalAlpha(0.70);
        for (double y = 0; y < h; y += gh) {
            for (double x = 0; x < w; x += gw) {
                g.drawImage(grain, x, y);
            }
        }
        g.restore();

        // 8. Delicate optical specular bevel rim (brightest top & left like Apple Liquid Glass)
        LinearGradient rimGrad = new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.rgb(255, 250, 242, 0.44)),
                new Stop(0.32, Color.rgb(255, 248, 238, 0.16)),
                new Stop(0.80, Color.rgb(255, 248, 238, 0.07)),
                new Stop(1.0, Color.rgb(255, 248, 238, 0.18)));
        g.setStroke(rimGrad);
        g.setLineWidth(1.3);
        g.strokeRoundRect(0.65, 0.65, w - 1.3, h - 1.3, r * 2.0, r * 2.0);
    }

    private static void strokeFlutedArc(GraphicsContext g, double bottomX, double h, double arcR) {
        // Spec 2.2: upper portion tilts gracefully rightward; lower portion settles vertical
        double cx = bottomX + arcR;
        double cy = h * 0.96;
        int steps = 20;
        g.beginPath();
        for (int s = 0; s <= steps; s++) {
            double frac = s / (double) steps;
            double y = -8.0 + (h + 16.0) * frac;
            double dy = y - cy;
            double dx = Math.sqrt(Math.max(0.0, arcR * arcR - dy * dy));
            double x = cx - dx;
            if (s == 0) {
                g.moveTo(x, y);
            } else {
                g.lineTo(x, y);
            }
        }
        g.stroke();
    }

    /**
     * Motion Primitives shared-element sliding pill switcher for a group of ToggleButtons.
     * Places a smooth white pill inside a #F3F1EA segment-group container that glides with EASE_SWISS.
     */
    public static StackPane createSlidingSegmentBar(ToggleGroup group, List<ToggleButton> buttons, double spacing) {
        HBox buttonRow = new HBox(spacing);
        buttonRow.setAlignment(Pos.CENTER_LEFT);
        for (ToggleButton tb : buttons) {
            tb.getStyleClass().add("sliding-seg-btn");
            buttonRow.getChildren().add(tb);
        }

        Region pill = new Region();
        pill.getStyleClass().add("sliding-pill");
        pill.setManaged(false);
        pill.setMouseTransparent(true);
        pill.setVisible(false);

        Pane trackLayer = new Pane(pill);
        trackLayer.setMouseTransparent(true);

        StackPane root = new StackPane(trackLayer, buttonRow) {
            @Override
            protected void layoutChildren() {
                super.layoutChildren();
                Object run = getProperties().get("smartmeet.pill.updater");
                if (run instanceof Runnable) {
                    ((Runnable) run).run();
                }
            }
        };
        root.getStyleClass().add("segment-group");
        root.setAlignment(Pos.CENTER_LEFT);

        final AnimationTimer[] springTimer = new AnimationTimer[1];
        final double[] curX = new double[1];
        final double[] velX = new double[1];
        final double[] curW = new double[1];
        final double[] velW = new double[1];
        final double[] targetGeom = new double[4]; // tx, ty, tw, th
        final boolean[] snappedOnce = new boolean[1];

        Runnable updatePill = () -> {
            Toggle selected = group.getSelectedToggle();
            if (!(selected instanceof ToggleButton)) {
                pill.setVisible(false);
                return;
            }
            ToggleButton activeBtn = (ToggleButton) selected;
            if (activeBtn.getWidth() <= 1 || activeBtn.getHeight() <= 1) {
                return;
            }
            Bounds btnInTrack = trackLayer.sceneToLocal(activeBtn.localToScene(activeBtn.getBoundsInLocal()));
            if (btnInTrack == null || btnInTrack.getWidth() <= 1) {
                return;
            }
            double tx = btnInTrack.getMinX();
            double ty = btnInTrack.getMinY();
            double tw = btnInTrack.getWidth();
            double th = btnInTrack.getHeight();
            targetGeom[0] = tx;
            targetGeom[1] = ty;
            targetGeom[2] = tw;
            targetGeom[3] = th;

            pill.setVisible(true);
            if (!snappedOnce[0] || activeBtn.getScene() == null) {
                curX[0] = tx;
                curW[0] = tw;
                velX[0] = 0.0;
                velW[0] = 0.0;
                pill.resizeRelocate(tx, ty, tw, th);
                pill.setPrefSize(tw, th);
                pill.setMinWidth(tw);
                pill.setMaxWidth(tw);
                pill.setLayoutX(tx);
                pill.setLayoutY(ty);
                pill.setScaleX(1.0);
                pill.setScaleY(1.0);
                snappedOnce[0] = true;
                return;
            }
            pill.setLayoutY(ty);
            pill.setPrefHeight(th);
            pill.setMinHeight(th);
            pill.setMaxHeight(th);

            if (springTimer[0] != null) {
                springTimer[0].stop();
            }
            final long[] lastNs = new long[]{0L};
            // Anisotropic Apple Liquid Glass sliding spring: X (w=17, z=0.48), width (w=16, z=0.60)
            AnimationTimer st = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (lastNs[0] == 0L) {
                        lastNs[0] = now;
                        return;
                    }
                    double dt = Math.min(0.032, (now - lastNs[0]) / 1_000_000_000.0);
                    lastNs[0] = now;
                    double ax = 289.0 * (targetGeom[0] - curX[0]) - 16.32 * velX[0];
                    velX[0] += ax * dt;
                    curX[0] += velX[0] * dt;

                    double aw = 256.0 * (targetGeom[2] - curW[0]) - 19.2 * velW[0];
                    velW[0] += aw * dt;
                    curW[0] += velW[0] * dt;

                    // Optical droplet stretch while sliding fast (settles cleanly to 1.0)
                    double speedNorm = Math.min(1.0, Math.abs(velX[0]) / 900.0);
                    pill.setScaleX(1.0 + speedNorm * 0.08);
                    pill.setScaleY(1.0 - speedNorm * 0.06);
                    pill.setLayoutX(curX[0]);
                    double safeW = Math.max(20.0, curW[0]);
                    pill.setPrefWidth(safeW);
                    pill.setMinWidth(safeW);
                    pill.setMaxWidth(safeW);

                    if (Math.abs(targetGeom[0] - curX[0]) < 0.25 && Math.abs(velX[0]) < 2.0
                            && Math.abs(targetGeom[2] - curW[0]) < 0.25 && Math.abs(velW[0]) < 2.0) {
                        curX[0] = targetGeom[0];
                        curW[0] = targetGeom[2];
                        pill.setLayoutX(targetGeom[0]);
                        pill.setPrefWidth(targetGeom[2]);
                        pill.setMinWidth(targetGeom[2]);
                        pill.setMaxWidth(targetGeom[2]);
                        pill.setScaleX(1.0);
                        pill.setScaleY(1.0);
                        stop();
                    }
                }
            };
            springTimer[0] = st;
            st.start();
        };

        root.getProperties().put("smartmeet.pill.updater", updatePill);
        group.selectedToggleProperty().addListener((obs, oldT, newT) -> Platform.runLater(updatePill));
        ChangeListener<Number> geomListener = (obs, o, n) -> Platform.runLater(updatePill);
        buttonRow.widthProperty().addListener(geomListener);
        buttonRow.heightProperty().addListener(geomListener);
        for (ToggleButton tb : buttons) {
            tb.widthProperty().addListener(geomListener);
            tb.textProperty().addListener((obs, o, n) -> Platform.runLater(updatePill));
        }
        root.sceneProperty().addListener((obs, oldS, newS) -> {
            if (newS != null) {
                Platform.runLater(updatePill);
            }
        });
        root.layoutBoundsProperty().addListener((obs, o, n) -> {
            if (!snappedOnce[0] && n.getWidth() > 0) {
                Platform.runLater(updatePill);
            }
        });
        return root;
    }

    /**
     * Aceternity Spotlight distilled to a whisper-soft warm terracotta radial tint (zero neon glow).
     * Non-managed Canvas overlay clipped cleanly to the card rounded radius; never shifts layout bounds.
     */
    public static void installSpotlightSurface(Pane card, double cornerRadius) {
        if (card == null || Boolean.TRUE.equals(card.getProperties().get(SPOTLIGHT_INSTALLED_KEY))) {
            return;
        }
        card.getProperties().put(SPOTLIGHT_INSTALLED_KEY, Boolean.TRUE);

        Canvas overlay = new Canvas();
        overlay.setManaged(false);
        overlay.setMouseTransparent(true);
        overlay.setOpacity(0.0);

        Rectangle clip = new Rectangle();
        clip.setArcWidth(cornerRadius * 2.0);
        clip.setArcHeight(cornerRadius * 2.0);
        overlay.setClip(clip);

        final double[] pointer = new double[]{-1, -1};
        Runnable draw = () -> {
            double w = card.getWidth();
            double h = card.getHeight();
            if (w <= 2 || h <= 2) {
                return;
            }
            if (Math.abs(overlay.getWidth() - w) > 0.5 || Math.abs(overlay.getHeight() - h) > 0.5) {
                overlay.setWidth(w);
                overlay.setHeight(h);
                clip.setWidth(w);
                clip.setHeight(h);
            }
            overlay.relocate(0, 0);
            GraphicsContext g = overlay.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);
            double cx = pointer[0] >= 0 ? pointer[0] : w * 0.25;
            double cy = pointer[1] >= 0 ? pointer[1] : h * 0.20;
            double radius = Math.max(180.0, Math.min(340.0, Math.max(w, h) * 0.72));
            RadialGradient wash = new RadialGradient(0, 0, cx, cy, radius, false, CycleMethod.NO_CYCLE,
                    new Stop(0.0, Color.rgb(217, 123, 84, 0.055)),
                    new Stop(0.55, Color.rgb(217, 123, 84, 0.018)),
                    new Stop(1.0, Color.TRANSPARENT));
            g.setFill(wash);
            g.fillRect(0, 0, w, h);

            // Whisper-quiet hairline rim warmth following pointer (zero neon edge glow)
            RadialGradient edgeGleam = new RadialGradient(0, 0, cx, cy, Math.max(140.0, radius * 0.65), false, CycleMethod.NO_CYCLE,
                    new Stop(0.0, Color.rgb(201, 100, 66, 0.24)),
                    new Stop(0.7, Color.rgb(201, 100, 66, 0.06)),
                    new Stop(1.0, Color.TRANSPARENT));
            g.setStroke(edgeGleam);
            g.setLineWidth(1.2);
            g.strokeRoundRect(0.6, 0.6, w - 1.2, h - 1.2, cornerRadius * 2.0, cornerRadius * 2.0);
        };

        ChangeListener<Number> sizeListener = (obs, o, n) -> draw.run();
        card.widthProperty().addListener(sizeListener);
        card.heightProperty().addListener(sizeListener);
        card.getChildren().add(overlay);

        card.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
            pointer[0] = e.getX();
            pointer[1] = e.getY();
            draw.run();
            FadeTransition ft = new FadeTransition(Duration.millis(220), overlay);
            ft.setInterpolator(EASE_SWISS);
            ft.setToValue(1.0);
            ft.play();
        });
        card.addEventHandler(MouseEvent.MOUSE_MOVED, e -> {
            pointer[0] = e.getX();
            pointer[1] = e.getY();
            draw.run();
        });
        card.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            FadeTransition ft = new FadeTransition(Duration.millis(260), overlay);
            ft.setInterpolator(EASE_SWISS);
            ft.setToValue(0.0);
            ft.play();
        });
    }

    /**
     * Libraries.dev Border Beam distilled to a delicate warm terracotta perimeter arc
     * reserved strictly for a single focal card per viewport (auto-pauses off-scene).
     */
    public static void installBorderBeam(Pane card, double cornerRadius, double strokeWidth) {
        if (card == null || Boolean.TRUE.equals(card.getProperties().get(BORDER_BEAM_INSTALLED_KEY))) {
            return;
        }
        card.getProperties().put(BORDER_BEAM_INSTALLED_KEY, Boolean.TRUE);

        Canvas beamCanvas = new Canvas();
        beamCanvas.setManaged(false);
        beamCanvas.setMouseTransparent(true);
        card.getChildren().add(beamCanvas);

        final double[] phase = new double[]{0.12};

        Runnable renderFrame = () -> {
            double w = card.getWidth();
            double h = card.getHeight();
            if (w <= 12 || h <= 12) {
                return;
            }
            if (Math.abs(beamCanvas.getWidth() - w) > 0.5 || Math.abs(beamCanvas.getHeight() - h) > 0.5) {
                beamCanvas.setWidth(w);
                beamCanvas.setHeight(h);
            }
            beamCanvas.relocate(0, 0);
            GraphicsContext g = beamCanvas.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);

            double pad = strokeWidth / 2.0 + 0.35;
            double rw = w - pad * 2;
            double rh = h - pad * 2;
            double perim = 2.0 * (rw + rh);
            double beamLen = perim * 0.28;
            int segs = 72;
            double segLen = beamLen / segs;

            g.setLineCap(StrokeLineCap.ROUND);
            // Pass 1: smooth continuous warm terracotta halo (overlapping segments avoid beads)
            g.setLineWidth(strokeWidth + 3.2);
            for (int i = 0; i < segs; i++) {
                double t = i / (double) (segs - 1);
                double d0 = (phase[0] * perim + i * segLen) % perim;
                double d1 = (d0 + segLen * 1.18) % perim;
                double[] p0 = pointOnRoundedBorder(d0, pad, pad, rw, rh, cornerRadius);
                double[] p1 = pointOnRoundedBorder(d1, pad, pad, rw, rh, cornerRadius);
                if (Math.hypot(p1[0] - p0[0], p1[1] - p0[1]) > segLen * 2.8) {
                    continue;
                }
                g.setStroke(Color.rgb(201, 100, 66, Math.pow(t, 2.0) * 0.24));
                g.strokeLine(p0[0], p0[1], p1[0], p1[1]);
            }
            // Pass 2: smooth continuous ivory-copper core crest
            g.setLineWidth(strokeWidth + 0.4);
            for (int i = 0; i < segs; i++) {
                double t = i / (double) (segs - 1);
                double d0 = (phase[0] * perim + i * segLen) % perim;
                double d1 = (d0 + segLen * 1.18) % perim;
                double[] p0 = pointOnRoundedBorder(d0, pad, pad, rw, rh, cornerRadius);
                double[] p1 = pointOnRoundedBorder(d1, pad, pad, rw, rh, cornerRadius);
                if (Math.hypot(p1[0] - p0[0], p1[1] - p0[1]) > segLen * 2.8) {
                    continue;
                }
                double alpha = Math.pow(t, 1.8) * 0.88;
                g.setStroke(t > 0.78 ? Color.rgb(246, 188, 158, alpha) : Color.rgb(214, 110, 72, alpha));
                g.strokeLine(p0[0], p0[1], p1[0], p1[1]);
            }
        };

        final long[] lastNs = new long[]{0};
        AnimationTimer timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (lastNs[0] == 0) {
                    lastNs[0] = now;
                    renderFrame.run();
                    return;
                }
                double dt = (now - lastNs[0]) / 1_000_000_000.0;
                if (dt < 0.032) {
                    return; // Cap comfortably at ~30fps for zero CPU bloat
                }
                lastNs[0] = now;
                phase[0] = (phase[0] + dt / 3.8) % 1.0;
                renderFrame.run();
            }
        };

        ChangeListener<Number> sz = (obs, o, n) -> renderFrame.run();
        card.widthProperty().addListener(sz);
        card.heightProperty().addListener(sz);
        card.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                renderFrame.run();
                timer.start();
            } else {
                timer.stop();
                lastNs[0] = 0;
            }
        });
        Platform.runLater(renderFrame);
    }

    private static double[] pointOnRoundedBorder(double dist, double x, double y, double w, double h, double r) {
        double cr = Math.min(r, Math.min(w, h) / 2.0);
        double straightW = Math.max(0, w - 2 * cr);
        double straightH = Math.max(0, h - 2 * cr);
        double arc = Math.PI * cr / 2.0;

        // Walk clockwise: top, TR arc, right, BR arc, bottom, BL arc, left, TL arc
        double d = dist;
        if (d < straightW) {
            return new double[]{x + cr + d, y};
        }
        d -= straightW;
        if (d < arc) {
            double a = -Math.PI / 2.0 + d / cr;
            return new double[]{x + w - cr + Math.cos(a) * cr, y + cr + Math.sin(a) * cr};
        }
        d -= arc;
        if (d < straightH) {
            return new double[]{x + w, y + cr + d};
        }
        d -= straightH;
        if (d < arc) {
            double a = d / cr;
            return new double[]{x + w - cr + Math.cos(a) * cr, y + h - cr + Math.sin(a) * cr};
        }
        d -= arc;
        if (d < straightW) {
            return new double[]{x + w - cr - d, y + h};
        }
        d -= straightW;
        if (d < arc) {
            double a = Math.PI / 2.0 + d / cr;
            return new double[]{x + cr + Math.cos(a) * cr, y + h - cr + Math.sin(a) * cr};
        }
        d -= arc;
        if (d < straightH) {
            return new double[]{x, y + h - cr - d};
        }
        d -= straightH;
        double a = Math.PI + Math.min(arc, d) / cr;
        return new double[]{x + cr + Math.cos(a) * cr, y + cr + Math.sin(a) * cr};
    }

    /**
     * React Bits inspired editorial line-mask reveal (GPU translateY + opacity with crisp clip).
     * Always ends deterministically at opacity 1.0 and translateY 0.
     */
    public static void playLineMaskReveal(Node node, double delayMs) {
        if (node == null) {
            return;
        }
        Rectangle clip = new Rectangle();
        ChangeListener<Bounds> bindClip = (obs, o, b) -> {
            clip.setX(b.getMinX() - 4);
            clip.setY(b.getMinY() - 2);
            clip.setWidth(Math.max(0, b.getWidth() + 8));
            clip.setHeight(Math.max(0, b.getHeight() + 6));
        };
        node.layoutBoundsProperty().addListener(bindClip);
        Bounds b = node.getLayoutBounds();
        clip.setX(b.getMinX() - 4);
        clip.setY(b.getMinY() - 2);
        clip.setWidth(Math.max(0, b.getWidth() + 8));
        clip.setHeight(Math.max(0, b.getHeight() + 6));
        node.setClip(clip);

        node.setOpacity(0.18);
        node.setTranslateY(10.0);

        Timeline tl = new Timeline(
                new KeyFrame(Duration.millis(delayMs),
                        new KeyValue(node.opacityProperty(), 0.18),
                        new KeyValue(node.translateYProperty(), 10.0)),
                new KeyFrame(Duration.millis(delayMs + 340),
                        new KeyValue(node.opacityProperty(), 1.0, EASE_SWISS),
                        new KeyValue(node.translateYProperty(), 0.0, EASE_SWISS))
        );
        tl.setOnFinished(e -> {
            node.setOpacity(1.0);
            node.setTranslateY(0.0);
            node.layoutBoundsProperty().removeListener(bindClip);
            node.setClip(null);
        });
        tl.play();
    }

    /**
     * Staggered calm card entrance for structured lists (e.g., AI insight cards).
     */
    public static void playStaggeredEntrance(List<? extends Node> nodes, double stepMs) {
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            double delay = i * stepMs;
            n.setOpacity(0.84);
            n.setTranslateY(8.0);
            Timeline tl = new Timeline(
                    new KeyFrame(Duration.millis(delay),
                            new KeyValue(n.opacityProperty(), 0.84),
                            new KeyValue(n.translateYProperty(), 8.0)),
                    new KeyFrame(Duration.millis(delay + 260),
                            new KeyValue(n.opacityProperty(), 1.0, EASE_SWISS),
                            new KeyValue(n.translateYProperty(), 0.0, EASE_SWISS))
            );
            tl.setOnFinished(e -> {
                n.setOpacity(1.0);
                n.setTranslateY(0.0);
            });
            tl.play();
        }
    }

    /**
     * Animate UI smooth tabular numeric counter roll for executive KPI cards.
     */
    public static void animateCounter(Label label, double target, String prefix, String suffix, int decimals, int durationMs) {
        if (label == null) {
            return;
        }
        String fmt = "%." + Math.max(0, decimals) + "f";
        String finalText = prefix + String.format(Locale.ROOT, fmt, target) + suffix;
        Object prevTl = label.getProperties().get(COUNTER_TIMELINE_KEY);
        if (prevTl instanceof Timeline) {
            ((Timeline) prevTl).stop();
        }
        double start = 0.0;
        Object prevVal = label.getProperties().get(COUNTER_VALUE_KEY);
        if (prevVal instanceof Number) {
            start = ((Number) prevVal).doubleValue();
        }
        label.getProperties().put(COUNTER_VALUE_KEY, target);

        if (durationMs <= 0 || Math.abs(target - start) < 0.001) {
            label.setText(finalText);
            return;
        }
        final double from = start;
        final double delta = target - start;
        int steps = 16;
        Timeline tl = new Timeline();
        for (int i = 1; i <= steps; i++) {
            double rawT = i / (double) steps;
            double easedT = 1.0 - Math.pow(1.0 - rawT, 3.0);
            double val = (i == steps) ? target : (from + delta * easedT);
            String stepText = (i == steps) ? finalText : (prefix + String.format(Locale.ROOT, fmt, val) + suffix);
            tl.getKeyFrames().add(new KeyFrame(Duration.millis(rawT * durationMs), e -> label.setText(stepText)));
        }
        tl.setOnFinished(e -> label.setText(finalText));
        label.getProperties().put(COUNTER_TIMELINE_KEY, tl);
        tl.play();
    }

    /**
     * Cult UI morphing HUD status pill transition with subtle cross-scale fade.
     */
    public static void morphStatusPill(HBox pill, Circle dot, Label textLabel, String dotHex, String newText) {
        if (dot != null && dotHex != null) {
            dot.setFill(Color.web(dotHex));
        }
        if (textLabel == null) {
            return;
        }
        boolean changed = !newText.equals(textLabel.getText());
        textLabel.setText(newText);
        if (pill == null || !changed) {
            return;
        }
        pill.setOpacity(0.86);
        pill.setScaleX(0.975);
        pill.setScaleY(0.975);
        Timeline tl = new Timeline(
                new KeyFrame(Duration.millis(190),
                        new KeyValue(pill.opacityProperty(), 1.0, EASE_SWISS),
                        new KeyValue(pill.scaleXProperty(), 1.0, EASE_SWISS),
                        new KeyValue(pill.scaleYProperty(), 1.0, EASE_SWISS))
        );
        tl.play();
    }

    public static void enhanceSubtree(Parent root) {
        if (root == null) {
            return;
        }
        walkAndEnhance(root);
    }

    private static void walkAndEnhance(Node node) {
        if (node instanceof ButtonBase) {
            if (hasAnyClass(node, TACTILE_BUTTON_CLASSES)) {
                installTactileButton((ButtonBase) node);
            }
        } else if (hasAnyClass(node, LIFT_CARD_CLASSES)) {
            installSubtleCardHover(node);
        }
        if (node instanceof Parent) {
            for (Node child : ((Parent) node).getChildrenUnmodifiable()) {
                walkAndEnhance(child);
            }
        }
    }

    private static boolean hasAnyClass(Node node, String spaceSeparated) {
        for (String cls : node.getStyleClass()) {
            for (String token : spaceSeparated.split(" ")) {
                if (token.equals(cls)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasAnyClass(Node node, String[] classes) {
        for (String cls : node.getStyleClass()) {
            for (String target : classes) {
                if (target.equals(cls)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Apple iOS 26 inspired Liquid Glass toggle switch graphic bound to a ToggleButton.
     * Flips cleanly using anisotropic damped spring physics (w=16, z=0.6) with optical
     * mid-flight liquid stretch, white specular lens thumb, and gentle press magnification.
     */
    public static StackPane createLiquidGlassSwitch(ToggleButton owner, String onColorHex) {
        double trackW = 28.0;
        double trackH = 16.0;
        double thumbSize = 12.0;
        double pad = 2.0;
        double maxTx = trackW - thumbSize - pad * 2.0;

        Region track = new Region();
        track.setMinSize(trackW, trackH);
        track.setPrefSize(trackW, trackH);
        track.setMaxSize(trackW, trackH);
        track.setMouseTransparent(true);

        Region thumb = new Region();
        thumb.setMinSize(thumbSize, thumbSize);
        thumb.setPrefSize(thumbSize, thumbSize);
        thumb.setMaxSize(thumbSize, thumbSize);
        thumb.setMouseTransparent(true);
        thumb.setStyle("-fx-background-color: linear-gradient(to bottom, #FFFFFF 0%, #F4F2EC 100%);"
                + " -fx-background-radius: 999;"
                + " -fx-border-color: rgba(255,255,255,0.95);"
                + " -fx-border-radius: 999; -fx-border-width: 0.9;"
                + " -fx-effect: dropshadow(gaussian, rgba(20,20,19,0.20), 4, 0.0, 0, 1);");

        StackPane root = new StackPane(track, thumb);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setMinSize(trackW, trackH);
        root.setPrefSize(trackW, trackH);
        root.setMaxSize(trackW, trackH);
        root.setMouseTransparent(true);

        final double[] pos = new double[]{owner.isSelected() ? 1.0 : 0.0};
        final double[] vel = new double[]{0.0};
        final double[] scaleBias = new double[]{1.0};
        final Color offTrack = Color.rgb(20, 20, 19, 0.14);
        final Color onTrack = Color.web(onColorHex);

        Runnable paintState = () -> {
            double p = Math.max(-0.18, Math.min(1.18, pos[0]));
            double mix = Math.max(0.0, Math.min(1.0, p));
            Color bg = offTrack.interpolate(onTrack, mix);
            String rgba = String.format(Locale.ROOT, "rgba(%d,%d,%d,%.3f)",
                    (int) Math.round(bg.getRed() * 255),
                    (int) Math.round(bg.getGreen() * 255),
                    (int) Math.round(bg.getBlue() * 255),
                    bg.getOpacity());
            track.setStyle("-fx-background-color: " + rgba + ";"
                    + " -fx-background-radius: 999;"
                    + " -fx-border-color: rgba(255,255,255," + (0.35 + 0.30 * mix) + ");"
                    + " -fx-border-radius: 999; -fx-border-width: 0.8;");
            thumb.setTranslateX(pad + p * maxTx);
            double stretch = Math.min(0.28, Math.abs(vel[0]) * 0.045);
            thumb.setScaleX((1.0 + stretch) * scaleBias[0]);
            thumb.setScaleY((1.0 - stretch * 0.36) * scaleBias[0]);
        };
        paintState.run();

        final AnimationTimer[] active = new AnimationTimer[1];
        Runnable animateTo = () -> {
            if (active[0] != null) {
                active[0].stop();
            }
            double target = owner.isSelected() ? 1.0 : 0.0;
            final long[] lastNs = new long[]{0L};
            AnimationTimer st = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (lastNs[0] == 0L) {
                        lastNs[0] = now;
                        return;
                    }
                    double dt = Math.min(0.032, (now - lastNs[0]) / 1_000_000_000.0);
                    lastNs[0] = now;
                    // Press spring w=16, z=0.60 (k=256, c=19.2)
                    double acc = 256.0 * (target - pos[0]) - 19.2 * vel[0];
                    vel[0] += acc * dt;
                    pos[0] += vel[0] * dt;
                    paintState.run();
                    if (Math.abs(target - pos[0]) < 0.004 && Math.abs(vel[0]) < 0.02) {
                        pos[0] = target;
                        vel[0] = 0.0;
                        paintState.run();
                        stop();
                    }
                }
            };
            active[0] = st;
            st.start();
        };

        owner.selectedProperty().addListener((obs, o, n) -> animateTo.run());
        owner.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            scaleBias[0] = 1.12;
            paintState.run();
        });
        owner.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            scaleBias[0] = 1.0;
            paintState.run();
        });
        owner.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            scaleBias[0] = 1.0;
            paintState.run();
        });
        return root;
    }

    /**
     * Apple Liquid Glass anisotropic spring button (X: w=17 z=0.42, Y: w=12 z=0.34, press: w=16 z=0.60).
     * Out-of-phase X/Y wobble yields tactile liquid inertia rather than stiff linear scaling.
     */
    public static void installLiquidGlassButton(ButtonBase btn, double maxPull) {
        if (btn == null || Boolean.TRUE.equals(btn.getProperties().get("smartmeet.liquid.installed"))) {
            return;
        }
        btn.getProperties().put("smartmeet.liquid.installed", Boolean.TRUE);
        btn.getProperties().put("smartmeet.magnetic.installed", Boolean.TRUE);

        final double[] tx = new double[]{0.0};
        final double[] ty = new double[]{0.0};
        final double[] vx = new double[]{0.0};
        final double[] vy = new double[]{0.0};
        final double[] sx = new double[]{1.0};
        final double[] sy = new double[]{1.0};
        final double[] vsx = new double[]{0.0};
        final double[] vsy = new double[]{0.0};
        final double[] targetTx = new double[]{0.0};
        final double[] targetTy = new double[]{0.0};
        final double[] targetSx = new double[]{1.0};
        final double[] targetSy = new double[]{1.0};

        final long[] lastNs = new long[]{0L};
        final AnimationTimer springLoop = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (lastNs[0] == 0L) {
                    lastNs[0] = now;
                    return;
                }
                double dt = Math.min(0.032, (now - lastNs[0]) / 1_000_000_000.0);
                lastNs[0] = now;

                // Anisotropic hover translation: X (w=17, z=0.42 -> k=289, c=14.28), Y (w=12, z=0.34 -> k=144, c=8.16)
                double ax = 289.0 * (targetTx[0] - tx[0]) - 14.28 * vx[0];
                vx[0] += ax * dt;
                tx[0] += vx[0] * dt;

                double ay = 144.0 * (targetTy[0] - ty[0]) - 8.16 * vy[0];
                vy[0] += ay * dt;
                ty[0] += vy[0] * dt;

                // Press/hover liquid scale: X (w=17, z=0.42), Y (w=12, z=0.34)
                double asx = 289.0 * (targetSx[0] - sx[0]) - 14.28 * vsx[0];
                vsx[0] += asx * dt;
                sx[0] += vsx[0] * dt;

                double asy = 144.0 * (targetSy[0] - sy[0]) - 8.16 * vsy[0];
                vsy[0] += asy * dt;
                sy[0] += vsy[0] * dt;

                btn.setTranslateX(tx[0]);
                btn.setTranslateY(ty[0]);
                btn.setScaleX(sx[0]);
                btn.setScaleY(sy[0]);

                boolean settled = Math.abs(targetTx[0] - tx[0]) < 0.04 && Math.abs(vx[0]) < 0.25
                        && Math.abs(targetTy[0] - ty[0]) < 0.04 && Math.abs(vy[0]) < 0.25
                        && Math.abs(targetSx[0] - sx[0]) < 0.001 && Math.abs(vsx[0]) < 0.01
                        && Math.abs(targetSy[0] - sy[0]) < 0.001 && Math.abs(vsy[0]) < 0.01;
                if (settled) {
                    tx[0] = targetTx[0];
                    ty[0] = targetTy[0];
                    sx[0] = targetSx[0];
                    sy[0] = targetSy[0];
                    btn.setTranslateX(tx[0]);
                    btn.setTranslateY(ty[0]);
                    btn.setScaleX(sx[0]);
                    btn.setScaleY(sy[0]);
                    lastNs[0] = 0L;
                    stop();
                }
            }
        };

        Runnable wake = () -> {
            lastNs[0] = 0L;
            springLoop.start();
        };

        btn.addEventHandler(MouseEvent.MOUSE_MOVED, e -> {
            if (btn.isDisabled() || btn.getWidth() <= 1 || btn.getHeight() <= 1) {
                return;
            }
            double nx = ((e.getX() / btn.getWidth()) - 0.5) * 2.0;
            double ny = ((e.getY() / btn.getHeight()) - 0.5) * 2.0;
            targetTx[0] = Math.max(-maxPull, Math.min(maxPull, nx * maxPull));
            targetTy[0] = Math.max(-maxPull * 0.75, Math.min(maxPull * 0.75, ny * maxPull * 0.75));
            targetSx[0] = 1.022;
            targetSy[0] = 1.016;
            wake.run();
        });
        btn.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            if (!btn.isDisabled()) {
                targetSx[0] = 0.945;
                targetSy[0] = 0.962;
                wake.run();
            }
        });
        btn.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            targetSx[0] = 1.025;
            targetSy[0] = 1.018;
            wake.run();
        });
        btn.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            targetTx[0] = 0.0;
            targetTy[0] = 0.0;
            targetSx[0] = 1.0;
            targetSy[0] = 1.0;
            wake.run();
        });
    }

    /**
     * Libraries.dev Magnetic UI tactile pull on primary focal CTA buttons (delegates to anisotropic liquid spring).
     */
    public static void installMagneticButton(ButtonBase btn, double maxPull) {
        installLiquidGlassButton(btn, maxPull);
    }

    public static void installTactileButton(ButtonBase btn) {
        if (btn == null || Boolean.TRUE.equals(btn.getProperties().get(MOTION_INSTALLED_KEY))) {
            return;
        }
        btn.getProperties().put(MOTION_INSTALLED_KEY, Boolean.TRUE);
        if (Boolean.TRUE.equals(btn.getProperties().get("smartmeet.liquid.installed"))) {
            return;
        }
        btn.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            if (!btn.isDisabled()) {
                animateScale(btn, 0.965, 75);
            }
        });
        btn.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> animateScale(btn, 1.0, 210));
        btn.addEventHandler(MouseEvent.MOUSE_EXITED, e -> animateScale(btn, 1.0, 210));
    }

    public static void installSubtleCardHover(Node card) {
        // Swiss Minimalism: zero hover lift/scale; warm spotlight + border tint handle affordance.
        if (card == null || Boolean.TRUE.equals(card.getProperties().get(CARD_HOVER_INSTALLED_KEY))) {
            return;
        }
        card.getProperties().put(CARD_HOVER_INSTALLED_KEY, Boolean.TRUE);
    }

    private static void animateScale(Node node, double target, double millis) {
        ScaleTransition st = new ScaleTransition(Duration.millis(millis), node);
        st.setToX(target);
        st.setToY(target);
        st.setInterpolator(EASE_CINEMA);
        st.play();
    }

    public static void playPageEntrance(Node node) {
        if (node == null) {
            return;
        }
        node.setOpacity(0.92);
        node.setTranslateY(6.0);

        Timeline tl = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(node.opacityProperty(), 0.92),
                        new KeyValue(node.translateYProperty(), 6.0)),
                new KeyFrame(Duration.millis(240),
                        new KeyValue(node.opacityProperty(), 1.0, EASE_SWISS),
                        new KeyValue(node.translateYProperty(), 0.0, EASE_SWISS))
        );
        tl.play();
    }

    public static Timeline installPulse(Node dotNode) {
        if (dotNode == null) {
            return null;
        }
        Timeline pulse = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(dotNode.opacityProperty(), 1.0)),
                new KeyFrame(Duration.millis(1200), new KeyValue(dotNode.opacityProperty(), 0.38, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.millis(2400), new KeyValue(dotNode.opacityProperty(), 1.0, Interpolator.EASE_BOTH))
        );
        pulse.setCycleCount(Animation.INDEFINITE);
        pulse.play();
        return pulse;
    }

    public static Set<String> getTactileClassNames() {
        return Set.of(TACTILE_BUTTON_CLASSES.split(" "));
    }
}
