package com.smartmeet.ui;

import com.smartmeet.config.AppConfig;
import com.smartmeet.config.DataSourceManager;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MembershipOrder;
import com.smartmeet.model.MembershipTier;
import com.smartmeet.model.SystemStats;
import com.smartmeet.model.UserType;
import com.smartmeet.service.MembershipService;
import com.smartmeet.service.SessionContext;
import com.smartmeet.service.transcription.TranscriptionFactory;
import com.smartmeet.service.transcription.TranscriptionStrategy;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Executive Studio Cockpit for administrators combining live KPI telemetry,
 * custom Canvas visual analytics, OOP runtime architecture inspection, and user controls.
 */
public class AdminPane extends BorderPane {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final MembershipService membershipService;
    private final Runnable onDataChanged;

    private final Label kpiUsers = new Label("0");
    private final Label kpiVip = new Label("0");
    private final Label kpiMeetings = new Label("0");
    private final Label kpiMinutes = new Label("0");
    private final Label kpiRevenue = new Label("¥0.00");

    private final StudioCharts.MembershipDonutChart donutChart = new StudioCharts.MembershipDonutChart();
    private final StudioCharts.ConversionRevenueChart conversionChart = new StudioCharts.ConversionRevenueChart();
    private final Label donutBadge = new Label("实时统计");
    private final Label revenueBadge = new Label("订单联动");

    private final Label oopSessionVal = new Label("-");
    private final Label oopPoolVal = new Label("-");
    private final Label oopStrategyVal = new Label("-");
    private final Label oopRuleVal = new Label("-");

    private final TableView<AbstractUser> userTable = new TableView<>();
    private final ComboBox<UserType> roleBox = new ComboBox<>();
    private final ComboBox<MembershipTier> tierBox = new ComboBox<>();
    private final Spinner<Integer> addDaysSpinner = new Spinner<>(0, 3650, 30, 30);

    public AdminPane(MembershipService membershipService, Runnable onDataChanged) {
        this.membershipService = membershipService;
        this.onDataChanged = onDataChanged;
        buildUi();
    }

    private void buildUi() {
        setPadding(new Insets(10, 20, 12, 20));

        VBox centerStack = new VBox(8);

        // 1. Compact Executive KPI Row
        HBox kpiRow = new HBox(10,
                buildKpiCard("注册用户", kpiUsers, UiIcons.USERS, "#C96442", "kpi-icon-indigo"),
                buildKpiCard("有效 VIP", kpiVip, UiIcons.CROWN, "#A6721F", "kpi-icon-amber"),
                buildKpiCard("累计会议", kpiMeetings, UiIcons.VIDEO, "#4D7380", "kpi-icon-sky"),
                buildKpiCard("已生成纪要", kpiMinutes, UiIcons.FILE_TEXT, "#2F6F56", "kpi-icon-emerald"),
                buildKpiCard("模拟营收", kpiRevenue, UiIcons.COIN, "#7A6855", "kpi-icon-violet")
        );

        // 2. Warm Editorial Visual Analytics Row (Custom High-DPI Canvas Charts)
        VBox donutCard = buildChartCard(
                UiIcons.PIE_CHART, "#A6721F",
                "会员等级分布环形图", "普通 / VIP / 管理员账户占比",
                donutBadge, "chip-amber",
                donutChart
        );
        donutCard.setPrefWidth(365);
        HBox.setHgrow(donutCard, Priority.ALWAYS);

        VBox convCard = buildChartCard(
                UiIcons.BAR_CHART, "#2F6F56",
                "会议纪要转化健康度 & 套餐营收构成", "转化率、VIP 渗透与各档位充值分布",
                revenueBadge, "chip-emerald",
                conversionChart
        );
        convCard.setPrefWidth(455);
        HBox.setHgrow(convCard, Priority.ALWAYS);

        HBox chartsRow = new HBox(12, donutCard, convCard);

        // 3. Live OOP Runtime Architecture Inspector Strip
        HBox oopStrip = buildOopInspectorStrip();

        // 4. User Governance Table
        buildUserTable();
        userTable.getStyleClass().add("admin-users-table");
        userTable.setMinHeight(190);
        VBox.setVgrow(userTable, Priority.ALWAYS);

        centerStack.getChildren().addAll(kpiRow, chartsRow, oopStrip, userTable);
        setCenter(centerStack);

        // 5. Bottom Control Bar
        HBox controlBar = buildControlBar();
        BorderPane.setMargin(controlBar, new Insets(8, 0, 0, 0));
        setBottom(controlBar);
    }

