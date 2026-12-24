package com.voicemodulator.ui;

import com.voicemodulator.audio.AudioDeviceInfo;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.service.InputValidator;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Audio settings of the active profile. Returns the modified settings object. */
final class SettingsDialog extends Dialog<AppSettings> {

    private static final String SYSTEM_DEFAULT = "Системное по умолчанию";

    SettingsDialog(Window owner, AppSettings settings, List<AudioDeviceInfo> inputs, List<AudioDeviceInfo> outputs) {
        initOwner(owner);
        setTitle("Настройки");
        setHeaderText(null);
        getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());

        ComboBox<String> input = deviceBox(inputs, settings.getInputDeviceName());
        ComboBox<String> output = deviceBox(outputs, settings.getOutputDeviceName());

        CheckBox monitor = new CheckBox("Слышать себя и звуки в наушниках (устройство по умолчанию)");
        monitor.setSelected(settings.isMonitorEnabled());

        Slider soundboardVolume = new Slider(0, 1, settings.getSoundboardVolume());

        ComboBox<Float> sampleRate = new ComboBox<>();
        sampleRate.getItems().addAll(InputValidator.SUPPORTED_SAMPLE_RATES.stream().sorted().toList());
        sampleRate.setValue(settings.getSampleRate());
        sampleRate.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(Float v) {
                return v == null ? "" : Ui.fmt("%.0f Гц", v);
            }

            @Override
            public Float fromString(String s) {
                return null;
            }
        });

        ComboBox<Integer> bufferSize = new ComboBox<>();
        for (int b = InputValidator.MIN_BUFFER_SIZE; b <= InputValidator.MAX_BUFFER_SIZE; b *= 2) {
            bufferSize.getItems().add(b);
        }
        bufferSize.setValue(settings.getBufferSize());

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(16));
        ColumnConstraints c1 = new ColumnConstraints();
        ColumnConstraints c2 = new ColumnConstraints(360);
        c2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(c1, c2, new ColumnConstraints());

        int row = 0;
        grid.add(new Label("Микрофон"), 0, row);
        grid.add(input, 1, row++, 2, 1);
        grid.add(new Label("Вывод звука"), 0, row);
        grid.add(output, 1, row++, 2, 1);
        Label hint = new Label("Для Discord и игр выберите здесь виртуальный кабель (например, VB-CABLE),\n"
                + "а в Discord или игре укажите этот кабель как микрофон.");
        hint.getStyleClass().add("hint");
        grid.add(hint, 1, row++, 2, 1);
        grid.add(monitor, 1, row++, 2, 1);
        grid.add(new Label("Громкость звуков"), 0, row);
        grid.add(soundboardVolume, 1, row);
        grid.add(Ui.bindValueLabel(soundboardVolume, Ui::percent), 2, row++);
        grid.add(new Label("Частота"), 0, row);
        grid.add(sampleRate, 1, row++);
        grid.add(new Label("Буфер (сэмплов)"), 0, row);
        grid.add(bufferSize, 1, row++);
        Label bufHint = new Label("Меньше буфер — меньше задержка, но возможны щелчки.");
        bufHint.getStyleClass().add("hint");
        grid.add(bufHint, 1, row, 2, 1);

        getDialogPane().setContent(grid);
        ButtonType save = new ButtonType("Сохранить", ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(save, Ui.CANCEL);

        setResultConverter(button -> {
            if (button != save) {
                return null;
            }
            settings.setInputDeviceName(deviceName(input.getValue()));
            settings.setOutputDeviceName(deviceName(output.getValue()));
            settings.setMonitorEnabled(monitor.isSelected());
            settings.setSoundboardVolume(Math.round(soundboardVolume.getValue() * 100) / 100.0);
            settings.setSampleRate(sampleRate.getValue());
            settings.setBufferSize(bufferSize.getValue());
            return settings;
        });
    }

    private static ComboBox<String> deviceBox(List<AudioDeviceInfo> devices, String current) {
        List<String> names = new ArrayList<>();
        names.add(SYSTEM_DEFAULT);
        devices.forEach(d -> names.add(d.name()));
        if (current != null && !names.contains(current)) {
            names.add(current); // saved device that is currently unplugged
        }
        ComboBox<String> box = new ComboBox<>();
        box.getItems().setAll(names);
        box.setValue(Objects.requireNonNullElse(current, SYSTEM_DEFAULT));
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private static String deviceName(String choice) {
        return choice == null || SYSTEM_DEFAULT.equals(choice) ? null : choice;
    }
}
