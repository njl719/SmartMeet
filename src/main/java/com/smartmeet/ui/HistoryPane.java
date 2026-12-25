package com.smartmeet.ui;

import com.smartmeet.config.AppConfig;
import com.smartmeet.model.AbstractUser;
import com.smartmeet.model.MeetingRecord;
import com.smartmeet.model.MeetingStatus;
import com.smartmeet.service.MeetingService;
import com.smartmeet.service.MinutesService;
import com.smartmeet.service.SessionContext;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.util.StringConverter;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Historical media studio asset manager with archive metrics telemetry,
 * title/mode filtering, local MP4/WAV playback, and Whisper re-transcription.
 */
public class HistoryPane extends BorderPane {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String MODE_ALL = "ALL";

    private final MeetingService meetingService;
    private final MinutesService minutesService;
    private final Consumer<Long> onJumpToMinutes;

    private final TableView<MeetingRecord> table = new TableView<>();
    private final TextField filterField = new TextField();
    private final ComboBox<String> modeFilterCombo = new ComboBox<>();
    private final ComboBox<String> engineCombo = new ComboBox<>();
    private final ProgressIndicator spinner = new ProgressIndicator();

    // Archive Metrics Bar values
    private final Label totalMeetingsVal = new Label("0 场");
    private final Label totalMeetingsSub = new Label("当前筛选 0 场");
    private final Label totalDurationVal = new Label("00:00");
    private final Label totalDurationSub = new Label("平均 00:00 / 场");
    private final Label mediaIntegrityVal = new Label("0%");
    private final Label mediaIntegritySub = new Label("MP4 0 · WAV 0");
    private final Label generatedMinutesVal = new Label("0 / 0");
    private final Label generatedMinutesSub = new Label("纪要覆盖率 0%");

    private final Label statusLabel = new Label("选择一条历史会议可播放本地 MP4/WAV、打开目录或重新触发 Whisper 转录。");

    private List<MeetingRecord> allMeetings = new ArrayList<>();
    private Set<Long> meetingIdsWithMinutes = Collections.emptySet();

    public HistoryPane(MeetingService meetingService, MinutesService minutesService, Consumer<Long> onJumpToMinutes) {
        this.meetingService = meetingService;
        this.minutesService = minutesService;
        this.onJumpToMinutes = onJumpToMinutes;
        buildUi();
    }

