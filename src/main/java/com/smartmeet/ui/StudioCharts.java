package com.smartmeet.ui;

import com.smartmeet.model.MembershipOrder;
import com.smartmeet.model.MembershipTier;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.math.BigDecimal;
import java.util.List;

/**
 * Custom high-DPI JavaFX Canvas charts crafted for the SmartMeet Warm Editorial theme.
 * All chart nodes repaint synchronously inside layoutChildren() so both interactive
 * resizing and single-frame offscreen captures render crisply without blank frames.
 */
public final class StudioCharts {

    private static final String FONT_SANS = "Microsoft YaHei UI";
    private static final String FONT_MONO = "Cascadia Mono";

    private StudioCharts() {
    }

    /**
     * Warm-editorial segmented donut chart visualizing Normal / VIP / Admin user distribution
     * with centered KPI total and right-aligned metric breakdown bars.
     */
    public static final class MembershipDonutChart extends Pane {
        private final Canvas canvas = new Canvas();
        private int vipCount;
        private int adminCount;
        private int normalCount;

        public MembershipDonutChart() {
            getChildren().add(canvas);
            setMinSize(220, 108);
            setPrefSize(360, 118);
        }

        public void setData(int vipCount, int adminCount, int normalCount) {
            this.vipCount = Math.max(0, vipCount);
            this.adminCount = Math.max(0, adminCount);
            this.normalCount = Math.max(0, normalCount);
            redraw();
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
            }
            redraw();
        }

        private void redraw() {
            double w = canvas.getWidth();
            double h = canvas.getHeight();
            if (w < 40 || h < 40) {
                return;
            }
            GraphicsContext g = canvas.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);

            int total = vipCount + adminCount + normalCount;
            double donutDia = Math.max(82, Math.min(h - 6, w * 0.37));
            double strokeW = Math.max(9.0, donutDia * 0.175);
            double ringDia = donutDia - strokeW;
            double cx = 12 + donutDia / 2.0;
            double cy = h / 2.0;
            double arcX = cx - ringDia / 2.0;
            double arcY = cy - ringDia / 2.0;

            // Subtle ambient backdrop ring
            g.setFill(Color.rgb(201, 100, 66, 0.04));
            g.fillOval(cx - donutDia / 2.0 - 3, cy - donutDia / 2.0 - 3, donutDia + 6, donutDia + 6);

            // Base track ring
            g.setStroke(Color.web("#E5E2D8"));
            g.setLineWidth(strokeW);
            g.setLineCap(StrokeLineCap.BUTT);
            g.strokeOval(arcX, arcY, ringDia, ringDia);

            int[] counts = {vipCount, adminCount, normalCount};
            Color[] colors = {
                    Color.web("#C96442"), // VIP Terracotta
                    Color.web("#2A2926"), // Admin Charcoal
                    Color.web("#B8B4A7")  // Normal Warm Sand
            };
            String[] labels = {"有效 VIP 会员", "系统管理员", "普通 / 未开通"};

            int nonZero = 0;
            for (int c : counts) {
                if (c > 0) {
                    nonZero++;
                }
            }

            if (total > 0) {
                double gapDeg = nonZero > 1 ? 4.5 : 0.0;
                double usableDeg = 360.0 - gapDeg * nonZero;
                double cursorAngle = 90.0;
                for (int i = 0; i < counts.length; i++) {
                    if (counts[i] <= 0) {
                        continue;
                    }
                    double sweep = usableDeg * (counts[i] / (double) total);
                    g.setStroke(colors[i]);
                    g.setLineWidth(strokeW);
                    g.setLineCap(StrokeLineCap.BUTT);
                    // Clockwise sweep uses negative extent in JavaFX GraphicsContext.strokeArc
                    g.strokeArc(arcX, arcY, ringDia, ringDia, cursorAngle, -sweep, ArcType.OPEN);
                    cursorAngle -= (sweep + gapDeg);
                }
            }

            // Inner circle crisp cutout outline
            double innerHoleR = (ringDia - strokeW) / 2.0 - 1.5;
            if (innerHoleR > 8) {
                g.setStroke(Color.web("#E5E2D8"));
                g.setLineWidth(1.0);
                g.strokeOval(cx - innerHoleR, cy - innerHoleR, innerHoleR * 2, innerHoleR * 2);
            }

