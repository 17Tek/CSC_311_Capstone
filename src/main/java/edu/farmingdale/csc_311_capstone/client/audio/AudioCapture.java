
package edu.farmingdale.csc_311_capstone.client.audio;

import javax.sound.sampled.*;
import java.util.Arrays;
import java.util.function.Consumer;

public class AudioCapture {

    public static final AudioFormat FORMAT =
            new AudioFormat(16000, 16, 1, true, false);

    private static final int BUFFER_SIZE = 640;

    private volatile boolean running;
    private volatile boolean muted;
    private TargetDataLine microphone;
    private Thread captureThread;

    public synchronized void start(Consumer<byte[]> onAudio)
            throws LineUnavailableException {

        if (running) return;

        TargetDataLine line = AudioSystem.getTargetDataLine(FORMAT);
        line.open(FORMAT);
        line.start();

        microphone = line;
        running = true;

        captureThread = new Thread(() -> {
            byte[] buffer = new byte[BUFFER_SIZE];

            while (running && line.isOpen()) {
                int bytesRead = line.read(buffer, 0, buffer.length);

                if (running && bytesRead > 0 && !muted) {
                    onAudio.accept(Arrays.copyOf(buffer, bytesRead));
                }
            }
        }, "audio-capture");

        captureThread.setDaemon(true);
        captureThread.start();
    }

    public synchronized void stop() {
        running = false;

        if (microphone != null) {
            microphone.stop();
            microphone.close();
            microphone = null;
        }

        if (captureThread != null) {
            captureThread.interrupt();
            try {
                captureThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            captureThread = null;
        }
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
    }

    public boolean isMuted() {
        return muted;
    }

    public boolean isRunning() {
        return running;
    }
}
