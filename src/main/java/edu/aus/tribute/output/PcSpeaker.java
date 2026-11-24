package edu.aus.tribute.output;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.AudioFileFormat;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/*
 * Plays the game's sounds through the PC's speakers (or a Bluetooth speaker
 * connected to it), so room-wide moments are loud enough for the whole arena.
 * The Cornucopia's small buzzer still plays every sound locally.
 *
 * Which sounds play here is set in match.properties:
 * <pre>
 *   pc.sound=room   hazard warning, cannon, refresh and hit (default)
 *   pc.sound=all    every sound, including granted / denied
 *   pc.sound=off    PC stays silent
 *   pc.sound.volume=80   0..100
 * </pre>
 *
 * Each sound is synthesised in code, so no audio files are needed. To use a
 * real sound effect instead, put a file named after the sound (hazard, cannon
 * or canon, refresh, granted, denied, hit) in a "sounds" folder next to the
 * program. On macOS mp3, m4a, aac, wav and aiff all work; elsewhere only wav.
 *
 * On macOS sounds are played with the system's "afplay" command (Java Sound
 * crashes there when Intel Java runs on an Apple-silicon Mac).
 *
 * Playback runs on its own thread ("pc-audio"), so a 2-second siren never
 * holds up the game-logic thread. Sounds queue up in order.
 */
public class PcSpeaker implements Consumer<Sound> {

