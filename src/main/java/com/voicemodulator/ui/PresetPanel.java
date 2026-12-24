package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;

/** Left column: searchable list of voices; clicking one makes it the active voice. */
final class PresetPanel extends VBox {

    private final VoiceModulatorCore core;
    private final TextField search = new TextField();
    private final ComboBox<VoiceCategory> category = new ComboBox<>();
    private final ToggleButton favoritesOnly = new ToggleButton("★");
    private final ListView<VoicePreset> list = new ListView<>();
    private final Button edit = new Button("Изменить");
    private final Button duplicate = new Button("Копия");
    private final Button delete = new Button("Удалить");

    private Set<Long> favorites = Set.of();
    private Long activePresetId;
    private boolean refreshing;
    private Long pickedInList; // the user just clicked this one: it's on screen, don't scroll to it

    PresetPanel(VoiceModulatorCore core) {
        this.core = core;
        getStyleClass().addAll("panel", "preset-panel");
        setSpacing(10);

        Label title = Ui.display(new Label("ГОЛОСА"));
        title.getStyleClass().add("panel-title");

        search.setPromptText("Найти голос…");
        search.getStyleClass().add("search");
        search.textProperty().addListener((obs, o, n) -> refresh());

        category.getItems().add(null);
        category.getItems().addAll(Arrays.asList(VoiceCategory.values()));
        category.setMaxWidth(Double.MAX_VALUE);
        category.setButtonCell(new CategoryCell());
        category.setCellFactory(lv -> new CategoryCell());
        category.valueProperty().addListener((obs, o, n) -> refresh());
        HBox.setHgrow(category, Priority.ALWAYS);

        favoritesOnly.setTooltip(new Tooltip("Только избранные"));
        favoritesOnly.getStyleClass().add("star-toggle");
        favoritesOnly.selectedProperty().addListener((obs, o, n) -> refresh());

        HBox filters = new HBox(6, category, favoritesOnly);

        list.setCellFactory(lv -> new PresetCell());
        list.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            updateButtons(n);
            if (!refreshing && n != null && !Objects.equals(n.getId(), activePresetId)) {
                pickedInList = n.getId();
                Ui.attempt(window(), "Не удалось выбрать голос", () -> core.audio().selectPreset(n.getId()));
            }
        });
        VBox.setVgrow(list, Priority.ALWAYS);

        Button clean = new Button("Без эффекта");
        clean.setTooltip(new Tooltip("Обычный голос, без обработки"));
        clean.setMaxWidth(Double.MAX_VALUE);
        clean.setOnAction(e -> Ui.attempt(window(), "Не удалось сбросить голос",
                () -> core.audio().selectPreset(null)));

        Button create = new Button("+ Новый");
        create.getStyleClass().add("accent");
        create.setOnAction(e -> createPreset());
        edit.setOnAction(e -> editSelected());
        duplicate.setOnAction(e -> duplicateSelected());
        delete.setOnAction(e -> deleteSelected());
        HBox top = new HBox(6, clean, create);
        HBox.setHgrow(clean, Priority.ALWAYS);
        HBox actions = new HBox(6, edit, duplicate, delete);
        for (Button b : new Button[]{edit, duplicate, delete}) {
            b.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(b, Priority.ALWAYS);
        }
        actions.getStyleClass().add("preset-actions");

        getChildren().addAll(title, search, filters, list, top, actions);
        updateButtons(null);
    }

    /** Reloads the list from the database, keeping the active preset selected. */
    void refresh() {
        long profileId = core.profiles().getActiveProfile().getId();
        favorites = core.voiceCatalog().favoriteIds(profileId);
        activePresetId = core.voiceCatalog().getActivePreset(profileId).map(VoicePreset::getId).orElse(null);
        String text = search.getText() == null || search.getText().isBlank() ? null : search.getText().strip();

        refreshing = true;
        try {
            list.getItems().setAll(core.voiceCatalog().search(profileId, text, category.getValue(),
                    favoritesOnly.isSelected()));
            list.getSelectionModel().clearSelection();
            list.getItems().stream().filter(p -> Objects.equals(p.getId(), activePresetId)).findFirst()
                    .ifPresent(p -> {
                        list.getSelectionModel().select(p);
                        if (!Objects.equals(p.getId(), pickedInList)) {
                            list.scrollTo(p);
                        }
                    });
            pickedInList = null;
        } finally {
            refreshing = false;
        }
        list.refresh();
        updateButtons(list.getSelectionModel().getSelectedItem());
    }

    private void updateButtons(VoicePreset selected) {
        boolean custom = selected != null && !selected.isBuiltIn();
        edit.setDisable(!custom);
        delete.setDisable(!custom);
        duplicate.setDisable(selected == null);
    }

    private void createPreset() {
        new PresetEditorDialog(window(), "Новый голос", null, preview()).showAndWait().ifPresent(draft ->
                Ui.attempt(window(), "Не удалось создать голос", () -> {
                    long profileId = profileId();
                    VoicePreset created = core.voiceCatalog().createCustomPreset(profileId, draft);
                    core.audio().selectPreset(created.getId());
                }));
        refresh();
    }

    private void editSelected() {
        VoicePreset p = list.getSelectionModel().getSelectedItem();
        if (p == null || p.isBuiltIn()) {
            return;
        }
        new PresetEditorDialog(window(), "Изменить голос", p, preview()).showAndWait().ifPresent(changes ->
                Ui.attempt(window(), "Не удалось сохранить голос",
                        () -> core.voiceCatalog().updateCustomPreset(profileId(), p.getId(), changes)));
        refresh();
    }

    private void duplicateSelected() {
        VoicePreset p = list.getSelectionModel().getSelectedItem();
        if (p == null) {
            return;
        }
        Ui.attempt(window(), "Не удалось скопировать голос", () -> {
            VoicePreset copy = core.voiceCatalog().duplicatePreset(profileId(), p.getId(), uniqueCopyName(p.getName()));
            core.audio().selectPreset(copy.getId());
        });
        refresh();
    }

    private void deleteSelected() {
        VoicePreset p = list.getSelectionModel().getSelectedItem();
        if (p == null || p.isBuiltIn() || !Ui.confirm(window(), "Удалить голос «" + p.getName() + "»?")) {
            return;
        }
        Ui.attempt(window(), "Не удалось удалить голос",
                () -> core.voiceCatalog().deleteCustomPreset(profileId(), p.getId()));
        refresh();
    }

    private String uniqueCopyName(String base) {
        Set<String> taken = new java.util.HashSet<>();
        core.voiceCatalog().listAvailable(profileId()).forEach(v -> taken.add(v.getName()));
        String name = base + " (копия)";
        for (int i = 2; taken.contains(name); i++) {
            name = base + " (копия " + i + ")";
        }
        return name;
    }

    /** Plays drafts with the last voice-check recording, or null if nothing was recorded yet. */
    private java.util.function.Consumer<VoicePreset> preview() {
        return core.voiceCheck().lastRecording()
                .<java.util.function.Consumer<VoicePreset>>map(rec -> draft -> Ui.attempt(window(),
                        "Не удалось воспроизвести", () -> core.voiceCheck().playWith(rec, draft)))
                .orElse(null);
    }

    private long profileId() {
        return core.profiles().getActiveProfile().getId();
    }

    private Window window() {
        return getScene().getWindow();
    }

    private static final class CategoryCell extends ListCell<VoiceCategory> {
        @Override
        protected void updateItem(VoiceCategory item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty ? null : Ui.categoryName(item));
        }
    }

    private final class PresetCell extends ListCell<VoicePreset> {
        private final Label badge = new Label();
        private final Label name = new Label();
        private final Label meta = new Label();
        private final Button star = new Button();
        private final HBox root;

        PresetCell() {
            badge.getStyleClass().add("voice-badge");
            badge.setMinWidth(Region.USE_PREF_SIZE);
            name.getStyleClass().add("preset-name");
            meta.getStyleClass().add("preset-meta");
            star.getStyleClass().add("star");
            star.setFocusTraversable(false);
            star.setOnAction(e -> {
                VoicePreset p = getItem();
                if (p != null) {
                    Ui.attempt(window(), "Не удалось изменить избранное",
                            () -> core.voiceCatalog().toggleFavorite(profileId(), p.getId()));
                    refresh();
                }
            });
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            VBox text = new VBox(1, name, meta);
            text.setAlignment(Pos.CENTER_LEFT);
            root = new HBox(10, badge, text, spacer, star);
            root.setAlignment(Pos.CENTER_LEFT);
        }

        @Override
        protected void updateItem(VoicePreset p, boolean empty) {
            super.updateItem(p, empty);
            getStyleClass().remove("active-preset");
            if (empty || p == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            name.setText(p.getName());
            badge.setText(Ui.monogram(p.getName()));
            Ui.setNeon(badge, getIndex());
            meta.setText(Ui.categoryName(p.getCategory()) + (p.isBuiltIn() ? "" : " · свой"));
            boolean fav = favorites.contains(p.getId());
            star.setText(fav ? "★" : "☆");
            star.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("on"), fav);
            if (Objects.equals(p.getId(), activePresetId)) {
                getStyleClass().add("active-preset");
            }
            setTooltip(p.getDescription() == null ? null : new Tooltip(p.getDescription()));
            setText(null);
            setGraphic(root);
        }
    }
}
