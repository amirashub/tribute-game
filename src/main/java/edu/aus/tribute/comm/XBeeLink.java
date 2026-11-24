package edu.aus.tribute.comm;

import com.fazecast.jSerialComm.SerialPort;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/*
 * The wireless link: talks to every node through the coordinator XBee
 * plugged into the PC (XBee Explorer).
 *
 * Radios: XBee Series 1 (802.15.4). The coordinator is in API mode (AP=1),
 * so every packet it hands us says which node sent it. Each node's firmware
 * gives its own XBee a 16-bit address (MY) at boot and sends to address 0
 * (the coordinator):
 * <pre>
 *   MY 0  PC (coordinator)     MY 3  RIVER
 *   MY 1  CORNUCOPIA           MY 4  POD1
 *   MY 2  CAVE                 MY 5  POD2
 * </pre>
 *
 * Incoming: "RX (Receive) Packet: 16-bit Address" frames (type 0x81). A text
 * line can arrive split across two packets, so bytes are collected per node
 * until '\n'.
 * Outgoing: "TX (Transmit) Request: 16-bit address" frames (type 0x01), which
 * the radios acknowledge and retry automatically.
 *
 * Runs its own reader thread ("xbee-reader") so radio traffic never blocks
 * the game.
 */
public class XBeeLink implements NodeLink {

    // ---- API frame types (Series 1 / 802.15.4) ----
    // Every XBee API message (a frame) begins with the byte 0x7E.
    static final int START = 0x7E;
    // The frame types we use: TX_16 sends text to a node, RX_16 receives text from a node, TX_STATUS says if a send was delivered.
    static final int TX_16 = 0x01;
    static final int RX_64 = 0x80;
    static final int RX_16 = 0x81;
    static final int TX_STATUS = 0x89;

    // The 16-bit radio address (MY) of each node. The firmware sets the same numbers at boot.
    private static final Map<NodeId, Integer> ADDRESSES = new EnumMap<>(NodeId.class);
    static {
        ADDRESSES.put(NodeId.CORNUCOPIA, 1);
        ADDRESSES.put(NodeId.CAVE, 2);
        ADDRESSES.put(NodeId.RIVER, 3);
        ADDRESSES.put(NodeId.POD1, 4);
        ADDRESSES.put(NodeId.POD2, 5);
    }

    // The serial port of the PC's XBee Explorer, and its speed (9600).
    private final String portName;
    private final int baudRate;
    // The nodes this radio is responsible for. Anything else is ignored.
    private final Set<NodeId> nodes = EnumSet.noneOf(NodeId.class);
    // A message can arrive in pieces. This keeps the unfinished text of each node until the newline comes.
    private final Map<NodeId, StringBuilder> partialLines = new EnumMap<>(NodeId.class);

    private SerialPort port;
    private OutputStream out;
    private Thread readerThread;
    // Tells the reader thread when to stop.
    private volatile boolean running;
    private volatile LineReceiver receiver;
    // Each sent frame gets a number, so the radio can report back whether it arrived.
    private int nextFrameId = 1;

    public XBeeLink(String portName) {
        this(portName, 9600);
    }

    public XBeeLink(String portName, int baudRate) {
        this.portName = portName;
        this.baudRate = baudRate;
    }

    // This link carries {@code node}'s traffic (others are ignored, e.g. still simulated).
    // Tell this radio which node it carries.
    public void addNode(NodeId node) {
        nodes.add(node);
    }

    // The 16-bit XBee address (MY) a node's firmware uses.
    // Node name to radio address.
    public static int addressOf(NodeId node) {
        return ADDRESSES.getOrDefault(node, -1);
    }

    // Which node owns a 16-bit address; null if none.
    // Radio address back to node name.
    public static NodeId nodeAt(int address) {
        for (Map.Entry<NodeId, Integer> e : ADDRESSES.entrySet()) {
            if (e.getValue() == address) {
                return e.getKey();
            }
        }
        return null;
    }

    @Override
    public void setReceiver(LineReceiver receiver) {
        this.receiver = receiver;
    }

