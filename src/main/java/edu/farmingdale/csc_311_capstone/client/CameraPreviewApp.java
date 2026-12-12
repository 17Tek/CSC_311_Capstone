package edu.farmingdale.csc_311_capstone.client;

import edu.farmingdale.csc_311_capstone.client.camera.CameraService;
import edu.farmingdale.csc_311_capstone.client.camera.JavaCvCameraService;
import javafx.animation.PauseTransition;
import javafx.animation.AnimationTimer;
import javafx.scene.shape.Rectangle;
import javafx.scene.paint.Color;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.scene.Group;
import edu.farmingdale.csc_311_capstone.client.audio.AudioManager;

//for background image
import javafx.scene.layout.*;
import javafx.scene.layout.BackgroundImage;
import javafx.scene.layout.BackgroundPosition;
import javafx.scene.layout.BackgroundRepeat;
import javafx.scene.layout.BackgroundSize;
import javafx.util.Duration;

import java.io.ByteArrayInputStream;

public class CameraPreviewApp extends Application {

    private static final String SERVER = "http://localhost:8080";

    private final CameraService camera = new JavaCvCameraService();
    private final CallClient client = new CallClient(SERVER);
    private final AudioManager audio = new AudioManager();

    private final Label status = new Label("Log in or sign up to start");

    @Override
    public void start(Stage stage) {

        //setting status text to be bold
        status.setStyle("-fx-font-weight: bold;");

        ImageView myView = videoView();
        ImageView partnerView = videoView();

        TextField username = new TextField();
        username.setPromptText("Username");
        PasswordField password = new PasswordField();
        password.setPromptText("Password");
        Button loginBtn = new Button("Log in");
        Button signUpBtn = new Button("Sign up");

        Button startBtn = new Button("Start camera");
        Button stopBtn = new Button("Stop camera");
        Button findBtn = new Button("Find partner");
        Button nextBtn = new Button("Next");
        Button muteBtn = new Button();
        muteBtn.setDisable(true);
        audio.setMuted(true);

        updateMicButton(muteBtn);

        // buttons are transparent
        loginBtn.setOpacity(0);
        signUpBtn.setOpacity(0);
        startBtn.setOpacity(0);
        stopBtn.setOpacity(0);
        findBtn.setOpacity(0);
        nextBtn.setOpacity(0);

        // text field backgrounds and borders transparent
        username.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-border-color: transparent;"
        );

        password.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-border-color: transparent;"
        );

        findBtn.setDisable(true);
        nextBtn.setDisable(true);

        CallClient.Listener callEvents = new CallClient.Listener() {
            @Override
            public void onMatched(String partnerName) {
                Platform.runLater(() -> {
                    setStatus("Talking to " + partnerName);

                    try {
                        audio.setMuted(true);
                        audio.start(client::sendAudio);
                        updateMicButton(muteBtn);
                        muteBtn.setDisable(false);
                    } catch (Exception ex) {
                        setStatus("Audio error: " + ex.getMessage());
                    }
                });
            }
            @Override
            public void onPartnerLeft() {
                Platform.runLater(() -> {
                    audio.stop();
                    audio.setMuted(true);
                    muteBtn.setDisable(true);
                    updateMicButton(muteBtn);
                    partnerView.setImage(null);
                    setStatus("Partner left. Press Find partner or Next");
                });
            }
            @Override public void onPartnerFrame(byte[] jpeg) {
                Image image = new Image(new ByteArrayInputStream(jpeg));
                Platform.runLater(() -> partnerView.setImage(image));
            }
            @Override
            public void onPartnerAudio(byte[] audioBytes) {
                audio.receiveAudio(audioBytes);
            }
            @Override
            public void onDisconnected(String reason) {
                Platform.runLater(() -> {
                    audio.stop();
                    audio.setMuted(true);
                    muteBtn.setDisable(true);
                    updateMicButton(muteBtn);

                    setStatus("Disconnected from server: " + reason);
                });
            }
        };

        Runnable afterLogin = () -> {
            findBtn.setDisable(false);
            nextBtn.setDisable(false);
            loginBtn.setDisable(true);
            signUpBtn.setDisable(true);
        };
        loginBtn.setOnAction(e -> authenticate(false, username.getText(), password.getText(), callEvents, afterLogin));
        signUpBtn.setOnAction(e -> authenticate(true, username.getText(), password.getText(), callEvents, afterLogin));

        startBtn.setOnAction(e -> {
            setStatus("Starting camera...");
            camera.start(jpegBytes -> {
                client.sendFrame(jpegBytes);
                Image image = new Image(new ByteArrayInputStream(jpegBytes));
                Platform.runLater(() -> myView.setImage(image));
            });
        });
        stopBtn.setOnAction(e -> {
            camera.stop();
            myView.setImage(null);
        });
        findBtn.setOnAction(e -> {
            client.findPartner();
            setStatus("Looking for a partner...");
        });
        muteBtn.setOnAction(e -> {
            boolean muted = !audio.isMuted();
            audio.setMuted(muted);

            updateMicButton(muteBtn);
        });
        nextBtn.setOnAction(e -> {
            audio.stop();
            audio.setMuted(true);
            muteBtn.setDisable(true);
            updateMicButton(muteBtn);

            partnerView.setImage(null);
            client.next();
            setStatus("Looking for a new partner...");
        });

        HBox loginRow = new HBox(10, username, password, loginBtn, signUpBtn);
        HBox videos = new HBox(10, labeled("", myView), labeled("", partnerView));
        HBox micMeter = new HBox(3);
        micMeter.setAlignment(Pos.CENTER);
        micMeter.setStyle(
                "-fx-background-color: #202020;" +
                        "-fx-padding: 4;" +
                        "-fx-border-color: black;" +
                        "-fx-border-width: 2;"
        );

        Rectangle[] bars = new Rectangle[12];

        for (int i = 0; i < bars.length; i++) {
            bars[i] = new Rectangle(5, 16);
            bars[i].setFill(Color.web("#444444"));
            micMeter.getChildren().add(bars[i]);
        }

        AnimationTimer meterTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                double level = audio.getAudioLevel();
                int activeBars = (int) Math.ceil(level * bars.length);

                for (int i = 0; i < bars.length; i++) {
                    if (i >= activeBars) {
                        bars[i].setFill(Color.web("#444444"));
                    } else if (i < 7) {
                        bars[i].setFill(Color.web("#66BC53"));
                    } else if (i < 10) {
                        bars[i].setFill(Color.web("#F7D774"));
                    } else {
                        bars[i].setFill(Color.web("#E65B58"));
                    }
                }
            }
        };

        meterTimer.start();

        stage.addEventHandler(
                javafx.stage.WindowEvent.WINDOW_HIDDEN,
                e -> meterTimer.stop()
        );

        HBox callRow = new HBox(
                10, startBtn, stopBtn, findBtn,
                nextBtn, status, muteBtn, micMeter
        );
        loginRow.setAlignment(Pos.CENTER_LEFT);
        callRow.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(10, loginRow, videos, callRow);
        root.setPadding(new Insets(10));

        // loading background image
        Image backgroundImage = new Image(
                getClass().getResource("/images/background.png").toExternalForm()
        );

        BackgroundImage bg = new BackgroundImage(
                backgroundImage,
                BackgroundRepeat.NO_REPEAT,
                BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER,
                new BackgroundSize(
                        100, 100, true, true, false, true
                )
        );

        root.setBackground(new Background(bg));

        stage.setTitle("Video Chat");

