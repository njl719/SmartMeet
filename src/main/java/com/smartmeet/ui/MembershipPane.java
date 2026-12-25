package com.smartmeet.ui;

import com.smartmeet.config.AppConfig;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MembershipOrder;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.service.AuthService;
import com.smartmeet.service.MembershipService;
import com.smartmeet.service.SessionContext;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Membership status, polymorphic benefit comparison, interactive renewal extension timeline simulator,
 * simulated recharge (30/90/120 or 365 days), and transaction history view.
 */
public class MembershipPane extends BorderPane {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MM-dd");

    private final AuthService authService;
    private final MembershipService membershipService;
    private final Runnable onMembershipUpdated;

    private final Label statusSummaryLabel = new Label();
    private final Label periodLabel = new Label();
    private final Label privilegeChipClass = new Label();
    private final Label privilegeChipLimit = new Label();
    private final Label privilegeChipHd = new Label();
    private final Label yearlyDaysTitleLabel = new Label();
    private final RadioButton days120Radio = new RadioButton("课件口径 · 120 天");
    private final RadioButton days365Radio = new RadioButton("自然年 · 365 天");
    private final TableView<MembershipOrder> orderTable = new TableView<>();

    // Interactive Renewal Timeline Simulator state
    private final StudioCharts.RenewalTimelineCanvas timelineCanvas = new StudioCharts.RenewalTimelineCanvas();
    private final Label simRuleBadge = new Label("未过期自动顺延");
    private final Map<MembershipTier, Button> simTabButtons = new EnumMap<>(MembershipTier.class);
    private final Map<MembershipTier, VBox> planCards = new EnumMap<>(MembershipTier.class);
    private MembershipTier previewTier = MembershipTier.YEARLY;

    public MembershipPane(AuthService authService, MembershipService membershipService, Runnable onMembershipUpdated) {
        this.authService = authService;
        this.membershipService = membershipService;
        this.onMembershipUpdated = onMembershipUpdated;
        buildUi();
    }

