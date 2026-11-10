package edu.aus.tribute.output;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.comm.NodeLink;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PcSpeakerTest {

    @Test
    void everySoundIsSynthesised() {
        for (Sound s : Sound.values()) {
            double[] samples = PcSpeaker.render(s);
            assertTrue(samples.length > PcSpeaker.RATE * 0.2);   // at least 0.2 s long
            double peak = 0;
            for (double v : samples) {
                peak = Math.max(peak, Math.abs(v));
            }
            assertTrue(peak > 0.1);                              // actually audible
        }
    }

    @Test
    void pcmNeverClipsPastSixteenBits() {
        byte[] pcm = PcSpeaker.toBytes(new double[] {2.0, -2.0, 0.5}, 1.0);
        short first = (short) ((pcm[1] << 8) | (pcm[0] & 0xFF));
        short second = (short) ((pcm[3] << 8) | (pcm[2] & 0xFF));
        assertEquals(Short.MAX_VALUE, first);
        assertEquals(-Short.MAX_VALUE, second);
    }

    @Test
    void commanderTellsSoundListenersAsWellAsTheBuzzer() {
        List<String> lines = new ArrayList<>();
        List<Sound> heard = new ArrayList<>();
        NodeCommander out = new NodeCommander(new NodeLink() {
            public void setReceiver(LineReceiver r) { }
            public void start() { }
            public void send(NodeId target, String line) { lines.add(target + " " + line); }
            public void stop() { }
        });
        out.addSoundListener(heard::add);
        out.sound(Sound.CANNON);
        assertEquals(List.of("CORNUCOPIA Z,2"), lines);
        assertEquals(List.of(Sound.CANNON), heard);
    }

    @Test
    void writesAPlayableWavFileForAfplay() throws Exception {
        byte[] pcm = PcSpeaker.toBytes(PcSpeaker.render(Sound.GRANTED), 0.8);
        java.io.File f = java.io.File.createTempFile("granted", ".wav");
        f.deleteOnExit();
        PcSpeaker.writeWav(pcm, f);
        javax.sound.sampled.AudioInputStream in = javax.sound.sampled.AudioSystem.getAudioInputStream(f);
        assertEquals(44100f, in.getFormat().getSampleRate());
        assertEquals(pcm.length / 2, in.getFrameLength());
        in.close();
    }
}
