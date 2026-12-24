package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.config.AppConfig;
import com.voicemodulator.repository.db.BackupService;
import com.voicemodulator.security.AuthService;
import com.voicemodulator.security.Session;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Desktop UI entry point.
 * <pre>
 *   mvn javafx:run
 * </pre>
 * Shows the login screen first. The core (services, audio, decrypted data) is started only after a
 * successful login and closed on logout. Data is kept in {@code ~/.voice-modulator}.
 */
public class VoiceModulatorApp extends Application {

    private static final Logger log = LoggerFactory.getLogger(VoiceModulatorApp.class);

    private AppConfig config;
    private AuthService auth;
    private BackupService backups;
    private Throwable startupError;

    private Stage stage;
    private AuthView authView;
    private MainWindow window;
    private Session session;
    private VoiceModulatorCore core;

    @Override
    public void init() {
        try {
            config = AppConfig.load();
            auth = AuthService.open(config);
            backups = new BackupService(auth.connections());
        } catch (Throwable e) {
            log.error("Startup failed", e);
            startupError = e;
        }
    }

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        if (startupError != null) {
            Alert alert = new Alert(Alert.AlertType.ERROR,
                    "Не удалось запустить программу:\n" + startupError.getMessage());
            alert.setHeaderText("Ошибка запуска");
            alert.showAndWait();
            Platform.exit();
            return;
        }
        for (int size : new int[] {32, 64, 256}) {
            var icon = VoiceModulatorApp.class.getResourceAsStream("/ui/icons/app-" + size + ".png");
            if (icon != null) {
                stage.getIcons().add(new Image(icon));
            }
        }
        Ui.loadFonts();
        stage.setTitle("Voice Modulator");
        stage.setMinWidth(980);
        stage.setMinHeight(600);
        showLogin();
        stage.show();
    }

    /** The running core, or {@code null} while nobody is logged in. */
    VoiceModulatorCore core() {
        return core;
    }

    private void showLogin() {
        authView = new AuthView(auth, this::openSession, this::restoreBeforeLogin);
        Scene scene = new Scene(authView, MainWindow.WIDTH, MainWindow.HEIGHT);
        scene.getStylesheets().add(Objects.requireNonNull(
                VoiceModulatorApp.class.getResource("/ui/app.css"), "ui/app.css missing").toExternalForm());
        stage.setScene(scene);
    }

    private void openSession(Session opened) {
        session = opened;
        Ui.background(() -> VoiceModulatorCore.start(config, opened.cipher()), started -> {
            core = started;
            window = new MainWindow(core, stage, opened.username(), new MainWindow.AccountActions() {
                @Override
                public void backup(Path target) {
                    saveBackup(target);
                }

                @Override
                public void restore(Path source) {
                    restoreWhileLoggedIn(source);
                }

                @Override
                public void logout() {
                    closeSession();
                    showLogin();
                }
            });
            authView = null;
        }, error -> {
            log.error("Core failed to start", error);
            closeSession();
            authView.setBusy(false);
            authView.showMessage("Не удалось открыть данные: " + Ui.messageOf(error));
        });
    }

    /** Stops audio, closes the services and wipes the encryption key. */
    private void closeSession() {
        if (window != null) {
            window.dispose();
            window = null;
        }
        if (core != null) {
            core.close();
            core = null;
        }
        if (session != null) {
            session.close();
            session = null;
        }
    }

    void saveBackup(Path target) {
        backups.backup(target);
    }

    void restoreWhileLoggedIn(Path source) {
        backups.verify(source); // a bad file must not end the session
        closeSession();
        restoreAndShowLogin(source);
    }

    private void restoreBeforeLogin() {
        FileChooser chooser = MainWindow.backupChooser("Восстановить из копии");
        File file = chooser.showOpenDialog(stage);
        if (file != null) {
            restoreAndShowLogin(file.toPath());
        }
    }

    private void restoreAndShowLogin(Path source) {
        String result;
        try {
            backups.restore(source);
            auth = AuthService.open(config); // upgrades the schema if the backup came from an older version
            result = "База восстановлена. Войдите с паролем, который был при создании копии.";
        } catch (RuntimeException e) {
            log.error("Restore failed", e);
            result = Ui.messageOf(e);
        }
        showLogin();
        authView.showMessage(result);
    }

    @Override
    public void stop() {
        closeSession();
    }

    public static void main(String[] args) {
        launch(VoiceModulatorApp.class, args);
    }
}