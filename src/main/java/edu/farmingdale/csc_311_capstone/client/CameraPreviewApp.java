package edu.farmingdale.csc_311_capstone.client;

import edu.farmingdale.csc_311_capstone.client.camera.CameraService;
import edu.farmingdale.csc_311_capstone.client.camera.JavaCvCameraService;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextAlignment;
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
import javafx.animation.Timeline;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public class CameraPreviewApp extends Application {

    private static final String SERVER = System.getProperty("server", "http://localhost:8080");

    private final CameraService camera = new JavaCvCameraService();
    private final CallClient client = new CallClient(SERVER);
    private final AudioManager audio = new AudioManager();

    private final Label status = new Label("Log in or sign up to start");

    // ---------- where everything is drawn in the art ----------
    // Each box is x, y, width, height in background.png / chat_screen.png pixels, measured from the images.
    // The last number is a column of plain background on the same rows (used to cut the widget out).
    // If someone redraws the art, these numbers need to be measured again.

    // background.png (1006 x 511)
    private static final double ART_W = 1006, ART_H = 511;
    private static final double VIDEO_W = 469, VIDEO_H = 342; // inside of each video panel
    private static final int TOP_BAR = 700, BOTTOM_BAR = 101;
    private static final PixelUi.Box USERNAME_BOX = new PixelUi.Box(8, 10, 163, 33, TOP_BAR);
    private static final PixelUi.Box PASSWORD_BOX = new PixelUi.Box(174, 10, 164, 33, TOP_BAR);
    private static final PixelUi.Box LOGIN_BOX    = new PixelUi.Box(341, 15, 47, 28, TOP_BAR);
    private static final PixelUi.Box SIGNUP_BOX   = new PixelUi.Box(391, 15, 47, 28, TOP_BAR);
    private static final PixelUi.Box ON_BOX       = new PixelUi.Box(8, 444, 92, 35, BOTTOM_BAR);
    private static final PixelUi.Box OFF_BOX      = new PixelUi.Box(104, 444, 93, 35, BOTTOM_BAR);
    private static final PixelUi.Box FIND_BOX     = new PixelUi.Box(201, 444, 85, 35, BOTTOM_BAR);
    private static final PixelUi.Box NEXT_BOX     = new PixelUi.Box(292, 444, 39, 35, BOTTOM_BAR);
    private static final PixelUi.Box CHAT_BOX     = new PixelUi.Box(337, 444, 46, 40, BOTTOM_BAR);
    // the long white box: status text on the left, mic button on the right
    private static final double INFO_X = 389, INFO_Y = 444, INFO_W = 605, INFO_H = 35;

    // chat_screen.png (400 x 500)
    private static final double CHAT_W = 400, CHAT_H = 500;
    private static final PixelUi.Box MESSAGE_BOX = new PixelUi.Box(10, 243, 156, 27, 168);
    private static final PixelUi.Box SEND_BOX    = new PixelUi.Box(171, 244, 58, 24, 168);
    private static final double SCREEN_X = 20, SCREEN_Y = 54, SCREEN_W = 360, SCREEN_H = 174; // green screen

    // Glow colours, picked from the art
    private static final Color PINK = Color.web("#f07db5");
    private static final Color GREEN = Color.web("#5fd35f");
    private static final Color BLUE = Color.web("#4a6cf7");
    private static final Color ORANGE = Color.web("#ff9a3c");
    private static final Color PURPLE = Color.web("#d65ce0");
    private static final Color CYAN = Color.web("#3fd0ff");

    private Stage chatStage;

    // Chat window controls
    private ListView<ChatLine> chatMessages;
    private TextField messageInput;
    private Button sendBtn;
    private Label chatTitle;

    // Preserve conversation when chat window closes
    private final ObservableList<ChatLine> conversationHistory = FXCollections.observableArrayList();
    private final Set<ChatLine> animatedLines = Collections.newSetFromMap(new IdentityHashMap<>());

    // One line of chat. sender == null means it's a system message
    private record ChatLine(String sender, String text, boolean fromMe) { }

    private String partnerName = "Stranger";
    private boolean chatActive = false;

    // Main window extras (only used on the FX thread)
    private final Label searchingPill = new Label();
    private final Label partnerTag = new Label();
    private final Label unreadBadge = new Label();
    private Timeline searchingDots;
    private int unread = 0;
    private boolean partnerVideoShown = false;
    private boolean myVideoShown = false;
    private StackPane usernameGroup, passwordGroup;
    private Button chatBtn;
    private Image chatArt;

    @Override
    public void start(Stage stage) {

        // Main window background image
        Image art = new Image(
                getClass().getResource("/images/background.png").toExternalForm()
        );
        chatArt = new Image(getClass().getResource("/images/chat_screen.png").toExternalForm());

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
        chatBtn = new Button("Chat");
        Button muteBtn = new Button("Unmute Mic");
        muteBtn.setDisable(true);
        audio.setMuted(true);

        // Buttons are cut out of the background art, so they can move and glow.
        // They look the same as the drawing until you hover, press, or they get disabled.
        PixelUi.pixelButton(loginBtn, PixelUi.cutOut(art, LOGIN_BOX), GREEN);
        PixelUi.pixelButton(signUpBtn, PixelUi.cutOut(art, SIGNUP_BOX), GREEN);
        BooleanProperty cameraLit = PixelUi.pixelButton(startBtn, PixelUi.cutOut(art, ON_BOX), PINK);
        PixelUi.pixelButton(stopBtn, PixelUi.cutOut(art, OFF_BOX), BLUE);
        PixelUi.pixelButton(findBtn, PixelUi.cutOut(art, FIND_BOX), ORANGE);
        PixelUi.pixelButton(nextBtn, PixelUi.cutOut(art, NEXT_BOX), PURPLE);
        PixelUi.pixelButton(chatBtn, PixelUi.cutOut(art, CHAT_BOX), PINK);

        // The mic button has no drawing, so it gets a small pixel-style chip that matches the art.
        // It shows the button's text and glows pink while the mic is live.
        Label micChip = new Label();
        micChip.textProperty().bind(muteBtn.textProperty());
        micChip.getStyleClass().add("mic-chip");
        BooleanProperty micLit = PixelUi.pixelButton(muteBtn, micChip, PINK);
        micLit.bind(muteBtn.textProperty().isEqualTo("Mute Mic")); // "Mute Mic" shows while the mic is on
        micLit.addListener((o, was, live) -> {
            if (live) micChip.getStyleClass().add("mic-live");
            else micChip.getStyleClass().remove("mic-live");
        });

        // text fields sit on their own cut-out box art, which glows while you type
        usernameGroup = fieldOnArt(username, PixelUi.cutOut(art, USERNAME_BOX), new Insets(3, 22, 5, 4));
        passwordGroup = fieldOnArt(password, PixelUi.cutOut(art, PASSWORD_BOX), new Insets(3, 22, 5, 4));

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
                    conversationHistory.clear();
                    animatedLines.clear();

                    addChatMessage(
                            "System",
                            "You're now chatting with " + name + ". Say hi!"
                    );

                    updateChatControls();

                    setStatus("Talking to " + name);
                    showSearching(false);
                    partnerTag.setText(name);
                    PixelUi.fade(partnerTag, 1, 250, null);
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

                    hidePartnerVideo(partnerView);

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

                Platform.runLater(() -> {
                    addChatMessage(partnerName, text);
                    // chat window closed: show a badge on the chat bubble and give it a bounce
                    if (chatStage == null || !chatStage.isShowing()) {
                        setUnread(unread + 1);
                        PixelUi.bounce(chatBtn);
                    }
                });
            }
            @Override
            public void onPartnerFrame(byte[] jpeg) {
                Image image = new Image(new ByteArrayInputStream(jpeg));
                Platform.runLater(() -> {
                    partnerView.setImage(image);
                    if (!partnerVideoShown) { // first frame of this call: fade the video in
                        partnerVideoShown = true;
                        PixelUi.fade(partnerView, 1, 300, null);
                    }
                });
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
                    showSearching(false);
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

        // Enter in the password box logs in
        password.setOnAction(e -> loginBtn.fire());

        // if no frames show up after a few seconds, the camera probably isn't working
        PauseTransition cameraTimeout = new PauseTransition(Duration.seconds(5));
        cameraTimeout.setOnFinished(e -> setStatus("Couldn't start the camera. Is another app using it?"));

        startBtn.setOnAction(e -> {

            setStatus("Starting camera...");
            cameraTimeout.playFromStart();

            camera.start(jpegBytes -> {

                client.sendFrame(jpegBytes);

                Image image = new Image(
                        new ByteArrayInputStream(jpegBytes)
                );

                Platform.runLater(() -> {
                    myView.setImage(image);
                    if (!myVideoShown) { // first frame: the camera really is on
                        myVideoShown = true;
                        cameraTimeout.stop();
                        cameraLit.set(true);
                        PixelUi.fade(myView, 1, 300, null);
                        if (status.getText().equals("Starting camera...")) setStatus("Camera on");
                    }
                });
            });
        });

        stopBtn.setOnAction(e -> {

            camera.stop();
            cameraTimeout.stop();
            cameraLit.set(false);
            myVideoShown = false;
            PixelUi.fade(myView, 0, 200, () -> { if (!myVideoShown) myView.setImage(null); });
        });

        findBtn.setOnAction(e -> {

            client.findPartner();

            setStatus("Looking for a partner...");
            if (!chatActive) showSearching(true);
        });
        muteBtn.setOnAction(e -> {
            boolean muted = !audio.isMuted();
            audio.setMuted(muted);

            muteBtn.setText(muted ? "Unmute Mic" : "Mute Mic");
        });
        nextBtn.setOnAction(e -> {

            boolean wasChatting = chatActive;
            chatActive = false;

            audio.stop();
            audio.setMuted(true);
            muteBtn.setDisable(true);
            muteBtn.setText("Unmute Mic");

            hidePartnerVideo(partnerView);

            if (wasChatting) addChatMessage("System", "You left the chat");

            updateChatControls();

            client.next();

            setStatus("Looking for a new partner...");
            showSearching(true);
        });

        chatBtn.setOnAction(e -> openChatWindow());

        // ---------- layout: every control sits exactly on top of where it's drawn ----------
        place(usernameGroup, USERNAME_BOX);
        place(passwordGroup, PASSWORD_BOX);
        place(loginBtn, LOGIN_BOX);
        place(signUpBtn, SIGNUP_BOX);

        place(startBtn, ON_BOX);
        place(stopBtn, OFF_BOX);
        place(findBtn, FIND_BOX);
        place(nextBtn, NEXT_BOX);
        place(chatBtn, CHAT_BOX);

        // unread-message badge on the chat bubble's top-right corner
        unreadBadge.getStyleClass().add("unread-badge");
        unreadBadge.setVisible(false);
        unreadBadge.setMouseTransparent(true);
        unreadBadge.relocate(CHAT_BOX.x() + CHAT_BOX.w() - 12, CHAT_BOX.y() - 6);

        // status text and mic button inside the long white box
        status.getStyleClass().add("info-status");
        status.setAlignment(Pos.CENTER_LEFT);
        place(status, INFO_X + 8, INFO_Y, INFO_W - 120, INFO_H);
        place(muteBtn, INFO_X + INFO_W - 104, INFO_Y + 5, 98, 25);

        // Video panels, inside the black borders
        StackPane myVideo = new StackPane(myView);
        place(myVideo, 15, 77, VIDEO_W, VIDEO_H);

        StackPane theirVideo = new StackPane(partnerView, buildSearchingPill(), buildPartnerTag());
        place(theirVideo, 521, 77, VIDEO_W, VIDEO_H);

        // Main application layout
        Pane root = new Pane(usernameGroup, passwordGroup, loginBtn, signUpBtn, myVideo, theirVideo,
                startBtn, stopBtn, findBtn, nextBtn, chatBtn, unreadBadge, status, muteBtn);
        root.setMinSize(ART_W, ART_H);
        root.setPrefSize(ART_W, ART_H);
        root.setMaxSize(ART_W, ART_H);
        // Glows near the edges would otherwise make the layout look bigger than the art,
        // which makes the whole window jump sideways a few pixels on hover
        root.setClip(new Rectangle(ART_W, ART_H));

        // the background, with the widgets painted out (the real controls are drawn on top)
        BackgroundImage bg = new BackgroundImage(
                PixelUi.erase(art, List.of(USERNAME_BOX, PASSWORD_BOX, LOGIN_BOX, SIGNUP_BOX,
                        ON_BOX, OFF_BOX, FIND_BOX, NEXT_BOX, CHAT_BOX)),
                BackgroundRepeat.NO_REPEAT,
                BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER,
                // root is exactly the image's size, so "cover" draws it 1:1
                new BackgroundSize(100, 100, true, true, false, true)
        );

        root.setBackground(new Background(bg));

        stage.setTitle("Video Chat");

// Wrap the layout so it can be scaled as one piece
        StackPane wrapper = new StackPane(new Group(root));
        wrapper.setStyle("-fx-background-color: linear-gradient(to right, #f07db5, #f7d774);"); //follows images color scheme
        Scene scene = new Scene(wrapper);
        scene.getStylesheets().add(getClass().getResource("/styles/app.css").toExternalForm());
        stage.setScene(scene);
        root.setOpacity(0);
        stage.show();
        PixelUi.fade(root, 1, 350, null); // fade the window's contents in on launch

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

                Platform.runLater(() -> {
                    setStatus("Error: " + describeError(ex));
                    PixelUi.shake(usernameGroup);
                    PixelUi.shake(passwordGroup);
                });
            }
        });
    }

    // Turns an exception into something readable. Some (like "connection refused")
    // have no message at all, which used to show up as "Error: null"
    private static String describeError(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof java.net.ConnectException) {
                return "Can't reach the server. Is Csc311CapstoneApplication running?";
            }
        }
        if (ex.getMessage() != null) return ex.getMessage();
        return ex.getCause() != null ? describeError(ex.getCause()) : ex.getClass().getSimpleName();
    }

    // Changes the status text with a quick fade so updates are easy to notice
    private void setStatus(String text) {
        if (text.equals(status.getText())) return;
        status.setText(text);
        status.setOpacity(0.25);
        PixelUi.fade(status, 1, 220, null);
    }

    private static ImageView videoView() {

        ImageView view = new ImageView();

        view.setFitWidth(VIDEO_W);
        view.setFitHeight(VIDEO_H);
        view.setPreserveRatio(true);
        view.setOpacity(0); // fades in when the first frame arrives

        return view;
    }

    // A text field drawn on top of its box from the art. The box glows while you type.
    private static StackPane fieldOnArt(TextField field, Image boxArt, Insets padding) {
        ImageView box = new ImageView(boxArt);
        field.getStyleClass().add("pixel-field");
        StackPane group = new StackPane(box, field);
        StackPane.setMargin(field, padding);
        PixelUi.glowOnFocus(box, field, PINK);
        return group;
    }

    private static void place(Region node, PixelUi.Box box) {
        place(node, box.x(), box.y(), box.w(), box.h());
    }

    // Puts a control at an exact spot (in art pixels) with a fixed size
    private static void place(Region node, double x, double y, double width, double height) {
        node.setMinSize(width, height);
        node.setPrefSize(width, height);
        node.setMaxSize(width, height);
        node.relocate(x, y);
    }

    // "Looking for a partner..." in the middle of the stranger panel, with animated dots
    private Label buildSearchingPill() {
        searchingPill.getStyleClass().addAll("glass-panel", "searching-pill");
        searchingPill.setOpacity(0);
        searchingPill.setMouseTransparent(true);
        String[] frames = {"Looking for a partner", "Looking for a partner.",
                "Looking for a partner..", "Looking for a partner..."};
        int[] i = {0};
        searchingDots = new Timeline(new KeyFrame(Duration.millis(400), e -> {
            i[0] = (i[0] + 1) % frames.length;
            searchingPill.setText(frames[i[0]]);
        }));
        searchingDots.setCycleCount(Animation.INDEFINITE);
        searchingPill.setText(frames[0]);
        searchingPill.setMinWidth(210); // keeps it from jumping as the dots change
        return searchingPill;
    }

    private void showSearching(boolean on) {
        if (on) {
            searchingDots.play();
            PixelUi.fade(searchingPill, 1, 250, null);
        } else {
            PixelUi.fade(searchingPill, 0, 200, searchingDots::stop);
        }
    }

    // Partner's name in the corner of their video while you're matched
    private Label buildPartnerTag() {
        partnerTag.getStyleClass().addAll("glass-panel", "partner-tag");
        partnerTag.setOpacity(0);
        partnerTag.setMouseTransparent(true);
        StackPane.setAlignment(partnerTag, Pos.TOP_LEFT);
        StackPane.setMargin(partnerTag, new Insets(8));
        return partnerTag;
    }

    private void hidePartnerVideo(ImageView partnerView) {
        partnerVideoShown = false;
        PixelUi.fade(partnerTag, 0, 200, null);
        PixelUi.fade(partnerView, 0, 250, () -> { if (!partnerVideoShown) partnerView.setImage(null); });
    }

    private void setUnread(int count) {
        unread = count;
        unreadBadge.setText(count > 9 ? "9+" : String.valueOf(count));
        if (count > 0 && !unreadBadge.isVisible()) {
            unreadBadge.setVisible(true);
            PixelUi.popIn(unreadBadge);
        } else if (count == 0) {
            unreadBadge.setVisible(false);
        }
    }

    // Open the separate chat window
    private void openChatWindow() {

        setUnread(0);

        // Prevent multiple chat windows
        if (chatStage != null && chatStage.isShowing()) {

            chatStage.toFront();
            return;
        }

        chatStage = new Stage();

        // "with <name>" next to the "Chat" title drawn in the art
        chatTitle = new Label();
        chatTitle.getStyleClass().add("chat-title");
        chatTitle.relocate(96, 20);
        updateChatTitle();

        // Conversation display area, on the green screen. Uses the same list as the
        // saved history, so the conversation is still there if the window is reopened.
        chatMessages = new ListView<>(conversationHistory);
        chatMessages.getStyleClass().add("lcd-log");
        chatMessages.setFocusTraversable(false);
        chatMessages.setCellFactory(list -> new ListCell<>() {
            { setPrefWidth(0); setWrapText(true); } // long messages wrap instead of scrolling sideways

            @Override
            protected void updateItem(ChatLine line, boolean empty) {
                super.updateItem(line, empty);
                getStyleClass().removeAll("lcd-me", "lcd-them", "lcd-system");
                if (empty || line == null) {
                    setText(null);
                    return;
                }
                setText(line.sender() == null || line.fromMe() ? line.text() : line.sender() + ": " + line.text());
                // your messages on the right, theirs on the left, system messages centered
                Pos pos = line.sender() == null ? Pos.CENTER : line.fromMe() ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT;
                setAlignment(pos);
                setTextAlignment(pos == Pos.CENTER ? TextAlignment.CENTER
                        : pos == Pos.CENTER_RIGHT ? TextAlignment.RIGHT : TextAlignment.LEFT);
                getStyleClass().add(line.sender() == null ? "lcd-system" : line.fromMe() ? "lcd-me" : "lcd-them");
                if (animatedLines.add(line)) PixelUi.popIn(this); // only new lines animate
            }
        });
        place(chatMessages, SCREEN_X, SCREEN_Y, SCREEN_W, SCREEN_H);
        if (!conversationHistory.isEmpty()) chatMessages.scrollTo(conversationHistory.size() - 1);

        // Message input field, on the white box from the art
        messageInput = new TextField();
        messageInput.setPromptText("Type a message...");
        messageInput.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() <= CallClient.MAX_CHAT_LENGTH ? change : null));
        StackPane inputGroup = fieldOnArt(messageInput, PixelUi.cutOut(chatArt, MESSAGE_BOX), new Insets(1, 3, 1, 2));
        place(inputGroup, MESSAGE_BOX);

        // Send button, cut out of the art like the main window's buttons
        sendBtn = new Button("Send");
        PixelUi.pixelButton(sendBtn, PixelUi.cutOut(chatArt, SEND_BOX), CYAN);
        place(sendBtn, SEND_BOX);

        // Disable sending if there is no active conversation
        updateChatControls();

        // Send using button
        sendBtn.setOnAction(e -> sendMessage());

        // Send using Enter
        messageInput.setOnAction(e -> sendMessage());

        // Chat window layout: everything placed on top of chat_screen.png
        Pane chatLayout = new Pane(chatTitle, chatMessages, inputGroup, sendBtn);
        chatLayout.setPrefSize(CHAT_W, CHAT_H);
        chatLayout.setClip(new Rectangle(CHAT_W, CHAT_H));

        // Chat window background image
        BackgroundImage chatBg = new BackgroundImage(
                PixelUi.erase(chatArt, List.of(MESSAGE_BOX, SEND_BOX)),
                BackgroundRepeat.NO_REPEAT,
                BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER,
                new BackgroundSize(100, 100, true, true, false, true)
        );

        chatLayout.setBackground(new Background(chatBg));

        Scene chatScene = new Scene(chatLayout, CHAT_W, CHAT_H);
        chatScene.getStylesheets().add(getClass().getResource("/styles/app.css").toExternalForm());

        chatStage.setTitle("Video Chat - Messages");
        chatStage.setScene(chatScene);
        chatStage.setResizable(false); // the art is a fixed size

        // Preserve conversation when window closes
        chatStage.setOnHidden(e -> {

            chatMessages = null;
            messageInput = null;
            sendBtn = null;
            chatTitle = null;

            chatStage = null;
        });

        chatLayout.setOpacity(0);
        chatStage.show();
        PixelUi.fade(chatLayout, 1, 250, null);
        if (chatActive) messageInput.requestFocus();
    }

    private void updateChatTitle() {
        if (chatTitle != null) chatTitle.setText(chatActive ? "with " + partnerName : "");
    }

    // Enable or disable chat controls
    private void updateChatControls() {

        if (messageInput != null) {
            messageInput.setDisable(!chatActive);
            messageInput.setPromptText(chatActive ? "Type a message..." : "Find a partner first");
        }

        if (sendBtn != null) {
            sendBtn.setDisable(!chatActive);
        }

        updateChatTitle();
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

    // Add messages to conversation history (the chat window shows the same list)
    private void addChatMessage(String sender, String message) {

        ChatLine line = "System".equals(sender)
                ? new ChatLine(null, message, false)
                : new ChatLine(sender, message, "You".equals(sender));

        conversationHistory.add(line);

        if (chatMessages != null) {
            chatMessages.scrollTo(conversationHistory.size() - 1);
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