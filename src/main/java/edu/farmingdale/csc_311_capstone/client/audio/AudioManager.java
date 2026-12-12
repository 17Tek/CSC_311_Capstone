
package edu.farmingdale.csc_311_capstone.client.audio;

import javax.sound.sampled.LineUnavailableException;
import java.util.function.Consumer;

public class AudioManager {

    private final AudioCapture capture = new AudioCapture();
    private final AudioPlayback playback = new AudioPlayback();

    private volatile boolean running;

    public synchronized void start(Consumer<byte[]> onAudio)
            throws LineUnavailableException {

        if (running) return;

        try {
            playback.start();
            capture.start(onAudio);
            running = true;
        } catch (LineUnavailableException | RuntimeException e) {
            stop();
            throw e;
        }
    }

    public synchronized void stop() {
        running = false;
        capture.stop();
        playback.stop();
    }

    public void receiveAudio(byte[] audio) {
        if (running) {
            playback.play(audio);
        }
    }

    public void setMuted(boolean muted) {
        capture.setMuted(muted);
    }

    public boolean isMuted() {
        return capture.isMuted();
    }

    public boolean isRunning() {
        return running;
    }
    // New microphone volume method
    public double getAudioLevel() {
        return capture.getAudioLevel();
    }

}
