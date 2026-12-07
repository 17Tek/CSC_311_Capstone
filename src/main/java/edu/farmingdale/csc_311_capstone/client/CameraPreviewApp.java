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
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.scene.Group;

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

    private final Label status = new Label("Log in or sign up to start");

    // Size of background.png, and of the inside of each video panel drawn on it
    private static final double ART_W = 1006, ART_H = 511;
    private static final double VIDEO_W = 469, VIDEO_H = 342;

    // Text chat
    private static final int MAX_CHAT_LINES = 200;
    private final TextField chatInput = new TextField();
    private final ListView<ChatLine> chatLog = new ListView<>();
    private String partnerName = "Stranger"; // only used on the FX thread

    // One line in the chat log. sender == null means it's a system message
    private record ChatLine(String sender, String text, boolean fromMe) { }

    @Override
    public void start(Stage stage) {

        setUpChatInput();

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
            @Override public void onMatched(String name) {
                Platform.runLater(() -> {
                    partnerName = name;
                    chatLog.getItems().clear();
                    addSystemLine("You're now chatting with " + name + ". Say hi!");
                    chatInput.setDisable(false);
                    chatInput.requestFocus();
                    setStatus("Talking to " + name);
                });
            }
            @Override public void onPartnerLeft() {
                Platform.runLater(() -> {
                    partnerView.setImage(null);
                    chatInput.setDisable(true);
                    addSystemLine(partnerName + " left the chat");
                    setStatus("Partner left. Press Find partner or Next");
                });
            }
            @Override public void onChat(String text) {
                Platform.runLater(() -> addChatLine(new ChatLine(partnerName, text, false)));
            }
            @Override public void onPartnerFrame(byte[] jpeg) {
                Image image = new Image(new ByteArrayInputStream(jpeg));
                Platform.runLater(() -> partnerView.setImage(image));
            }
            @Override public void onDisconnected(String reason) {
                Platform.runLater(() -> {
                    chatInput.setDisable(true);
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
        nextBtn.setOnAction(e -> {
            partnerView.setImage(null);
            if (!chatInput.isDisabled()) addSystemLine("You left the chat");
            chatInput.setDisable(true);
            client.next();
            setStatus("Looking for a new partner...");
        });

        // Every control sits exactly on top of its drawing in background.png.
        // Sizes are fixed (not based on the hidden button text), so they line up
        // the same on every computer no matter what font it uses.
        place(username,    8,  11, 163, 31);
        place(password,  174,  11, 164, 31);
        place(loginBtn,  341,  11,  47, 31);
        place(signUpBtn, 391,  11,  47, 31);

        place(startBtn,    8, 442,  92, 37); // ON
        place(stopBtn,   105, 442,  92, 37); // OFF
        place(findBtn,   201, 442,  85, 37); // FIND PARTNER
        place(nextBtn,   292, 442,  30, 37); // >> (next)
        place(chatInput, 332, 446, 658, 30); // the long white box

        // Video panels, inside the black borders. Chat history floats over the bottom
        // of your own video, so the partner's video stays clear
        VBox chatOverlay = buildChatOverlay();
        StackPane myVideo = new StackPane(myView, chatOverlay);
        StackPane.setAlignment(chatOverlay, Pos.BOTTOM_CENTER);
        StackPane.setMargin(chatOverlay, new Insets(8));
        place(myVideo, 15, 77, VIDEO_W, VIDEO_H);

        StackPane theirVideo = new StackPane(partnerView);
        place(theirVideo, 521, 77, VIDEO_W, VIDEO_H);

        Pane root = new Pane(username, password, loginBtn, signUpBtn, myVideo, theirVideo,
                startBtn, stopBtn, findBtn, nextBtn, chatInput);
        root.setMinSize(ART_W, ART_H);
        root.setPrefSize(ART_W, ART_H);
        root.setMaxSize(ART_W, ART_H);

        // loading background image
        Image backgroundImage = new Image(
                getClass().getResource("/images/background.png").toExternalForm()
        );

        BackgroundImage bg = new BackgroundImage(
                backgroundImage,
                BackgroundRepeat.NO_REPEAT,
                BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER,
                // root is exactly the image's size, so "cover" draws it 1:1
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

    // Enter sends. Disabled until you're matched with someone
    private void setUpChatInput() {
        chatInput.setPromptText("Type a message and press Enter");
        chatInput.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-border-color: transparent;"
        );
        chatInput.setDisable(true);
        // stop typing at the length limit
        chatInput.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() <= CallClient.MAX_CHAT_LENGTH ? change : null));
        chatInput.setOnAction(e -> {
            String text = chatInput.getText().strip();
            if (text.isEmpty()) return;
            client.sendChat(text);
            addChatLine(new ChatLine("You", text, true));
            chatInput.clear();
        });
    }

    // Status line on top, chat history below it, on a see-through dark background
    private VBox buildChatOverlay() {
        status.setStyle("-fx-font-weight: bold; -fx-text-fill: white;");
        status.setWrapText(true);

        chatLog.setFocusTraversable(false);
        chatLog.setPrefHeight(110);
        chatLog.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-control-inner-background: transparent;" +
                        "-fx-focus-color: transparent;" +
                        "-fx-faint-focus-color: transparent;"
        );
        chatLog.setCellFactory(list -> new ListCell<>() {
            { setPrefWidth(0); setWrapText(true); } // long messages wrap instead of scrolling sideways

            @Override
            protected void updateItem(ChatLine line, boolean empty) {
                super.updateItem(line, empty);
                String base = "-fx-background-color: transparent; -fx-padding: 1 4 1 4;";
                if (empty || line == null) {
                    setText(null);
                    setStyle(base);
                } else if (line.sender() == null) {
                    setText(line.text());
                    setStyle(base + "-fx-text-fill: #dddddd; -fx-font-style: italic;");
                } else {
                    setText(line.sender() + ": " + line.text());
                    // colors from the background gradient: yellow for you, pink for them
                    setStyle(base + "-fx-text-fill: " + (line.fromMe() ? "#f7d774" : "#f9a8d0") + ";");
                }
            }
        });
        // hide the history box until there's something in it
        chatLog.visibleProperty().bind(Bindings.isNotEmpty(chatLog.getItems()));
        chatLog.managedProperty().bind(chatLog.visibleProperty());

        VBox overlay = new VBox(4, status, chatLog);
        overlay.setPadding(new Insets(6));
        overlay.setMaxSize(VIDEO_W - 16, Region.USE_PREF_SIZE);
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.55); -fx-background-radius: 6;");
        return overlay;
    }

    private void addChatLine(ChatLine line) {
        var items = chatLog.getItems();
        items.add(line);
        if (items.size() > MAX_CHAT_LINES) items.remove(0);
        chatLog.scrollTo(items.size() - 1);
    }

    private void addSystemLine(String text) {
        addChatLine(new ChatLine(null, text, false));
    }

    private static ImageView videoView() {
        ImageView view = new ImageView();
        view.setFitWidth(VIDEO_W);
        view.setFitHeight(VIDEO_H);
        view.setPreserveRatio(true);
        return view;
    }

    // Puts a control at an exact spot (in background.png pixels) with a fixed size
    private static void place(Region node, double x, double y, double width, double height) {
        node.setMinSize(width, height);
        node.setPrefSize(width, height);
        node.setMaxSize(width, height);
        node.relocate(x, y);
    }

    @Override
    public void stop() {
        camera.stop();
        client.disconnect();
    }
}