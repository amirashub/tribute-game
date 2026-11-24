package edu.aus.tribute.output;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.comm.NodeLink;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/*
 * Readable commands that turn into protocol lines. Game code says
 * {@code out.sound(Sound.CANNON)}; only this class knows that means "Z,2".
 *
 * Protocol, Java to node:
 * <pre>
 *   A,n        armband ammo count
 *   C,g|y|r|b|o  armband HP light (green, yellow, red, blinking red, off)
 *   V,n        armband feedback pattern (see Feedback)
 *   L,0|1      unlock / lock the armband trigger
 *   G,0|1      station Poison fog off / on
 *   S,0..180   Cornucopia needle angle
 *   Z,n        Cornucopia buzzer pattern (see Sound)
 * </pre>
 */
public class NodeCommander {

    // The link every command goes through.
    private final NodeLink link;
    
    // Who wants to know about each command sent (the logger).
    private final List<BiConsumer<NodeId, String>> sentListeners = new CopyOnWriteArrayList<>();
    
    // Who wants to hear each sound (the PC speakers).
    private final List<Consumer<Sound>> soundListeners = new CopyOnWriteArrayList<>();

    public NodeCommander(NodeLink link) {
        this.link = link;
    }

    // For logging: called with every command sent.
    public void addSentListener(BiConsumer<NodeId, String> listener) {
        sentListeners.add(listener);
    }

    // Also told about every sound, e.g. PcSpeaker plays it through the laptop. 
    public void addSoundListener(Consumer<Sound> listener) {
        soundListeners.add(listener);
    }

    // Send the line, then tell the listeners.
    private void send(NodeId target, String line) {
        link.send(target, line);
        for (BiConsumer<NodeId, String> l : sentListeners) {
            l.accept(target, line);
        }
    }

    // These short methods are the commands the game uses. Each one builds the text for one protocol line.
    public void ammo(NodeId armband, int shots)            { send(armband, "A," + shots); }
    public void led(NodeId armband, Led led)                { send(armband, "C," + led.code()); }
    public void feedback(NodeId armband, Feedback f)        { send(armband, "V," + f.code()); }
    public void lockTrigger(NodeId armband, boolean locked) { send(armband, "L," + (locked ? 1 : 0)); }
    public void fog(NodeId station, boolean on)             { send(station, "G," + (on ? 1 : 0)); }
    
    // Gauge command from the first design. The firmware ignores it now. The angle is kept between 0 and 180.
    public void needle(int angle)                           { send(NodeId.CORNUCOPIA, "S," + Math.max(0, Math.min(180, angle))); }
    
    // A sound plays on the Cornucopia buzzer and on the PC speakers.
    public void sound(Sound s) {
        if (!s.pcOnly()) {
            send(NodeId.CORNUCOPIA, "Z," + s.code());   // the Cornucopia's buzzer
        }
        for (Consumer<Sound> l : soundListeners) {   // and the PC speakers
            l.accept(s);
        }
    }
}