    private void buildUi() {
        setPadding(new Insets(10, 20, 12, 20));

        VBox content = new VBox(8);

        // Hero Status Card + Embedded Interactive Renewal Timeline Preview Strip
        VBox heroCard = new VBox(7);
        heroCard.getStyleClass().add("hero-status-card");
        heroCard.setPadding(new Insets(9, 15, 9, 15));

        HBox statusTopRow = new HBox(16);
        statusTopRow.setAlignment(Pos.CENTER_LEFT);

        statusSummaryLabel.getStyleClass().add("status-summary");
        periodLabel.getStyleClass().add("muted-text");

        privilegeChipClass.getStyleClass().add("chip-indigo");
        privilegeChipLimit.getStyleClass().add("chip-emerald");
        privilegeChipHd.getStyleClass().add("chip-amber");
        HBox privChips = new HBox(7, privilegeChipClass, privilegeChipLimit, privilegeChipHd);
        privChips.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(privChips, new Insets(1, 0, 0, 0));

        VBox statusLeft = new VBox(3, statusSummaryLabel, periodLabel, privChips);
        HBox.setHgrow(statusLeft, Priority.ALWAYS);

        // Segmented 120 / 365 days selector on right
        ToggleGroup yearlyGroup = new ToggleGroup();
        days120Radio.setToggleGroup(yearlyGroup);
        days365Radio.setToggleGroup(yearlyGroup);
        days120Radio.getStyleClass().add("segment-radio");
        days365Radio.getStyleClass().add("segment-radio");

        boolean is365 = AppConfig.getInstance().getYearlyDays() == 365;
        days365Radio.setSelected(is365);
        days120Radio.setSelected(!is365);

        days120Radio.setOnAction(e -> {
            AppConfig.getInstance().setYearlyDays(120);
            updateYearlyCardText();
            selectPreviewTier(MembershipTier.YEARLY);
        });
        days365Radio.setOnAction(e -> {
            AppConfig.getInstance().setYearlyDays(365);
            updateYearlyCardText();
            selectPreviewTier(MembershipTier.YEARLY);
        });

        javafx.scene.layout.StackPane segmentPill = StudioMotion.createSlidingSegmentBar(
                yearlyGroup, List.of(days120Radio, days365Radio), 4);

        Label segTitle = new Label("年会员天数口径切换（实时联动下方时间轴）");
        segTitle.getStyleClass().add("dim-text");
        VBox statusRight = new VBox(5, segTitle, segmentPill);
        statusRight.setAlignment(Pos.CENTER_RIGHT);

        statusTopRow.getChildren().addAll(statusLeft, statusRight);

        // Embedded Interactive Renewal Timeline Simulator
        VBox timelineStrip = buildTimelineSimulatorStrip();
        heroCard.getChildren().addAll(statusTopRow, timelineStrip);

        // 3 SaaS Plan Cards
        HBox planRow = new HBox(12);
        VBox monthlyCard = buildPlanCard(MembershipTier.MONTHLY, "月会员 · 30 天", "适合短期团队会议与项目冲刺", false, null);
        VBox quarterlyCard = buildPlanCard(MembershipTier.QUARTERLY, "季度会员 · 90 天", "整学期高频会议高清录屏推荐", false, null);
        VBox yearlyCard = buildPlanCard(MembershipTier.YEARLY, "", "支持 120 / 365 天口径实时切换", true, yearlyDaysTitleLabel);

        planCards.put(MembershipTier.MONTHLY, monthlyCard);
        planCards.put(MembershipTier.QUARTERLY, quarterlyCard);
        planCards.put(MembershipTier.YEARLY, yearlyCard);
        updateYearlyCardText();

        HBox.setHgrow(monthlyCard, Priority.ALWAYS);
        HBox.setHgrow(quarterlyCard, Priority.ALWAYS);
        HBox.setHgrow(yearlyCard, Priority.ALWAYS);
        planRow.getChildren().addAll(monthlyCard, quarterlyCard, yearlyCard);

        // Orders Table Card
        VBox orderCard = new VBox(6);
        orderCard.getStyleClass().add("card");
        orderCard.setPadding(new Insets(9, 14, 10, 14));

        Label orderTitle = new Label("模拟充值流水记录");
        orderTitle.getStyleClass().add("section-title");
        Label tableBadge = new Label("membership_orders");
        tableBadge.getStyleClass().addAll("chip-slate", "mono-text");
        HBox orderHead = new HBox(10, orderTitle, tableBadge);
        orderHead.setAlignment(Pos.CENTER_LEFT);

        buildOrderTable();
        orderTable.getStyleClass().add("compact-orders-table");
        orderTable.setMinHeight(120);
        orderTable.setPrefHeight(150);
        VBox.setVgrow(orderTable, Priority.ALWAYS);

        orderCard.getChildren().addAll(orderHead, orderTable);
        VBox.setVgrow(orderCard, Priority.ALWAYS);

        content.getChildren().addAll(heroCard, planRow, orderCard);
        setCenter(content);

        selectPreviewTier(MembershipTier.YEARLY);
    }

    private VBox buildTimelineSimulatorStrip() {
        VBox box = new VBox(5);
        box.getStyleClass().add("timeline-sim-card");

        Label simTitle = new Label("续费顺延时间轴预览");
        simTitle.getStyleClass().add("timeline-sim-title");
        simTitle.setMinWidth(Region.USE_PREF_SIZE);

        Button mBtn = createSimTabButton(MembershipTier.MONTHLY, "月 +30天");
        Button qBtn = createSimTabButton(MembershipTier.QUARTERLY, "季 +90天");
        Button yBtn = createSimTabButton(MembershipTier.YEARLY, "年 +" + AppConfig.getInstance().getYearlyDays() + "天");
        simTabButtons.put(MembershipTier.MONTHLY, mBtn);
        simTabButtons.put(MembershipTier.QUARTERLY, qBtn);
        simTabButtons.put(MembershipTier.YEARLY, yBtn);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        simRuleBadge.getStyleClass().add("chip-emerald");
        simRuleBadge.setMinWidth(Region.USE_PREF_SIZE);

        HBox header = new HBox(8,
                UiIcons.stroke(UiIcons.CALENDAR, 13, "#C96442"),
                simTitle,
                mBtn, qBtn, yBtn,
                spacer,
                simRuleBadge
        );
        header.setAlignment(Pos.CENTER_LEFT);

        box.getChildren().addAll(header, timelineCanvas);
        return box;
    }

