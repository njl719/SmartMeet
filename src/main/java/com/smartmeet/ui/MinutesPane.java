package com.smartmeet.ui;

import com.smartmeet.model.MeetingMinutes;
import com.smartmeet.service.MinutesService;
import com.smartmeet.service.SessionContext;
import com.smartmeet.service.analysis.MeetingInsightReport;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI Meeting Intelligence Workbench combining offline structured insight cards
 * (executive summary, interactive checkable action items, bookmark/decision timeline,
 * keyword frequency bar chart), multi-keyword highlighted reader, inline editing,
 * and one-click HTML / Markdown / TXT report exporting.
 */
public class MinutesPane extends BorderPane {
    private static final DateTimeFormatter TABLE_TS_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");
    private static final DateTimeFormatter FULL_TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Pattern RAW_BOOKMARK_TOKEN = Pattern.compile(
            "(\\[\\d{1,2}:\\d{2}(?::\\d{2})?\\](?:\\[(?:重点|待办|决议|备注|高亮)\\])?|【会议实时打点】)"
    );

    private static final String[][] BAR_GRADIENTS = {
            {"#C96442", "#C96442"},
            {"#B86A4D", "#B86A4D"},
            {"#A8745E", "#A8745E"},
            {"#8E8478", "#8E8478"},
            {"#7E7B73", "#7E7B73"},
            {"#99958B", "#99958B"}
    };

    private final MinutesService minutesService;

    private final TextField searchField = new TextField();
    private final TableView<MeetingMinutes> table = new TableView<>();

    private final Label detailTitleLabel = new Label("请在左侧选择一条会议纪要");
    private final Label detailCodeChip = new Label();
    private final Label detailEngineChip = new Label();
    private final FlowPane keywordTagsPane = new FlowPane(6, 5);

    private final ToggleGroup modeToggleGroup = new ToggleGroup();
    private final ToggleButton insightModeBtn = new ToggleButton("AI 智能洞察");
    private final ToggleButton rawModeBtn = new ToggleButton("原文与高亮检索");

    private final VBox insightContainer = new VBox(10);
    private final ScrollPane insightScroll = new ScrollPane(insightContainer);
    private final TextFlow highlightFlow = new TextFlow();
    private final ScrollPane highlightScroll = new ScrollPane(highlightFlow);
    private final TextArea editArea = new TextArea();

    private final Button exportHtmlBtn = new Button("HTML 导出");
    private final Button exportMdBtn = new Button("MD");
    private final Button exportTxtBtn = new Button("TXT");
    private final Button editToggleBtn = new Button("编辑");
    private final Button saveEditBtn = new Button("保存修改");
    private final Button openVideoBtn = new Button("播放");

    private boolean editingMode = false;

    public MinutesPane(MinutesService minutesService) {
        this.minutesService = minutesService;
        buildUi();
    }

    private void buildUi() {
        setPadding(new Insets(16, 20, 18, 20));

        // Top Search Bar
        HBox searchBar = new HBox(10);
        searchBar.getStyleClass().add("toolbar-card");
        searchBar.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("输入会议关键字进行全文检索（多词空格分隔，自动切换至原文高亮模式）");
        HBox.setHgrow(searchField, Priority.ALWAYS);
        searchField.setOnAction(e -> performSearch());

        Button searchBtn = new Button("关键字检索");
        searchBtn.setGraphic(UiIcons.stroke(UiIcons.SEARCH, 14, "#FFFFFF"));
        searchBtn.getStyleClass().add("btn-primary");
        searchBtn.setMinWidth(Region.USE_PREF_SIZE);
        searchBtn.setOnAction(e -> performSearch());

        Button resetBtn = new Button("重置");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setMinWidth(Region.USE_PREF_SIZE);
        resetBtn.setOnAction(e -> {
            searchField.clear();
            insightModeBtn.setSelected(true);
            performSearch();
        });

        searchBar.getChildren().addAll(
                UiIcons.stroke(UiIcons.SEARCH, 16, "#C96442"),
                searchField, searchBtn, resetBtn
        );
        setTop(searchBar);

        // Left Minutes Table (sized cleanly for 1120x700+ zero overflow & full MM-dd HH:mm display)
        TableColumn<MeetingMinutes, String> titleCol = new TableColumn<>("会议主题");
        titleCol.setCellValueFactory(c -> new SimpleStringProperty(safe(c.getValue().getMeetingTitle())));
        titleCol.setMinWidth(98);
        titleCol.setPrefWidth(134);
        titleCol.setCellFactory(col -> createTooltipCell(false));

        TableColumn<MeetingMinutes, String> snippetCol = new TableColumn<>("纪要片段");
        snippetCol.setCellValueFactory(c -> new SimpleStringProperty(
                MinutesService.buildSnippet(c.getValue().getContent(), searchField.getText(), 24)));
        snippetCol.setMinWidth(58);
        snippetCol.setPrefWidth(76);
        snippetCol.setCellFactory(col -> createTooltipCell(false));

        TableColumn<MeetingMinutes, String> codeCol = new TableColumn<>("会议编号");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(safe(c.getValue().getMeetingCode())));
        codeCol.setMinWidth(86);
        codeCol.setPrefWidth(104);
        codeCol.setMaxWidth(132);
        codeCol.setCellFactory(col -> createTooltipCell(true));

