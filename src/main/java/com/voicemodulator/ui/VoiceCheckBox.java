package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.audio.AudioLevelListener;
import com.voicemodulator.audio.PlaybackHandle;
import com.voicemodulator.service.VoiceCheckService.Recording;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * "How do I sound?" block: record a phrase, then play it back with the current voice
 * (switching voices in the list re-uses the same recording) or as recorded.
 */
final class VoiceCheckBox extends VBox {

    private static final Duration LENGTH = Duration.ofSeconds(5);

    private final VoiceModulatorCore core;
    private final Consumer<String> status;
    private final AudioLevelListener levels;
    private final Runnable beforeRecording;

    private final Button record = new Button();
    private final Button playProcessed = new Button("▶ С эффектом");
    private final Button playOriginal = new Button("▶ Оригинал");
    private final Button stop = new Button("■");
    private final ProgressBar progress = new ProgressBar(0);
    private final Label info = new Label();

    private volatile boolean stopRequested;
    private final AnimationTimer progressTimer;
    private boolean recording;
    private long recordStartNanos;
    private Recording last;

    /**
     * @param levels          receives microphone levels while recording (for the panel's meter)
     * @param beforeRecording blocking hook run off the FX thread before recording (frees the microphone)
     */
    VoiceCheckBox(VoiceModulatorCore core, Consumer<String> status, AudioLevelListener levels,
                  Runnable beforeRecording) {
        this.core = core;
        this.status = status;
        this.levels = levels;
        this.beforeRecording = beforeRecording;
        getStyleClass().add("voice-check");
        setSpacing(8);
        setAlignment(Pos.CENTER);
        setMaxWidth(420);

        Label title = new Label("Проверка голоса");
        title.getStyleClass().add("section-title");
        Label hint = new Label("Запишите фразу (до " + LENGTH.toSeconds() + " с) и послушайте, как вас слышат. "
                + "Потом выбирайте другие голоса слева — та же запись прозвучит с новым эффектом.");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);

        record.getStyleClass().addAll("record", "accent");
        record.setOnAction(e -> {
            if (recording) {
                stopRequested = true;
            } else {
                startRecording();
            }
        });
        playProcessed.getStyleClass().add("accent");
        playProcessed.setOnAction(e -> play(true));
        playOriginal.setOnAction(e -> play(false));
        stop.setTooltip(new Tooltip("Остановить воспроизведение"));
        stop.setOnAction(e -> core.voiceCheck().stopPlayback());

        HBox buttons = new HBox(8, record, playProcessed, playOriginal, stop);
        buttons.setAlignment(Pos.CENTER);

        progress.getStyleClass().add("meter");
        progress.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progress, Priority.ALWAYS);
        info.getStyleClass().add("value-label");
        HBox progressRow = new HBox(10, progress, info);
        progressRow.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(title, hint, buttons, progressRow);

        progressTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (recording) {
                    double secs = (now - recordStartNanos) / 1e9;
                    progress.setProgress(Math.min(1, secs / LENGTH.toSeconds()));
                    info.setText(Ui.fmt("%.1f с", Math.min(secs, LENGTH.toSeconds())));
                }
            }
        };
        progressTimer.start();
        updateButtons();
    }

    void dispose() {
        progressTimer.stop();
    }

    boolean isRecording() {
        return recording;
    }

    private void startRecording() {
        recording = true;
        stopRequested = false;
        recordStartNanos = System.nanoTime();
        progress.setProgress(0);
        status.accept("Говорите… идёт запись");
        updateButtons();
        Ui.background(() -> {
            beforeRecording.run();
            Platform.runLater(() -> recordStartNanos = System.nanoTime());
            return core.voiceCheck().record(LENGTH, levels, () -> stopRequested);
        }, rec -> {
            recording = false;
            if (rec.samples().length < rec.sampleRate() / 4) {
                status.accept("Запись слишком короткая, попробуйте ещё раз");
            } else {
                last = rec;
                progress.setProgress(1);
                info.setText(Ui.fmt("%.1f с", rec.duration().toMillis() / 1000.0));
                status.accept("Записано. Слушаю с эффектом…");
                play(true);
            }
            updateButtons();
        }, error -> {
            recording = false;
            progress.setProgress(0);
            info.setText("");
            updateButtons();
            status.accept("Не удалось записать");
            Ui.showError(getScene().getWindow(), "Не удалось записать голос", error);
        });
    }

    private void play(boolean processed) {
        if (last == null) {
            return;
        }
        Ui.attempt(getScene().getWindow(), "Не удалось воспроизвести запись", () -> {
            PlaybackHandle h = processed
                    ? core.voiceCheck().playProcessed(last)
                    : core.voiceCheck().playOriginal(last);
            status.accept(processed ? "▶ Ваш голос с эффектом" : "▶ Ваш голос без обработки");
            return h;
        });
    }

    private void updateButtons() {
        record.setText(recording ? "■ Стоп" : last == null ? "● Записать" : "● Записать заново");
        boolean noClip = last == null || recording;
        playProcessed.setDisable(noClip);
        playOriginal.setDisable(noClip);
        stop.setDisable(noClip);
    }
}
