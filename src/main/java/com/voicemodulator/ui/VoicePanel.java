package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.audio.dsp.PresetEffectMapper;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.VoicePreset;
import javafx.animation.AnimationTimer;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Separator;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/** Center column: on/off switch for the live voice changer, current voice, level meters, volume. */
final class VoicePanel extends VBox {

    private static final PresetEffectMapper EFFECTS = PresetEffectMapper.withDefaults();

    private final VoiceModulatorCore core;
    private final Consumer<String> status;

    private final ToggleButton power = new ToggleButton();
    private final Label voiceName = new Label();
    private final Label voiceDescription = new Label();
    private final Label effectChain = new Label();
    private final CheckBox effectEnabled = new CheckBox("Эффект включён");
    private final Slider masterVolume = new Slider(0, 1, 1);
    private final ProgressBar inputMeter = meter();
    private final ProgressBar outputMeter = meter();
    private final VoiceCheckBox voiceCheck;
    /** Equalizer-like bars under the power button that jump with the voice. */
    private final Region[] waveBars = new Region[WAVE_SHAPE.length];

    private static final double[] WAVE_SHAPE = {
            .18, .3, .5, .4, .72, .88, .6, .95, .8, .5, .36, .66, .92, .76, .54,
            .84, 1, .7, .44, .58, .8, .48, .3, .54, .72, .4, .26, .36, .22, .14};
    private static final double WAVE_MIN = 4;
    private static final double WAVE_MAX = 48;

    private volatile float inputPeak;
    private volatile float outputPeak;
    private boolean updating;
    private final AnimationTimer meterTimer;
    private boolean busy;
    private VBox current;
    private final javafx.animation.FadeTransition voiceFade = new javafx.animation.FadeTransition(javafx.util.Duration.millis(260));

    VoicePanel(VoiceModulatorCore core, Consumer<String> status) {
        this.core = core;
        this.status = status;
        getStyleClass().addAll("panel", "voice-panel");
        setSpacing(12);
        setAlignment(Pos.TOP_CENTER);

        power.getStyleClass().add("power");
        Ui.display(power);
        power.setGraphic(Ui.icon(Ui.MIC_ICON));
        power.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
        power.setGraphicTextGap(6);
        power.setOnAction(e -> togglePower());

        voiceName.getStyleClass().add("voice-name");
        Ui.display(voiceName);
        voiceName.setWrapText(true);
        voiceName.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        voiceDescription.getStyleClass().add("voice-description");
        voiceDescription.setWrapText(true);
        effectChain.getStyleClass().add("effect-chain");
        effectChain.setWrapText(true);

        effectEnabled.setOnAction(e -> {
            if (!updating) {
                Ui.attempt(getScene().getWindow(), "Не удалось переключить эффект",
                        () -> core.audio().setVoiceChangerEnabled(effectEnabled.isSelected()));
            }
        });

        masterVolume.valueChangingProperty().addListener((obs, was, now) -> {
            if (!now) {
                saveMasterVolume();
            }
        });
        masterVolume.setOnMouseReleased(e -> saveMasterVolume());

        GridPane levels = new GridPane();
        levels.setHgap(10);
        levels.setVgap(8);
        levels.addRow(0, new Label("Микрофон"), inputMeter);
        levels.addRow(1, new Label("Выход"), outputMeter);
        levels.addRow(2, new Label("Громкость"), masterVolume, Ui.bindValueLabel(masterVolume, Ui::percent));
        GridPane.setHgrow(inputMeter, Priority.ALWAYS);
        GridPane.setHgrow(outputMeter, Priority.ALWAYS);
        GridPane.setHgrow(masterVolume, Priority.ALWAYS);
        levels.setMaxWidth(420);

        Label currentTitle = new Label("АКТИВНЫЙ ГОЛОС");
        currentTitle.getStyleClass().add("now-caption");
        current = new VBox(4, currentTitle, voiceName, voiceDescription, effectChain);
        current.setAlignment(Pos.CENTER);
        current.setMaxWidth(460);

        HBox wave = new HBox(4);
        wave.getStyleClass().add("wave");
        wave.setAlignment(Pos.CENTER);
        wave.setMinHeight(WAVE_MAX);
        wave.setPrefHeight(WAVE_MAX);
        wave.setMaxHeight(WAVE_MAX);
        for (int i = 0; i < waveBars.length; i++) {
            Region bar = new Region();
            bar.getStyleClass().addAll("wave-bar", i % 3 == 0 ? "wave-cyan" : "wave-pink");
            bar.setMinWidth(6);
            bar.setPrefWidth(6);
            bar.setMaxWidth(6);
            setBarHeight(bar, WAVE_MIN);
            waveBars[i] = bar;
            wave.getChildren().add(bar);
        }

        voiceCheck = new VoiceCheckBox(core, status,
                (in, out) -> inputPeak = Math.max(inputPeak, in),
                () -> {
                    // the live voice changer holds the microphone: switch it off for the check
                    if (core.audio().isVoiceChangerRunning()) {
                        core.audio().stopVoiceChanger();
                        javafx.application.Platform.runLater(() -> {
                            updatePower();
                            status.accept("Изменение голоса выключено на время проверки");
                        });
                    }
                });
        Separator separator = new Separator();
        separator.setMaxWidth(420);

        getChildren().addAll(current, power, wave, effectEnabled, levels, separator, voiceCheck);

        core.audio().setLevelListener((in, out) -> {
            inputPeak = Math.max(inputPeak, in);
            outputPeak = Math.max(outputPeak, out);
        });
        meterTimer = new AnimationTimer() {
            private double shownIn;
            private double shownOut;

            @Override
            public void handle(long now) {
                // eased attack and slow release: smooth, calm meters
                shownIn = inputPeak > shownIn ? shownIn + (inputPeak - shownIn) * 0.45 : shownIn * 0.93;
                shownOut = outputPeak > shownOut ? shownOut + (outputPeak - shownOut) * 0.45 : shownOut * 0.93;
                inputPeak = 0;
                outputPeak = 0;
                boolean running = core.audio().isVoiceChangerRunning();
                inputMeter.setProgress(running || voiceCheck.isRecording() ? Math.min(1, shownIn) : 0);
                outputMeter.setProgress(running ? Math.min(1, shownOut) : 0);
                double level = running ? Math.min(1, shownOut * 1.6) : voiceCheck.isRecording() ? Math.min(1, shownIn * 1.6) : 0;
                double t = now / 1e9;
                for (int i = 0; i < waveBars.length; i++) {
                    // the bars keep their shape and breathe a little, so the row looks alive while you talk
                    double wobble = 0.9 + 0.1 * Math.sin(t * 4 + i * 0.6);
                    setBarHeight(waveBars[i], WAVE_MIN + (WAVE_MAX - WAVE_MIN) * level * WAVE_SHAPE[i] * wobble);
                }
                wave.pseudoClassStateChanged(LIVE, running);
            }
        };
        meterTimer.start();

        updatePower();
    }