// Wrap the layout so it can be scaled as one piece
        StackPane wrapper = new StackPane(new Group(root));
        wrapper.setStyle("-fx-background-color: linear-gradient(to right, #f07db5, #f7d774);"); //follows images color scheme
        Scene scene = new Scene(wrapper);
        stage.setScene(scene);
        stage.show();

// Remember the size the window opened at, then scale everything evenly from there
        double baseW = scene.getWidth();
        double baseH = scene.getHeight();
        root.scaleXProperty().bind(Bindings.min(
                scene.widthProperty().divide(baseW),
                scene.heightProperty().divide(baseH)));
        root.scaleYProperty().bind(root.scaleXProperty());
        double dw = stage.getWidth() - baseW;
        double dh = stage.getHeight() - baseH;
        PauseTransition snap = new PauseTransition(Duration.millis(300));
        snap.setOnFinished(e -> {
            if (stage.isMaximized() || stage.isFullScreen()) return;
            double maxH = Screen.getPrimary().getVisualBounds().getHeight();
            double h = (stage.getWidth() - dw) * baseH / baseW + dh;
            stage.setHeight(Math.min(h, maxH));
        });
        // Allows application to snap back to ratio after resizing window
        stage.widthProperty().addListener((o, a, b) -> snap.playFromStart());
        stage.heightProperty().addListener((o, a, b) -> snap.playFromStart());
    }

    // Runs on a background thread so the window doesn't freeze
    private void authenticate(boolean signUp, String username, String password,
                              CallClient.Listener callEvents, Runnable afterLogin) {
        setStatus(signUp ? "Signing up..." : "Logging in...");
        Thread.ofVirtual().start(() -> {
            try {
                CallClient.LoggedInUser user = signUp
                        ? client.register(username, password)
                        : client.login(username, password);
                client.connect(user.id(), callEvents);
                Platform.runLater(() -> {
                    afterLogin.run();
                    setStatus("Logged in as " + user.displayName() + ". Start your camera and find a partner");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> setStatus("Error: " + ex.getMessage()));
            }
        });
    }

    private void setStatus(String text) { status.setText(text); }
    private void updateMicButton(Button button) {
        boolean muted = audio.isMuted();

        String color = muted ? "#E65B58" : "#66BC53";
        String shadow = muted ? "#A42E30" : "#347B31";

        button.setText(muted ? "MIC OFF" : "MIC ON");

        button.setStyle(
                "-fx-background-color: " + color + ";" +
                        "-fx-background-radius: 4;" +
                        "-fx-border-color: #202020;" +
                        "-fx-border-width: 3;" +
                        "-fx-border-radius: 4;" +
                        "-fx-font-family: 'Monospaced';" +
                        "-fx-font-size: 11px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: #202020;" +
                        "-fx-padding: 4 10 4 10;" +
                        "-fx-effect: dropshadow(gaussian, " +
                        shadow + ", 0, 1, 0, 3);" +
                        "-fx-cursor: hand;"
        );

        button.setTooltip(new javafx.scene.control.Tooltip(
                muted ? "Unmute microphone" : "Mute microphone"
        ));
    }

    private static ImageView videoView() {
        ImageView view = new ImageView();
        view.setFitWidth(480);
        view.setFitHeight(360);
        view.setPreserveRatio(true);
        return view;
    }

    private static VBox labeled(String title, ImageView view) {
        VBox box = new VBox(5, new Label(title), view);
        box.setMinSize(480, 380);
        return box;
    }

    @Override
    public void stop() {
        audio.stop();
        camera.stop();
        client.disconnect();
    }
}
