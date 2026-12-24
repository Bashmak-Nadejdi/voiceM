package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.service.AppEventListener;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TextInputDialog;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/** Builds the main window and keeps its parts in sync with the core. */
final class MainWindow {

    static final double WIDTH = 1180;
    static final double HEIGHT = 780;

    /** What the account menu asks the application to do. */
    interface AccountActions {
        void backup(Path target);

        void restore(Path source);

        void logout();
    }

    private final VoiceModulatorCore core;
    private final Stage stage;
    private final Label status = new Label("Готово");
    private final Region statusDot = new Region();
    private final Label voiceCount = new Label();
    private final javafx.scene.control.ToggleButton discordMode = new javafx.scene.control.ToggleButton("Режим Discord");
    private boolean discordBusy;
    private final PauseTransition statusReset = new PauseTransition(Duration.seconds(4));
    private final ComboBox<UserProfile> profiles = new ComboBox<>();
    private final PresetPanel presetPanel;
    private final VoicePanel voicePanel;
    private final SoundboardPanel soundboardPanel;
    private static final javafx.css.PseudoClass ON = javafx.css.PseudoClass.getPseudoClass("on");
    private final String username;
    private final AccountActions account;
    private final javafx.animation.AnimationTimer statusTimer;
    private boolean disposed;
    private boolean refreshPending;
    private boolean updatingProfiles;

    MainWindow(VoiceModulatorCore core, Stage stage, String username, AccountActions account) {
        this.core = core;
        this.username = username;
        this.account = account;
        this.stage = stage;
        this.presetPanel = new PresetPanel(core);
        this.voicePanel = new VoicePanel(core, this::setStatus);
        this.soundboardPanel = new SoundboardPanel(core, this::setStatus);

        BorderPane root = new BorderPane();
        root.getStyleClass().add("root-pane");
        root.setTop(topBar());
        root.setLeft(presetPanel);
        ScrollPane center = new ScrollPane(voicePanel);
        center.setFitToWidth(true);
        // fill the column when there is room, scroll when the window is short
        voicePanel.minHeightProperty().bind(center.viewportBoundsProperty().map(b -> b.getHeight()));
        center.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        center.getStyleClass().add("center-scroll");
        root.setCenter(center);
        root.setRight(soundboardPanel);
        root.setBottom(statusBar());
        BorderPane.setMargin(presetPanel, new Insets(0, 0, 0, 20));
        BorderPane.setMargin(center, new Insets(0, 16, 0, 16));
        BorderPane.setMargin(soundboardPanel, new Insets(0, 20, 0, 0));

        Scene scene = new Scene(root, WIDTH, HEIGHT);
        scene.getStylesheets().add(Objects.requireNonNull(
                MainWindow.class.getResource("/ui/app.css"), "ui/app.css missing").toExternalForm());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);

        stage.setScene(scene);

        statusReset.setOnFinished(e -> status.setText(core.audio().isVoiceChangerRunning()
                ? "Изменение голоса включено" : "Готово"));
        // the dot in the status bar glows while the voice changer runs
        statusTimer = new javafx.animation.AnimationTimer() {
            private boolean shown;

            @Override
            public void handle(long now) {
                boolean on = core.audio().isVoiceChangerRunning();
                if (on != shown) {
                    shown = on;
                    statusDot.pseudoClassStateChanged(ON, on);
                }
            }
        };
        statusTimer.start();

