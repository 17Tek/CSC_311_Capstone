package edu.farmingdale.csc_311_capstone.client;

import edu.farmingdale.csc_311_capstone.client.camera.CameraService;
import edu.farmingdale.csc_311_capstone.client.camera.JavaCvCameraService;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.ByteArrayInputStream;

/** Test window for the camera */
public class CameraPreviewApp extends Application {

    private final CameraService camera = new JavaCvCameraService();

    @Override
    public void start(Stage stage) {
        ImageView videoView = new ImageView();
        videoView.setFitWidth(640);
        videoView.setFitHeight(480);
        videoView.setPreserveRatio(true);

        Label status = new Label("Camera off");
        Button startBtn = new Button("Start camera");
        Button stopBtn = new Button("Stop camera");

        startBtn.setOnAction(e -> {
            status.setText("Starting...");
            camera.start(jpegBytes -> {
                Image image = new Image(new ByteArrayInputStream(jpegBytes));
                Platform.runLater(() -> {
                    videoView.setImage(image);
                    status.setText("Live  (" + jpegBytes.length / 1024 + " KB per frame)");
                });
            });
        });

        stopBtn.setOnAction(e -> {
            camera.stop();
            status.setText("Camera off");
        });

        HBox buttons = new HBox(10, startBtn, stopBtn, status);
        buttons.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(10, videoView, buttons);
        root.setPadding(new Insets(10));

        stage.setTitle("Camera Test");
        stage.setScene(new Scene(root));
        stage.show();
    }

    @Override
    public void stop() {
        camera.stop(); // release the webcam when the window closes
    }
}
