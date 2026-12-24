package com.voicemodulator.ui;

import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.service.Hotkeys;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/** Small helpers shared by the UI classes. */
final class Ui {

    private static final Map<VoiceCategory, String> CATEGORY_NAMES = Map.of(
            VoiceCategory.BASIC, "Базовые",
            VoiceCategory.HUMAN, "Человек",
            VoiceCategory.ROBOTIC, "Робот",
            VoiceCategory.CREATURE, "Существа",
            VoiceCategory.FUNNY, "Смешные",
            VoiceCategory.AMBIENT, "Атмосфера",
            VoiceCategory.CUSTOM, "Мои");

    private static final Map<KeyCode, String> NAMED_KEYS = Map.ofEntries(
            Map.entry(KeyCode.BACK_SPACE, "BACKSPACE"),
            Map.entry(KeyCode.PRINTSCREEN, "PRINTSCREEN"),
            Map.entry(KeyCode.BACK_QUOTE, "BACK_QUOTE"),
            Map.entry(KeyCode.QUOTE, "QUOTE"));

    static final ButtonType OK = new ButtonType("OK", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
    static final ButtonType CANCEL = new ButtonType("Отмена", javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
    static final ButtonType YES = new ButtonType("Да", javafx.scene.control.ButtonBar.ButtonData.YES);
    static final ButtonType NO = new ButtonType("Нет", javafx.scene.control.ButtonBar.ButtonData.NO);

    /** Family of the bundled display font (Unbounded Black); platforms name it differently. */
    private static String displayFamily = "Unbounded Black";

    private Ui() {
    }

    /** Loads the fonts shipped in /ui/fonts. Call once before the first window is built. */
    static void loadFonts() {
        for (String file : new String[]{"Rubik-Regular.ttf", "Rubik-Bold.ttf", "Unbounded-Black.ttf"}) {
            try (java.io.InputStream in = Ui.class.getResourceAsStream("/ui/fonts/" + file)) {
                javafx.scene.text.Font f = in == null ? null : javafx.scene.text.Font.loadFont(in, 12);
                if (f != null && file.startsWith("Unbounded")) {
                    displayFamily = f.getFamily();
                }
            } catch (java.io.IOException ignored) {
                // a missing font only falls back to the system font
            }
        }
    }

    /** Sets the big chunky display font on a label or button; size and colour come from CSS. */
    static <T extends javafx.scene.control.Labeled> T display(T node) {
        node.getStyleClass().add("display"); // the strict theme uses the regular UI font
        return node;
    }

    static final java.util.List<String> NEON_CLASSES = java.util.List.of("neon-0", "neon-1", "neon-2", "neon-3", "neon-4");

    /** One of five neon colours by position, as a style class ("neon-0".."neon-4"). */
    static String neonClass(int index) {
        return NEON_CLASSES.get(Math.floorMod(index, NEON_CLASSES.size()));
    }

    /** Puts {@code node} on exactly one neon colour class. */
    static void setNeon(javafx.scene.Node node, int index) {
        node.getStyleClass().removeAll(NEON_CLASSES);
        node.getStyleClass().add(neonClass(index));
    }

    /** A two-letter badge for a voice name: "Гелиевый робот" → "ГР", "Пират" → "ПИ". */
    static String monogram(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        String[] words = name.strip().split("[\\s\\-]+");
        String m = words.length > 1 && !words[1].isEmpty()
                ? words[0].substring(0, 1) + words[1].substring(0, 1)
                : words[0].substring(0, Math.min(2, words[0].length()));
        return m.toUpperCase(Locale.ROOT);
    }

    /** A simple outline icon drawn from SVG path data; colour follows the CSS class "icon". */
    static javafx.scene.shape.SVGPath icon(String path) {
        javafx.scene.shape.SVGPath p = new javafx.scene.shape.SVGPath();
        p.setContent(path);
        p.setFillRule(javafx.scene.shape.FillRule.EVEN_ODD);
        p.getStyleClass().add("icon");
        return p;
    }

    static final String MIC_ICON = "M12 2a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3z"
            + "M5 10h2a5 5 0 0 0 10 0h2a7 7 0 0 1-6 6.9V20h3v2H8v-2h3v-3.1A7 7 0 0 1 5 10z";
    static final String HEADSET_ICON = "M12 3a9 9 0 0 0-9 9v6a3 3 0 0 0 3 3h2v-8H5v-1a7 7 0 0 1 14 0v1h-3v8h2"
            + "a3 3 0 0 0 3-3v-6a9 9 0 0 0-9-9z";
    static final String GEAR_ICON = "M10 2h4l.6 2.6 1.9.8 2.3-1.4 2.8 2.8-1.4 2.3.8 1.9L22 10v4l-2.6.6-.8 1.9 1.4 2.3"
            + "-2.8 2.8-2.3-1.4-1.9.8L14 22h-4l-.6-2.6-1.9-.8-2.3 1.4-2.8-2.8 1.4-2.3-.8-1.9L2 14v-4l2.6-.6.8-1.9"
            + "-1.4-2.3 2.8-2.8 2.3 1.4 1.9-.8z M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7z";

    /** Gives a dialog the owner window's (dark) stylesheet. */
    static <D extends javafx.scene.control.Dialog<?>> D style(D dialog, Window owner) {
        if (dialog instanceof javafx.scene.control.TextInputDialog
                || (dialog instanceof Alert a && a.getAlertType() == Alert.AlertType.ERROR)) {
            dialog.getDialogPane().getButtonTypes().replaceAll(b ->
                    b == ButtonType.OK ? OK : b == ButtonType.CANCEL ? CANCEL : b);
        }
        if (owner != null) {
            dialog.initOwner(owner);
            if (owner.getScene() != null) {
                dialog.getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
            }
        }
        return dialog;
    }

    static String categoryName(VoiceCategory c) {
        return c == null ? "Все категории" : CATEGORY_NAMES.getOrDefault(c, c.getDisplayName());
    }

    /** Text for the user: every violation on its own line, or the exception's message. */
    static String messageOf(Throwable error) {
        if (error instanceof com.voicemodulator.exception.ValidationException v && v.getViolations() != null) {
            return String.join("\n", v.getViolations());
        }
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }

    /** Shows an error dialog with the exception's message. */
    static void showError(Window owner, String title, Throwable error) {
        Alert alert = style(new Alert(Alert.AlertType.ERROR), owner);
        alert.setTitle("Ошибка");
        alert.setHeaderText(title);
        alert.setContentText(messageOf(error));
        alert.showAndWait();
    }

    static boolean confirm(Window owner, String question) {
        Alert alert = style(new Alert(Alert.AlertType.CONFIRMATION, question, YES, NO), owner);
        alert.setTitle("Подтверждение");
        alert.setHeaderText(null);
        return alert.showAndWait().filter(YES::equals).isPresent();
    }

    /** Runs a core call, showing an error dialog instead of propagating the exception. */
    static <T> Optional<T> attempt(Window owner, String title, Supplier<T> action) {
        try {
            return Optional.ofNullable(action.get());
        } catch (RuntimeException e) {
            showError(owner, title, e);
            return Optional.empty();
        }
    }

    static void attempt(Window owner, String title, Runnable action) {
        attempt(owner, title, () -> {
            action.run();
            return Boolean.TRUE;
        });
    }

    /** Runs blocking work off the FX thread, then delivers the result (or error) back on it. */
    static <T> void background(Supplier<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        Thread t = new Thread(() -> {
            try {
                T result = work.get();
                Platform.runLater(() -> onSuccess.accept(result));
            } catch (Throwable e) {
                Platform.runLater(() -> onError.accept(e));
            }
        }, "ui-worker");
        t.setDaemon(true);
        t.start();
    }

    static void runOnFx(Runnable r) {
        if (Platform.isFxApplicationThread()) {
            r.run();
        } else {
            Platform.runLater(r);
        }
    }

    /** A slider with a live value label next to it. */
    static Label bindValueLabel(Slider slider, DoubleFunction<String> format) {
        Label label = new Label(format.apply(slider.getValue()));
        label.getStyleClass().add("value-label");
        label.setMinWidth(64);
        slider.valueProperty().addListener((obs, o, n) -> label.setText(format.apply(n.doubleValue())));
        return label;
    }

    static String percent(double v) {
        return Math.round(v * 100) + " %";
    }

    static String fmt(String pattern, Object... args) {
        return String.format(Locale.ROOT, pattern, args);
    }

    /**
     * Converts a key press into the core's hotkey notation ("CTRL+ALT+F1"),
     * or {@code null} if it is a bare modifier or a key the core doesn't know.
     */
    static String hotkeyOf(KeyEvent e) {
        KeyCode code = e.getCode();
        if (code == null || code.isModifierKey() || code == KeyCode.UNDEFINED) {
            return null;
        }
        String key;
        if (code.isLetterKey() || code.isFunctionKey()) {
            key = code.getName().toUpperCase(Locale.ROOT);
        } else if (code.isKeypadKey() && code.isDigitKey()) {
            key = "NUMPAD" + code.getName().replaceAll("\\D", "");
        } else if (code.isDigitKey()) {
            key = code.getName();
        } else {
            key = NAMED_KEYS.getOrDefault(code, code.name());
        }
        StringBuilder sb = new StringBuilder();
        if (e.isControlDown()) sb.append("CTRL+");
        if (e.isAltDown()) sb.append("ALT+");
        if (e.isShiftDown()) sb.append("SHIFT+");
        if (e.isMetaDown()) sb.append("META+");
        try {
            return Hotkeys.normalize(sb.append(key).toString());
        } catch (RuntimeException invalid) {
            return null;
        }
    }
}
