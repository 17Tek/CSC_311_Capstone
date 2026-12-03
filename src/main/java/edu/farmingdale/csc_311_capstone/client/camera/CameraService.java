package edu.farmingdale.csc_311_capstone.client.camera;

import java.util.function.Consumer;

/** Frames come out as JPEG bytes, ready to send over a WebSocket */
public interface CameraService {

    /** Opens the webcam */
    void start(Consumer<byte[]> onFrame);

    /** Stops capturing and releases the webcam */
    void stop();

    boolean isRunning();
}