    @Override
    public void start() throws IOException {
        // Open the serial port. If it fails, the message tells the user what to check.
        port = SerialPort.getCommPort(portName);
        port.setBaudRate(baudRate);
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 200, 0);
        if (!port.openPort()) {
            throw new IOException("Could not open " + portName
                    + ". Is the XBee Explorer plugged in? Close XCTU / Serial Monitor if they have it open.");
        }
        out = port.getOutputStream();
        running = true;
        // Start a separate thread that listens all the time, so the game never waits for the radio.
        readerThread = new Thread(this::readLoop, "xbee-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    // Reads bytes, assembles API frames, hands each complete text line on.
    private void readLoop() {
        // The FrameReader turns the stream of bytes into whole frames.
        FrameReader frames = new FrameReader();
        try (InputStream in = port.getInputStream()) {
            while (running) {
                int b;
                try {
                    b = in.read();
                } catch (com.fazecast.jSerialComm.SerialPortTimeoutException timeout) {
                    continue; // nothing arrived in the last 200 ms
                }
                if (b < 0) {
                    continue;
                }
                // Give it one byte. It returns a frame only when a complete, correct one has arrived.
                byte[] frame = frames.feed(b);
                if (frame != null) {
                    onFrame(frame);
                }
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("XBee link lost: " + e.getMessage());
            }
        }
    }

    // One complete, checksum-verified frame (frame data only: type byte first).
    void onFrame(byte[] data) {
        // The first byte of the frame says what kind of frame it is.
        int type = data[0] & 0xFF;
        if (type == RX_16 && data.length >= 5) {
            // The sender's radio address is in bytes 1 and 2.
            int source = ((data[1] & 0xFF) << 8) | (data[2] & 0xFF);
            // data[3] = signal strength, data[4] = options, then the payload
            // Work out which node that address belongs to.
            NodeId node = nodeAt(source);
            if (node == null || !nodes.contains(node)) {
                System.out.println("[xbee] ignored data from address " + source);
                return;
            }
            // The text after the 5 header bytes is the message from the node.
            collect(node, new String(data, 5, data.length - 5, StandardCharsets.US_ASCII));
        // A node used a 64-bit address, which means its firmware did not set MY.
        } else if (type == RX_64) {
            System.out.println("[xbee] a node sent with a 64-bit address: its firmware did not set MY");
        // A send was not acknowledged: the node is off or out of range.
        } else if (type == TX_STATUS && data.length >= 3 && data[2] != 0) {
            System.out.println("[xbee] a command was not acknowledged (node off or out of range?)");
        }
    }

    // Adds text from one node; delivers each finished line.
    private void collect(NodeId node, String text) {
        // Get the unfinished text for this node.
        StringBuilder line = partialLines.computeIfAbsent(node, n -> new StringBuilder());
        for (char c : text.toCharArray()) {
            if (c == '\r') {
                continue;
            }
            // A newline ends a message: deliver the finished line to the game.
            if (c == '\n') {
                String finished = line.toString().trim();
                line.setLength(0);
                LineReceiver r = receiver;
                if (!finished.isEmpty() && r != null) {
                    r.onLine(node, finished);
                }
            // Normal characters are added to the line. A line over 64 characters must be garbage, so it is dropped.
            } else if (line.length() < 64) {
                line.append(c);
            } else {
                line.setLength(0); // garbage: drop it
            }
        }
    }

    @Override
    // Send one command. synchronized so two threads cannot mix their bytes.
    public synchronized void send(NodeId target, String line) {
        // Ignore commands for nodes this radio does not carry.
        if (out == null || !nodes.contains(target)) {
            return;
        }
        int address = addressOf(target);
        if (address < 0) {
            return;
        }
        try {
            // Wrap the text in a TX frame and write it to the radio. The newline lets the node find the end of the message.
            out.write(txFrame(nextFrameId, address, line + "\n"));
            out.flush();
            nextFrameId = nextFrameId % 255 + 1; // 1..255 (0 would disable the status reply)
        } catch (IOException e) {
            System.err.println("Could not send to " + target + ": " + e.getMessage());
        }
    }

    @Override
    public void stop() {
        running = false;
        if (port != null) {
            port.closePort();
        }
    }

    // ================= frame encoding / decoding =================

    // Builds a "TX Request: 16-bit address" frame carrying {@code text}.
    // Builds the frame bytes: type, frame number, address, options, then the text.
    static byte[] txFrame(int frameId, int address, String text) {
        byte[] payload = text.getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        data.write(TX_16);
        data.write(frameId);
        data.write(address >> 8);
        data.write(address & 0xFF);
        data.write(0x00); // options: normal (with ACK and retries)
        data.write(payload, 0, payload.length);
        return wrap(data.toByteArray());
    }

    // Adds start byte, length and checksum around frame data.
    // Adds the start byte, the length and the checksum around the frame data.
    static byte[] wrap(byte[] data) {
        byte[] frame = new byte[data.length + 4];
        frame[0] = (byte) START;
        frame[1] = (byte) (data.length >> 8);
        frame[2] = (byte) (data.length & 0xFF);
        int sum = 0;
        for (int i = 0; i < data.length; i++) {
            frame[3 + i] = data[i];
            sum += data[i] & 0xFF;
        }
        // The checksum: 0xFF minus the sum of the data bytes. The receiver uses it to detect corrupted frames.
        frame[frame.length - 1] = (byte) (0xFF - (sum & 0xFF));
        return frame;
    }

    /*
     * Turns a byte stream into frames. Feed one byte at a time; returns the
     * frame data when a frame completes with a good checksum, otherwise null.
     * A bad checksum or a stray byte just resynchronises on the next 0x7E.
     */
    // Reads frames from a byte stream, one byte at a time, using a small state machine.
    static final class FrameReader {
        private int state;        // 0 wait start, 1 len hi, 2 len lo, 3 data, 4 checksum
        private int length;
        private int sum;
        private byte[] data;
        private int index;

        // The state says what we are waiting for: start byte, then two length bytes, then the data, then the checksum.
        byte[] feed(int b) {
            b &= 0xFF;
            switch (state) {
                case 0:
                    if (b == START) {
                        state = 1;
                    }
                    return null;
                case 1:
                    length = b << 8;
                    state = 2;
                    return null;
                case 2:
                    length |= b;
                    if (length == 0 || length > 120) {
                        state = 0; // impossible for our radios: resync
                        return null;
                    }
                    data = new byte[length];
                    index = 0;
                    sum = 0;
                    state = 3;
                    return null;
                case 3:
                    data[index++] = (byte) b;
                    sum += b;
                    if (index == length) {
                        state = 4;
                    }
                    return null;
                default:
                    state = 0;
                    // The checksum is correct only if the data sum plus the checksum byte makes 0xFF. A bad frame is dropped.
                    return ((sum + b) & 0xFF) == 0xFF ? data : null;
            }
        }
    }
}
