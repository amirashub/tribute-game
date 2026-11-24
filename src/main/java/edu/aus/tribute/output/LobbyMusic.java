package edu.aus.tribute.output;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.io.File;

/*
 * Background music for the lobby: plays on a loop while players gather, and
 * stops the moment a match begins.
 *
 * Put an audio file called "lobby" in the "sounds" folder next to the program.
 * On a Mac it can be .mp3, .m4a, .aac, .wav or .aiff; on Windows and Linux it
 * must be .wav. If there is no such file, this class does nothing at all, so
 * the game runs exactly as before.
 *
 * On macOS the system's own "afplay" command is used, because Java Sound
 * crashes when an Intel Java runs on an Apple-silicon Mac (the same reason
 * {@link PcSpeaker} avoids it).
 */
public class LobbyMusic {

    private final File file; // null when no music file was found
    private volatile boolean playing;
    private Process process; // macOS: the afplay process
    private Clip clip; // elsewhere: the Java Sound clip
    private Thread looper;

    public LobbyMusic(File soundFolder) {
        this.file = findFile(soundFolder);
    }

    // The lobby music file, or null if the folder has none.
    private static File findFile(File soundFolder) {
        if (soundFolder == null) {
            return null;
        }
        for (String ext : new String[] {"mp3", "m4a", "aac", "wav", "aiff"}) {
            File f = new File(soundFolder, "lobby." + ext);
            if (f.isFile()) {
                return f;
            }
        }
        return null;
    }

    // True when there is a music file to play.
    public boolean isAvailable() {
        return file != null;
    }

    // Starts the loop. Does nothing if there is no file, or if it is already playing.
    public synchronized void start() {
        if (file == null || playing) {
            return;
        }
        playing = true;
        if (PcSpeaker.MAC) {
            startWithAfplay();
        } else {
            startWithJavaSound();
        }
    }

    // Stops the music. Safe to call when nothing is playing. 
    public synchronized void stop() {
        playing = false;
        if (process != null) {
            process.destroy();
            process = null;
        }
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
        }
        if (looper != null) {
            looper.interrupt();
            looper = null;
        }
    }

    // macOS: run afplay again each time it finishes, until stop() is called.
    private void startWithAfplay() {
        looper = new Thread(() -> {
            while (playing) {
                try {
                    Process p = new ProcessBuilder("afplay", file.getAbsolutePath())
                            .redirectErrorStream(true)
                            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                            .start();
                    synchronized (this) {
                        if (!playing) { // stopped while we were starting
                            p.destroy();
                            return;
                        }
                        process = p;
                    }
                    p.waitFor();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Exception e) {
                    System.err.println("Lobby music unavailable: " + e.getMessage());
                    playing = false;
                    return;
                }
            }
        }, "lobby-music");
        looper.setDaemon(true);
        looper.start();
    }

    // Windows and Linux: one Java Sound clip, looping. WAV only.
    private void startWithJavaSound() {
        try (AudioInputStream in = AudioSystem.getAudioInputStream(file)) {
            clip = AudioSystem.getClip();
            clip.open(in);
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        } catch (Exception e) {
            System.err.println("Lobby music unavailable (" + file.getName()
                    + " must be a .wav on this system): " + e.getMessage());
            playing = false;
            clip = null;
        }
    }
}
