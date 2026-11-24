package edu.aus.tribute.comm;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

/*
 * A pretend network for developing without hardware. The simulator window
 * calls {@link #inject} to act like a node sending a message, and listens
 * for the commands Java sends back to each node.
 */
public class SimulatedLink implements NodeLink {

    // Where fake messages from the simulator window are delivered.
    private volatile LineReceiver receiver;
    // The simulator window listens here to see the commands the game sends.
    private final List<BiConsumer<NodeId, String>> outgoingListeners = new CopyOnWriteArrayList<>();

    @Override
    public void setReceiver(LineReceiver receiver) {
        this.receiver = receiver;
    }

    @Override
    public void start() {
        // Nothing to open.
    }

    @Override
    // The game sends a command: nothing goes out, the window is just told.
    public void send(NodeId target, String line) {
        for (BiConsumer<NodeId, String> listener : outgoingListeners) {
            listener.accept(target, line);
        }
    }

    @Override
    public void stop() {
        // Nothing to close.
    }

    // Pretends that {@code source} just sent {@code line} to Java.
    public void inject(NodeId source, String line) {
        LineReceiver r = receiver;
        if (r != null) {
            r.onLine(source, line);
        }
    }

    // Registers a callback for every command Java sends to a simulated node.
    public void addOutgoingListener(BiConsumer<NodeId, String> listener) {
        outgoingListeners.add(listener);
    }
}