    boolean isBusy() {
        return busy || voiceCheck.isRecording();
    }

    void dispose() {
        meterTimer.stop();
        voiceCheck.dispose();
    }

    /** Re-reads the active preset and settings. */
    void refresh() {
        updating = true;
        try {
            long profileId = core.profiles().getActiveProfile().getId();
            VoicePreset preset = core.voiceCatalog().getActivePreset(profileId).orElse(null);
            String before = voiceName.getText();
            if (preset == null) {
                voiceName.setText("Обычный голос");
                voiceDescription.setText("Без обработки");
                effectChain.setText("");
            } else {
                voiceName.setText(preset.getName());
                voiceDescription.setText(preset.getDescription() == null ? "" : preset.getDescription());
                effectChain.setText(EFFECTS.buildChain(preset, AppSettings.DEFAULT_SAMPLE_RATE).name());
            }
            if (before != null && !before.isEmpty() && !before.equals(voiceName.getText())) {
                voiceFade.setNode(current);
                voiceFade.setFromValue(0.15);
                voiceFade.setToValue(1);
                voiceFade.playFromStart();
            }
            AppSettings s = core.profiles().getActiveSettings();
            effectEnabled.setSelected(s.isVoiceChangerEnabled());
            if (!masterVolume.isValueChanging()) {
                masterVolume.setValue(s.getMasterVolume());
            }
        } finally {
            updating = false;
        }
        updatePower();
    }

    private void togglePower() {
        if (busy || voiceCheck.isRecording()) {
            power.setSelected(core.audio().isVoiceChangerRunning());
            return;
        }
        boolean start = !core.audio().isVoiceChangerRunning();
        busy = true;
        power.setDisable(true);
        power.setText(start ? "Запуск…" : "Остановка…");
        status.accept(start ? "Открываю микрофон…" : "Останавливаю…");
        Ui.background(() -> {
            if (start) {
                core.audio().startVoiceChanger();
            } else {
                core.audio().stopVoiceChanger();
            }
            return null;
        }, ignored -> {
            busy = false;
            updatePower();
            status.accept(start ? "Изменение голоса включено" : "Изменение голоса выключено");
        }, error -> {
            busy = false;
            updatePower();
            status.accept("Ошибка запуска звука");
            Ui.showError(getScene().getWindow(), "Не удалось запустить изменение голоса", error);
        });
    }

    private void updatePower() {
        boolean running = core.audio().isVoiceChangerRunning();
        power.setDisable(busy);
        if (!busy) {
            power.setSelected(running);
            power.setText(running ? "ВКЛ" : "ВЫКЛ");
        }
    }

    private void saveMasterVolume() {
        if (updating) {
            return;
        }
        double v = Math.round(masterVolume.getValue() * 100) / 100.0;
        AppSettings s = core.profiles().getActiveSettings();
        if (Math.abs(s.getMasterVolume() - v) < 0.001) {
            return;
        }
        s.setMasterVolume(v);
        Ui.attempt(getScene().getWindow(), "Не удалось сохранить громкость", () -> core.profiles().updateSettings(s));
    }

    private static final javafx.css.PseudoClass LIVE = javafx.css.PseudoClass.getPseudoClass("live");

    private static void setBarHeight(Region bar, double h) {
        bar.setMinHeight(h);
        bar.setPrefHeight(h);
        bar.setMaxHeight(h);
    }

    private static ProgressBar meter() {
        ProgressBar bar = new ProgressBar(0);
        bar.getStyleClass().add("meter");
        bar.setMaxWidth(Double.MAX_VALUE);
        return bar;
    }
}