        // service events may come from any thread; coalesce them into one refresh on the FX thread
        core.events().addListener(new AppEventListener() {
            @Override
            public void onActiveProfileChanged(UserProfile profile) {
                scheduleRefresh();
            }

            @Override
            public void onSettingsChanged(AppSettings settings) {
                scheduleRefresh();
            }

            @Override
            public void onActivePresetChanged(long profileId, VoicePreset preset) {
                scheduleRefresh();
            }
        });
        refreshAll();
    }

    /** Stops everything that would keep using the core after logout. */
    void dispose() {
        disposed = true;
        statusTimer.stop();
        statusReset.stop();
        voicePanel.dispose();
    }

    private MenuButton accountMenu() {
        MenuItem report = new MenuItem("Отчёт по звукам…");
        report.setOnAction(e -> Ui.attempt(stage, "Не удалось построить отчёт",
                () -> new ReportDialog(stage, core).showAndWait()));
        MenuItem backup = new MenuItem("Сохранить копию базы…");
        backup.setOnAction(e -> saveBackup());
        MenuItem restore = new MenuItem("Восстановить из копии…");
        restore.setOnAction(e -> restoreBackup());
        MenuItem logout = new MenuItem("Выйти из аккаунта");
        logout.setOnAction(e -> {
            if (canLeave()) {
                account.logout();
            }
        });
        MenuButton menu = new MenuButton(username, null, report, new SeparatorMenuItem(), backup, restore,
                new SeparatorMenuItem(), logout);
        menu.setId("account-menu");
        menu.setMaxWidth(150);
        menu.setTooltip(new javafx.scene.control.Tooltip("Аккаунт, отчёт и резервная копия"));
        return menu;
    }

    /** A recording or a device switch in progress must finish first: it still uses the core. */
    private boolean canLeave() {
        if (discordBusy || voicePanel.isBusy()) {
            setStatus("Дождитесь окончания записи или переключения и повторите");
            return false;
        }
        return true;
    }

    static FileChooser backupChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Копия Voice Modulator (*.vmbackup)", "*.vmbackup"),
                new FileChooser.ExtensionFilter("Все файлы", "*.*"));
        return chooser;
    }

    private void saveBackup() {
        FileChooser chooser = backupChooser("Сохранить копию базы");
        chooser.setInitialFileName("voice-modulator-" + LocalDate.now() + ".vmbackup");
        File file = chooser.showSaveDialog(stage);
        if (file != null) {
            Ui.attempt(stage, "Не удалось сохранить копию", () -> {
                account.backup(file.toPath());
                setStatus("Копия сохранена: " + file.getName());
            });
        }
    }

    private void restoreBackup() {
        if (!canLeave()) {
            return;
        }
        File file = backupChooser("Восстановить из копии").showOpenDialog(stage);
        if (file != null && Ui.confirm(stage, "Заменить все текущие данные данными из «" + file.getName()
                + "»?\nТекущая база останется рядом как запасной файл. После этого нужно войти снова.")) {
            Ui.attempt(stage, "Не удалось восстановить базу", () -> account.restore(file.toPath()));
        }
    }

    private HBox topBar() {
        Label logoVoice = Ui.display(new Label("Voice"));
        logoVoice.getStyleClass().addAll("app-title", "logo-voice");
        Label logoMod = Ui.display(new Label("Modulator"));
        logoMod.getStyleClass().addAll("app-title", "logo-mod");
        HBox title = new HBox(8, logoVoice, logoMod);
        title.setAlignment(Pos.CENTER_LEFT);
        voiceCount.getStyleClass().add("badge");

        profiles.setCellFactory(lv -> new ProfileCell());
        profiles.setButtonCell(new ProfileCell());
        profiles.setPrefWidth(160);
        profiles.valueProperty().addListener((obs, o, n) -> {
            if (!updatingProfiles && n != null && !n.isActive()) {
                Ui.attempt(stage, "Не удалось переключить профиль", () -> core.profiles().switchProfile(n.getId()));
                refreshAll();
            }
        });

        MenuItem create = new MenuItem("Новый профиль…");
        create.setOnAction(e -> askName("Новый профиль", "").ifPresent(name ->
                Ui.attempt(stage, "Не удалось создать профиль", () -> {
                    UserProfile p = core.profiles().createProfile(name);
                    core.profiles().switchProfile(p.getId());
                })));
        MenuItem rename = new MenuItem("Переименовать…");
        rename.setOnAction(e -> {
            UserProfile active = core.profiles().getActiveProfile();
            askName("Переименовать профиль", active.getName()).ifPresent(name ->
                    Ui.attempt(stage, "Не удалось переименовать", () -> core.profiles().renameProfile(active.getId(), name)));
            refreshAll();
        });
        MenuItem delete = new MenuItem("Удалить");
        delete.setOnAction(e -> {
            UserProfile active = core.profiles().getActiveProfile();
            if (Ui.confirm(stage, "Удалить профиль «" + active.getName() + "» вместе с его голосами и звуками?")) {
                Ui.attempt(stage, "Не удалось удалить профиль", () -> core.profiles().deleteProfile(active.getId()));
                refreshAll();
            }
        });
        MenuButton profileMenu = new MenuButton("…", null, create, rename, delete);
        profileMenu.getStyleClass().add("profile-menu");

        Button settings = new Button(null, Ui.icon(Ui.GEAR_ICON));
        settings.getStyleClass().add("icon-button");
        settings.setTooltip(new javafx.scene.control.Tooltip("Настройки"));
        settings.setAccessibleText("Настройки");
        settings.setOnAction(e -> openSettings());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        discordMode.getStyleClass().add("discord-toggle");
        discordMode.setGraphic(Ui.icon(Ui.HEADSET_ICON));
        discordMode.setTooltip(new javafx.scene.control.Tooltip(
                "Голос уходит в виртуальный кабель VB-CABLE, а вы слышите себя в наушниках.\n"
                        + "В Discord выберите микрофон «CABLE Output»."));
        discordMode.setOnAction(e -> toggleDiscordMode());

        Label profileLabel = new Label("Профиль");
        profileLabel.getStyleClass().add("caption");
        HBox bar = new HBox(10, title, voiceCount, spacer, discordMode, profileLabel, profiles, profileMenu, settings,
                accountMenu());
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("top-bar");
        return bar;
    }

    private HBox statusBar() {
        statusDot.getStyleClass().add("status-dot");
        HBox bar = new HBox(8, statusDot, status);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("status-bar");
        return bar;
    }

    private void toggleDiscordMode() {
        if (discordBusy) {
            return;
        }
        boolean turnOn = !core.audio().isDiscordModeOn();
        discordBusy = true;
        discordMode.setDisable(true);
        setStatus(turnOn ? "Ищу виртуальный кабель…" : "Выключаю режим Discord…");
        Ui.background(() -> {
            if (turnOn) {
                return core.audio().enableDiscordMode().map(d -> d.name()).orElse(null);
            }
            core.audio().disableDiscordMode();
            return "";
        }, cable -> {
            discordDone();
            if (!turnOn) {
                setStatus("Режим Discord выключен, звук идёт на обычный выход");
            } else if (cable == null) {
                setStatus("Виртуальный кабель не найден");
                showCableHelp();
            } else {
                setStatus("Режим Discord: голос идёт в «" + cable + "». В Discord выберите микрофон «CABLE Output»");
            }
        }, error -> {
            discordDone();
            setStatus("Не удалось включить режим Discord");
            Ui.showError(stage, "Не удалось включить режим Discord", error);
        });
    }

    private void discordDone() {
        discordBusy = false;
        discordMode.setDisable(false);
        refreshAll();
    }

    /** Explains how to install VB-CABLE and pick it in Discord. */
    private void showCableHelp() {
        javafx.scene.control.Alert help = Ui.style(new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.INFORMATION), stage);
        help.setTitle("Режим Discord");
        help.setHeaderText("Нужен виртуальный кабель VB-CABLE");
        Label steps = new Label(String.join("\n",
                "Программа передаёт изменённый голос в Discord через бесплатный",
                "виртуальный кабель VB-CABLE. Он пока не установлен.",
                "",
                "1. Скачайте VB-CABLE с сайта VB-Audio (ссылка ниже).",
                "2. Распакуйте архив и запустите VBCABLE_Setup_x64.exe",
                "    от имени администратора, нажмите Install Driver.",
                "3. Перезагрузите компьютер и снова откройте эту программу.",
                "4. Нажмите «Режим Discord» ещё раз.",
                "5. В Discord: Настройки → Голос и видео → Устройство ввода",
                "    выберите «CABLE Output (VB-Audio Virtual Cable)».",
                "",
                "Если голос в Discord звучит странно, выключите там шумоподавление."));
        steps.setWrapText(true);
        javafx.scene.control.TextField link = new javafx.scene.control.TextField(VB_CABLE_URL);
        link.setEditable(false);
        Button copy = new Button("Скопировать ссылку");
        copy.setOnAction(e -> {
            javafx.scene.input.ClipboardContent c = new javafx.scene.input.ClipboardContent();
            c.putString(VB_CABLE_URL);
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
            copy.setText("Скопировано");
        });
        HBox linkRow = new HBox(8, link, copy);
        HBox.setHgrow(link, Priority.ALWAYS);
        javafx.scene.layout.VBox content = new javafx.scene.layout.VBox(12, steps, linkRow);
        content.setPrefWidth(480);
        help.getDialogPane().setContent(content);
        help.showAndWait();
    }

    private static final String VB_CABLE_URL = "https://vb-audio.com/Cable/";

    private void openSettings() {
        AppSettings current = core.profiles().getActiveSettings();
        new SettingsDialog(stage, current, core.audio().listInputDevices(), core.audio().listOutputDevices())
                .showAndWait()
                .ifPresent(s -> Ui.attempt(stage, "Не удалось сохранить настройки", () -> {
                    core.profiles().updateSettings(s);
                    setStatus("Настройки сохранены");
                }));
    }

    private void onKey(KeyEvent e) {
        String hotkey = Ui.hotkeyOf(e);
        if (hotkey == null) {
            return;
        }
        // let plain typing into text fields through; combos with Ctrl/Alt/Win still trigger sounds
        boolean typing = stage.getScene().getFocusOwner() instanceof TextInputControl
                && !(e.isControlDown() || e.isAltDown() || e.isMetaDown());
        if (!typing && soundboardPanel.playHotkey(hotkey)) {
            e.consume();
        }
    }

    private void scheduleRefresh() {
        Ui.runOnFx(() -> {
            if (!refreshPending) {
                refreshPending = true;
                javafx.application.Platform.runLater(() -> {
                    refreshPending = false;
                    refreshAll();
                });
            }
        });
    }

    private void refreshAll() {
        if (disposed) {
            return;
        }
        updatingProfiles = true;
        try {
            UserProfile active = core.profiles().getActiveProfile();
            profiles.getItems().setAll(core.profiles().listProfiles());
            profiles.getItems().stream().filter(p -> p.getId().equals(active.getId())).findFirst()
                    .ifPresent(profiles::setValue);
        } finally {
            updatingProfiles = false;
        }
        int voices = core.voiceCatalog().listAvailable(core.profiles().getActiveProfile().getId()).size();
        voiceCount.setText(voices + " " + voicesWord(voices));
        if (!discordBusy) {
            discordMode.setSelected(core.audio().isDiscordModeOn());
        }
        presetPanel.refresh();
        voicePanel.refresh();
        soundboardPanel.refresh();
    }

    /** "1 голос", "3 голоса", "26 голосов". */
    static String voicesWord(int n) {
        int n100 = n % 100;
        int n10 = n % 10;
        if (n100 >= 11 && n100 <= 14) {
            return "голосов";
        }
        return n10 == 1 ? "голос" : n10 >= 2 && n10 <= 4 ? "голоса" : "голосов";
    }

    private void setStatus(String text) {
        status.setText(text);
        statusReset.playFromStart();
    }

    private Optional<String> askName(String title, String initial) {
        TextInputDialog d = Ui.style(new TextInputDialog(initial), stage);
        d.setTitle(title);
        d.setHeaderText(null);
        d.setContentText("Название:");
        return d.showAndWait().map(String::strip).filter(s -> !s.isEmpty());
    }

    private static final class ProfileCell extends ListCell<UserProfile> {
        @Override
        protected void updateItem(UserProfile item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item.getName());
        }
    }
}
