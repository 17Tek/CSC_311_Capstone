package edu.farmingdale.csc_311_capstone.client.camera;

import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.bytedeco.javacv.OpenCVFrameGrabber;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.function.Consumer;

/**
 * Webcam capture using JavaCV. Runs the capture loop on its own thread
 * and hands out each frame as JPEG bytes.
 */
public class JavaCvCameraService implements CameraService {

    private final int deviceIndex;
    private final int width;
    private final int height;
    private final int fps;

    private volatile boolean running = false;
    private Thread captureThread;

    /** Default camera  */
    public JavaCvCameraService() {
        this(0, 640, 480, 15);
    }

    public JavaCvCameraService(int deviceIndex, int width, int height, int fps) {
        this.deviceIndex = deviceIndex;
        this.width = width;
        this.height = height;
        this.fps = fps;
    }

    @Override
    public synchronized void start(Consumer<byte[]> onFrame) {
        if (running) return;
        running = true;

        captureThread = new Thread(() -> captureLoop(onFrame), "camera-capture");
        captureThread.setDaemon(true); // won't keep the app alive on exit
        captureThread.start();
    }

    private void captureLoop(Consumer<byte[]> onFrame) {
        long frameDelayMs = 1000L / fps;

        Java2DFrameConverter converter = new Java2DFrameConverter();

        try (OpenCVFrameGrabber grabber = new OpenCVFrameGrabber(deviceIndex)) {

            grabber.setImageWidth(width);
            grabber.setImageHeight(height);
            grabber.start();

            while (running) {
                long started = System.currentTimeMillis();

                Frame frame = grabber.grab();
                if (frame != null && frame.image != null) {
                    BufferedImage image = converter.convert(frame);
                    onFrame.accept(toJpeg(image));
                }

                // Keep a steady frame rate
                long elapsed = System.currentTimeMillis() - started;
                if (elapsed < frameDelayMs) {
                    Thread.sleep(frameDelayMs - elapsed);
                }
            }
            grabber.stop();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            System.err.println("Camera error: " + e.getMessage());
            e.printStackTrace();
        } finally {
            running = false;
        }
    }

    private static byte[] toJpeg(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }

    @Override
    public synchronized void stop() {
        running = false;
        if (captureThread != null) {
            try {
                captureThread.join(2000); // release the camera
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            captureThread = null;
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
