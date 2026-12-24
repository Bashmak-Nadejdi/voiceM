package com.voicemodulator.ui;

import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.function.Consumer;
import java.util.function.DoubleFunction;

/**
 * Create / edit dialog for a custom voice preset. Returns the edited draft.
 * Effects are grouped in tabs; "Прослушать" plays the last voice-check recording with the
 * current slider positions, before anything is saved.
 */
final class PresetEditorDialog extends Dialog<VoicePreset> {

    private final TextField name = new TextField();
    private final TextArea description = new TextArea();

    // voice
    private final Slider pitch = slider(VoicePreset.MIN_PITCH, VoicePreset.MAX_PITCH, 0.5);
    private final Slider formant = slider(VoicePreset.MIN_FORMANT, VoicePreset.MAX_FORMANT, 0.5);
    private final Slider robot = slider(0, 1, 0.01);
    private final Slider whisper = slider(0, 1, 0.01);
    private final Slider gain = slider(VoicePreset.MIN_GAIN_DB, VoicePreset.MAX_GAIN_DB, 0.5);
    // gags
    private final Slider pitchJump = slider(0, VoicePreset.MAX_PITCH_JUMP, 0.5);
    private final Slider stutter = slider(0, 1, 0.01);
    private final Slider distortion = slider(0, 1, 0.01);
    private final Slider bitcrush = slider(0, 1, 0.01);
    // filters
    private final Slider lowCut = slider(0, VoicePreset.MAX_LOW_CUT_HZ, 10);
    private final Slider highCut = slider(0, VoicePreset.MAX_HIGH_CUT_HZ, 50);
    private final Slider ringHz = slider(0, VoicePreset.MAX_RING_MOD_HZ, 1);
    private final Slider ringMix = slider(0, 1, 0.01);
    // movement
    private final Slider vibratoHz = slider(0, VoicePreset.MAX_VIBRATO_HZ, 0.1);
    private final Slider vibratoDepth = slider(0, 1, 0.01);
    private final Slider tremoloHz = slider(0, VoicePreset.MAX_TREMOLO_HZ, 0.1);
    private final Slider tremoloDepth = slider(0, 1, 0.01);
    private final Slider chorus = slider(0, 1, 0.01);
    // extra voices and line
    private final Slider harmony1 = slider(VoicePreset.MIN_HARMONY, VoicePreset.MAX_HARMONY, 1);
    private final Slider harmony2 = slider(VoicePreset.MIN_HARMONY, VoicePreset.MAX_HARMONY, 1);
    private final Slider harmonyMix = slider(0, 1, 0.01);
    private final Slider flangerHz = slider(0, VoicePreset.MAX_FLANGER_HZ, 0.05);
    private final Slider flangerMix = slider(0, 1, 0.01);
    private final Slider dropout = slider(0, 1, 0.01);
    private final Slider hiss = slider(0, 1, 0.01);
    // space
    private final Slider delayMs = slider(0, VoicePreset.MAX_DELAY_MS, 10);
    private final Slider delayFeedback = slider(0, VoicePreset.MAX_DELAY_FEEDBACK, 0.01);
    private final Slider delayMix = slider(0, 1, 0.01);
    private final Slider reverb = slider(0, 1, 0.01);

