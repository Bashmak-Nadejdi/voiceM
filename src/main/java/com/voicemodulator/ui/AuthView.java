package com.voicemodulator.ui;

import com.voicemodulator.security.AuthService;
import com.voicemodulator.security.Session;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.Arrays;
import java.util.function.Consumer;

/** First screen of the program: creates the account on the first run, afterwards asks for the password. */
final class AuthView extends StackPane {

    private final AuthService auth;
    private final Consumer<Session> onSession;
    private final boolean creating;

    private final TextField username = new TextField();
    private final PasswordField password = new PasswordField();
    private final PasswordField repeated = new PasswordField();
    private final Label message = new Label();
    private final Button submit = new Button();
    private final Timeline lockTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateLock()));
    private boolean busy;
    private boolean locked;

    /** @param onRestore opens the "restore from backup" flow; offered only while there is no account yet */
    AuthView(AuthService auth, Consumer<Session> onSession, Runnable onRestore) {
        this.auth = auth;
        this.onSession = onSession;
        this.creating = !auth.hasAccount();
        getStyleClass().addAll("root-pane", "auth-view");

        Label logoVoice = new Label("Voice");
        logoVoice.getStyleClass().addAll("app-title", "logo-voice");
        Label logoMod = new Label("Modulator");
        logoMod.getStyleClass().addAll("app-title", "logo-mod");
        HBox logo = new HBox(8, logoVoice, logoMod);
        logo.setAlignment(Pos.CENTER);

        Label title = new Label(creating ? "Создайте аккаунт" : "Вход");
        title.getStyleClass().add("auth-title");
        username.setId("username");
        password.setId("password");
        repeated.setId("repeated");
        submit.setId("submit");
        message.setId("message");
        message.getStyleClass().add("auth-error");
        message.setWrapText(true);
        submit.setText(creating ? "Создать и войти" : "Войти");
        submit.getStyleClass().add("accent");
        submit.setMaxWidth(Double.MAX_VALUE);
        submit.setDefaultButton(true);
        submit.setOnAction(e -> submit());

        VBox card = new VBox(8, logo, title, field("Имя", username), field("Пароль", password));
        if (creating) {
            Label hint = new Label("Не короче " + AuthService.MIN_PASSWORD + " символов, с буквой и цифрой. "
                    + "Паролем шифруются данные, поэтому восстановить его нельзя: запомните его.");
            hint.getStyleClass().add("hint");
            hint.setWrapText(true);
            hint.setMinHeight(USE_PREF_SIZE);
            card.getChildren().addAll(field("Пароль ещё раз", repeated), hint);
        }
        card.getChildren().addAll(message, submit);
        if (creating) {
            Hyperlink restore = new Hyperlink("Восстановить из резервной копии…");
            restore.setOnAction(e -> onRestore.run());
            HBox row = new HBox(restore);
            row.setAlignment(Pos.CENTER);
            card.getChildren().add(row);
        }
        card.getStyleClass().add("auth-card");
        card.setMaxSize(380, USE_PREF_SIZE);
        getChildren().add(card);

        showMessage("");
        lockTimer.setCycleCount(Animation.INDEFINITE);
        updateLock();
        Platform.runLater(username::requestFocus);
    }

    private static VBox field(String label, TextField input) {
        Label caption = new Label(label);
        caption.getStyleClass().add("caption");
        caption.setLabelFor(input);
        return new VBox(4, caption, input);
    }

    private void submit() {
        if (busy || locked) {
            return;
        }
        String name = username.getText();
        char[] pass = password.getText().toCharArray();
        char[] again = repeated.getText().toCharArray();
        password.clear();
        repeated.clear();
        setBusy(true);
        showMessage("");
        // PBKDF2 takes a noticeable moment by design, so it runs off the UI thread
        Ui.background(() -> {
            try {
                return creating ? auth.createAccount(name, pass, again) : auth.login(name, pass);
            } finally {
                Arrays.fill(pass, '\0');
                Arrays.fill(again, '\0');
            }
        }, onSession, error -> {
            setBusy(false);
            showMessage(Ui.messageOf(error));
            updateLock();
            password.requestFocus();
        });
    }

    /** Shown while the program is loading after the login, and undone when loading fails. */
    void setBusy(boolean value) {
        busy = value;
        submit.setText(value ? "Подождите…" : creating ? "Создать и войти" : "Войти");
        updateDisabled();
    }

    void showMessage(String text) {
        message.setText(text);
        message.setVisible(!text.isEmpty());
        message.setManaged(!text.isEmpty());
        message.setMinHeight(USE_PREF_SIZE);
    }

    private void updateLock() {
        java.time.Duration left = auth.lockRemaining();
        boolean was = locked;
        locked = !left.isZero();
        if (locked) {
            showMessage(AuthService.lockedMessage(left));
            lockTimer.play();
        } else {
            lockTimer.stop();
            if (was) {
                showMessage("");
            }
        }
        updateDisabled();
    }

    private void updateDisabled() {
        submit.setDisable(busy || locked);
        username.setDisable(busy || locked);
        password.setDisable(busy || locked);
        repeated.setDisable(busy || locked);
    }
}