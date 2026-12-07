package edu.farmingdale.csc_311_capstone.client;

import edu.farmingdale.csc_311_capstone.client.camera.CameraService;
import edu.farmingdale.csc_311_capstone.client.camera.JavaCvCameraService;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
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
import javafx.stage.Stage;

import java.io.ByteArrayInputStream;

public class CameraPreviewApp extends Application {

    private static final String SERVER = System.getProperty("server", "http://localhost:8080");

    private final CameraService camera = new JavaCvCameraService();
    private final CallClient client = new CallClient(SERVER);
    private final AudioManager audio = new AudioManager();

    private final Label status = new Label("Log in or sign up to start");

    private Stage chatStage;

    // Chat window controls
    private TextArea chatMessages;
    private TextField messageInput;
    private Button sendBtn;

    // Preserve conversation when chat window closes
    private final StringBuilder conversationHistory = new StringBuilder();

    private String partnerName = "Stranger";
    private boolean chatActive = false;

    @Override
    public void start(Stage stage) {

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
        Button muteBtn = new Button("Unmute Mic");
        muteBtn.setDisable(true);
        audio.setMuted(true);

        // Transparent buttons
        loginBtn.setOpacity(0);
        signUpBtn.setOpacity(0);
        startBtn.setOpacity(0);
        stopBtn.setOpacity(0);
        findBtn.setOpacity(0);
        nextBtn.setOpacity(0);
        chatBtn.setOpacity(0);

        // Transparent username and password fields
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
            public void onMatched(String name) {

                Platform.runLater(() -> {

                    partnerName = name;
                    chatActive = true;

                    // Start a new conversation with the new partner
                    conversationHistory.setLength(0);

                    if (chatMessages != null) {
                        chatMessages.clear();
                    }

                    addChatMessage(
                            "System",
                            "You're now chatting with " + name + ". Say hi!"
                    );

                    updateChatControls();

                    setStatus("Talking to " + name);
                    try {
                        audio.setMuted(true);
                        audio.start(client::sendAudio);
                        muteBtn.setText("Unmute Mic");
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
                    muteBtn.setText("Unmute Mic");

                    chatActive = false;

                    partnerView.setImage(null);

                    addChatMessage(
                            "System",
                            partnerName + " left the chat"
                    );

                    updateChatControls();

                    setStatus("Partner left. Press Find partner or Next");
                });
            }

            @Override
            public void onChat(String text) {

                Platform.runLater(() ->
                        addChatMessage(partnerName, text)
                );
            }
            @Override
            public void onPartnerFrame(byte[] jpeg) {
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
                    chatActive = false;
                    updateChatControls();
                    audio.stop();
                    audio.setMuted(true);
                    muteBtn.setDisable(true);
                    muteBtn.setText("Unmute Mic");
                    setStatus("Disconnected from server: " + reason);
                });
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
                authenticate(
                        false,
                        username.getText(),
                        password.getText(),
                        callEvents,
                        afterLogin
                )
        );

        signUpBtn.setOnAction(e ->
                authenticate(
                        true,
                        username.getText(),
                        password.getText(),
                        callEvents,
                        afterLogin
                )
        );