    private VBox buildChartCard(String iconPath, String iconColor, String title, String subtitle,
                                Label badge, String badgeClass, Region chartNode) {
        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("chart-title");
        Label subLbl = new Label(subtitle);
        subLbl.getStyleClass().add("chart-subtitle");
        VBox titleCol = new VBox(1, titleLbl, subLbl);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        badge.getStyleClass().add(badgeClass);
        badge.setMinWidth(Region.USE_PREF_SIZE);

        HBox header = new HBox(8, UiIcons.stroke(iconPath, 15, iconColor), titleCol, sp, badge);
        header.setAlignment(Pos.CENTER_LEFT);

        chartNode.setMinHeight(106);
        chartNode.setPrefHeight(108);
        chartNode.setMaxHeight(118);
        VBox.setVgrow(chartNode, Priority.ALWAYS);

        VBox card = new VBox(6, header, chartNode);
        card.getStyleClass().add("chart-card");
        StudioMotion.installSpotlightSurface(card, 14);
        return card;
    }

    private HBox buildOopInspectorStrip() {
        HBox bar = new HBox(10);
        bar.getStyleClass().add("oop-inspector-bar");
        bar.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label("OOP 运行时透视");
        title.getStyleClass().add("oop-inspector-title");
        title.setMinWidth(Region.USE_PREF_SIZE);

        HBox head = new HBox(6, UiIcons.dot(3.5, "#2F6F56"), UiIcons.stroke(UiIcons.LAYERS, 13, "#C96442"), title);
        head.setAlignment(Pos.CENTER_LEFT);
        head.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        bar.getChildren().addAll(
                head,
                buildOopChip("多态会话", oopSessionVal, "oop-chip-val-indigo"),
                buildOopChip("连接池", oopPoolVal, "oop-chip-val-emerald"),
                buildOopChip("转录策略", oopStrategyVal, "oop-chip-val-sky"),
                spacer,
                buildOopChip("年卡口径", oopRuleVal, "oop-chip-val-amber")
        );
        return bar;
    }

    private HBox buildOopChip(String key, Label valLabel, String valColorClass) {
        Label keyLbl = new Label(key);
        keyLbl.getStyleClass().add("oop-chip-key");
        keyLbl.setMinWidth(Region.USE_PREF_SIZE);

        valLabel.getStyleClass().addAll("oop-chip-val", valColorClass);
        valLabel.setMinWidth(Region.USE_PREF_SIZE);

        HBox chip = new HBox(6, keyLbl, valLabel);
        chip.getStyleClass().add("oop-chip");
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.setMinWidth(Region.USE_PREF_SIZE);
        return chip;
    }