            // Center KPI text
            g.setTextAlign(TextAlignment.CENTER);
            g.setTextBaseline(VPos.CENTER);
            g.setFill(Color.web("#141413"));
            g.setFont(Font.font(FONT_SANS, FontWeight.BOLD, Math.min(19.5, donutDia * 0.20)));
            g.fillText(String.valueOf(total), cx, cy - 6);

            g.setFill(Color.web("#6E6C64"));
            g.setFont(Font.font(FONT_SANS, FontWeight.NORMAL, 9.5));
            g.fillText("用户总数", cx, cy + 11);

            // Right-hand structured legend with mini proportion bars
            double legendX = cx + donutDia / 2.0 + 22;
            double legendRight = w - 6;
            double legendW = legendRight - legendX;
            if (legendW < 85) {
                return;
            }

            double rowH = 30.0;
            double blockH = rowH * 3;
            double startY = Math.max(8, (h - blockH) / 2.0);

            for (int i = 0; i < 3; i++) {
                double y = startY + i * rowH;
                double pct = total > 0 ? (counts[i] * 100.0 / total) : 0.0;

                // Color dot
                g.setFill(colors[i]);
                g.fillOval(legendX, y + 4, 8, 8);

                // Label
                g.setTextAlign(TextAlignment.LEFT);
                g.setTextBaseline(VPos.TOP);
                g.setFill(Color.web("#4F4E4A"));
                g.setFont(Font.font(FONT_SANS, FontWeight.NORMAL, 11.5));
                g.fillText(labels[i], legendX + 14, y + 1);

                // Count + percentage right-aligned
                g.setTextAlign(TextAlignment.RIGHT);
                g.setFill(counts[i] > 0 ? Color.web("#141413") : Color.web("#8A887E"));
                g.setFont(Font.font(FONT_MONO, FontWeight.BOLD, 11.0));
                g.fillText(String.format("%d人 · %.0f%%", counts[i], pct), legendRight, y + 2);

                // Crisp mini proportion track
                double barX = legendX + 14;
                double barW = Math.max(20, legendRight - barX);
                double barY = y + 20;
                g.setFill(Color.web("#E7E4DA"));
                g.fillRoundRect(barX, barY, barW, 4, 4, 4);
                if (pct > 0) {
                    double fillW = Math.max(6, barW * (pct / 100.0));
                    g.setFill(colors[i]);
                    g.fillRoundRect(barX, barY, fillW, 4, 4, 4);
                }
            }
        }
    }

    /**
     * Dual-zone executive health chart showing Meeting -> Minutes conversion rate,
     * VIP penetration ratio, and simulated revenue breakdown across membership tiers.
     */
    public static final class ConversionRevenueChart extends Pane {
        private final Canvas canvas = new Canvas();

        private long totalMeetings;
        private long totalMinutes;
        private long totalUsers;
        private long activeVipUsers;

        private BigDecimal yearlyRev = BigDecimal.ZERO;
        private BigDecimal quarterlyRev = BigDecimal.ZERO;
        private BigDecimal monthlyRev = BigDecimal.ZERO;
        private int yearlyOrders;
        private int quarterlyOrders;
        private int monthlyOrders;

        public ConversionRevenueChart() {
            getChildren().add(canvas);
            setMinSize(260, 108);
            setPrefSize(420, 118);
        }

        public void setData(long totalMeetings, long totalMinutes, long totalUsers,
                            long activeVipUsers, List<MembershipOrder> orders) {
            this.totalMeetings = Math.max(0, totalMeetings);
            this.totalMinutes = Math.max(0, totalMinutes);
            this.totalUsers = Math.max(0, totalUsers);
            this.activeVipUsers = Math.max(0, activeVipUsers);

            this.yearlyRev = BigDecimal.ZERO;
            this.quarterlyRev = BigDecimal.ZERO;
            this.monthlyRev = BigDecimal.ZERO;
            this.yearlyOrders = 0;
            this.quarterlyOrders = 0;
            this.monthlyOrders = 0;

            if (orders != null) {
                for (MembershipOrder order : orders) {
                    if (order == null || order.getPlanCode() == null) {
                        continue;
                    }
                    BigDecimal amt = order.getAmount() != null ? order.getAmount() : BigDecimal.ZERO;
                    if (order.getPlanCode() == MembershipTier.YEARLY) {
                        yearlyRev = yearlyRev.add(amt);
                        yearlyOrders++;
                    } else if (order.getPlanCode() == MembershipTier.QUARTERLY) {
                        quarterlyRev = quarterlyRev.add(amt);
                        quarterlyOrders++;
                    } else if (order.getPlanCode() == MembershipTier.MONTHLY) {
                        monthlyRev = monthlyRev.add(amt);
                        monthlyOrders++;
                    }
                }
            }
            redraw();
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
            }
            redraw();
        }

        private void redraw() {
            double w = canvas.getWidth();
            double h = canvas.getHeight();
            if (w < 60 || h < 60) {
                return;
            }
            GraphicsContext g = canvas.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);

            double padX = 4;
            double innerW = w - padX * 2;
            double gap = 16;
            double gaugeW = (innerW - gap) / 2.0;

            // Top Zone: Two horizontal health capsule gauges
            double convRatio = totalMeetings > 0 ? Math.min(1.0, totalMinutes / (double) totalMeetings) : 0.0;
            double vipRatio = totalUsers > 0 ? Math.min(1.0, activeVipUsers / (double) totalUsers) : 0.0;

            drawGauge(g, padX, 4, gaugeW,
                    "纪要转化率",
                    String.format("%.0f%% (%d/%d)", convRatio * 100.0, totalMinutes, totalMeetings),
                    convRatio,
                    Color.web("#2F6F56"), Color.web("#418B6E"), Color.web("#245B46"));

            drawGauge(g, padX + gaugeW + gap, 4, gaugeW,
                    "VIP 渗透率",
                    String.format("%.0f%% (%d/%d)", vipRatio * 100.0, activeVipUsers, totalUsers),
                    vipRatio,
                    Color.web("#4D7380"), Color.web("#668D9B"), Color.web("#3B5C68"));

            // Hairline divider
            double divY = 39;
            g.setStroke(Color.web("#E5E2D8"));
            g.setLineWidth(1.0);
            g.strokeLine(padX, divY, w - padX, divY);

            // Bottom Zone: Revenue breakdown by tier
            double maxRev = Math.max(
                    Math.max(yearlyRev.doubleValue(), quarterlyRev.doubleValue()),
                    Math.max(monthlyRev.doubleValue(), 1.0)
            );
            String[] names = {"年会员", "季会员", "月会员"};
            double[] revs = {yearlyRev.doubleValue(), quarterlyRev.doubleValue(), monthlyRev.doubleValue()};
            int[] cnts = {yearlyOrders, quarterlyOrders, monthlyOrders};
            Color[] startCols = {Color.web("#C96442"), Color.web("#5E5D59"), Color.web("#B87F24")};
            Color[] endCols = {Color.web("#DF8363"), Color.web("#8A887E"), Color.web("#CFA048")};

            double listTop = divY + 4;
            double rowSpan = Math.max(18.0, (h - listTop - 2) / 3.0);
            double labelW = 48;
            double valW = 102;
            double barX = padX + labelW + 6;
            double barW = Math.max(40, w - padX - valW - barX - 8);

            for (int i = 0; i < 3; i++) {
                double cy = listTop + i * rowSpan + rowSpan * 0.48;

                // Plan name
                g.setTextAlign(TextAlignment.LEFT);
                g.setTextBaseline(VPos.CENTER);
                g.setFill(Color.web("#4F4E4A"));
                g.setFont(Font.font(FONT_SANS, FontWeight.NORMAL, 11.5));
                g.fillText(names[i], padX, cy);

                // Bar track
                double barH = 8.0;
                double barY = cy - barH / 2.0;
                g.setFill(Color.web("#E7E4DA"));
                g.fillRoundRect(barX, barY, barW, barH, barH, barH);

                if (revs[i] > 0) {
                    double fillW = Math.max(8.0, barW * (revs[i] / maxRev));
                    LinearGradient grad = new LinearGradient(barX, barY, barX + fillW, barY, false, CycleMethod.NO_CYCLE,
                            new Stop(0.0, startCols[i]), new Stop(1.0, endCols[i]));
                    g.setFill(grad);
                    g.fillRoundRect(barX, barY, fillW, barH, barH, barH);
                }

                // Right-aligned amount + order count
                g.setTextAlign(TextAlignment.RIGHT);
                g.setFill(revs[i] > 0 ? Color.web("#141413") : Color.web("#8A887E"));
                g.setFont(Font.font(FONT_MONO, FontWeight.BOLD, 11.0));
                g.fillText(String.format("¥%.0f (%d笔)", revs[i], cnts[i]), w - padX, cy);
            }
        }

        private void drawGauge(GraphicsContext g, double x, double y, double width,
                               String label, String metric, double ratio,
                               Color cStart, Color cEnd, Color textCol) {
            g.setTextAlign(TextAlignment.LEFT);
            g.setTextBaseline(VPos.TOP);
            g.setFill(Color.web("#6E6C64"));
            g.setFont(Font.font(FONT_SANS, FontWeight.BOLD, 11.5));
            g.fillText(label, x, y);

            g.setTextAlign(TextAlignment.RIGHT);
            g.setFill(textCol);
            g.setFont(Font.font(FONT_MONO, FontWeight.BOLD, 11.0));
            g.fillText(metric, x + width, y + 1);

            double trackY = y + 21;
            double trackH = 8;
            g.setFill(Color.web("#E7E4DA"));
            g.fillRoundRect(x, trackY, width, trackH, trackH, trackH);

            double clamped = Math.max(0.0, Math.min(1.0, ratio));
            if (clamped > 0.001) {
                double fillW = Math.max(trackH, width * clamped);
                LinearGradient grad = new LinearGradient(x, trackY, x + fillW, trackY, false, CycleMethod.NO_CYCLE,
                        new Stop(0.0, cStart), new Stop(1.0, cEnd));
                g.setFill(grad);
                g.fillRoundRect(x, trackY, fillW, trackH, trackH, trackH);
            }
        }
    }

    /**
     * Interactive membership expiration extension visualizer rendering current remaining
     * period + simulated added duration as a continuous non-overwriting timeline bar.
     */
    public static final class RenewalTimelineCanvas extends Pane {
        private final Canvas canvas = new Canvas();

        private boolean currentlyActive;
        private long currentRemainingDays;
        private int addedDays = 120;
        private String planLabel = "年会员";
        private String todayStr = "";
        private String currentEndStr = "";
        private String newEndStr = "";

        public RenewalTimelineCanvas() {
            getChildren().add(canvas);
            setMinHeight(52);
            setPrefHeight(54);
            setMaxHeight(58);
        }

        public void updateSimulation(boolean currentlyActive, long currentRemainingDays, int addedDays,
                                     String planLabel, String todayStr, String currentEndStr, String newEndStr) {
            this.currentlyActive = currentlyActive;
            this.currentRemainingDays = Math.max(0L, currentRemainingDays);
            this.addedDays = Math.max(1, addedDays);
            this.planLabel = planLabel != null ? planLabel : "";
            this.todayStr = todayStr != null ? todayStr : "";
            this.currentEndStr = currentEndStr != null ? currentEndStr : "";
            this.newEndStr = newEndStr != null ? newEndStr : "";
            redraw();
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
            }
            redraw();
        }

        private void redraw() {
            double w = canvas.getWidth();
            double h = canvas.getHeight();
            if (w < 80 || h < 30) {
                return;
            }
            GraphicsContext g = canvas.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);

            double padX = 4;
            double trackW = w - padX * 2;
            double trackY = 4;
            double trackH = 26;

            // Background warm stone pill track
            g.setFill(Color.web("#EAE8DF"));
            g.fillRoundRect(padX, trackY, trackW, trackH, trackH, trackH);
            g.setStroke(Color.web("#DCD9CE"));
            g.setLineWidth(1.0);
            g.strokeRoundRect(padX + 0.5, trackY + 0.5, trackW - 1, trackH - 1, trackH, trackH);

            double labelY = trackY + trackH + 14;

            if (currentlyActive && currentRemainingDays > 0) {
                double rawRatio = currentRemainingDays / (double) (currentRemainingDays + addedDays);
                double curRatio = Math.max(0.20, Math.min(0.70, rawRatio));
                double gap = 3.0;
                double leftW = Math.max(60, trackW * curRatio - gap / 2.0);
                double rightX = padX + leftW + gap;
                double rightW = Math.max(60, padX + trackW - rightX);

                // Current remaining segment (Amber)
                LinearGradient amberGrad = new LinearGradient(padX, trackY, padX + leftW, trackY, false, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#C96442")), new Stop(1.0, Color.web("#DF8363")));
                g.setFill(amberGrad);
                g.fillRoundRect(padX, trackY, leftW, trackH, trackH, trackH);

                // Added extension segment (Indigo -> Emerald)
                LinearGradient extGrad = new LinearGradient(rightX, trackY, rightX + rightW, trackY, false, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#2F6F56")), new Stop(1.0, Color.web("#478F72")));
                g.setFill(extGrad);
                g.fillRoundRect(rightX, trackY, rightW, trackH, trackH, trackH);

                // In-bar concise labels
                g.setTextBaseline(VPos.CENTER);
                g.setTextAlign(TextAlignment.CENTER);
                g.setFont(Font.font(FONT_SANS, FontWeight.BOLD, 11.0));
                if (leftW >= 96) {
                    g.setFill(Color.web("#FAF9F5"));
                    g.fillText("当前剩余 " + currentRemainingDays + " 天", padX + leftW / 2.0, trackY + trackH / 2.0 + 0.5);
                }
                if (rightW >= 106) {
                    g.setFill(Color.WHITE);
                    g.fillText(planLabel + " +" + addedDays + " 天顺延", rightX + rightW / 2.0, trackY + trackH / 2.0 + 0.5);
                }

                // Vertical stitch tick at original expiration split
                double splitX = padX + leftW + gap / 2.0;
                g.setStroke(Color.web("#B35334"));
                g.setLineWidth(1.5);
                g.strokeLine(splitX, trackY - 2, splitX, trackY + trackH + 4);

                // Milestone captions underneath
                g.setTextBaseline(VPos.CENTER);
                g.setTextAlign(TextAlignment.LEFT);
                g.setFill(Color.web("#6E6C64"));
                g.setFont(Font.font(FONT_MONO, FontWeight.NORMAL, 10.5));
                g.fillText("今日 " + todayStr, padX, labelY);

                double midLabelX = Math.max(padX + 135, Math.min(w - padX - 165, splitX));
                g.setTextAlign(TextAlignment.CENTER);
                g.setFill(Color.web("#A24A2D"));
                g.setFont(Font.font(FONT_MONO, FontWeight.BOLD, 10.5));
                g.fillText("原到期 " + currentEndStr, midLabelX, labelY);

                g.setTextAlign(TextAlignment.RIGHT);
                g.setFill(Color.web("#2F6F56"));
                g.setFont(Font.font(FONT_MONO, FontWeight.BOLD, 11.0));
                g.fillText("顺延后 " + newEndStr, w - padX, labelY);
            } else {
                // Expired / non-VIP user: fresh start from today
                LinearGradient freshGrad = new LinearGradient(padX, trackY, padX + trackW, trackY, false, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#2F6F56")), new Stop(1.0, Color.web("#478F72")));
                g.setFill(freshGrad);
                g.fillRoundRect(padX, trackY, trackW, trackH, trackH, trackH);

                g.setTextBaseline(VPos.CENTER);
                g.setTextAlign(TextAlignment.CENTER);
                g.setFill(Color.WHITE);
                g.setFont(Font.font(FONT_SANS, FontWeight.BOLD, 11.0));
                g.fillText("立即开通 " + planLabel + " · 从今日起算 +" + addedDays + " 天 VIP 有效期",
                        padX + trackW / 2.0, trackY + trackH / 2.0 + 0.5);

                g.setTextAlign(TextAlignment.LEFT);
                g.setFill(Color.web("#6E6C64"));
                g.setFont(Font.font(FONT_MONO, FontWeight.NORMAL, 10.5));
                g.fillText("起算起点 · 今日 " + todayStr + "（当前未开通）", padX, labelY);

                g.setTextAlign(TextAlignment.RIGHT);
                g.setFill(Color.web("#2F6F56"));
                g.setFont(Font.font(FONT_MONO, FontWeight.BOLD, 11.0));
                g.fillText("预计到期 · " + newEndStr, w - padX, labelY);
            }
        }
    }
}
