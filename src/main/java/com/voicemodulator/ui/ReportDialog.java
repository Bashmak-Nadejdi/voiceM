package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.report.ReportService;
import com.voicemodulator.report.SoundUsage;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.File;
import java.util.List;
import java.util.function.Function;

/** "Most used sounds" report with a profile filter and CSV export. */
final class ReportDialog extends Dialog<Void> {

    private final VoiceModulatorCore core;
    private final TableView<SoundUsage> table = new TableView<>();
    private final Label total = new Label();

    ReportDialog(Window owner, VoiceModulatorCore core) {
        this.core = core;
        Ui.style(this, owner);
        setTitle("Отчёт");
        setHeaderText(null);
        setResizable(true);

        Label title = new Label("Самые используемые звуки");
        title.getStyleClass().add("section-title");
        ComboBox<UserProfile> profile = new ComboBox<>();
        profile.getItems().add(null);
        profile.getItems().addAll(core.profiles().listProfiles());
        profile.setConverter(new StringConverter<>() {
            @Override
            public String toString(UserProfile p) {
                return p == null ? "Все профили" : p.getName();
            }

            @Override
            public UserProfile fromString(String s) {
                return null;
            }
        });
        profile.setPromptText("Все профили");
        profile.valueProperty().addListener((obs, o, n) -> load(n));
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox header = new HBox(10, title, gap, profile);
        header.setAlignment(Pos.CENTER_LEFT);

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Звуков пока нет"));
        table.getColumns().add(column("Звук", 190, SoundUsage::sound));
        table.getColumns().add(column("Профиль", 130, SoundUsage::profile));
        table.getColumns().add(column("Клавиша", 100, r -> r.hotkey() == null ? "" : r.hotkey()));
        table.getColumns().add(column("Проигрываний", 110, SoundUsage::plays));
        table.getColumns().add(column("Последний раз", 130, ReportService::formatTime));
        VBox.setVgrow(table, Priority.ALWAYS);

        Button export = new Button("Сохранить в CSV…");
        export.setOnAction(e -> export());
        Region gap2 = new Region();
        HBox.setHgrow(gap2, Priority.ALWAYS);
        HBox footer = new HBox(10, total, gap2, export);
        footer.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(12, header, table, footer);
        content.setPadding(new Insets(16));
        content.setPrefSize(720, 440);
        getDialogPane().setContent(content);
        getDialogPane().getButtonTypes().add(new ButtonType("Закрыть", ButtonBar.ButtonData.CANCEL_CLOSE));
        load(null);
    }

    private static <T> TableColumn<SoundUsage, T> column(String title, double width, Function<SoundUsage, T> value) {
        TableColumn<SoundUsage, T> c = new TableColumn<>(title);
        c.setPrefWidth(width);
        c.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(value.apply(d.getValue())));
        return c;
    }

    private void load(UserProfile profile) {
        List<SoundUsage> rows = core.reports().soundUsage(profile == null ? null : profile.getId());
        table.getItems().setAll(rows);
        total.setText("Звуков: " + rows.size() + " · проигрываний: " + ReportService.totalPlays(rows));
    }

    private void export() {
        Window window = getDialogPane().getScene().getWindow();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Сохранить отчёт");
        chooser.setInitialFileName("sound-report.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Таблица CSV", "*.csv"));
        File file = chooser.showSaveDialog(window);
        if (file != null) {
            Ui.attempt(window, "Не удалось сохранить отчёт", () -> {
                ReportService.exportCsv(List.copyOf(table.getItems()), file.toPath());
                total.setText("Сохранено: " + file.getName());
            });
        }
    }
}