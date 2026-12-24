package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.service.SoundboardService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** Right column: soundboard buttons. Click plays; right-click edits. */
final class SoundboardPanel extends VBox {

    private final VoiceModulatorCore core;
    private final Consumer<String> status;
    private final FlowPane buttons = new FlowPane(8, 8);
    private final Label empty = new Label("Пока пусто.\nПеретащите сюда звуки или нажмите «+ Звук».\n"
            + SoundboardService.SUPPORTED_FORMATS_TEXT);
    private File lastDirectory;

    SoundboardPanel(VoiceModulatorCore core, Consumer<String> status) {
        this.core = core;
        this.status = status;
        getStyleClass().addAll("panel", "soundboard-panel");
        setSpacing(10);

        Label title = Ui.display(new Label("ЗВУКИ"));
        title.getStyleClass().add("panel-title");

        Button add = new Button("+ Звук");
        add.getStyleClass().add("lime");
        add.setOnAction(e -> addSounds());
        Button stop = new Button("Остановить все звуки");
        stop.getStyleClass().add("danger");
        stop.setMaxWidth(Double.MAX_VALUE);
        stop.setOnAction(e -> {
            core.audio().stopAllSounds();
            status.accept("Звуки остановлены");
        });
        javafx.scene.layout.Region gap = new javafx.scene.layout.Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox header = new HBox(8, title, gap, add);
        header.setAlignment(Pos.CENTER_LEFT);

        empty.getStyleClass().add("hint");
        buttons.setPadding(new Insets(2));
        ScrollPane scroll = new ScrollPane(new VBox(buttons, empty));
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("sound-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Label hint = new Label("Правый клик по звуку — переименовать, горячая клавиша, громкость, удалить.");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);

        getChildren().addAll(header, scroll, stop, hint);
        setupDragAndDrop();
    }

    /** Dropping audio files anywhere on the column adds them; the column is highlighted while dragging over it. */
    private void setupDragAndDrop() {
        setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
            }
            e.consume();
        });
        setOnDragEntered(e -> {
            if (e.getDragboard().hasFiles()) {
                pseudoClassStateChanged(DROP, true);
            }
        });
        setOnDragExited(e -> pseudoClassStateChanged(DROP, false));
        setOnDragDropped(e -> {
            boolean ok = e.getDragboard().hasFiles();
            if (ok) {
                List<File> files = e.getDragboard().getFiles();
                // let the drag finish first, so Explorer isn't blocked by our dialogs
                javafx.application.Platform.runLater(() -> addFiles(files));
            }
            pseudoClassStateChanged(DROP, false);
            e.setDropCompleted(ok);
            e.consume();
        });
    }

    private static final javafx.css.PseudoClass DROP = javafx.css.PseudoClass.getPseudoClass("drop");

    void refresh() {
        List<SoundboardItem> items = core.soundboard().listSounds(profileId());
        buttons.getChildren().clear();
        for (int i = 0; i < items.size(); i++) {
            Button b = soundButton(items.get(i));
            Ui.setNeon(b, i);
            buttons.getChildren().add(b);
        }
        empty.setVisible(items.isEmpty());
        empty.setManaged(items.isEmpty());
    }

    /** Plays the active profile's sound bound to the hotkey; returns true if there was one. */
    boolean playHotkey(String hotkey) {
        try {
            return core.audio().playSoundByHotkey(hotkey).map(h -> {
                status.accept("▶ " + h.label());
                return true;
            }).orElse(false);
        } catch (RuntimeException e) {
            status.accept("Не удалось воспроизвести: " + e.getMessage());
            return true;
        }
    }

    private Button soundButton(SoundboardItem item) {
        Label name = new Label(item.getName());
        name.getStyleClass().add("sound-name");
        name.setWrapText(true);
        Label key = new Label(item.hasHotkey() ? item.getHotkey() : " ");
        key.getStyleClass().add("sound-key");
        VBox box = new VBox(4, name, key);
        box.setAlignment(Pos.CENTER_LEFT);

        Button b = new Button();
        b.setGraphic(box);
        b.getStyleClass().add("sound-button");
        b.setTooltip(new Tooltip(item.getFilePath() + "\nГромкость " + Ui.percent(item.getVolume())
                + " · проиграно " + item.getPlayCount() + " раз"));
        b.setOnAction(e -> play(item));

        MenuItem rename = new MenuItem("Переименовать…");
        rename.setOnAction(e -> rename(item));
        MenuItem hotkey = new MenuItem("Горячая клавиша…");
        hotkey.setOnAction(e -> assignHotkey(item));
        MenuItem volume = new MenuItem("Громкость…");
        volume.setOnAction(e -> changeVolume(item));
        MenuItem remove = new MenuItem("Удалить");
        remove.setOnAction(e -> remove(item));
        b.setContextMenu(new ContextMenu(rename, hotkey, volume, new SeparatorMenuItem(), remove));
        return b;
    }

    private void play(SoundboardItem item) {
        try {
            core.audio().playSound(item.getId());
            status.accept("▶ " + item.getName());
        } catch (RuntimeException e) {
            Ui.showError(window(), "Не удалось воспроизвести «" + item.getName() + "»", e);
        }
    }

    private void addSounds() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Добавить звуки");
        List<String> patterns = SoundboardService.SUPPORTED_EXTENSIONS.stream().sorted().map(ext -> "*." + ext).toList();
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Все аудио (" + SoundboardService.SUPPORTED_FORMATS_TEXT + ")", patterns),
                new FileChooser.ExtensionFilter("Все файлы", "*.*"));
        if (lastDirectory != null && lastDirectory.isDirectory()) {
            chooser.setInitialDirectory(lastDirectory);
        }
        List<File> files = chooser.showOpenMultipleDialog(window());
        if (files != null && !files.isEmpty()) {
            addFiles(files);
        }
    }

    /** Adds files (from the dialog or a drop); folders are scanned one level deep. Problems are listed in one dialog. */
    private void addFiles(List<File> dropped) {
        List<File> files = new java.util.ArrayList<>();
        for (File f : dropped) {
            if (f.isDirectory()) {
                File[] inside = f.listFiles(c -> c.isFile() && SoundboardService.isSupportedFile(c.getName()));
                if (inside != null) {
                    java.util.Arrays.sort(inside);
                    files.addAll(List.of(inside));
                }
            } else {
                files.add(f);
            }
        }
        if (files.isEmpty()) {
            status.accept("Нет подходящих звуков. Подходят: " + SoundboardService.SUPPORTED_FORMATS_TEXT);
            return;
        }
        lastDirectory = files.getFirst().getParentFile();
        int added = 0;
        List<String> problems = new java.util.ArrayList<>();
        for (File f : files) {
            String name = f.getName().replaceFirst("\\.[^.]+$", "");
            try {
                SoundboardService.checkSoundFile(f.getAbsolutePath());
                com.voicemodulator.audio.JavaSoundPlayer.probe(f.toPath());
                core.soundboard().addSound(profileId(), name, f.getAbsolutePath(), null, 1.0);
                added++;
            } catch (RuntimeException ex) {
                problems.add("• " + f.getName() + ": " + ex.getMessage());
            }
        }
        refresh();
        status.accept(added > 0 ? "Добавлено звуков: " + added : "Звуки не добавлены");
        if (!problems.isEmpty()) {
            javafx.scene.control.Alert alert = Ui.style(new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.WARNING), window());
            alert.getButtonTypes().setAll(Ui.OK);
            alert.setTitle("Добавление звуков");
            alert.setHeaderText(added > 0 ? "Добавлено: " + added + ", не удалось: " + problems.size()
                    : "Не удалось добавить файлы");
            alert.setContentText(String.join("\n", problems));
            alert.showAndWait();
        }
    }

    private void rename(SoundboardItem item) {
        TextInputDialog d = Ui.style(new TextInputDialog(item.getName()), window());
        d.setTitle("Переименовать");
        d.setHeaderText(null);
        d.setContentText("Название:");
        d.showAndWait().filter(s -> !s.isBlank()).ifPresent(name ->
                Ui.attempt(window(), "Не удалось переименовать", () -> core.soundboard().renameSound(item.getId(), name)));
        refresh();
    }

    private void assignHotkey(SoundboardItem item) {
        captureHotkey(item.getHotkey()).ifPresent(key ->
                Ui.attempt(window(), "Не удалось назначить клавишу",
                        () -> core.soundboard().assignHotkey(item.getId(), key.isEmpty() ? null : key)));
        refresh();
    }

    private void changeVolume(SoundboardItem item) {
        Slider slider = new Slider(0, 1, item.getVolume());
        HBox content = new HBox(10, slider, Ui.bindValueLabel(slider, Ui::percent));
        content.setPadding(new Insets(16));
        HBox.setHgrow(slider, Priority.ALWAYS);
        content.setPrefWidth(360);

        Dialog<Double> d = new Dialog<>();
        d.initOwner(window());
        d.setTitle("Громкость: " + item.getName());
        d.getDialogPane().getStylesheets().addAll(getScene().getStylesheets());
        d.getDialogPane().setContent(content);
        d.getDialogPane().getButtonTypes().addAll(Ui.OK, Ui.CANCEL);
        d.setResultConverter(b -> b == Ui.OK ? Math.round(slider.getValue() * 100) / 100.0 : null);
        d.showAndWait().ifPresent(v ->
                Ui.attempt(window(), "Не удалось изменить громкость", () -> core.soundboard().setVolume(item.getId(), v)));
        refresh();
    }

    private void remove(SoundboardItem item) {
        if (Ui.confirm(window(), "Убрать звук «" + item.getName() + "» из списка?\n(Сам файл не удаляется.)")) {
            Ui.attempt(window(), "Не удалось удалить", () -> core.soundboard().removeSound(item.getId()));
            refresh();
        }
    }

    /** Dialog that records a key combination. Empty string = remove the hotkey. */
    private Optional<String> captureHotkey(String current) {
        Label shown = new Label(current == null ? "—" : current);
        shown.getStyleClass().add("hotkey-capture");
        Label hint = new Label("Нажмите нужное сочетание клавиш, например Ctrl+Alt+1.\n"
                + "Работает, пока окно программы активно.");
        hint.getStyleClass().add("hint");
        VBox content = new VBox(12, hint, shown);
        content.setPadding(new Insets(16));
        content.setPrefWidth(380);

        Dialog<String> d = new Dialog<>();
        d.initOwner(window());
        d.setTitle("Горячая клавиша");
        d.getDialogPane().getStylesheets().addAll(getScene().getStylesheets());
        d.getDialogPane().setContent(content);
        ButtonType save = new ButtonType("Сохранить", ButtonBar.ButtonData.OK_DONE);
        ButtonType clear = new ButtonType("Убрать", ButtonBar.ButtonData.LEFT);
        d.getDialogPane().getButtonTypes().addAll(save, clear, Ui.CANCEL);
        String[] captured = {current};
        d.getDialogPane().lookupButton(save).setDisable(current == null);
        d.getDialogPane().addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            String key = Ui.hotkeyOf(e);
            if (key != null) {
                captured[0] = key;
                shown.setText(key);
                d.getDialogPane().lookupButton(save).setDisable(false);
            }
            e.consume(); // keep Enter/Space/Escape from triggering the dialog buttons
        });
        d.setResultConverter(b -> b == save ? captured[0] : b == clear ? "" : null);
        return d.showAndWait();
    }

    private long profileId() {
        return core.profiles().getActiveProfile().getId();
    }

    private Window window() {
        return getScene().getWindow();
    }
}