    static final float RATE = 44100f;
    private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);

    private final Set<Sound> enabled;
    private final double volume;
    private final File soundFolder;
    private final Map<Sound, byte[]> cache = new EnumMap<>(Sound.class);
    private final ExecutorService player = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "pc-audio");
        t.setDaemon(true);
        return t;
    });
    private volatile boolean audioBroken;

    
     // @param mode    "room", "all" or "off" (see class comment)
     // @param volume  0..100
     
    public PcSpeaker(String mode, int volume, File soundFolder) {
        switch (mode == null ? "room" : mode.trim().toLowerCase()) {
            case "off":
                enabled = Set.of();
                break;
            case "all":
                enabled = Set.of(Sound.values());
                break;
            default:
                enabled = Set.of(Sound.HAZARD, Sound.CANNON, Sound.REFRESH, Sound.HIT);
        }
        this.volume = Math.max(0, Math.min(100, volume)) / 100.0;
        this.soundFolder = soundFolder;
    }

    // Called by NodeCommander whenever the Cornucopia is told to play a sound.
    @Override
    public void accept(Sound sound) {
        if (!enabled.contains(sound) || audioBroken) {
            return;
        }
        player.execute(() -> play(sound));
    }

    public void shutdown() {
        player.execute(this::closeLine);
        player.shutdown();
    }

    // --sound-test: plays every sound once, in order, then returns.
    public void playAllAndWait() throws InterruptedException {
        for (Sound s : Sound.values()) {
            player.execute(() -> {
                System.out.println("Playing " + s + " (Z," + s.code() + ")");
                play(s);
                pause(500);
            });
        }
        player.execute(this::closeLine);
        player.shutdown();
        player.awaitTermination(1, java.util.concurrent.TimeUnit.MINUTES);
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // playback
   
    // Each sound is written once to a temporary WAV file and played with "afplay", the
    // player built into macOS. 
    // Other systems use one Java Sound line that is opened once and kept open.

    static final boolean MAC = System.getProperty("os.name", "").toLowerCase().contains("mac");

    private SourceDataLine line;// only touched on the pc-audio thread
    private final Map<Sound, File> wavFiles = new EnumMap<>(Sound.class);

    private static final String[] EXTENSIONS = {"mp3", "m4a", "aac", "wav", "aiff"};

    // The team's own recording for this sound (sounds/hazard.mp3 etc.), or null.
    private File ownFile(Sound sound) {
        String name = sound.name().toLowerCase();
        String[] names = sound == Sound.CANNON ? new String[] {"cannon", "canon"} : new String[] {name};
        for (String n : names) {
            for (String ext : EXTENSIONS) {
                File f = new File(soundFolder, n + "." + ext);
                if (f.isFile()) {
                    return f;
                }
            }
        }
        return null;
    }

    private void runAfplay(File file) throws Exception {
        Process p = new ProcessBuilder("afplay", "-v", String.format(java.util.Locale.ROOT, "%.2f", volume),
                file.getAbsolutePath())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        if (!p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) {   // long files are cut off after 10 s
            p.destroy();
        }
    }

    private void play(Sound sound) {
        try {
            if (MAC) {
                File own = ownFile(sound);
                if (own != null) {
                    runAfplay(own);
                    return;
                }
            }
            byte[] pcm = cache.computeIfAbsent(sound, this::load);
            if (MAC) {
                playWithAfplay(sound, pcm);
            } else {
                playWithJavaSound(pcm);
            }
        } catch (Exception e) {
            // No sound card (e.g. a headless test machine): warn once, then stay quiet.
            audioBroken = true;
            System.err.println("PC sound unavailable: " + e.getMessage());
        }
    }

    private void playWithAfplay(Sound sound, byte[] pcm) throws Exception {
        File wav = wavFiles.get(sound);
        if (wav == null) {
            wav = File.createTempFile("tribute-" + sound.name().toLowerCase() + "-", ".wav");
            wav.deleteOnExit();
            writeWav(pcm, wav);
            wavFiles.put(sound, wav);
        }
        Process p = new ProcessBuilder("afplay", wav.getAbsolutePath())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        if (!p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) {
            p.destroy();
        }
    }

    // Saves 16-bit mono PCM as a .wav file (no audio device involved).
    static void writeWav(byte[] pcm, File out) throws Exception {
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(pcm), FORMAT, pcm.length / 2)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, out);
        }
    }

    private void playWithJavaSound(byte[] pcm) throws Exception {
        if (line == null) {
            line = AudioSystem.getSourceDataLine(FORMAT);
            line.open(FORMAT, (int) (RATE * 2)); // 1 s buffer (16-bit mono)
            line.start();
        }
        line.write(pcm, 0, pcm.length);
        line.drain();
    }

    // The sound's PCM: a WAV from the sounds folder if there is one, else synthesised.
    private byte[] load(Sound sound) {
        File wav = new File(soundFolder, sound.name().toLowerCase() + ".wav");
        if (wav.isFile()) {
            try (InputStream raw = new BufferedInputStream(new java.io.FileInputStream(wav));
                 AudioInputStream in = AudioSystem.getAudioInputStream(raw);
                 AudioInputStream converted = AudioSystem.getAudioInputStream(FORMAT, in)) {
                return converted.readAllBytes();
            } catch (Exception e) {
                System.err.println("Could not use " + wav + " (" + e.getMessage() + "), using the built-in sound");
            }
        }
        return toBytes(render(sound), volume);
    }
    
    // Closes the audio line when the program exits. 
    private void closeLine() {
        if (line != null) {
            line.close();
            line = null;
        }
    }

    // Samples (-1..1) to 16-bit little-endian PCM at the chosen volume.
    static byte[] toBytes(double[] samples, double volume) {
        byte[] out = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            double v = Math.max(-1, Math.min(1, samples[i])) * volume;
            short s = (short) Math.round(v * Short.MAX_VALUE);
            out[2 * i] = (byte) s;
            out[2 * i + 1] = (byte) (s >> 8);
        }
        return out;
    }

    // synthesis

    // Builds the samples (-1..1) for one game sound.
    static double[] render(Sound sound) {
        switch (sound) {
            case HAZARD:  return siren();
            case CANNON:  return cannon();
            case REFRESH: return chime(new double[] {523.25, 659.25, 783.99, 1046.5}, 0.16, 0.9);
            case GRANTED: return chime(new double[] {880, 1318.5}, 0.11, 0.35);
            case DENIED:  return buzz();
            case HIT:     return hit();
            default:      return new double[0];
        }
    }

    // Air-raid style siren: pitch sweeps 500 -> 1100 -> 500 Hz, twice (2.4 s).
    private static double[] siren() {
        int n = (int) (RATE * 2.4);
        double[] s = new double[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / RATE;
            double sweep = 0.5 - 0.5 * Math.cos(2 * Math.PI * t / 1.2);   // 0..1..0 every 1.2 s
            double freq = 500 + 600 * sweep;
            phase += 2 * Math.PI * freq / RATE;
            // a little of the 3rd harmonic makes it sound like a horn, not a pure beep
            s[i] = 0.75 * Math.sin(phase) + 0.2 * Math.sin(3 * phase);
        }
        return fade(s, 0.02, 0.15);
    }

    // The cannon: a deep thump plus a burst of rumble, dying away over 1.6 s.
    private static double[] cannon() {
        int n = (int) (RATE * 1.6);
        double[] s = new double[n];
        Random noise = new Random(42);// fixed seed: the same boom every time
        double rumble = 0;
        for (int i = 0; i < n; i++) {
            double t = i / RATE;
            double decay = Math.exp(-t * 3.2);
            double freq = 70 * Math.exp(-t * 1.5) + 38; // pitch drops as it fades
            double thump = Math.sin(2 * Math.PI * freq * t);
            rumble = 0.97 * rumble + 0.03 * (noise.nextDouble() * 2 - 1); // low-passed noise
            s[i] = decay * (0.8 * thump + 2.5 * rumble);
        }
        return fade(s, 0.002, 0.2);
    }
    
    // Bell-like notes one after another, each ringing on under the next. 
    private static double[] chime(double[] notes, double gap, double ring) {
        int n = (int) (RATE * (gap * (notes.length - 1) + ring));
        double[] s = new double[n];
        for (int k = 0; k < notes.length; k++) {
            int start = (int) (RATE * gap * k);
            for (int i = start; i < n; i++) {
                double t = (i - start) / RATE;
                double env = Math.exp(-t * 6);
                s[i] += 0.45 * env * (Math.sin(2 * Math.PI * notes[k] * t)
                        + 0.3 * Math.sin(2 * Math.PI * 2 * notes[k] * t));
            }
        }
        return fade(s, 0.005, 0.05);
    }

    // A short, dull thud with a bit of crack on top (0.25 s): "someone was hit".
    private static double[] hit() {
        int n = (int) (RATE * 0.25);
        double[] s = new double[n];
        Random noise = new Random(7);
        for (int i = 0; i < n; i++) {
            double t = i / RATE;
            double thud = Math.sin(2 * Math.PI * (140 * Math.exp(-t * 9) + 60) * t);
            double crack = (noise.nextDouble() * 2 - 1) * Math.exp(-t * 40);
            s[i] = Math.exp(-t * 14) * (0.9 * thud + 0.5 * crack);
        }
        return fade(s, 0.001, 0.03);
    }

    // Two low, harsh buzzes. 
    private static double[] buzz() {
        int n = (int) (RATE * 0.75);
        double[] s = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / RATE;
            boolean on = t < 0.3 || (t > 0.42 && t < 0.72);
            if (on) {
                s[i] = 0.5 * Math.signum(Math.sin(2 * Math.PI * 160 * t));// square wave
            }
        }
        return fade(s, 0.005, 0.03);
    }

    // Short fade in/out so sounds start and stop without a click. 
    private static double[] fade(double[] s, double inSeconds, double outSeconds) {
        int in = (int) (RATE * inSeconds);
        int out = (int) (RATE * outSeconds);
        for (int i = 0; i < s.length; i++) {
            double g = 1;
            if (i < in) g = (double) i / in;
            if (i > s.length - out) g = Math.min(g, (double) (s.length - i) / out);
            s[i] *= g;
        }
        return s;
    }
}
