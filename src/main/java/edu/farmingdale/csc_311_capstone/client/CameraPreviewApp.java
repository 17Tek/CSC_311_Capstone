package edu.farmingdale.csc_311_capstone.client;

import edu.farmingdale.csc_311_capstone.client.camera.CameraService;
import edu.farmingdale.csc_311_capstone.client.camera.JavaCvCameraService;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.io.ByteArrayInputStream;

public class CameraPreviewApp extends Application {

    private static final String SERVER = "http://localhost:8080";

    private final CameraService camera = new JavaCvCameraService();
    private final CallClient client = new CallClient(SERVER);

    private final Label status = new Label("Log in or sign up to start");
    private Stage chatStage;

    @Override
    public void start(Stage stage) {

        // Setting status text to be bold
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
        Button chatBtn = new Button("Chat");

        // Buttons are transparent
        loginBtn.setOpacity(0);
        signUpBtn.setOpacity(0);
        startBtn.setOpacity(0);
        stopBtn.setOpacity(0);
        findBtn.setOpacity(0);
        nextBtn.setOpacity(0);
        chatBtn.setOpacity(0);

        // Text field backgrounds and borders transparent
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
        chatBtn.setDisable(true);

        CallClient.Listener callEvents = new CallClient.Listener() {
            @Override
            public void onMatched(String partnerName) {
                Platform.runLater(() ->
                        setStatus("Talking to " + partnerName)
                );
            }

            @Override
            public void onPartnerLeft() {
                Platform.runLater(() -> {
                    partnerView.setImage(null);
                    setStatus("Partner left. Press Find partner or Next");
                });
            }

            @Override
            public void onPartnerFrame(byte[] jpeg) {
                Image image = new Image(new ByteArrayInputStream(jpeg));
                Platform.runLater(() -> partnerView.setImage(image));
            }

            @Override
            public void onDisconnected(String reason) {
                Platform.runLater(() ->
                        setStatus("Disconnected from server: " + reason)
                );
            }
        };

        Runnable afterLogin = () -> {
            findBtn.setDisable(false);
            nextBtn.setDisable(false);
            loginBtn.setDisable(true);
            signUpBtn.setDisable(true);
            chatBtn.setDisable(false);
        };

        loginBtn.setOnAction(e ->
                authenticate(false, username.getText(), password.getText(),
                        callEvents, afterLogin)
        );

        signUpBtn.setOnAction(e ->
                authenticate(true, username.getText(), password.getText(),
                        callEvents, afterLogin)
        );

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
        nextBtn.setOnAction(e -> {
            partnerView.setImage(null);
            client.next();
            setStatus("Looking for a new partner...");
        });

        chatBtn.setOnAction(e -> openChatWindow());

        HBox loginRow = new HBox(10, username, password, loginBtn, signUpBtn);
        HBox videos = new HBox(10, labeled("", myView), labeled("", partnerView));
        HBox callRow = new HBox(10, startBtn, stopBtn, findBtn, nextBtn, chatBtn, status);
        loginRow.setAlignment(Pos.CENTER_LEFT);
        callRow.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(10, loginRow, videos, callRow);
        root.setPadding(new Insets(10));

        // Loading main application background image
        Image backgroundImage = new Image(
                getClass().getResource("/images/background.png").toExternalForm()
        );

        BackgroundImage bg = new BackgroundImage(
                backgroundImage,
                BackgroundRepeat.NO_REPEAT,
                BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER,
                new BackgroundSize(100, 100, true, true, false, true)
        );

        root.setBackground(new Background(bg));

        stage.setTitle("Video Chat");
        stage.setScene(new Scene(root));
        stage.show();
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
                    setStatus("Logged in as " + user.displayName()
                            + ". Start your camera and find a partner");
                });
            } catch (Exception ex) {
                Platform.runLater(() ->
                        setStatus("Error: " + ex.getMessage())
                );
            }
        });
    }

    private void setStatus(String text) {
        status.setText(text);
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
        camera.stop();
        client.disconnect();
    }

    private void openChatWindow() {

        // Prevent opening multiple chat windows
        if (chatStage != null && chatStage.isShowing()) {
            chatStage.toFront();
            return;
        }

        chatStage = new Stage();

        Label title = new Label("");
        title.setStyle("-fx-font-weight: bold; -fx-font-size: 18px;");

        TextArea chatMessages = new TextArea();
        chatMessages.setEditable(false);
        chatMessages.setWrapText(true);
        chatMessages.setPromptText("Conversation...");

        TextField messageInput = new TextField();
        messageInput.setPromptText("Type a message...");
        messageInput.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-border-color: transparent;"
        );

        Button sendBtn = new Button("Send");
        sendBtn.setOpacity(0);

        HBox messageRow = new HBox(10, messageInput, sendBtn);

        VBox chatLayout = new VBox(10,
                title,
                chatMessages,
                messageRow
        );

        chatLayout.setPadding(new Insets(15));

        // loading chat window background image
        Image chatBackground = new Image(
                getClass().getResource("/images/chat_screen.png").toExternalForm()
        );

        BackgroundImage chatBg = new BackgroundImage(
                chatBackground,
                BackgroundRepeat.NO_REPEAT,
                BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER,
                new BackgroundSize(100, 100, true, true, false, true)
        );

        chatLayout.setBackground(new Background(chatBg));

        Scene chatScene = new Scene(chatLayout, 400, 500);

        chatStage.setTitle("Video Chat - Messages");
        chatStage.setScene(chatScene);
        chatStage.show();
    }
}