    /**
     * @param preview plays a draft with the last voice-check recording, or {@code null} if there is none
     */
    PresetEditorDialog(Window owner, String title, VoicePreset source, Consumer<VoicePreset> preview) {
        Ui.style(this, owner);
        setTitle(title);
        setHeaderText(null);

        if (source != null) {
            load(source);
        }
        name.setPromptText("Название");
        description.setPromptText("Описание (необязательно)");
        description.setPrefRowCount(2);
        description.setWrapText(true);

        GridPane header = grid();
        header.add(new Label("Название"), 0, 0);
        header.add(name, 1, 0, 2, 1);
        header.add(new Label("Описание"), 0, 1);
        header.add(description, 1, 1, 2, 1);

        GridPane voice = grid();
        int r = 0;
        r = addRow(voice, r, "Высота тона", pitch, v -> Ui.fmt("%+.1f пт", v));
        r = addRow(voice, r, "Тембр (размер головы)", formant, v -> Ui.fmt("%+.1f пт", v));
        r = addRow(voice, r, "Робот", robot, PresetEditorDialog::percentOrOff);
        r = addRow(voice, r, "Шёпот", whisper, PresetEditorDialog::percentOrOff);
        r = addRow(voice, r, "Громкость", gain, v -> Ui.fmt("%+.1f дБ", v));
        hint(voice, r, "Высота и тембр меняются отдельно. Мужчина → женщина: высота +6, тембр +3. "
                + "Женщина → мужчина: −5 и −3. Бурундук: +12 и +12. Гелий: высота 0, тембр +8.");

        GridPane gags = grid();
        r = 0;
        r = addRow(gags, r, "Скачки высоты", pitchJump, v -> v < 0.25 ? "выкл" : Ui.fmt("±%.1f пт", v));
        r = addRow(gags, r, "Заедание (лаги)", stutter, PresetEditorDialog::percentOrOff);
        r = addRow(gags, r, "Искажение", distortion, PresetEditorDialog::percentOrOff);
        r = addRow(gags, r, "«Цифра» (8-бит)", bitcrush, PresetEditorDialog::percentOrOff);
        r = addRow(gags, r, "Металл: частота", ringHz, PresetEditorDialog::hzOrOff);
        r = addRow(gags, r, "Металл: уровень", ringMix, PresetEditorDialog::percentOrOff);
        hint(gags, r, "Скачки: голос случайно прыгает вверх-вниз. Заедание: как на плохой связи.\n"
                + "Металл 30–110 Гц — жестяной робот, 300+ Гц — инопланетный звон.");

        GridPane tone = grid();
        r = 0;
        r = addRow(tone, r, "Срез низких", lowCut, PresetEditorDialog::hzOrOff);
        r = addRow(tone, r, "Срез высоких", highCut, PresetEditorDialog::hzOrOff);
        hint(tone, r, "Телефон: низкие 300 Гц, высокие 3400 Гц. Из-за стены: высокие 400 Гц.");

        GridPane movement = grid();
        r = 0;
        r = addRow(movement, r, "Вибрато: скорость", vibratoHz, v -> Ui.fmt("%.1f Гц", v));
        r = addRow(movement, r, "Вибрато: глубина", vibratoDepth, PresetEditorDialog::percentOrOff);
        r = addRow(movement, r, "Тремоло: скорость", tremoloHz, v -> Ui.fmt("%.1f Гц", v));
        r = addRow(movement, r, "Тремоло: глубина", tremoloDepth, PresetEditorDialog::percentOrOff);
        r = addRow(movement, r, "Хор", chorus, PresetEditorDialog::percentOrOff);
        hint(movement, r, "Вибрато качает высоту тона, тремоло — громкость, хор добавляет «двойников».");

        GridPane extra = grid();
        r = 0;
        r = addRow(extra, r, "Второй голос", harmony1, PresetEditorDialog::semitonesOrOff);
        r = addRow(extra, r, "Третий голос", harmony2, PresetEditorDialog::semitonesOrOff);
        r = addRow(extra, r, "Голоса: уровень", harmonyMix, PresetEditorDialog::percentOrOff);
        r = addRow(extra, r, "Флэнжер: скорость", flangerHz, v -> Ui.fmt("%.2f Гц", v));
        r = addRow(extra, r, "Флэнжер: уровень", flangerMix, PresetEditorDialog::percentOrOff);
        r = addRow(extra, r, "Обрывы связи", dropout, PresetEditorDialog::percentOrOff);
        r = addRow(extra, r, "Шипение", hiss, PresetEditorDialog::percentOrOff);
        hint(extra, r, "Второй голос −12 — дуэт с самим собой на октаву ниже. +16 и +19 поверх бурундука — хор.\n"
                + "Флэнжер 0.25 Гц — реактивный самолёт. Обрывы и шипение — плохая связь.");

        GridPane space = grid();
        r = 0;
        r = addRow(space, r, "Эхо: задержка", delayMs, v -> v == 0 ? "выкл" : Ui.fmt("%.0f мс", v));
        r = addRow(space, r, "Эхо: повторы", delayFeedback, Ui::percent);
        r = addRow(space, r, "Эхо: уровень", delayMix, PresetEditorDialog::percentOrOff);
        addRow(space, r, "Реверберация", reverb, PresetEditorDialog::percentOrOff);

        TabPane tabs = new TabPane(
                tab("Голос", voice), tab("Приколы", gags), tab("Фильтры", tone), tab("Колебания", movement),
                tab("Голоса и связь", extra), tab("Пространство", space));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        VBox content = new VBox(4, header, tabs);
        content.setPrefWidth(600);
        getDialogPane().setContent(content);

        ButtonType listen = new ButtonType("▶ Прослушать", ButtonBar.ButtonData.LEFT);
        ButtonType save = new ButtonType("Сохранить", ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(listen, save, Ui.CANCEL);
        getDialogPane().lookupButton(save).disableProperty().bind(name.textProperty().isEmpty());

        Button listenButton = (Button) getDialogPane().lookupButton(listen);
        if (preview == null) {
            listenButton.setDisable(true);
            listenButton.setTooltip(new javafx.scene.control.Tooltip(
                    "Сначала запишите фразу в «Проверке голоса»"));
        }
        // keep the dialog open: play instead of closing
        listenButton.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            if (preview != null) {
                preview.accept(toDraft("preview"));
            }
        });