    private Button createSimTabButton(MembershipTier tier, String label) {
        Button btn = new Button(label);
        btn.getStyleClass().add("sim-plan-tab");
        btn.setFocusTraversable(false);
        btn.setMinWidth(Region.USE_PREF_SIZE);
        btn.setOnAction(e -> selectPreviewTier(tier));
        return btn;
    }

    private void buildOrderTable() {
        TableColumn<MembershipOrder, String> noCol = new TableColumn<>("流水号");
        noCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getOrderNo()));
        noCol.setMinWidth(185);
        noCol.setPrefWidth(210);
        noCol.setCellFactory(col -> new TableCell<MembershipOrder, String>() {
            {
                getStyleClass().add("mono-cell");
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
            }
        });

        TableColumn<MembershipOrder, String> planCol = new TableColumn<>("套餐类型");
        planCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPlanCode().getDisplayName()));
        planCol.setMinWidth(88);
        planCol.setPrefWidth(100);

        TableColumn<MembershipOrder, String> daysCol = new TableColumn<>("增加天数");
        daysCol.setCellValueFactory(c -> new SimpleStringProperty("+" + c.getValue().getDaysAdded() + " 天"));
        daysCol.setMinWidth(88);
        daysCol.setPrefWidth(96);
        daysCol.setCellFactory(col -> new TableCell<MembershipOrder, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label pill = new Label(item);
                    pill.getStyleClass().add("chip-emerald");
                    setGraphic(pill);
                    setText(null);
                }
            }
        });

        TableColumn<MembershipOrder, String> amtCol = new TableColumn<>("金额（模拟）");
        amtCol.setCellValueFactory(c -> new SimpleStringProperty("¥ " + c.getValue().getAmount()));
        amtCol.setMinWidth(98);
        amtCol.setPrefWidth(110);

        TableColumn<MembershipOrder, String> chCol = new TableColumn<>("支付渠道");
        chCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPayChannel()));
        chCol.setMinWidth(102);
        chCol.setPrefWidth(115);

        TableColumn<MembershipOrder, String> tsCol = new TableColumn<>("充值时间");
        tsCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getCreatedAt() != null ? c.getValue().getCreatedAt().format(TS_FMT) : "-"));
        tsCol.setMinWidth(160);
        tsCol.setPrefWidth(176);

        orderTable.getColumns().addAll(List.of(noCol, planCol, daysCol, amtCol, chCol, tsCol));
        orderTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        orderTable.setPlaceholder(new Label("暂无充值记录"));
    }

    private VBox buildPlanCard(MembershipTier tier, String staticTitle, String subtitle,
                               boolean highlight, Label dynamicTitleRef) {
        VBox card = new VBox(4);
        card.getStyleClass().add(highlight ? "plan-card-highlight" : "plan-card");
        card.setPadding(new Insets(9, 14, 10, 14));

        Label titleLbl = dynamicTitleRef != null ? dynamicTitleRef : new Label(staticTitle);
        titleLbl.getStyleClass().add("plan-title");

        HBox headerRow = new HBox(8, titleLbl);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        if (highlight) {
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            Label recTag = new Label("推荐方案");
            recTag.getStyleClass().add("chip-indigo");
            recTag.setMinWidth(Region.USE_PREF_SIZE);
            headerRow.getChildren().addAll(sp, recTag);
        }

        Label curr = new Label("¥");
        curr.getStyleClass().add("price-currency");
        Label priceLbl = new Label(tier.getPrice().toPlainString());
        priceLbl.getStyleClass().add("price-text-compact");
        HBox priceRow = new HBox(4, curr, priceLbl);
        priceRow.setAlignment(Pos.BASELINE_LEFT);

        Label subLbl = new Label(subtitle);
        subLbl.getStyleClass().add("muted-text");

        VBox perks = new VBox(3,
                perkRow("单次会议上限提升至 " + AppConfig.getInstance().getVipMeetingLimitMinutes() + " 分钟"),
                perkRow("解锁高清屏幕共享与人像画中画")
        );

        Region pushDown = new Region();
        VBox.setVgrow(pushDown, Priority.ALWAYS);

        Button buyBtn = new Button("立即模拟充值");
        buyBtn.getStyleClass().addAll(highlight ? "btn-primary" : "btn-secondary", "btn-compact");
        buyBtn.setMaxWidth(Double.MAX_VALUE);
        if (highlight) {
            StudioMotion.installMagneticButton(buyBtn, 3.8);
        }
        buyBtn.setOnAction(e -> {
            selectPreviewTier(tier);
            handleRecharge(tier);
        });

        card.setOnMouseEntered(e -> selectPreviewTier(tier));
        card.setOnMouseClicked(e -> selectPreviewTier(tier));

        card.getChildren().addAll(headerRow, priceRow, subLbl, perks, pushDown, buyBtn);
        StudioMotion.installSpotlightSurface(card, 14);
        return card;
    }

    private static HBox perkRow(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("plan-perk-text");
        l.setWrapText(true);
        HBox row = new HBox(7, UiIcons.stroke(UiIcons.CHECK, 13, "#2F6F56"), l);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void updateYearlyCardText() {
        int days = AppConfig.getInstance().getYearlyDays();
        yearlyDaysTitleLabel.setText("年会员 · " + days + " 天");
        Button yTab = simTabButtons.get(MembershipTier.YEARLY);
        if (yTab != null) {
            yTab.setText("年 +" + days + "天");
        }
    }

    private void selectPreviewTier(MembershipTier tier) {
        if (tier == null || tier == MembershipTier.NONE) {
            return;
        }
        this.previewTier = tier;
        for (Map.Entry<MembershipTier, Button> entry : simTabButtons.entrySet()) {
            Button btn = entry.getValue();
            if (entry.getKey() == tier) {
                if (!btn.getStyleClass().contains("sim-plan-tab-active")) {
                    btn.getStyleClass().add("sim-plan-tab-active");
                }
            } else {
                btn.getStyleClass().remove("sim-plan-tab-active");
            }
        }
        for (Map.Entry<MembershipTier, VBox> entry : planCards.entrySet()) {
            VBox card = entry.getValue();
            if (entry.getKey() == tier && tier != MembershipTier.YEARLY) {
                if (!card.getStyleClass().contains("plan-card-previewing")) {
                    card.getStyleClass().add("plan-card-previewing");
                }
            } else {
                card.getStyleClass().remove("plan-card-previewing");
            }
        }
        updateTimelineSimulation();
    }

    private void updateTimelineSimulation() {
        AbstractUser user = SessionContext.getInstance().getCurrentUser();
        LocalDateTime now = LocalDateTime.now();
        int yearlyDays = AppConfig.getInstance().getYearlyDays();
        int daysToAdd = previewTier.resolveDays(yearlyDays);

        LocalDateTime currentEnd = user != null ? user.getMemberEndTime() : null;
        boolean active = user != null && user.isMembershipActive(now);
        long remSeconds = user != null ? user.getRemainingMembershipSeconds(now) : 0L;
        long remDays = active ? Math.max(1L, (remSeconds + 86399L) / 86400L) : 0L;

        LocalDateTime projectedEnd = membershipService.calculateNewEndTime(currentEnd, daysToAdd, now);

        simRuleBadge.getStyleClass().removeAll("chip-emerald", "chip-indigo");
        if (active) {
            simRuleBadge.setText("未过期自动顺延 · 不覆盖剩余 " + remDays + " 天");
            simRuleBadge.getStyleClass().add("chip-emerald");
        } else {
            simRuleBadge.setText("已过期 / 未开通 · 从今日起算 +" + daysToAdd + " 天");
            simRuleBadge.getStyleClass().add("chip-indigo");
        }

        timelineCanvas.updateSimulation(
                active,
                remDays,
                daysToAdd,
                previewTier.getDisplayName(),
                now.format(SHORT_DATE_FMT),
                currentEnd != null ? currentEnd.format(DATE_FMT) : now.format(DATE_FMT),
                projectedEnd.format(DATE_FMT)
        );
    }

    private void handleRecharge(MembershipTier plan) {
        AbstractUser user = SessionContext.getInstance().getCurrentUser();
        if (user == null) {
            return;
        }
        int yearlyDays = AppConfig.getInstance().getYearlyDays();
        int days = plan.resolveDays(yearlyDays);
        boolean ok = UiDialogs.confirm("模拟会员充值确认",
                "确认以【模拟支付】方式开通：" + plan.getDisplayName() + "（+" + days + " 天）？\n"
                        + "模拟金额：¥ " + plan.getPrice().toPlainString() + "\n"
                        + "规则：若当前会员未过期将自动顺延到期时间，无需接入第三方支付 API。");
        if (!ok) {
            return;
        }
        try {
            MembershipService.RechargeResult res = membershipService.recharge(user.getId(), plan, yearlyDays);
            authService.refreshCurrentUser();
            refreshData();
            if (onMembershipUpdated != null) {
                onMembershipUpdated.run();
            }
            UiDialogs.showInfo("充值成功",
                    "模拟支付成功！流水号：" + res.getOrder().getOrderNo() + "\n"
                            + "新增天数：+" + res.getOrder().getDaysAdded() + " 天\n"
                            + "新到期时间：" + res.getUpdatedUser().getMemberEndTime().format(TS_FMT));
        } catch (Exception ex) {
            UiDialogs.showError("充值失败", ex.getMessage());
        }
    }

    public void updateLiveCountdown() {
        AbstractUser user = SessionContext.getInstance().getCurrentUser();
        if (user == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        long remSec = user.getRemainingMembershipSeconds(now);
        boolean active = remSec > 0;
        statusSummaryLabel.setText(user.getDisplayBadge() + "  ·  剩余有效期 "
                + MembershipService.formatMembershipCountdown(remSec));
        statusSummaryLabel.getStyleClass().removeAll("status-summary", "status-summary-muted");
        statusSummaryLabel.getStyleClass().add(active ? "status-summary" : "status-summary-muted");
    }

    public void refreshData() {
        AbstractUser user = authService.refreshCurrentUser();
        if (user == null) {
            return;
        }
        updateLiveCountdown();

        String startStr = user.getMemberStartTime() != null ? user.getMemberStartTime().format(TS_FMT) : "-";
        String endStr = user.getMemberEndTime() != null ? user.getMemberEndTime().format(TS_FMT) : "-";
        periodLabel.setText("有效期区间：" + startStr + "  至  " + endStr);

        boolean hd = user.canUseHighDefinitionCapture();
        privilegeChipClass.setText("多态实例 · " + user.getClass().getSimpleName());
        privilegeChipLimit.setText("单次上限 " + user.getMaxMeetingMinutes(AppConfig.getInstance()) + " 分钟");
        privilegeChipLimit.getStyleClass().removeAll("chip-emerald", "chip-slate");
        privilegeChipLimit.getStyleClass().add(hd ? "chip-emerald" : "chip-slate");

        privilegeChipHd.setText(hd ? "高清采集 HD 已解锁" : "标清采集 SD 720p");
        privilegeChipHd.getStyleClass().removeAll("chip-amber", "chip-slate");
        privilegeChipHd.getStyleClass().add(hd ? "chip-amber" : "chip-slate");

        updateYearlyCardText();
        updateTimelineSimulation();

        List<MembershipOrder> orders = membershipService.getUserOrders(user.getId());
        orderTable.setItems(FXCollections.observableArrayList(orders));
    }
}
