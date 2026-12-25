package com.smartmeet.ui;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Global Ctrl+K Command Palette modal overlay with instant fuzzy/substring filtering
 * and keyboard-first Up/Down/Enter/Escape navigation.
 */
public class CommandPaletteOverlay extends StackPane {

    private final List<CommandAction> allCommands = new ArrayList<>();
    private final List<CommandAction> filteredCommands = new ArrayList<>();
    private final List<HBox> visibleRowNodes = new ArrayList<>();

    private final VBox modalBox = new VBox(0);
    private final TextField searchField = new TextField();
    private final Label countChip = new Label("0 项");
    private final VBox listContainer = new VBox(3) {
        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            if (open) {
                syncSelectionIndicatorImmediate();
            }
        }
    };
    private final Region selectionIndicator = new Region();
    private final Pane indicatorLayer = new Pane(selectionIndicator);
    private final StackPane listContentStack = new StackPane(indicatorLayer, listContainer);
    private final ScrollPane listScroll = new ScrollPane();
    private Timeline indicatorAnim;
    private boolean indicatorSnappedOnce;

    private int selectedIndex = -1;
    private boolean open;

    public CommandPaletteOverlay(List<CommandAction> initialCommands) {
        if (initialCommands != null) {
            allCommands.addAll(initialCommands);
        }
        buildUi();
        setVisible(false);
        setManaged(false);
    }

    public void setCommands(List<CommandAction> commands) {
        allCommands.clear();
        if (commands != null) {
            allCommands.addAll(commands);
        }
        if (open) {
            applyFilter(searchField.getText());
        }
    }

    private void buildUi() {
        getStyleClass().add("cmd-backdrop");
        setAlignment(Pos.TOP_CENTER);

        // Close when clicking translucent backdrop outside modal card
        setOnMousePressed(e -> {
            if (e.getTarget() == this) {
                close();
                e.consume();
            }
        });

        modalBox.getStyleClass().add("cmd-modal");
        modalBox.setPrefWidth(568);
        modalBox.setMaxWidth(580);
        modalBox.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(modalBox, Pos.TOP_CENTER);
        StackPane.setMargin(modalBox, new Insets(56, 24, 24, 24));

        // Top Search Bar
        HBox searchBar = new HBox(10);
        searchBar.getStyleClass().add("cmd-search-bar");
        searchBar.setAlignment(Pos.CENTER_LEFT);

        searchField.getStyleClass().add("cmd-search-input");
        searchField.setPromptText("输入命令、模块或关键词（如：会议、纪要、OOP）...");
        HBox.setHgrow(searchField, Priority.ALWAYS);

        countChip.getStyleClass().add("chip-slate");
        countChip.setMinWidth(Region.USE_PREF_SIZE);

        Label escBtn = new Label("Esc");
        escBtn.getStyleClass().addAll("kbd-cap", "cmd-esc-cap");
        escBtn.setMinWidth(Region.USE_PREF_SIZE);
        escBtn.setOnMouseClicked(e -> {
            close();
            e.consume();
        });

        searchBar.getChildren().addAll(
                UiIcons.stroke(UiIcons.SEARCH, 16, "#C96442"),
                searchField,
                countChip,
                escBtn
        );

        // Scrollable Command List with Motion Primitives sliding selection indicator
        selectionIndicator.getStyleClass().add("cmd-selection-indicator");
        selectionIndicator.setManaged(false);
        selectionIndicator.setMouseTransparent(true);
        selectionIndicator.setVisible(false);
        indicatorLayer.setMouseTransparent(true);

        listContainer.setPadding(new Insets(6, 14, 10, 10));
        listContainer.layoutBoundsProperty().addListener((obs, o, n) -> {
            if (open) {
                Platform.runLater(this::syncSelectionIndicator);
            }
        });
        listScroll.setContent(listContentStack);
        listScroll.setFitToWidth(true);
        listScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        listScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        listScroll.setPrefViewportHeight(394);
        listScroll.setMaxHeight(398);

        // Bottom Keycap Hint Strip
        HBox footer = new HBox(12);
        footer.getStyleClass().add("cmd-footer");
        footer.setAlignment(Pos.CENTER_LEFT);

        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);

        Label engineBadge = new Label("SmartMeet Command Engine");
        engineBadge.getStyleClass().add("cmd-footer-hint");

        footer.getChildren().addAll(
                keyHint("↑↓", "选择"),
                keyHint("Enter", "执行"),
                keyHint("Esc", "关闭"),
                footerSpacer,
                UiIcons.dot(3.2, "#C96442"),
                engineBadge
        );

        modalBox.getChildren().addAll(searchBar, listScroll, footer);
        getChildren().add(modalBox);

        // Reactive filtering + keyboard navigation
        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilter(newVal));

        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (!open) {
                return;
            }
            if (e.getCode() == KeyCode.ESCAPE) {
                close();
                e.consume();
            } else if (e.getCode() == KeyCode.DOWN) {
                moveSelection(1);
                e.consume();
            } else if (e.getCode() == KeyCode.UP) {
                moveSelection(-1);
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                executeSelected();
                e.consume();
            }
        });
    }

    private HBox keyHint(String key, String action) {
        Label cap = new Label(key);
        cap.getStyleClass().add("kbd-cap");
        Label txt = new Label(action);
        txt.getStyleClass().add("cmd-footer-hint");
        HBox pair = new HBox(5, cap, txt);
        pair.setAlignment(Pos.CENTER_LEFT);
        return pair;
    }

    public void open() {
        openWithQuery("");
    }

    public void openWithQuery(String initialQuery) {
        open = true;
        String q = initialQuery != null ? initialQuery : "";
        searchField.setText(q);
        applyFilter(q);

        setManaged(true);
        setVisible(true);
        toFront();

        // Animate UI crisp scale + fade + gentle rise entrance
        setOpacity(0.92);
        modalBox.setScaleX(0.97);
        modalBox.setScaleY(0.97);
        modalBox.setTranslateY(10.0);
        Timeline enterTl = new Timeline(
                new KeyFrame(Duration.millis(210),
                        new KeyValue(opacityProperty(), 1.0, StudioMotion.EASE_SWISS),
                        new KeyValue(modalBox.scaleXProperty(), 1.0, StudioMotion.EASE_SWISS),
                        new KeyValue(modalBox.scaleYProperty(), 1.0, StudioMotion.EASE_SWISS),
                        new KeyValue(modalBox.translateYProperty(), 0.0, StudioMotion.EASE_SWISS))
        );
        enterTl.setOnFinished(e -> {
            setOpacity(1.0);
            modalBox.setScaleX(1.0);
            modalBox.setScaleY(1.0);
            modalBox.setTranslateY(0.0);
        });
        enterTl.play();

        Platform.runLater(() -> {
            modalBox.applyCss();
            modalBox.layout();
            syncSelectionIndicator();
            searchField.requestFocus();
            searchField.positionCaret(searchField.getText().length());
        });
    }

    public void close() {
        if (!open) {
            return;
        }
        open = false;
        setVisible(false);
        setManaged(false);
    }

    public boolean isOpen() {
        return open;
    }

    private void applyFilter(String rawQuery) {
        filteredCommands.clear();
        visibleRowNodes.clear();
        listContainer.getChildren().clear();

        for (CommandAction cmd : allCommands) {
            if (matchesQuery(cmd, rawQuery)) {
                filteredCommands.add(cmd);
            }
        }
        countChip.setText(filteredCommands.size() + " 项");

        if (filteredCommands.isEmpty()) {
            selectedIndex = -1;
            VBox empty = new VBox(8,
                    UiIcons.stroke(UiIcons.SEARCH, 22, "#A09D92"),
                    styledLabel("未找到匹配命令", "placeholder-title"),
                    styledLabel("试试输入：会议、纪要、历史、会员、看板、OOP 或刷新", "placeholder-text")
            );
            empty.setAlignment(Pos.CENTER);
            empty.setPadding(new Insets(38, 16, 38, 16));
            listContainer.getChildren().add(empty);
            return;
        }

        // Preserve category grouping in original registration order and align filteredCommands with visual row order
        Map<String, List<CommandAction>> grouped = new LinkedHashMap<>();
        for (CommandAction cmd : filteredCommands) {
            grouped.computeIfAbsent(cmd.getCategory(), k -> new ArrayList<>()).add(cmd);
        }
        filteredCommands.clear();

        for (Map.Entry<String, List<CommandAction>> entry : grouped.entrySet()) {
            Label header = new Label(entry.getKey());
            header.getStyleClass().add("cmd-section-header");
            listContainer.getChildren().add(header);

            for (CommandAction cmd : entry.getValue()) {
                int visualIndex = filteredCommands.size();
                filteredCommands.add(cmd);
                HBox row = buildCommandRow(cmd, visualIndex);
                visibleRowNodes.add(row);
                listContainer.getChildren().add(row);
            }
        }

        selectedIndex = 0;
        indicatorSnappedOnce = false;
        refreshSelectionVisuals();
        listScroll.setVvalue(0);
    }

    private HBox buildCommandRow(CommandAction cmd, int index) {
        StackPane iconBox = new StackPane(UiIcons.stroke(cmd.getIconPath(), 15, cmd.getIconColor()));
        iconBox.getStyleClass().add("cmd-item-icon-box");

        Label title = new Label(cmd.getTitle());
        title.getStyleClass().add("cmd-item-title");
        Label desc = new Label(cmd.getSubtitle());
        desc.getStyleClass().add("cmd-item-desc");
        VBox texts = new VBox(1, title, desc);
        texts.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(texts, Priority.ALWAYS);

        HBox row = new HBox(11, iconBox, texts);
        row.getStyleClass().add("cmd-item");
        row.setAlignment(Pos.CENTER_LEFT);

        if (cmd.getShortcutBadge() != null && !cmd.getShortcutBadge().isBlank()) {
            Label badge = new Label(cmd.getShortcutBadge());
            badge.getStyleClass().add("kbd-cap");
            badge.setMinWidth(Region.USE_PREF_SIZE);
            row.getChildren().add(badge);
        }

        row.setOnMouseEntered(e -> {
            if (selectedIndex != index) {
                selectedIndex = index;
                refreshSelectionVisuals();
            }
        });
        row.setOnMouseClicked(e -> {
            selectedIndex = index;
            executeSelected();
            e.consume();
        });
        return row;
    }

    private void moveSelection(int delta) {
        if (filteredCommands.isEmpty()) {
            return;
        }
        int n = filteredCommands.size();
        selectedIndex = (selectedIndex + delta + n) % n;
        refreshSelectionVisuals();
        ensureSelectedVisible();
    }

    private void refreshSelectionVisuals() {
        for (int i = 0; i < visibleRowNodes.size(); i++) {
            HBox row = visibleRowNodes.get(i);
            if (i == selectedIndex) {
                if (!row.getStyleClass().contains("cmd-item-selected")) {
                    row.getStyleClass().add("cmd-item-selected");
                }
            } else {
                row.getStyleClass().remove("cmd-item-selected");
            }
        }
        Platform.runLater(this::syncSelectionIndicator);
    }

    private void syncSelectionIndicator() {
        if (!open || selectedIndex < 0 || selectedIndex >= visibleRowNodes.size()) {
            selectionIndicator.setVisible(false);
            return;
        }
        HBox row = visibleRowNodes.get(selectedIndex);
        double tx = listContainer.getPadding().getLeft();
        double tw = Math.max(0, listContainer.getWidth() - tx - listContainer.getPadding().getRight());
        double ty = row.getLayoutY();
        double th = row.getHeight();
        if (tw <= 10 || th <= 1) {
            return;
        }
        selectionIndicator.setVisible(true);
        if (!indicatorSnappedOnce) {
            applyIndicatorRect(tx, ty, tw, th);
            indicatorSnappedOnce = true;
            return;
        }
        if (indicatorAnim != null) {
            indicatorAnim.stop();
        }
        indicatorAnim = new Timeline(
                new KeyFrame(Duration.millis(170),
                        new KeyValue(selectionIndicator.layoutXProperty(), tx, StudioMotion.EASE_SWISS),
                        new KeyValue(selectionIndicator.layoutYProperty(), ty, StudioMotion.EASE_SWISS),
                        new KeyValue(selectionIndicator.prefWidthProperty(), tw, StudioMotion.EASE_SWISS),
                        new KeyValue(selectionIndicator.minWidthProperty(), tw, StudioMotion.EASE_SWISS),
                        new KeyValue(selectionIndicator.maxWidthProperty(), tw, StudioMotion.EASE_SWISS),
                        new KeyValue(selectionIndicator.prefHeightProperty(), th, StudioMotion.EASE_SWISS),
                        new KeyValue(selectionIndicator.minHeightProperty(), th, StudioMotion.EASE_SWISS),
                        new KeyValue(selectionIndicator.maxHeightProperty(), th, StudioMotion.EASE_SWISS))
        );
        indicatorAnim.play();
    }

    private void syncSelectionIndicatorImmediate() {
        if (!open || selectedIndex < 0 || selectedIndex >= visibleRowNodes.size()) {
            selectionIndicator.setVisible(false);
            return;
        }
        if (indicatorAnim != null && indicatorAnim.getStatus() == javafx.animation.Animation.Status.RUNNING) {
            return;
        }
        HBox row = visibleRowNodes.get(selectedIndex);
        double tx = listContainer.getPadding().getLeft();
        double tw = Math.max(0, listContainer.getWidth() - tx - listContainer.getPadding().getRight());
        double ty = row.getLayoutY();
        double th = row.getHeight();
        if (tw <= 10 || th <= 1) {
            return;
        }
        selectionIndicator.setVisible(true);
        applyIndicatorRect(tx, ty, tw, th);
        indicatorSnappedOnce = true;
    }

    private void applyIndicatorRect(double x, double y, double w, double h) {
        selectionIndicator.setPrefSize(w, h);
        selectionIndicator.setMinSize(w, h);
        selectionIndicator.setMaxSize(w, h);
        selectionIndicator.resizeRelocate(x, y, w, h);
    }

    private void ensureSelectedVisible() {
        if (selectedIndex < 0 || selectedIndex >= visibleRowNodes.size()) {
            return;
        }
        Node target = visibleRowNodes.get(selectedIndex);
        double contentH = listContainer.getHeight();
        double viewportH = listScroll.getViewportBounds().getHeight();
        if (contentH <= viewportH || contentH <= 0) {
            return;
        }
        double minY = target.getBoundsInParent().getMinY();
        double maxY = target.getBoundsInParent().getMaxY();
        double scrollRange = contentH - viewportH;
        double currentTop = listScroll.getVvalue() * scrollRange;
        double currentBottom = currentTop + viewportH;
        if (minY < currentTop) {
            listScroll.setVvalue(Math.max(0.0, minY / scrollRange));
        } else if (maxY > currentBottom) {
            listScroll.setVvalue(Math.min(1.0, (maxY - viewportH) / scrollRange));
        }
    }

    private void executeSelected() {
        if (selectedIndex < 0 || selectedIndex >= filteredCommands.size()) {
            return;
        }
        CommandAction chosen = filteredCommands.get(selectedIndex);
        close();
        if (chosen.getAction() != null) {
            Platform.runLater(chosen.getAction());
        }
    }

    private static Label styledLabel(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        return l;
    }

    /**
     * Pure fuzzy + multi-token substring matcher for instant command palette filtering.
     */
    static boolean matchesQuery(CommandAction action, String rawQuery) {
        if (action == null) {
            return false;
        }
        if (rawQuery == null || rawQuery.trim().isEmpty()) {
            return true;
        }
        String haystack = (action.getTitle() + " " + action.getSubtitle() + " "
                + action.getCategory() + " " + action.getKeywords()).toLowerCase(Locale.ROOT);
        String[] tokens = rawQuery.trim().toLowerCase(Locale.ROOT).split("\\s+");
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            if (!haystack.contains(token) && !isSubsequence(token, haystack)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSubsequence(String needle, String haystack) {
        int ni = 0;
        for (int hi = 0; hi < haystack.length() && ni < needle.length(); hi++) {
            if (haystack.charAt(hi) == needle.charAt(ni)) {
                ni++;
            }
        }
        return ni == needle.length();
    }

    /**
     * Immutable command palette action descriptor.
     */
    public static final class CommandAction {
        private final String id;
        private final String category;
        private final String title;
        private final String subtitle;
        private final String keywords;
        private final String iconPath;
        private final String iconColor;
        private final String shortcutBadge;
        private final Runnable action;

        public CommandAction(String id, String category, String title, String subtitle, String keywords,
                             String iconPath, String iconColor, String shortcutBadge, Runnable action) {
            this.id = id;
            this.category = category;
            this.title = title;
            this.subtitle = subtitle;
            this.keywords = keywords != null ? keywords : "";
            this.iconPath = iconPath;
            this.iconColor = iconColor;
            this.shortcutBadge = shortcutBadge;
            this.action = action;
        }

        public String getId() {
            return id;
        }

        public String getCategory() {
            return category;
        }

        public String getTitle() {
            return title;
        }

        public String getSubtitle() {
            return subtitle;
        }

        public String getKeywords() {
            return keywords;
        }

        public String getIconPath() {
            return iconPath;
        }

        public String getIconColor() {
            return iconColor;
        }

        public String getShortcutBadge() {
            return shortcutBadge;
        }

        public Runnable getAction() {
            return action;
        }
    }
}