        setResultConverter(button -> button == save ? toDraft(name.getText().strip()) : null);
    }

    private void load(VoicePreset p) {
        name.setText(p.getName());
        description.setText(p.getDescription());
        pitch.setValue(p.getPitchSemitones());
        formant.setValue(p.getFormantSemitones());
        robot.setValue(p.getRobot());
        whisper.setValue(p.getWhisper());
        pitchJump.setValue(p.getPitchJump());
        stutter.setValue(p.getStutter());
        gain.setValue(p.getGainDb());
        distortion.setValue(p.getDistortion());
        bitcrush.setValue(p.getBitcrush());
        lowCut.setValue(p.getLowCutHz());
        highCut.setValue(p.getHighCutHz());
        ringHz.setValue(p.getRingModHz());
        ringMix.setValue(p.getRingModMix());
        vibratoHz.setValue(p.getVibratoHz());
        vibratoDepth.setValue(p.getVibratoDepth());
        tremoloHz.setValue(p.getTremoloHz());
        tremoloDepth.setValue(p.getTremoloDepth());
        chorus.setValue(p.getChorusMix());
        delayMs.setValue(p.getDelayMs());
        delayFeedback.setValue(p.getDelayFeedback());
        delayMix.setValue(p.getDelayMix());
        reverb.setValue(p.getReverbMix());
        harmony1.setValue(p.getHarmony1Semitones());
        harmony2.setValue(p.getHarmony2Semitones());
        harmonyMix.setValue(p.getHarmonyMix());
        flangerHz.setValue(p.getFlangerHz());
        flangerMix.setValue(p.getFlangerMix());
        dropout.setValue(p.getDropout());
        hiss.setValue(p.getHiss());
    }

    private VoicePreset toDraft(String draftName) {
        double low = round(lowCut.getValue(), 1);
        double high = round(highCut.getValue(), 1);
        if (low > 0 && high > 0 && low >= high) {
            high = 0; // contradictory band: keep the low cut, drop the high cut
        }
        return new VoicePreset(draftName, VoiceCategory.CUSTOM)
                .withDescription(description.getText() == null || description.getText().isBlank()
                        ? null : description.getText().strip())
                .withPitch(round(pitch.getValue(), 10))
                .withFormant(round(formant.getValue(), 10))
                .withRobot(round(robot.getValue(), 100))
                .withWhisper(round(whisper.getValue(), 100))
                .withPitchJump(round(pitchJump.getValue(), 10))
                .withStutter(round(stutter.getValue(), 100))
                .withGain(round(gain.getValue(), 10))
                .withDistortion(round(distortion.getValue(), 100))
                .withBitcrush(round(bitcrush.getValue(), 100))
                .withBand(low, high)
                .withRingMod(round(ringHz.getValue(), 1), round(ringMix.getValue(), 100))
                .withVibrato(round(vibratoHz.getValue(), 10), round(vibratoDepth.getValue(), 100))
                .withTremolo(round(tremoloHz.getValue(), 10), round(tremoloDepth.getValue(), 100))
                .withChorus(round(chorus.getValue(), 100))
                .withDelay((int) Math.round(delayMs.getValue()),
                        round(delayFeedback.getValue(), 100), round(delayMix.getValue(), 100))
                .withReverb(round(reverb.getValue(), 100))
                .withHarmony(round(harmony1.getValue(), 1), round(harmony2.getValue(), 1),
                        round(harmonyMix.getValue(), 100))
                .withFlanger(round(flangerHz.getValue(), 100), round(flangerMix.getValue(), 100))
                .withDropout(round(dropout.getValue(), 100))
                .withHiss(round(hiss.getValue(), 100));
    }

    private static String semitonesOrOff(double v) {
        return Math.abs(v) < 0.5 ? "выкл" : Ui.fmt("%+.0f пт", v);
    }

    private static String percentOrOff(double v) {
        return v < 0.005 ? "выкл" : Ui.percent(v);
    }

    private static String hzOrOff(double v) {
        return v < 0.5 ? "выкл" : Ui.fmt("%.0f Гц", v);
    }

    private static double round(double v, int scale) {
        return Math.round(v * scale) / (double) scale;
    }

    private static Tab tab(String title, GridPane content) {
        return new Tab(title, content);
    }

    private static GridPane grid() {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(14, 16, 14, 16));
        ColumnConstraints labels = new ColumnConstraints(170);
        ColumnConstraints controls = new ColumnConstraints(300);
        controls.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(labels, controls, new ColumnConstraints(70));
        return grid;
    }

    private static int addRow(GridPane grid, int row, String text, Slider slider, DoubleFunction<String> format) {
        grid.add(new Label(text), 0, row);
        grid.add(slider, 1, row);
        grid.add(Ui.bindValueLabel(slider, format), 2, row);
        return row + 1;
    }

    private static void hint(GridPane grid, int row, String text) {
        Label l = new Label(text);
        l.getStyleClass().add("hint");
        l.setWrapText(true);
        grid.add(l, 0, row, 3, 1);
    }

    private static Slider slider(double min, double max, double step) {
        Slider s = new Slider(min, max, Math.max(min, Math.min(max, 0)));
        s.setBlockIncrement(step);
        s.setMajorTickUnit(step);
        s.setMinorTickCount(0);
        s.setSnapToTicks(true);
        return s;
    }
}