        startBtn.setOnAction(e -> {

            setStatus("Starting camera...");

            camera.start(jpegBytes -> {

                client.sendFrame(jpegBytes);

                Image image = new Image(
                        new ByteArrayInputStream(jpegBytes)
                );

                Platform.runLater(() ->
                        myView.setImage(image)
                );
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

            muteBtn.setText(muted ? "Unmute Mic" : "Mute Mic");
        });
        nextBtn.setOnAction(e -> {

            chatActive = false;

            audio.stop();
            audio.setMuted(true);
            muteBtn.setDisable(true);
            muteBtn.setText("Unmute Mic");

            partnerView.setImage(null);

            addChatMessage("System", "You left the chat");

            updateChatControls();

            client.next();

            setStatus("Looking for a new partner...");
        });

        chatBtn.setOnAction(e -> openChatWindow());

        // Login row
        HBox loginRow = new HBox(
                10,
                username,
                password,
                loginBtn,
                signUpBtn
        );

        // Video row
        HBox videos = new HBox(
                10,
                labeled("", myView),
                labeled("", partnerView)
        );

        // Camera controls, Chat button, and status
        HBox callRow = new HBox(
                10,
                startBtn,
                stopBtn,
                findBtn,
                nextBtn,
                chatBtn,
                muteBtn,
                status
        );

        loginRow.setAlignment(Pos.CENTER_LEFT);
        videos.setAlignment(Pos.CENTER);
        callRow.setAlignment(Pos.CENTER_LEFT);

        // Main application layout
        VBox root = new VBox(
                10,
                loginRow,
                videos,
                callRow
        );

        root.setPadding(new Insets(10));

        // Main window background image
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

    // Authenticate user on a background thread
    private void authenticate(
            boolean signUp,
            String username,
            String password,
            CallClient.Listener callEvents,
            Runnable afterLogin
    ) {

        setStatus(signUp ? "Signing up..." : "Logging in...");

        Thread.ofVirtual().start(() -> {

            try {

                CallClient.LoggedInUser user = signUp
                        ? client.register(username, password)
                        : client.login(username, password);

                client.connect(user.id(), callEvents);

                Platform.runLater(() -> {

                    afterLogin.run();

                    setStatus(
                            "Logged in as " + user.displayName()
                                    + ". Start your camera and find a partner"
                    );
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

        VBox box = new VBox(
                5,
                new Label(title),
                view
        );

        box.setMinSize(480, 380);

        return box;
    }

    // Open the separate chat window
    private void openChatWindow() {

        // Prevent multiple chat windows
        if (chatStage != null && chatStage.isShowing()) {

            chatStage.toFront();
            return;
        }

        chatStage = new Stage();

        Label title = new Label("");

        title.setStyle(
                "-fx-font-weight: bold; -fx-font-size: 18px;"
        );

        // Conversation display area
        chatMessages = new TextArea();

        chatMessages.setEditable(false);
        chatMessages.setWrapText(true);
        chatMessages.setPromptText("Conversation...");

        // Fixed conversation box dimensions
        chatMessages.setPrefWidth(350);
        chatMessages.setPrefHeight(300);

        chatMessages.setMinWidth(350);
        chatMessages.setMaxWidth(350);

        chatMessages.setMinHeight(300);
        chatMessages.setMaxHeight(300);

        // Transparent conversation box
        chatMessages.setStyle(
                "-fx-control-inner-background: transparent;" +
                        "-fx-background-color: transparent;" +
                        "-fx-border-color: transparent;" +
                        "-fx-text-fill: black;"
        );

        chatMessages.setText(conversationHistory.toString());

        // Message input field
        messageInput = new TextField();

        messageInput.setPromptText("Type a message...");

        messageInput.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-border-color: transparent;"
        );

        // Send button
        sendBtn = new Button("Send");

        sendBtn.setOpacity(0);

        // Disable sending if there is no active conversation
        updateChatControls();

        // Send using button
        sendBtn.setOnAction(e -> sendMessage());

        // Send using Enter
        messageInput.setOnAction(e -> sendMessage());

        // Message input row
        HBox messageRow = new HBox(
                10,
                messageInput,
                sendBtn
        );

        messageRow.setAlignment(Pos.CENTER);

        HBox.setHgrow(messageInput, Priority.ALWAYS);

        // Chat window layout
        VBox chatLayout = new VBox(
                10,
                title,
                chatMessages,
                messageRow
        );

        chatLayout.setPadding(new Insets(15));

        // Chat window background image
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

        // Preserve conversation when window closes
        chatStage.setOnCloseRequest(e -> {

            chatMessages = null;
            messageInput = null;
            sendBtn = null;

            chatStage = null;
        });

        chatStage.show();
    }

    // Enable or disable chat controls
    private void updateChatControls() {

        if (messageInput != null) {
            messageInput.setDisable(!chatActive);
        }

        if (sendBtn != null) {
            sendBtn.setDisable(!chatActive);
        }
    }

    // Send a chat message
    private void sendMessage() {

        if (messageInput == null || !chatActive) {
            return;
        }

        String message = messageInput.getText().strip();

        if (message.isEmpty()) {
            return;
        }

        if (message.length() > CallClient.MAX_CHAT_LENGTH) {
            return;
        }

        client.sendChat(message);

        addChatMessage("You", message);

        messageInput.clear();
    }

    // Add messages to conversation history and display
    private void addChatMessage(String sender, String message) {

        String formattedMessage;

        if ("System".equals(sender)) {
            formattedMessage = message;
        } else {
            formattedMessage = sender + ": " + message;
        }

        conversationHistory.append(formattedMessage).append("\n");

        if (chatMessages != null) {

            chatMessages.appendText(formattedMessage + "\n");

            chatMessages.positionCaret(
                    chatMessages.getLength()
            );
        }
    }

    @Override
    public void stop() {

        if (chatStage != null) {
            chatStage.close();
        }

        audio.stop();
        camera.stop();
        client.disconnect();
    }
}