    private void buildUi() {
        setPadding(new Insets(16, 20, 18, 20));

        // 1. Sleek Top Media Archive Metrics Bar (4 balanced compact cards)
        HBox metricsBar = new HBox(10,
                buildMetricCard("总会议场次", totalMeetingsVal, totalMeetingsSub, UiIcons.HISTORY, "#C96442", "kpi-icon-indigo"),
                buildMetricCard("累计录制时长", totalDurationVal, totalDurationSub, UiIcons.CLOCK, "#4D7380", "kpi-icon-sky"),
                buildMetricCard("媒体完整率", mediaIntegrityVal, mediaIntegritySub, UiIcons.ACTIVITY, "#2F6F56", "kpi-icon-emerald"),
                buildMetricCard("已生成纪要", generatedMinutesVal, generatedMinutesSub, UiIcons.FILE_TEXT, "#A6721F", "kpi-icon-amber")
        );
        metricsBar.setAlignment(Pos.CENTER_LEFT);

        // 2. Search, Mode Filter & Re-transcribe Toolbar
        HBox filterBar = new HBox(8);
        filterBar.getStyleClass().add("toolbar-card");
        filterBar.setAlignment(Pos.CENTER_LEFT);

        filterField.setPromptText("按会议主题或编号快速筛选...");
        filterField.setMinWidth(120);
        HBox.setHgrow(filterField, Priority.ALWAYS);
        filterField.textProperty().addListener((obs, oldV, newV) -> applyFilter());

        modeFilterCombo.getItems().addAll(
                MODE_ALL, "SCREEN_CAM_MIC", "SCREEN_MIC", "SCREEN_CAM_SILENT", "SCREEN_SILENT", "SIMULATED_FALLBACK"
        );
        modeFilterCombo.setValue(MODE_ALL);
        modeFilterCombo.setPrefWidth(144);
        modeFilterCombo.setMinWidth(130);
        modeFilterCombo.setConverter(new StringConverter<String>() {
            @Override
            public String toString(String mode) {
                if (mode == null || MODE_ALL.equals(mode)) {
                    return "全部采集模式";
                }
                return formatCaptureMode(mode);
            }

            @Override
            public String fromString(String s) {
                return MODE_ALL;
            }
        });
        modeFilterCombo.valueProperty().addListener((obs, oldV, newV) -> applyFilter());

        Label engineLbl = new Label("重转录");
        engineLbl.getStyleClass().add("dim-text");
        engineLbl.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setMargin(engineLbl, new Insets(0, 0, 0, 10));

        engineCombo.getItems().addAll("LOCAL_WHISPER", "OPENAI_API");
        engineCombo.setValue(AppConfig.getInstance().getWhisperMode());
        engineCombo.setPrefWidth(196);
        engineCombo.setMinWidth(182);
        engineCombo.setConverter(new StringConverter<String>() {
            @Override
            public String toString(String mode) {
                if ("LOCAL_WHISPER".equals(mode)) {
                    return "Local Whisper（离线）";
                }
                if ("OPENAI_API".equals(mode)) {
                    return "OpenAI Whisper API";
                }
                return mode == null ? "" : mode;
            }

            @Override
            public String fromString(String s) {
                return "LOCAL_WHISPER";
            }
        });

        Button refreshBtn = new Button("刷新");
        refreshBtn.setGraphic(UiIcons.stroke(UiIcons.REFRESH, 13, "#4F4E4A"));
        refreshBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        refreshBtn.setMinWidth(Region.USE_PREF_SIZE);
        refreshBtn.setOnAction(e -> refreshData());

        filterBar.getChildren().addAll(
                UiIcons.stroke(UiIcons.SEARCH, 15, "#C96442"),
                filterField, modeFilterCombo, engineLbl, engineCombo, refreshBtn
        );

        VBox topHeader = new VBox(10, metricsBar, filterBar);
        setTop(topHeader);

        // 3. Center Media Archive Table (zero horizontal overflow at 1120x700+)
        TableColumn<MeetingRecord, String> codeCol = new TableColumn<>("会议编号");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getMeetingCode()));
        codeCol.setMinWidth(122);
        codeCol.setPrefWidth(134);
        codeCol.setCellFactory(col -> new TableCell<MeetingRecord, String>() {
            {
                getStyleClass().add("mono-cell");
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                setTooltip(empty || item == null ? null : new Tooltip(item));
            }
        });

        TableColumn<MeetingRecord, String> titleCol = new TableColumn<>("会议主题");
        titleCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTitle()));
        titleCol.setMinWidth(154);
        titleCol.setPrefWidth(202);
        titleCol.setCellFactory(col -> new TableCell<MeetingRecord, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                setTooltip(empty || item == null ? null : new Tooltip(item));
            }
        });

        TableColumn<MeetingRecord, String> modeCol = new TableColumn<>("采集模式");
        modeCol.setCellValueFactory(c -> new SimpleStringProperty(formatCaptureMode(c.getValue().getCaptureMode())));
        modeCol.setMinWidth(112);
        modeCol.setPrefWidth(118);

        TableColumn<MeetingRecord, String> durCol = new TableColumn<>("时长");
        durCol.setCellValueFactory(c -> new SimpleStringProperty(formatDuration(c.getValue().getDurationSec())));
        durCol.setMinWidth(48);
        durCol.setPrefWidth(54);

        TableColumn<MeetingRecord, MeetingStatus> statusCol = new TableColumn<>("状态");
        statusCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getStatus()));
        statusCol.setMinWidth(60);
        statusCol.setPrefWidth(68);
        statusCol.setCellFactory(col -> new TableCell<MeetingRecord, MeetingStatus>() {
            @Override
            protected void updateItem(MeetingStatus status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label pill = new Label(status.getLabel());
                    pill.setMinWidth(Region.USE_PREF_SIZE);
                    if (status == MeetingStatus.FINISHED) {
                        pill.getStyleClass().add("chip-emerald");
                    } else if (status == MeetingStatus.RECORDING) {
                        pill.getStyleClass().add("chip-rose");
                    } else {
                        pill.getStyleClass().add("chip-amber");
                    }
                    setGraphic(pill);
                    setText(null);
                }
            }
        });

        TableColumn<MeetingRecord, MeetingRecord> filesCol = new TableColumn<>("媒体与纪要资产");
        filesCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        filesCol.setMinWidth(124);
        filesCol.setPrefWidth(140);
        filesCol.setCellFactory(col -> new TableCell<MeetingRecord, MeetingRecord>() {
            @Override
            protected void updateItem(MeetingRecord rec, boolean empty) {
                super.updateItem(rec, empty);
                if (empty || rec == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    boolean hasMp4 = fileExists(rec.getVideoPath());
                    boolean hasWav = fileExists(rec.getAudioPath());
                    boolean hasMinutes = rec.getId() != null && meetingIdsWithMinutes.contains(rec.getId());

                    Label mp4 = new Label("MP4");
                    mp4.getStyleClass().addAll(hasMp4 ? "chip-emerald" : "chip-slate", "media-pill");
                    mp4.setMinWidth(Region.USE_PREF_SIZE);

                    Label wav = new Label("WAV");
                    wav.getStyleClass().addAll(hasWav ? "chip-indigo" : "chip-slate", "media-pill");
                    wav.setMinWidth(Region.USE_PREF_SIZE);

                    Label min = new Label("纪要");
                    min.getStyleClass().addAll(hasMinutes ? "chip-amber" : "chip-slate", "media-pill");
                    min.setMinWidth(Region.USE_PREF_SIZE);

                    HBox box = new HBox(4, mp4, wav, min);
                    box.setAlignment(Pos.CENTER_LEFT);
                    setGraphic(box);
                    setText(null);
                }
            }
        });

        TableColumn<MeetingRecord, String> timeCol = new TableColumn<>("开始时间");
        timeCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getStartedAt() != null ? c.getValue().getStartedAt().format(TS_FMT) : "-"));
        timeCol.setMinWidth(154);
        timeCol.setPrefWidth(160);
        timeCol.setCellFactory(col -> new TableCell<MeetingRecord, String>() {
            {
                getStyleClass().add("mono-cell");
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
            }
        });

        table.getColumns().addAll(List.of(codeCol, titleCol, modeCol, durCol, statusCol, filesCol, timeCol));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("暂无符合筛选条件的历史会议记录。"));
        BorderPane.setMargin(table, new Insets(12, 0, 12, 0));
        setCenter(table);

        // 4. Bottom Studio Action Dock
        HBox btnRow = new HBox(8);
        btnRow.setAlignment(Pos.CENTER_LEFT);

        Button playMp4Btn = new Button("播放录像");
        playMp4Btn.setGraphic(UiIcons.stroke(UiIcons.PLAY, 14, "#FFFFFF"));
        playMp4Btn.getStyleClass().add("btn-primary");
        playMp4Btn.setOnAction(e -> {
            MeetingRecord rec = requireSelected();
            if (rec != null) {
                UiDialogs.openLocalFile(rec.getVideoPath(), "该会议未生成 MP4 视频文件（可能处于无 FFmpeg 降级模式）。");
            }
        });

        Button playWavBtn = new Button("播放音频");
        playWavBtn.setGraphic(UiIcons.stroke(UiIcons.VOLUME, 14, "#4F4E4A"));
        playWavBtn.getStyleClass().add("btn-secondary");
        playWavBtn.setOnAction(e -> {
            MeetingRecord rec = requireSelected();
            if (rec != null) {
                UiDialogs.openLocalFile(rec.getAudioPath(), "该会议未找到本地 WAV 音频文件。");
            }
        });

        Button openDirBtn = new Button("打开目录");
        openDirBtn.setGraphic(UiIcons.stroke(UiIcons.FOLDER, 14, "#4F4E4A"));
        openDirBtn.getStyleClass().add("btn-secondary");
        openDirBtn.setOnAction(e -> {
            MeetingRecord rec = requireSelected();
            if (rec != null) {
                String path = rec.getVideoPath() != null ? rec.getVideoPath() : rec.getAudioPath();
                UiDialogs.openParentFolder(path);
            }
        });

        Button reTranscribeBtn = new Button("重新 Whisper 转录");
        reTranscribeBtn.setGraphic(UiIcons.stroke(UiIcons.SPARKLES, 14, "#FFFFFF"));
        reTranscribeBtn.getStyleClass().add("btn-success");
        reTranscribeBtn.disableProperty().bind(spinner.visibleProperty());
        reTranscribeBtn.setOnAction(e -> reTranscribeSelected());

        Button viewMinutesBtn = new Button("查看纪要");
        viewMinutesBtn.setGraphic(UiIcons.stroke(UiIcons.FILE_TEXT, 14, "#4F4E4A"));
        viewMinutesBtn.getStyleClass().add("btn-secondary");
        viewMinutesBtn.setOnAction(e -> {
            MeetingRecord rec = requireSelected();
            if (rec != null && onJumpToMinutes != null) {
                onJumpToMinutes.accept(rec.getId());
            }
        });

        for (Button b : new Button[]{playMp4Btn, playWavBtn, openDirBtn, reTranscribeBtn, viewMinutesBtn}) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        Region btnSpacer = new Region();
        HBox.setHgrow(btnSpacer, Priority.ALWAYS);
        btnRow.getChildren().addAll(playMp4Btn, playWavBtn, openDirBtn, btnSpacer, reTranscribeBtn, viewMinutesBtn);

        spinner.setMinSize(16, 16);
        spinner.setPrefSize(16, 16);
        spinner.setMaxSize(16, 16);
        spinner.setVisible(false);
        spinner.setManaged(false);

        Circle readyDot = UiIcons.dot(3.5, "#2F6F56");
        readyDot.visibleProperty().bind(spinner.visibleProperty().not());
        readyDot.managedProperty().bind(readyDot.visibleProperty());

        statusLabel.getStyleClass().add("muted-text");
        statusLabel.setMinWidth(0);
        HBox.setHgrow(statusLabel, Priority.ALWAYS);

        HBox statusStrip = new HBox(8, spinner, readyDot, statusLabel);
        statusStrip.setAlignment(Pos.CENTER_LEFT);

        Region dockDiv = new Region();
        dockDiv.getStyleClass().add("hairline-divider");

        VBox actionDock = new VBox(8, btnRow, dockDiv, statusStrip);
        actionDock.getStyleClass().add("toolbar-card");
        setBottom(actionDock);
    }

    private VBox buildMetricCard(String titleText, Label valueLabel, Label subLabel,
                                 String iconPath, String iconHex, String badgeClass) {
        StackPane iconBadge = new StackPane(UiIcons.stroke(iconPath, 14, iconHex));
        iconBadge.getStyleClass().addAll("kpi-icon-badge-sm", badgeClass);

        Label titleLbl = new Label(titleText);
        titleLbl.getStyleClass().add("kpi-label");
        titleLbl.setMinWidth(0);

        HBox head = new HBox(8, iconBadge, titleLbl);
        head.setAlignment(Pos.CENTER_LEFT);

        valueLabel.getStyleClass().add("kpi-value-compact");
        valueLabel.setMinWidth(0);

        subLabel.getStyleClass().add("dim-text");
        subLabel.setMinWidth(0);

        VBox card = new VBox(3, head, valueLabel, subLabel);
        card.getStyleClass().add("kpi-card-compact");
        card.setMinWidth(0);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    public void refreshData() {
        AbstractUser user = SessionContext.getInstance().getCurrentUser();
        allMeetings = meetingService.listMeetings(user);
        meetingIdsWithMinutes = minutesService.findMeetingIdsWithMinutes(user);
        updateMetrics(allMeetings);
        applyFilter();
    }

    private void applyFilter() {
        String query = filterField.getText() == null ? "" : filterField.getText().trim().toLowerCase(Locale.ROOT);
        String selectedMode = modeFilterCombo.getValue();
        boolean filterByMode = selectedMode != null && !MODE_ALL.equals(selectedMode);

        List<MeetingRecord> filtered = new ArrayList<>();
        for (MeetingRecord rec : allMeetings) {
            if (filterByMode && !matchesMode(rec.getCaptureMode(), selectedMode)) {
                continue;
            }
            if (!query.isEmpty()) {
                String title = rec.getTitle() == null ? "" : rec.getTitle().toLowerCase(Locale.ROOT);
                String code = rec.getMeetingCode() == null ? "" : rec.getMeetingCode().toLowerCase(Locale.ROOT);
                String modeDesc = formatCaptureMode(rec.getCaptureMode()).toLowerCase(Locale.ROOT);
                if (!title.contains(query) && !code.contains(query) && !modeDesc.contains(query)) {
                    continue;
                }
            }
            filtered.add(rec);
        }

        table.setItems(FXCollections.observableArrayList(filtered));
        totalMeetingsSub.setText(filtered.size() == allMeetings.size()
                ? "全部归档已加载"
                : "筛选命中 " + filtered.size() + " / " + allMeetings.size() + " 场");
        if (!filtered.isEmpty()) {
            table.getSelectionModel().selectFirst();
        }
    }

    private void updateMetrics(List<MeetingRecord> records) {
        int total = records.size();
        int totalSec = 0;
        int mp4Count = 0;
        int wavCount = 0;
        int intactCount = 0;
        int withMinutes = 0;

        for (MeetingRecord rec : records) {
            totalSec += Math.max(0, rec.getDurationSec());
            boolean hasMp4 = fileExists(rec.getVideoPath());
            boolean hasWav = fileExists(rec.getAudioPath());
            if (hasMp4) {
                mp4Count++;
            }
            if (hasWav) {
                wavCount++;
            }
            if (hasMp4 || hasWav) {
                intactCount++;
            }
            if (rec.getId() != null && meetingIdsWithMinutes.contains(rec.getId())) {
                withMinutes++;
            }
        }

        totalMeetingsVal.setText(total + " 场");
        totalDurationVal.setText(formatTotalDuration(totalSec));
        int avgSec = total > 0 ? totalSec / total : 0;
        totalDurationSub.setText("平均 " + formatDuration(avgSec) + " / 场");

        int integrityPct = total > 0 ? (int) Math.round(intactCount * 100.0 / total) : 0;
        mediaIntegrityVal.setText(integrityPct + "%");
        mediaIntegritySub.setText("MP4 " + mp4Count + " · WAV " + wavCount);

        int minutesPct = total > 0 ? (int) Math.round(withMinutes * 100.0 / total) : 0;
        generatedMinutesVal.setText(withMinutes + " / " + total);
        generatedMinutesSub.setText("纪要覆盖率 " + minutesPct + "%");
    }

    private void reTranscribeSelected() {
        MeetingRecord rec = requireSelected();
        if (rec == null) {
            return;
        }
        if (minutesService.findByMeetingId(rec.getId()).isPresent()
                && !UiDialogs.confirm("确认重新转录", "将先把原纪要备份至导出目录的 history 文件夹，再用新转录结果更新正文。是否继续？")) {
            return;
        }
        String mode = engineCombo.getValue();
        spinner.setVisible(true);
        spinner.setManaged(true);
        statusLabel.setText("正在通过 " + mode + " 转录会议 [" + rec.getMeetingCode() + "]...");

        Task<MinutesService.MinutesTranscriptionOutcome> task = new Task<MinutesService.MinutesTranscriptionOutcome>() {
            @Override
            protected MinutesService.MinutesTranscriptionOutcome call() throws Exception {
                return minutesService.transcribeAndSave(rec, mode);
            }
        };
        task.setOnSucceeded(e -> {
            spinner.setVisible(false);
            spinner.setManaged(false);
            MinutesService.MinutesTranscriptionOutcome outcome = task.getValue();
            statusLabel.setText("转录完成：" + outcome.getNotice());
            refreshData();
            UiDialogs.showInfo("转录成功", outcome.getNotice());
            if (onJumpToMinutes != null) {
                onJumpToMinutes.accept(rec.getId());
            }
        });
        task.setOnFailed(e -> {
            spinner.setVisible(false);
            spinner.setManaged(false);
            Throwable ex = task.getException();
            statusLabel.setText("转录失败：" + ex.getMessage());
            UiDialogs.showError("Whisper 转录失败", ex.getMessage());
        });
        Thread t = new Thread(task, "retranscribe-worker");
        t.setDaemon(true);
        t.start();
    }

    private MeetingRecord requireSelected() {
        MeetingRecord rec = table.getSelectionModel().getSelectedItem();
        if (rec == null) {
            UiDialogs.showWarn("未选择记录", "请先在表格中选择一条历史会议记录。");
        }
        return rec;
    }

    private static boolean matchesMode(String rawMode, String filterMode) {
        if (rawMode == null) {
            return false;
        }
        if (filterMode.equals(rawMode)) {
            return true;
        }
        if ("SCREEN_CAM_SILENT".equals(filterMode) && "SCREEN_CAM".equals(rawMode)) {
            return true;
        }
        return "SCREEN_SILENT".equals(filterMode) && "SCREEN_ONLY".equals(rawMode);
    }

    private static boolean fileExists(String path) {
        return path != null && !path.isBlank() && Files.exists(Paths.get(path));
    }

    private static String formatDuration(int seconds) {
        if (seconds < 60) {
            return seconds + " 秒";
        }
        int mins = seconds / 60;
        int rem = seconds % 60;
        return String.format("%02d:%02d", mins, rem);
    }

    private static String formatTotalDuration(int seconds) {
        if (seconds <= 0) {
            return "00:00";
        }
        int hours = seconds / 3600;
        int mins = (seconds % 3600) / 60;
        int rem = seconds % 60;
        if (hours > 0) {
            return String.format("%dh %02dm", hours, mins);
        }
        return String.format("%02d:%02d", mins, rem);
    }

    private static String formatCaptureMode(String raw) {
        if (raw == null) {
            return "-";
        }
        if ("SCREEN_CAM_MIC".equals(raw)) {
            return "屏 · 摄 · 麦全通道";
        }
        if ("SCREEN_MIC".equals(raw)) {
            return "屏幕 · 麦克风";
        }
        if ("SCREEN_CAM_SILENT".equals(raw) || "SCREEN_CAM".equals(raw)) {
            return "屏幕 · 摄像头(静音)";
        }
        if ("SCREEN_SILENT".equals(raw) || "SCREEN_ONLY".equals(raw)) {
            return "纯屏幕采集";
        }
        if ("SIMULATED_FALLBACK".equals(raw)) {
            return "离线仿真降级";
        }
        return raw;
    }
}
