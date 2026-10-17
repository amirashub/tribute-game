package edu.aus.tribute.comm;

/**
 * How the Java program talks to the hardware. The rest of the program only
 * knows this interface, so the transport can be swapped without touching game
 * code: {@link SimulatedLink} for testing without hardware, {@link UsbLink}
 * for one board on a USB cable, and {@link XBeeLink} for the wireless network.
 */
public interface NodeLink {

    /** Receives one complete text line that arrived from a node. */
    @FunctionalInterface
    interface LineReceiver {
        void onLine(NodeId source, String line);
    }

    /** Where incoming lines should be delivered. Call before {@link #start()}. */
    void setReceiver(LineReceiver receiver);

    /** Opens the connection (ports, threads). */
    void start() throws Exception;

    /** Sends one command line (without the trailing newline) to one node. */
    void send(NodeId target, String line);

    /** Closes the connection. */
    void stop();
}
