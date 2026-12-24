package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.config.AppConfig;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Desktop UI entry point.
 * <pre>
 *   mvn javafx:run
 * </pre>
 * Data is kept in {@code ~/.voice-modulator} (see application.properties).
 */
public class VoiceModulatorApp extends Application {

    private static final Logger log = LoggerFactory.getLogger(VoiceModulatorApp.class);

    private VoiceModulatorCore core;
    private Throwable startupError;

    @Override
    public void init() {
        try {
            core = VoiceModulatorCore.start(AppConfig.load());
        } catch (Throwable e) {
            log.error("Core failed to start", e);
            startupError = e;
        }
    }

    @Override
    public void start(Stage stage) {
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
        new MainWindow(core, stage).show();
    }

    @Override
    public void stop() {
        if (core != null) {
            core.close();
        }
    }

    public static void main(String[] args) {
        launch(VoiceModulatorApp.class, args);
    }
}
