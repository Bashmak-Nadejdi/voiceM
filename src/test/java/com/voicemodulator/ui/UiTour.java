package com.voicemodulator.ui;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.testutil.TestSupport;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Walks through the real windows on a throwaway database, checks the login flow and saves screenshots
 * for the user guide. Not part of the test suite; run its main method with the output folder as argument.
 */
public final class UiTour extends VoiceModulatorApp {

    private static final String PASSWORD = "demo2026pass";
    private static Path out;
    private static Path work;

    public static void main(String[] args) {
        try {
            out = Files.createDirectories(Path.of(args[0]).toAbsolutePath());
            work = Files.createTempDirectory("vm-tour");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        System.setProperty("db.url", "jdbc:sqlite:" + work.resolve("tour.db"));
        Application.launch(UiTour.class);
    }

    private Stage stage;

    @Override
    public void start(Stage primaryStage) {
        super.start(primaryStage);
        stage = primaryStage;
        Thread t = new Thread(() -> {
            int code = 0;
            try {
                tour();
                System.out.println("TOUR OK");
            } catch (Throwable e) {
                e.printStackTrace();
                code = 1;
            }
            Runtime.getRuntime().halt(code);
        }, "tour");
        t.setDaemon(true);
        t.start();
    }

    private void tour() throws Exception {
        pause(1200);
        login("demo", "short", "short");
        waitFor(() -> text("#message").contains("Пароль"));
        shot("02-validation", stage);
        fx(() -> {
            ((TextField) find("#username")).setText("");
            ((AuthView) stage.getScene().getRoot()).showMessage("");
            return null;
        });
        shot("01-create-account", stage);
        login("demo", PASSWORD, PASSWORD);
        waitFor(() -> core() != null && find("#account-menu") != null);

        VoiceModulatorCore core = core();
        fx(() -> {
            long p = core.profiles().getActiveProfile().getId();
            String[] names = {"Гудок", "Аплодисменты", "Барабаны", "Сирена", "Звонок"};
            int[] plays = {14, 9, 6, 3, 0};
            for (int i = 0; i < names.length; i++) {
                Path wav = TestSupport.writeWav(work.resolve("sound" + i + ".wav"), 44_100f, 300 + 60 * i, 0.3);
                long id = core.soundboard().addSound(p, names[i], wav.toString(), "Ctrl+" + (i + 1), 0.8).getId();
                for (int n = 0; n < plays[i]; n++) {
                    core.soundboard().recordPlay(id);
                }
            }
            VoicePreset robot = core.voiceCatalog().listAvailable(p).stream()
                    .filter(v -> v.getName().toLowerCase().contains("робот")).findFirst().orElseThrow();
            core.audio().selectPreset(robot.getId());
            core.profiles().renameProfile(p, "Игры"); // renaming also triggers a refresh
            core.profiles().switchProfile(core.profiles().createProfile("Работа").getId());
            core.profiles().switchProfile(p);
            return null;
        });
        pause(1500);
        shot("03-main-window", stage);

        MenuButton menu = (MenuButton) fx(() -> find("#account-menu"));
        fx(() -> {
            stage.toFront();
            stage.requestFocus();
            menu.show();
            return null;
        });
        pause(500);
        for (Window w : fx(() -> java.util.List.copyOf(Window.getWindows()))) {
            if (w != stage) {
                shot("04-account-menu", w);
            }
        }
        fx(() -> {
            menu.hide();
            return null;
        });
        item(menu, "Отчёт");
        dialogShot("05-report");
        fire(".icon-button");
        dialogShot("06-settings");

        Path backup = work.resolve("demo.vmbackup");
        fx(() -> {
            saveBackup(backup);
            core.profiles().createProfile("После копии");
            restoreWhileLoggedIn(backup);
            return null;
        });
        waitFor(() -> core() == null && text("#message").contains("восстановлена"));
        shot("09-restored", stage);
        login("demo", PASSWORD, "");
        waitFor(() -> core() != null && find("#account-menu") != null);
        fx(() -> {
            java.util.List<String> names = core().profiles().listProfiles().stream().map(x -> x.getName()).toList();
            if (names.contains("После копии") || !names.contains("Игры")) {
                throw new IllegalStateException("Restore did not bring the old data back: " + names);
            }
            // reading the paths proves that the restored values decrypt with the same password
            long p = core().profiles().getActiveProfile().getId();
            if (!core().soundboard().listSounds(p).get(0).getFilePath().endsWith(".wav")) {
                throw new IllegalStateException("Sound path was not decrypted");
            }
            return null;
        });
        MenuButton menuAgain = (MenuButton) fx(() -> find("#account-menu"));
        item(menuAgain, "Выйти");
        waitFor(() -> core() == null && find("#repeated") == null && find("#submit") != null);
        pause(500);
        shot("07-login", stage);
        for (int i = 0; i < 5; i++) {
            waitFor(() -> !find("#submit").isDisabled());
            login("demo", "wrong" + i + "pass", "");
            waitFor(() -> !text("#message").isEmpty() && text("#submit").equals("Войти"));
        }
        waitFor(() -> text("#message").contains("заблокирован") && find("#submit").isDisabled());
        pause(300);
        shot("08-locked", stage);
    }

    private void login(String name, String password, String repeated) throws Exception {
        fx(() -> {
            ((TextField) find("#username")).setText(name);
            ((TextField) find("#password")).setText(password);
            if (find("#repeated") != null) {
                ((TextField) find("#repeated")).setText(repeated);
            }
            ((Button) find("#submit")).fire();
            return null;
        });
    }

    private Node find(String selector) {
        return stage.getScene().getRoot().lookup(selector);
    }

    private String text(String selector) {
        return find(selector) instanceof javafx.scene.control.Labeled l ? l.getText() : "";
    }

    private void item(MenuButton menu, String prefix) {
        MenuItem item = menu.getItems().stream().filter(i -> i.getText() != null && i.getText().startsWith(prefix))
                .findFirst().orElseThrow();
        Platform.runLater(item::fire); // may block in showAndWait
    }

    private void fire(String selector) {
        Platform.runLater(() -> ((Button) find(selector)).fire());
    }

    private void dialogShot(String name) throws Exception {
        waitFor(() -> Window.getWindows().size() > 1);
        pause(700);
        Window dialog = fx(() -> Window.getWindows().stream().filter(w -> w != stage).findFirst().orElseThrow());
        shot(name, dialog);
        fx(() -> {
            dialog.hide();
            return null;
        });
        waitFor(() -> Window.getWindows().size() == 1);
    }

    private void shot(String name, Window window) throws Exception {
        pause(300);
        WritableImage image = fx(() -> {
            Parent root = window.getScene().getRoot();
            SnapshotParameters p = new SnapshotParameters();
            p.setTransform(Transform.scale(2, 2));
            p.setFill(Color.web("#0f1114"));
            return root.snapshot(p, null);
        });
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage png = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        PixelReader pixels = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                png.setRGB(x, y, pixels.getArgb(x, y));
            }
        }
        ImageIO.write(png, "png", out.resolve(name + ".png").toFile());
        System.out.println("saved " + name + " " + w + "x" + h);
    }

    private static <T> T fx(Supplier<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.get());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        return result.get();
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        long end = System.nanoTime() + 20_000_000_000L;
        while (!fx(condition::getAsBoolean)) {
            if (System.nanoTime() > end) {
                throw new IllegalStateException("Timed out waiting for the UI");
            }
            pause(100);
        }
    }

    private static void pause(long millis) throws InterruptedException {
        Thread.sleep(millis);
    }
}