        TableColumn<MeetingMinutes, String> timeCol = new TableColumn<>("更新时间");
        timeCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getUpdatedAt() != null ? c.getValue().getUpdatedAt().format(TABLE_TS_FMT) : "-"));
        timeCol.setMinWidth(96);
        timeCol.setPrefWidth(102);
        timeCol.setMaxWidth(114);
        timeCol.setCellFactory(col -> new TableCell<MeetingMinutes, String>() {
            {
                getStyleClass().add("mono-cell");
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setTooltip(null);
                } else {
                    setText(item);
                    MeetingMinutes rowItem = getTableRow() != null ? getTableRow().getItem() : null;
                    if (rowItem != null && rowItem.getUpdatedAt() != null) {
                        setTooltip(new Tooltip(rowItem.getUpdatedAt().format(FULL_TS_FMT)));
                    } else {
                        setTooltip(null);
                    }
                }
            }
        });

        table.getStyleClass().add("minutes-table");
        table.getColumns().addAll(List.of(titleCol, snippetCol, codeCol, timeCol));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("暂无符合条件的会议纪要"));
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> renderSelected(newVal));

        // Right AI Intelligence & Highlight Workbench
        VBox detailCard = new VBox(8);
        detailCard.getStyleClass().add("card");
        detailCard.setPadding(new Insets(13, 15, 13, 15));
        detailCard.setMinWidth(0);

        detailTitleLabel.getStyleClass().add("section-title");
        detailTitleLabel.setMinWidth(0);
        HBox.setHgrow(detailTitleLabel, Priority.ALWAYS);

        detailCodeChip.getStyleClass().addAll("chip-slate", "mono-text");
        detailCodeChip.setMinWidth(Region.USE_PREF_SIZE);
        detailCodeChip.setVisible(false);
        detailCodeChip.setManaged(false);

        detailEngineChip.getStyleClass().add("chip-indigo");
        detailEngineChip.setMinWidth(Region.USE_PREF_SIZE);
        detailEngineChip.setVisible(false);
        detailEngineChip.setManaged(false);

        HBox titleMetaRow = new HBox(8, detailTitleLabel, detailCodeChip, detailEngineChip);
        titleMetaRow.setAlignment(Pos.CENTER_LEFT);

        // Segmented Mode Switcher: AI 智能洞察 (default) vs 原文与高亮检索
        insightModeBtn.setToggleGroup(modeToggleGroup);
        insightModeBtn.getStyleClass().add("studio-mode-btn");
        insightModeBtn.setGraphic(UiIcons.stroke(UiIcons.SPARKLES, 13, "#B35334"));
        insightModeBtn.setMinWidth(Region.USE_PREF_SIZE);
        insightModeBtn.setSelected(true);

        rawModeBtn.setToggleGroup(modeToggleGroup);
        rawModeBtn.getStyleClass().add("studio-mode-btn");
        rawModeBtn.setGraphic(UiIcons.stroke(UiIcons.FILE_TEXT, 13, "#6E6C64"));
        rawModeBtn.setMinWidth(Region.USE_PREF_SIZE);

        // Prevent unselecting the active segment button
        modeToggleGroup.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            if (newToggle == null && oldToggle != null) {
                oldToggle.setSelected(true);
                return;
            }
            if (editingMode) {
                setEditMode(false);
            }
            syncContentVisibility();
        });

        StackPane segmentBox = StudioMotion.createSlidingSegmentBar(
                modeToggleGroup, List.of(insightModeBtn, rawModeBtn), 4);

        Region modeSpacer = new Region();
        HBox.setHgrow(modeSpacer, Priority.ALWAYS);

        Label offlineHint = new Label("离线 AI 引擎");
        offlineHint.getStyleClass().add("dim-text");
        offlineHint.setGraphic(UiIcons.stroke(UiIcons.CPU, 12, "#8A887E"));
        offlineHint.setGraphicTextGap(5);
        offlineHint.setMinWidth(0);

        HBox modeBar = new HBox(8, segmentBox, modeSpacer, offlineHint);
        modeBar.setAlignment(Pos.CENTER_LEFT);

        keywordTagsPane.setAlignment(Pos.CENTER_LEFT);

        // View 1: Structured AI Insight ScrollPane
        insightContainer.setSpacing(8);
        insightContainer.setPadding(new Insets(10, 14, 12, 10));
        insightContainer.setFillWidth(true);
        insightScroll.getStyleClass().add("reader-scroll");
        insightScroll.setFitToWidth(true);
        insightScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        // View 2: Multi-keyword Highlighted Raw Transcript ScrollPane
        highlightFlow.getStyleClass().add("highlight-flow");
        highlightScroll.getStyleClass().add("reader-scroll");
        highlightScroll.setFitToWidth(true);
        highlightScroll.setFitToHeight(true);
        highlightScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        // View 3: Inline Editor
        editArea.setWrapText(true);

        StackPane contentStack = new StackPane(insightScroll, highlightScroll, editArea);
        contentStack.setMinHeight(120);
        VBox.setVgrow(contentStack, Priority.ALWAYS);

        // Action Bar
        exportHtmlBtn.setGraphic(UiIcons.stroke(UiIcons.GLOBE, 13, "#FFFFFF"));
        exportHtmlBtn.getStyleClass().addAll("btn-primary", "btn-compact");
        exportHtmlBtn.setMinWidth(Region.USE_PREF_SIZE);
        exportHtmlBtn.setOnAction(e -> exportSelected(MinutesService.ExportFormat.HTML));

        Button previewHtmlBtn = new Button("预览");
        previewHtmlBtn.setGraphic(UiIcons.stroke(UiIcons.ARROW_RIGHT, 13, "#4F4E4A"));
        previewHtmlBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        previewHtmlBtn.setMinWidth(Region.USE_PREF_SIZE);
        previewHtmlBtn.setTooltip(new Tooltip("一键生成暖纸编辑风交互式 HTML 简报并在浏览器直接打开展示"));
        previewHtmlBtn.setOnAction(e -> previewSelectedHtmlInBrowser());

        exportMdBtn.setGraphic(UiIcons.stroke(UiIcons.DOWNLOAD, 13, "#4F4E4A"));
        exportMdBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        exportMdBtn.setMinWidth(Region.USE_PREF_SIZE);
        exportMdBtn.setOnAction(e -> exportSelected(MinutesService.ExportFormat.MARKDOWN));

        exportTxtBtn.setGraphic(UiIcons.stroke(UiIcons.FILE_TEXT, 13, "#4F4E4A"));
        exportTxtBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        exportTxtBtn.setMinWidth(Region.USE_PREF_SIZE);
        exportTxtBtn.setOnAction(e -> exportSelected(MinutesService.ExportFormat.TXT));

        editToggleBtn.setGraphic(UiIcons.stroke(UiIcons.EDIT, 13, "#4F4E4A"));
        editToggleBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        editToggleBtn.setMinWidth(Region.USE_PREF_SIZE);
        editToggleBtn.setOnAction(e -> toggleEditMode());

        saveEditBtn.setGraphic(UiIcons.stroke(UiIcons.CHECK, 13, "#FFFFFF"));
        saveEditBtn.getStyleClass().addAll("btn-success", "btn-compact");
        saveEditBtn.setMinWidth(Region.USE_PREF_SIZE);
        saveEditBtn.setVisible(false);
        saveEditBtn.setManaged(false);
        saveEditBtn.setOnAction(e -> saveEditedContent());

        openVideoBtn.setGraphic(UiIcons.stroke(UiIcons.PLAY, 13, "#4F4E4A"));
        openVideoBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        openVideoBtn.setMinWidth(Region.USE_PREF_SIZE);
        openVideoBtn.setOnAction(e -> {
            MeetingMinutes sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) {
                return;
            }
            String path = (sel.getVideoPath() != null && !sel.getVideoPath().isBlank()) ? sel.getVideoPath() : sel.getAudioPath();
            UiDialogs.openLocalFile(path, "未找到该会议的本地 MP4/WAV 文件。");
        });

        exportHtmlBtn.setText("HTML 简报");
        editToggleBtn.setText("编辑");
        for (Button b : List.of(exportHtmlBtn, previewHtmlBtn, exportMdBtn, exportTxtBtn, editToggleBtn, saveEditBtn, openVideoBtn)) {
            b.getStyleClass().add("btn-action-tight");
        }
        HBox actionRow = new HBox(5, exportHtmlBtn, previewHtmlBtn, exportMdBtn, exportTxtBtn, editToggleBtn, saveEditBtn, openVideoBtn);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        detailCard.getChildren().addAll(
                titleMetaRow, modeBar, keywordTagsPane,
                contentStack, actionRow
        );

        SplitPane splitPane = new SplitPane(table, detailCard);
        splitPane.setDividerPositions(0.41);
        BorderPane.setMargin(splitPane, new Insets(12, 0, 0, 0));
        setCenter(splitPane);

        syncContentVisibility();
        renderEmptyInsightState();
    }

    private static TableCell<MeetingMinutes, String> createTooltipCell(boolean mono) {
        return new TableCell<MeetingMinutes, String>() {
            {
                if (mono) {
                    getStyleClass().add("mono-cell");
                }
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.isEmpty()) {
                    setText(null);
                    setTooltip(null);
                } else {
                    setText(item);
                    setTooltip(new Tooltip(item));
                }
            }
        };
    }

    public void refreshData() {
        performSearch();
    }

    public void selectMeetingId(long meetingId) {
        searchField.clear();
        insightModeBtn.setSelected(true);
        performSearch();
        for (MeetingMinutes item : table.getItems()) {
            if (item.getMeetingId() != null && item.getMeetingId() == meetingId) {
                table.getSelectionModel().select(item);
                break;
            }
        }
    }

    private void performSearch() {
        String query = searchField.getText();
        boolean hasQuery = query != null && !query.isBlank();
        if (hasQuery) {
            rawModeBtn.setSelected(true);
        }
        List<MeetingMinutes> rows = minutesService.search(SessionContext.getInstance().getCurrentUser(), query);
        table.setItems(FXCollections.observableArrayList(rows));
        if (!rows.isEmpty()) {
            table.getSelectionModel().selectFirst();
        } else {
            renderSelected(null);
        }
    }

    private void renderSelected(MeetingMinutes minutes) {
        setEditMode(false);
        highlightFlow.getChildren().clear();
        keywordTagsPane.getChildren().clear();
        if (minutes == null) {
            detailTitleLabel.setText("请在左侧选择一条会议纪要");
            detailCodeChip.setVisible(false);
            detailCodeChip.setManaged(false);
            detailEngineChip.setVisible(false);
            detailEngineChip.setManaged(false);
            editArea.clear();
            renderEmptyInsightState();
            syncContentVisibility();
            return;
        }
        detailTitleLabel.setText(safe(minutes.getMeetingTitle()));

        detailCodeChip.setText(safe(minutes.getMeetingCode()));
        detailCodeChip.setVisible(true);
        detailCodeChip.setManaged(true);

        detailEngineChip.setText("引擎 · " + safe(minutes.getEngineType()));
        detailEngineChip.setVisible(true);
        detailEngineChip.setManaged(true);

        // Compute structured AI insights offline in <1ms
        MeetingInsightReport report = minutesService.analyzeMinutes(minutes);

        // Populate clickable keyword tag pills (preferring DB keywords, falling back to analyzed keywords)
        List<String> tagList = new ArrayList<>();
        if (minutes.getKeywords() != null && !minutes.getKeywords().isBlank()) {
            String[] tags = minutes.getKeywords().split("[,，\\s]+");
            for (String tag : tags) {
                String clean = tag.trim();
                if (!clean.isEmpty() && tagList.size() < 6) {
                    tagList.add(clean);
                }
            }
        } else {
            for (MeetingInsightReport.KeywordStat stat : report.getTopKeywords()) {
                if (tagList.size() >= 6) {
                    break;
                }
                tagList.add(stat.getKeyword());
            }
        }
        for (String tag : tagList) {
            Label pill = new Label("# " + tag);
            pill.getStyleClass().add("tag-pill");
            pill.setStyle("-fx-cursor: hand;");
            pill.setTooltip(new Tooltip("点击在原文中检索并高亮 \"" + tag + "\""));
            pill.setOnMouseClicked(e -> {
                searchField.setText(tag);
                rawModeBtn.setSelected(true);
                renderRawHighlight(safe(minutes.getContent()), tag);
                syncContentVisibility();
            });
            keywordTagsPane.getChildren().add(pill);
        }

        String content = safe(minutes.getContent());
        editArea.setText(content);

        renderInsightView(report);
        renderRawHighlight(content, searchField.getText());
        syncContentVisibility();
        insightScroll.setVvalue(0);
    }

    private void renderEmptyInsightState() {
        insightContainer.getChildren().clear();
        VBox box = new VBox(8);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(36, 16, 36, 16));
        Label title = new Label("离线 AI 会议洞察工作台已就绪");
        title.getStyleClass().add("placeholder-title");
        Label sub = new Label("在左侧选择一条会议纪要，即可自动抽取核心摘要、可交互待办清单、打点时间轴与高频词频分布。");
        sub.getStyleClass().add("placeholder-text");
        sub.setWrapText(true);
        sub.setAlignment(Pos.CENTER);
        box.getChildren().addAll(UiIcons.stroke(UiIcons.SPARKLES, 28, "#C96442"), title, sub);
        insightContainer.getChildren().add(box);
    }

    private void renderInsightView(MeetingInsightReport report) {
        insightContainer.getChildren().clear();

        // 1. Compact 4-Stat Metrics Strip with Animate UI numeric counter roll
        VBox statChars = buildAnimatedStatBox("纪要字数", report.getCharacterCount(), " 字", "#B35334");
        VBox statActions = buildAnimatedStatBox("待办行动项", report.getActionItemCount(), " 项", "#2F6F56");
        VBox statEvents = buildAnimatedStatBox("决议 · 打点", report.getTimelineEvents().size(), " 条", "#A6721F");
        VBox statRead = buildStatBox("预计阅读", report.getFormattedReadingTime(), "#4D7380");
        HBox statsStrip = new HBox(8, statChars, statActions, statEvents, statRead);
        statsStrip.setAlignment(Pos.CENTER_LEFT);

        // 2. Executive Summary Card
        VBox summaryCard = buildSummaryCard(report.getExecutiveSummary());

        // 3. Interactive Checkable Action Items Card
        VBox actionsCard = buildActionItemsCard(report.getActionItems());

        // 4. Decisions & Live Bookmarks Timeline Card
        VBox timelineCard = buildTimelineCard(report.getTimelineEvents(), report.getBookmarkCount());

        // 5. Keyword Frequency Horizontal Bar Chart Card
        VBox keywordChartCard = buildKeywordBarChartCard(report.getTopKeywords());

        insightContainer.getChildren().addAll(statsStrip, summaryCard, actionsCard, timelineCard, keywordChartCard);
        StudioMotion.playStaggeredEntrance(List.of(statsStrip, summaryCard, actionsCard, timelineCard, keywordChartCard), 45);
    }

    private VBox buildAnimatedStatBox(String label, int targetValue, String suffix, String accentHex) {
        Label lbl = new Label(label);
        lbl.getStyleClass().add("dim-text");
        lbl.setMinWidth(0);

        Label val = new Label("0" + suffix);
        val.setStyle("-fx-font-family: \"Cascadia Mono\", \"Consolas\", monospace; -fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: " + accentHex + ";");
        val.setMinWidth(0);
        StudioMotion.animateCounter(val, targetValue, "", suffix, 0, 380);

        VBox box = new VBox(2, lbl, val);
        box.getStyleClass().add("insight-stat-box");
        box.setMinWidth(0);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private VBox buildStatBox(String label, String value, String accentHex) {
        Label lbl = new Label(label);
        lbl.getStyleClass().add("dim-text");
        lbl.setMinWidth(0);

        Label val = new Label(value);
        val.setStyle("-fx-font-size: 14.5px; -fx-font-weight: bold; -fx-text-fill: " + accentHex + ";");
        val.setMinWidth(0);

        VBox box = new VBox(2, lbl, val);
        box.getStyleClass().add("insight-stat-box");
        box.setMinWidth(0);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private VBox buildSummaryCard(List<String> summarySentences) {
        VBox card = new VBox(7);
        card.getStyleClass().add("insight-summary-box");

        Label title = new Label("核心摘要");
        title.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #141413;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label badge = new Label("关键句抽取");
        badge.getStyleClass().add("chip-indigo");
        badge.setMinWidth(Region.USE_PREF_SIZE);

        HBox head = new HBox(7, UiIcons.stroke(UiIcons.SPARKLES, 14, "#B35334"), title, sp, badge);
        head.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().add(head);

        if (summarySentences.isEmpty()) {
            Label empty = new Label("暂无可提炼的纪要正文内容。");
            empty.getStyleClass().add("muted-text");
            card.getChildren().add(empty);
        } else {
            for (String sentence : summarySentences) {
                Circle dot = UiIcons.dot(3.0, "#C96442");
                VBox dotWrap = new VBox(dot);
                dotWrap.setPadding(new Insets(6, 0, 0, 0));

                Label text = new Label(sentence);
                text.setWrapText(true);
                text.setMinWidth(0);
                text.setMinHeight(Region.USE_PREF_SIZE);
                text.setStyle("-fx-text-fill: #2A2926; -fx-font-size: 12.5px; -fx-line-spacing: 2px;");
                HBox.setHgrow(text, Priority.ALWAYS);

                HBox row = new HBox(8, dotWrap, text);
                row.setAlignment(Pos.TOP_LEFT);
                card.getChildren().add(row);
            }
        }
        return card;
    }

    private VBox buildActionItemsCard(List<MeetingInsightReport.ActionItem> items) {
        VBox card = new VBox(8);
        card.getStyleClass().add("insight-card");

        Label title = new Label("可交互待办清单");
        title.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #141413;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Label progressChip = new Label("已完成 0 / " + items.size());
        progressChip.getStyleClass().add(items.isEmpty() ? "chip-slate" : "chip-emerald");
        progressChip.setMinWidth(Region.USE_PREF_SIZE);

        HBox head = new HBox(7, UiIcons.stroke(UiIcons.CHECK_SQUARE, 14, "#2F6F56"), title, sp, progressChip);
        head.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().add(head);

        if (items.isEmpty()) {
            Label empty = new Label("未检测到显式待办行动项，可在会议中使用「待办」打点或编辑补充。");
            empty.getStyleClass().add("muted-text");
            empty.setWrapText(true);
            empty.setMinHeight(Region.USE_PREF_SIZE);
            card.getChildren().add(empty);
            return card;
        }

        List<CheckBox> boxes = new ArrayList<>();
        Runnable updateProgress = () -> {
            int done = 0;
            for (CheckBox cb : boxes) {
                if (cb.isSelected()) {
                    done++;
                }
            }
            progressChip.setText("已完成 " + done + " / " + boxes.size());
        };

        for (MeetingInsightReport.ActionItem item : items) {
            CheckBox cb = new CheckBox();
            cb.setPadding(new Insets(2, 0, 0, 0));
            boxes.add(cb);

            Label descLbl = new Label(item.getDescription());
            descLbl.setWrapText(true);
            descLbl.setMinWidth(0);
            descLbl.setMinHeight(Region.USE_PREF_SIZE);
            descLbl.setStyle("-fx-text-fill: #2A2926; -fx-font-size: 12.5px;");

            FlowPane badges = new FlowPane(5, 4);
            badges.setAlignment(Pos.CENTER_LEFT);

            Label priChip = new Label(item.getPriority().getLabel());
            priChip.getStyleClass().addAll(priorityChipClass(item.getPriority()), "media-pill");
            badges.getChildren().add(priChip);

            Label ownerChip = new Label("负责 · " + item.getOwner());
            ownerChip.getStyleClass().addAll("chip-slate", "media-pill");
            badges.getChildren().add(ownerChip);

            if (item.hasTimestamp()) {
                Label tsChip = new Label(item.getTimestamp());
                tsChip.getStyleClass().add("bookmark-time-chip");
                badges.getChildren().add(tsChip);
            }

            Label srcLbl = new Label(item.getSourceTag());
            srcLbl.getStyleClass().add("dim-text");
            badges.getChildren().add(srcLbl);

            VBox body = new VBox(5, descLbl, badges);
            body.setMinWidth(0);
            HBox.setHgrow(body, Priority.ALWAYS);

            HBox row = new HBox(9, cb, body);
            row.getStyleClass().add("insight-action-row");
            row.setAlignment(Pos.TOP_LEFT);

            cb.selectedProperty().addListener((obs, wasSel, isSel) -> {
                if (isSel) {
                    descLbl.setStyle("-fx-text-fill: #8A887E; -fx-font-size: 12.5px;");
                    row.setOpacity(0.72);
                } else {
                    descLbl.setStyle("-fx-text-fill: #2A2926; -fx-font-size: 12.5px;");
                    row.setOpacity(1.0);
                }
                updateProgress.run();
            });

            body.setStyle("-fx-cursor: hand;");
            body.setOnMouseClicked(e -> cb.setSelected(!cb.isSelected()));

            card.getChildren().add(row);
        }
        return card;
    }

    private VBox buildTimelineCard(List<MeetingInsightReport.TimelineEvent> events, int bookmarkCount) {
        VBox card = new VBox(8);
        card.getStyleClass().add("insight-card");

        Label title = new Label("打点时间轴与关键决议");
        title.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #141413;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        String chipText = bookmarkCount > 0
                ? events.size() + " 条 · 含 " + bookmarkCount + " 打点"
                : events.size() + " 条节点";
        Label countBadge = new Label(chipText);
        countBadge.getStyleClass().add(events.isEmpty() ? "chip-slate" : "chip-amber");
        countBadge.setMinWidth(Region.USE_PREF_SIZE);

        HBox head = new HBox(7, UiIcons.stroke(UiIcons.BOOKMARK, 14, "#A6721F"), title, sp, countBadge);
        head.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().add(head);

        if (events.isEmpty()) {
            Label empty = new Label("暂未检测到会议打点或显式决议，录制时可点击「重点 / 待办 / 决议」快速打点。");
            empty.getStyleClass().add("muted-text");
            empty.setWrapText(true);
            empty.setMinHeight(Region.USE_PREF_SIZE);
            card.getChildren().add(empty);
            return card;
        }

        for (int i = 0; i < events.size(); i++) {
            MeetingInsightReport.TimelineEvent ev = events.get(i);
            boolean isLast = (i == events.size() - 1);

            Circle dot = UiIcons.dot(4.0, eventDotHex(ev.getType()));
            VBox rail = new VBox(3);
            rail.setAlignment(Pos.TOP_CENTER);
            rail.setMinWidth(14);
            rail.setPrefWidth(14);
            rail.setPadding(new Insets(5, 0, 0, 0));
            rail.getChildren().add(dot);
            if (!isLast) {
                Region line = new Region();
                line.setPrefWidth(1.5);
                line.setMaxWidth(1.5);
                line.setMinHeight(18);
                line.setStyle("-fx-background-color: #DFDCD1;");
                VBox.setVgrow(line, Priority.ALWAYS);
                rail.getChildren().add(line);
            }

            Label tsChip = new Label(ev.getTimestamp());
            tsChip.getStyleClass().add("bookmark-time-chip");
            tsChip.setMinWidth(Region.USE_PREF_SIZE);

            Label typeChip = new Label(ev.getType().getSymbol() + " " + ev.getType().getLabel());
            typeChip.getStyleClass().addAll(eventChipClass(ev.getType()), "media-pill");
            typeChip.setMinWidth(Region.USE_PREF_SIZE);

            HBox metaRow = new HBox(6, tsChip, typeChip);
            metaRow.setAlignment(Pos.CENTER_LEFT);

            Label textLbl = new Label(ev.getText());
            textLbl.setWrapText(true);
            textLbl.setMinWidth(0);
            textLbl.setMinHeight(Region.USE_PREF_SIZE);
            textLbl.setStyle("-fx-text-fill: #2A2926; -fx-font-size: 12.5px;");

            VBox contentCol = new VBox(4, metaRow, textLbl);
            contentCol.setMinWidth(0);
            contentCol.setPadding(new Insets(0, 0, isLast ? 0 : 6, 0));
            HBox.setHgrow(contentCol, Priority.ALWAYS);

            HBox row = new HBox(8, rail, contentCol);
            row.setAlignment(Pos.TOP_LEFT);
            card.getChildren().add(row);
        }
        return card;
    }

    private VBox buildKeywordBarChartCard(List<MeetingInsightReport.KeywordStat> keywords) {
        VBox card = new VBox(8);
        card.getStyleClass().add("insight-card");

        Label title = new Label("高频主题词分布");
        title.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #141413;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label topChip = new Label("Top " + keywords.size());
        topChip.getStyleClass().add("chip-indigo");
        topChip.setMinWidth(Region.USE_PREF_SIZE);

        HBox head = new HBox(7, UiIcons.stroke(UiIcons.BAR_CHART, 14, "#C96442"), title, sp, topChip);
        head.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().add(head);

        if (keywords.isEmpty()) {
            Label empty = new Label("暂无足够文本生成高频词分布图。");
            empty.getStyleClass().add("muted-text");
            card.getChildren().add(empty);
            return card;
        }

        for (int i = 0; i < keywords.size(); i++) {
            MeetingInsightReport.KeywordStat stat = keywords.get(i);
            String[] palette = BAR_GRADIENTS[i % BAR_GRADIENTS.length];

            Label kwLbl = new Label(stat.getKeyword());
            kwLbl.setMinWidth(88);
            kwLbl.setPrefWidth(98);
            kwLbl.setMaxWidth(112);
            kwLbl.setStyle("-fx-text-fill: #4F4E4A; -fx-font-size: 12px; -fx-font-weight: bold;");
            kwLbl.setTooltip(new Tooltip(stat.getKeyword() + " (" + stat.getCount() + " 次)"));

            // Vector Rectangle inside Pane avoids circular prefWidth feedback and stays razor-sharp at HiDPI
            Pane track = new Pane();
            track.setMinWidth(40);
            track.setMinHeight(11);
            track.setPrefHeight(11);
            track.setMaxHeight(11);
            track.setStyle("-fx-background-color: #EAE8DF; -fx-background-radius: 6; "
                    + "-fx-border-color: #DFDCD1; -fx-border-radius: 6; -fx-border-width: 1;");
            HBox.setHgrow(track, Priority.ALWAYS);

            double clampedRatio = Math.max(0.10, Math.min(1.0, stat.getRatio()));
            Rectangle bar = new Rectangle(0, 1, 0, 9);
            bar.setArcWidth(8);
            bar.setArcHeight(8);
            bar.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                    new Stop(0.0, Color.web(palette[0])),
                    new Stop(1.0, Color.web(palette[1]))));
            bar.widthProperty().bind(track.widthProperty().subtract(2).multiply(clampedRatio));
            bar.setLayoutX(1);
            track.getChildren().add(bar);

            Label countLbl = new Label(stat.getCount() + " 次");
            countLbl.getStyleClass().add("mono-text");
            countLbl.setMinWidth(34);
            countLbl.setPrefWidth(38);
            countLbl.setAlignment(Pos.CENTER_RIGHT);
            countLbl.setStyle("-fx-text-fill: #6E6C64; -fx-font-size: 11.5px;");

            HBox row = new HBox(8, kwLbl, track, countLbl);
            row.setAlignment(Pos.CENTER_LEFT);
            card.getChildren().add(row);
        }
        return card;
    }

    private void renderRawHighlight(String content, String query) {
        highlightFlow.getChildren().clear();
        if (content == null || content.isEmpty()) {
            return;
        }
        boolean hasQuery = query != null && !query.trim().isEmpty();
        if (hasQuery) {
            List<MinutesService.TextSpan> spans = MinutesService.splitHighlightSpans(content, query);
            for (MinutesService.TextSpan span : spans) {
                Text textNode = new Text(span.getText());
                if (span.isHighlighted()) {
                    textNode.setFill(Color.web("#A6721F"));
                    textNode.setFont(Font.font("Microsoft YaHei UI", FontWeight.BOLD, 14));
                    textNode.setUnderline(true);
                } else {
                    textNode.setFill(Color.web("#2A2926"));
                    textNode.setFont(Font.font("Microsoft YaHei UI", FontWeight.NORMAL, 13.5));
                }
                highlightFlow.getChildren().add(textNode);
            }
            return;
        }

        // Subtle syntax coloring for bookmark timestamps & section headers in raw reader mode
        Matcher m = RAW_BOOKMARK_TOKEN.matcher(content);
        int cursor = 0;
        while (m.find()) {
            if (m.start() > cursor) {
                Text normal = new Text(content.substring(cursor, m.start()));
                normal.setFill(Color.web("#2A2926"));
                normal.setFont(Font.font("Microsoft YaHei UI", FontWeight.NORMAL, 13.5));
                highlightFlow.getChildren().add(normal);
            }
            String token = m.group(1);
            Text styled = new Text(token);
            if (token.startsWith("【")) {
                styled.setFill(Color.web("#4D7380"));
                styled.setFont(Font.font("Microsoft YaHei UI", FontWeight.BOLD, 13.5));
            } else if (token.contains("待办")) {
                styled.setFill(Color.web("#2F6F56"));
                styled.setFont(Font.font("Cascadia Mono", FontWeight.BOLD, 13));
            } else if (token.contains("重点")) {
                styled.setFill(Color.web("#A6721F"));
                styled.setFont(Font.font("Cascadia Mono", FontWeight.BOLD, 13));
            } else {
                styled.setFill(Color.web("#B35334"));
                styled.setFont(Font.font("Cascadia Mono", FontWeight.BOLD, 13));
            }
            highlightFlow.getChildren().add(styled);
            cursor = m.end();
        }
        if (cursor < content.length()) {
            Text tail = new Text(content.substring(cursor));
            tail.setFill(Color.web("#2A2926"));
            tail.setFont(Font.font("Microsoft YaHei UI", FontWeight.NORMAL, 13.5));
            highlightFlow.getChildren().add(tail);
        }
    }

    private void syncContentVisibility() {
        boolean showInsight = !editingMode && insightModeBtn.isSelected();
        boolean showRaw = !editingMode && rawModeBtn.isSelected();

        insightScroll.setVisible(showInsight);
        insightScroll.setManaged(showInsight);

        highlightScroll.setVisible(showRaw);
        highlightScroll.setManaged(showRaw);

        editArea.setVisible(editingMode);
        editArea.setManaged(editingMode);

        insightModeBtn.setGraphic(UiIcons.stroke(UiIcons.SPARKLES, 13, insightModeBtn.isSelected() ? "#141413" : "#6E6C64"));
        rawModeBtn.setGraphic(UiIcons.stroke(UiIcons.FILE_TEXT, 13, rawModeBtn.isSelected() ? "#141413" : "#6E6C64"));
    }

    private void toggleEditMode() {
        if (table.getSelectionModel().getSelectedItem() == null) {
            return;
        }
        setEditMode(!editingMode);
    }

    private void setEditMode(boolean enabled) {
        editingMode = enabled;
        saveEditBtn.setVisible(enabled);
        saveEditBtn.setManaged(enabled);
        editToggleBtn.setText(enabled ? "取消" : "编辑");
        syncContentVisibility();
    }

    private void saveEditedContent() {
        MeetingMinutes selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        try {
            MeetingMinutes updated = minutesService.saveMinutes(selected.getMeetingId(), editArea.getText(), selected.getEngineType());
            setEditMode(false);
            performSearch();
            selectMeetingId(updated.getMeetingId());
            UiDialogs.showInfo("保存成功", "会议纪要、关键词索引与 AI 洞察已同步更新。");
        } catch (Exception ex) {
            UiDialogs.showError("保存失败", ex.getMessage());
        }
    }

    private void exportSelected(MinutesService.ExportFormat format) {
        MeetingMinutes selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            UiDialogs.showWarn("未选择纪要", "请先在左侧选择一条会议纪要。");
            return;
        }
        FileChooser chooser = new FileChooser();
        if (format == MinutesService.ExportFormat.HTML) {
            chooser.setTitle("导出可视化 AI 会议洞察报告 (HTML)");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("HTML 可视化报告 (*.html)", "*.html"));
            chooser.setInitialFileName(safe(selected.getMeetingCode()) + "_insight_report.html");
        } else if (format == MinutesService.ExportFormat.MARKDOWN) {
            chooser.setTitle("导出 Markdown 会议纪要");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Markdown 文档 (*.md)", "*.md"));
            chooser.setInitialFileName(safe(selected.getMeetingCode()) + "_minutes.md");
        } else {
            chooser.setTitle("导出 TXT 会议纪要");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("纯文本文件 (*.txt)", "*.txt"));
            chooser.setInitialFileName(safe(selected.getMeetingCode()) + "_minutes.txt");
        }

        File file = chooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (file == null) {
            return;
        }
        try {
            Path exported = minutesService.exportMinutes(selected, file.toPath(), format);
            if (format == MinutesService.ExportFormat.HTML) {
                boolean openNow = UiDialogs.confirm("可视化报告导出成功",
                        "AI 会议洞察报告已导出至：\n" + exported.toAbsolutePath() + "\n\n是否立即在浏览器中打开查看？");
                if (openNow) {
                    UiDialogs.openLocalFile(exported.toAbsolutePath().toString(), "无法找到导出的 HTML 报告文件。");
                }
            } else {
                UiDialogs.showInfo("导出成功", "会议纪要已导出至：\n" + exported.toAbsolutePath());
            }
        } catch (Exception ex) {
            UiDialogs.showError("导出失败", ex.getMessage());
        }
    }

    private void previewSelectedHtmlInBrowser() {
        MeetingMinutes selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            UiDialogs.showWarn("未选择纪要", "请先在左侧选择一条会议纪要。");
            return;
        }
        try {
            Path tempReport = java.nio.file.Files.createTempFile(
                    "smartmeet_" + safe(selected.getMeetingCode()).replaceAll("[^A-Za-z0-9_-]", "_") + "_",
                    ".html"
            );
            Path exported = minutesService.exportMinutes(selected, tempReport, MinutesService.ExportFormat.HTML);
            UiDialogs.openLocalFile(exported.toAbsolutePath().toString(), "无法生成并打开 HTML 预览简报。");
        } catch (Exception ex) {
            UiDialogs.showError("预览失败", ex.getMessage());
        }
    }

    private static String priorityChipClass(MeetingInsightReport.Priority priority) {
        if (priority == MeetingInsightReport.Priority.HIGH) {
            return "chip-rose";
        }
        if (priority == MeetingInsightReport.Priority.MEDIUM) {
            return "chip-indigo";
        }
        return "chip-slate";
    }

    private static String eventDotHex(MeetingInsightReport.EventType type) {
        if (type == MeetingInsightReport.EventType.BOOKMARK_ACTION) {
            return "#2F6F56";
        }
        if (type == MeetingInsightReport.EventType.BOOKMARK_HIGHLIGHT || type == MeetingInsightReport.EventType.HIGHLIGHT) {
            return "#A6721F";
        }
        if (type == MeetingInsightReport.EventType.BOOKMARK_DECISION) {
            return "#C96442";
        }
        return "#4D7380";
    }

    private static String eventChipClass(MeetingInsightReport.EventType type) {
        if (type == MeetingInsightReport.EventType.BOOKMARK_ACTION) {
            return "chip-emerald";
        }
        if (type == MeetingInsightReport.EventType.BOOKMARK_HIGHLIGHT || type == MeetingInsightReport.EventType.HIGHLIGHT) {
            return "chip-amber";
        }
        if (type == MeetingInsightReport.EventType.BOOKMARK_DECISION) {
            return "chip-indigo";
        }
        return "chip-slate";
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