    private void buildUserTable() {
        TableColumn<AbstractUser, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getId())));
        idCol.setMinWidth(38);
        idCol.setPrefWidth(42);
        idCol.setMaxWidth(48);

        TableColumn<AbstractUser, String> accCol = new TableColumn<>("账号");
        accCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getUsername()));
        accCol.setMinWidth(76);
        accCol.setPrefWidth(88);

        TableColumn<AbstractUser, String> nameCol = new TableColumn<>("会员名称");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getMemberName()));
        nameCol.setMinWidth(84);
        nameCol.setPrefWidth(98);

        TableColumn<AbstractUser, String> contactCol = new TableColumn<>("联系方式");
        contactCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getContact()));
        contactCol.setMinWidth(172);
        contactCol.setPrefWidth(186);

        TableColumn<AbstractUser, String> typeCol = new TableColumn<>("角色类型");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getUserType().getLabel()));
        typeCol.setMinWidth(76);
        typeCol.setPrefWidth(84);

        TableColumn<AbstractUser, AbstractUser> badgeCol = new TableColumn<>("多态状态");
        badgeCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        badgeCol.setMinWidth(82);
        badgeCol.setPrefWidth(88);
        badgeCol.setCellFactory(col -> new TableCell<AbstractUser, AbstractUser>() {
            @Override
            protected void updateItem(AbstractUser u, boolean empty) {
                super.updateItem(u, empty);
                if (empty || u == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label pill = new Label(u.getDisplayBadge());
                    pill.setMinWidth(Region.USE_PREF_SIZE);
                    if (u.getUserType() == UserType.ADMIN) {
                        pill.getStyleClass().add("badge-admin");
                    } else if (u.isMembershipActive(LocalDateTime.now())) {
                        pill.getStyleClass().add("badge-vip");
                    } else {
                        pill.getStyleClass().add("badge-normal");
                    }
                    setGraphic(pill);
                    setText(null);
                }
            }
        });

        TableColumn<AbstractUser, String> endCol = new TableColumn<>("会员到期日");
        endCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getMemberEndTime() != null ? c.getValue().getMemberEndTime().format(TS_FMT) : "-"));
        endCol.setMinWidth(94);
        endCol.setPrefWidth(104);
        endCol.setCellFactory(col -> new TableCell<AbstractUser, String>() {
            {
                getStyleClass().add("mono-cell");
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
            }
        });

        TableColumn<AbstractUser, String> createCol = new TableColumn<>("注册日期");
        createCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getCreatedAt() != null ? c.getValue().getCreatedAt().format(TS_FMT) : "-"));
        createCol.setMinWidth(94);
        createCol.setPrefWidth(104);
        createCol.setCellFactory(col -> new TableCell<AbstractUser, String>() {
            {
                getStyleClass().add("mono-cell");
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
            }
        });

        userTable.getColumns().addAll(List.of(idCol, accCol, nameCol, contactCol, typeCol, badgeCol, endCol, createCol));
        userTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        userTable.getSelectionModel().selectedItemProperty().addListener((obs, oldU, newU) -> {
            if (newU != null) {
                roleBox.setValue(newU.getUserType());
                tierBox.setValue(newU.getMembershipTier() != null ? newU.getMembershipTier() : MembershipTier.NONE);
            }
        });
    }

    private HBox buildControlBar() {
        HBox controlBar = new HBox(10);
        controlBar.getStyleClass().add("toolbar-card");
        controlBar.setAlignment(Pos.CENTER_LEFT);

        roleBox.getItems().addAll(UserType.NORMAL, UserType.VIP, UserType.ADMIN);
        roleBox.setValue(UserType.VIP);
        roleBox.setPrefWidth(114);
        roleBox.setMinWidth(108);
        roleBox.setConverter(new StringConverter<UserType>() {
            @Override
            public String toString(UserType t) {
                return t == null ? "" : t.getLabel();
            }

            @Override
            public UserType fromString(String s) {
                return UserType.NORMAL;
            }
        });

        tierBox.getItems().addAll(MembershipTier.NONE, MembershipTier.MONTHLY, MembershipTier.QUARTERLY, MembershipTier.YEARLY);
        tierBox.setValue(MembershipTier.MONTHLY);
        tierBox.setPrefWidth(102);
        tierBox.setMinWidth(96);
        tierBox.setConverter(new StringConverter<MembershipTier>() {
            @Override
            public String toString(MembershipTier tier) {
                return tier == null ? "" : tier.getDisplayName();
            }

            @Override
            public MembershipTier fromString(String s) {
                return MembershipTier.NONE;
            }
        });

        addDaysSpinner.setEditable(true);
        addDaysSpinner.setPrefWidth(88);
        addDaysSpinner.setMinWidth(84);
        addDaysSpinner.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (!isFocused) {
                commitSpinnerQuietly();
            }
        });

        Button applyBtn = new Button("保存调整");
        applyBtn.setGraphic(UiIcons.stroke(UiIcons.CHECK, 14, "#FFFFFF"));
        applyBtn.getStyleClass().add("btn-primary");
        applyBtn.setMinWidth(Region.USE_PREF_SIZE);
        StudioMotion.installMagneticButton(applyBtn, 3.8);
        applyBtn.setOnAction(e -> applyAdjustment());

        Button refreshBtn = new Button("刷新看板");
        refreshBtn.setGraphic(UiIcons.stroke(UiIcons.REFRESH, 14, "#4F4E4A"));
        refreshBtn.getStyleClass().add("btn-secondary");
        refreshBtn.setMinWidth(Region.USE_PREF_SIZE);
        refreshBtn.setOnAction(e -> refreshData());

        Label l1 = new Label("角色");
        l1.getStyleClass().add("field-label");
        l1.setMinWidth(Region.USE_PREF_SIZE);
        Label l2 = new Label("等级");
        l2.getStyleClass().add("field-label");
        l2.setMinWidth(Region.USE_PREF_SIZE);
        Label l3 = new Label("顺延天数");
        l3.getStyleClass().add("field-label");
        l3.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        controlBar.getChildren().addAll(
                l1, roleBox, l2, tierBox, l3, addDaysSpinner,
                spacer, applyBtn, refreshBtn
        );
        return controlBar;
    }

    private VBox buildKpiCard(String labelText, Label valueLabel, String iconPath, String iconColor, String badgeClass) {
        VBox box = new VBox(4);
        box.getStyleClass().add("kpi-card-compact");
        HBox.setHgrow(box, Priority.ALWAYS);

        Label lbl = new Label(labelText);
        lbl.getStyleClass().add("kpi-label");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        StackPane iconBadge = new StackPane(UiIcons.stroke(iconPath, 14, iconColor));
        iconBadge.getStyleClass().addAll("kpi-icon-badge-sm", badgeClass);

        HBox top = new HBox(6, lbl, sp, iconBadge);
        top.setAlignment(Pos.CENTER_LEFT);

        valueLabel.getStyleClass().add("kpi-value-compact");

        box.getChildren().addAll(top, valueLabel);
        StudioMotion.installSpotlightSurface(box, 12);
        return box;
    }

    private int resolveSpinnerDays() {
        String text = addDaysSpinner.getEditor().getText();
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("请输入有效的顺延天数（0 ~ 3650 整数）。");
        }
        int parsed;
        try {
            parsed = Integer.parseInt(text.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("顺延天数必须为整数，当前输入：" + text.trim());
        }
        if (parsed < 0 || parsed > 3650) {
            throw new IllegalArgumentException("顺延天数范围应在 0 ~ 3650 之间。");
        }
        addDaysSpinner.getValueFactory().setValue(parsed);
        return parsed;
    }

    private void commitSpinnerQuietly() {
        try {
            resolveSpinnerDays();
        } catch (IllegalArgumentException ignored) {
            addDaysSpinner.getEditor().setText(String.valueOf(addDaysSpinner.getValue()));
        }
    }

    private void applyAdjustment() {
        AbstractUser selected = userTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            UiDialogs.showWarn("未选择用户", "请先在用户列表中选择要调整的账户。");
            return;
        }
        try {
            int addDays = resolveSpinnerDays();
            membershipService.adjustMembershipByAdmin(
                    selected.getId(),
                    roleBox.getValue(),
                    tierBox.getValue(),
                    addDays
            );
            refreshData();
            if (onDataChanged != null) {
                onDataChanged.run();
            }
            UiDialogs.showInfo("调整成功", "已更新用户 [" + selected.getUsername() + "] 的角色与会员有效期。");
        } catch (Exception ex) {
            UiDialogs.showError("调整失败", ex.getMessage());
        }
    }

    private void refreshOopRuntimeStrip() {
        AbstractUser current = SessionContext.getInstance().getCurrentUser();
        String userClass = current != null ? current.getClass().getSimpleName() : "Guest";
        oopSessionVal.setText("Session -> " + userClass);

        oopPoolVal.setText(detectActivePoolLabel());

        AppConfig cfg = AppConfig.getInstance();
        TranscriptionStrategy activeStrategy = TranscriptionFactory.create(cfg);
        oopStrategyVal.setText(activeStrategy.getClass().getSimpleName());

        oopRuleVal.setText(cfg.getYearlyDays() + " 天");
    }

    static String detectActivePoolLabel() {
        if (!DataSourceManager.getInstance().isInitialized()) {
            return "HikariCP / Standby";
        }
        try (Connection conn = DataSourceManager.getInstance().getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            if (product != null && product.toUpperCase().contains("H2")) {
                return "HikariCP / H2";
            }
            if (product != null && !product.isBlank()) {
                return "HikariCP / " + product;
            }
        } catch (Exception ignored) {
            // Fall through to safe default label without surfacing transient JDBC diagnostics
        }
        return "HikariCP / MySQL";
    }

    public void refreshData() {
        SystemStats stats = membershipService.getSystemStats();
        StudioMotion.animateCounter(kpiUsers, stats.getTotalUsers(), "", "", 0, 480);
        StudioMotion.animateCounter(kpiVip, stats.getActiveVipUsers(), "", "", 0, 500);
        StudioMotion.animateCounter(kpiMeetings, stats.getTotalMeetings(), "", "", 0, 520);
        StudioMotion.animateCounter(kpiMinutes, stats.getTotalMinutes(), "", "", 0, 540);
        StudioMotion.animateCounter(kpiRevenue, stats.getTotalRevenue().doubleValue(), "¥", "", 2, 580);

        List<AbstractUser> users = membershipService.getAllUsers();
        List<MembershipOrder> orders = membershipService.getAllOrders();

        int vipCount = 0;
        int adminCount = 0;
        int normalCount = 0;
        LocalDateTime now = LocalDateTime.now();
        for (AbstractUser u : users) {
            if (u.getUserType() == UserType.ADMIN) {
                adminCount++;
            } else if (u.isMembershipActive(now)) {
                vipCount++;
            } else {
                normalCount++;
            }
        }
        donutChart.setData(vipCount, adminCount, normalCount);
        double paidRatio = users.isEmpty() ? 0.0 : (vipCount * 100.0 / users.size());
        donutBadge.setText(String.format("VIP %.0f%%", paidRatio));

        conversionChart.setData(
                stats.getTotalMeetings(),
                stats.getTotalMinutes(),
                stats.getTotalUsers(),
                stats.getActiveVipUsers(),
                orders
        );
        revenueBadge.setText(orders.size() + " 笔订单");

        refreshOopRuntimeStrip();

        userTable.setItems(FXCollections.observableArrayList(users));
        if (!users.isEmpty()) {
            userTable.getSelectionModel().selectFirst();
        }
    }
}
