
package edu.farmingdale.csc_311_capstone.client.audio;

import javax.sound.sampled.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

public class AudioPlayback {

    private final BlockingQueue<byte[]> audioQueue =
            new ArrayBlockingQueue<>(10);

    private volatile boolean running;
    private SourceDataLine speaker;
    private Thread playbackThread;

    public synchronized void start()
            throws LineUnavailableException {

        if (running) return;

        audioQueue.clear();

        SourceDataLine line =
                AudioSystem.getSourceDataLine(AudioCapture.FORMAT);

        line.open(AudioCapture.FORMAT, 3200);
        line.start();

        speaker = line;
        running = true;

        playbackThread = new Thread(() -> {
            try {
                while (running) {
                    byte[] audio = audioQueue.take();

                    if (running && line.isOpen()) {
                        line.write(audio, 0, audio.length);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "audio-playback");

        playbackThread.setDaemon(true);
        playbackThread.start();
    }

    public synchronized void play(byte[] audio) {
        if (!running) return;

        // Drop old audio if playback falls behind.
        if (!audioQueue.offer(audio)) {
            audioQueue.poll();
            audioQueue.offer(audio);
        }
    }

    public synchronized void stop() {
        running = false;

        if (playbackThread != null) {
            playbackThread.interrupt();
        }

        if (speaker != null) {
            speaker.stop();
            speaker.flush();
            speaker.close();
            speaker = null;
        }

        if (playbackThread != null) {
            try {
                playbackThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            playbackThread = null;
        }

        audioQueue.clear();
    }

    public boolean isRunning() {
        return running;
    }
}
