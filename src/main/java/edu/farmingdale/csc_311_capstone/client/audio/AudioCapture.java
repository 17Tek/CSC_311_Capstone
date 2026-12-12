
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
    private volatile double audioLevel = 0.0;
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
                    audioLevel = calculateLevel(buffer, bytesRead);
                    onAudio.accept(Arrays.copyOf(buffer, bytesRead));
                } else {
                    audioLevel = 0.0;
                }
            }
        }, "audio-capture");

        captureThread.setDaemon(true);
        captureThread.start();
    }

    public synchronized void stop() {
        running = false;
        audioLevel = 0.0;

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

        if (muted) {
            audioLevel = 0.0;
        }
    }

    public boolean isMuted() {
        return muted;
    }

    public boolean isRunning() {
        return running;
    }
    private double calculateLevel(byte[] buffer, int length) {
        double sum = 0;
        int samples = length / 2;

        if (samples == 0) return 0.0;

        for (int i = 0; i < samples * 2; i += 2) {
            short sample = (short) (
                    (buffer[i] & 0xFF) |
                            (buffer[i + 1] << 8)
            );

            double normalized = sample / 32768.0;
            sum += normalized * normalized;
        }

        double rms = Math.sqrt(sum / samples);

        return Math.min(1.0, rms * 5);
    }

    public double getAudioLevel() {
        return muted || !running ? 0.0 : audioLevel;
    }
}
