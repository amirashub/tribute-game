package edu.aus.tribute.comm;

import com.fazecast.jSerialComm.SerialPort;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Talks to ONE board plugged in by USB (your Uno, or a LilyPad through the
 * FTDI breakout). Used for development before the XBees arrive: the board's
 * messages arrive here exactly as they would over the radio.
 *
 * Runs its own reader thread so a slow or silent board never blocks the game.
 */
public class UsbLink implements NodeLink {

    private final String portName;
    private final NodeId node;
    private final int baudRate;

    private SerialPort port;
    private OutputStream out;
    private Thread readerThread;
    private volatile boolean running;
    private volatile LineReceiver receiver;

    /**
     * @param portName e.g. "/dev/cu.usbserial-A10K1Q" on a Mac, "COM4" on Windows
     * @param node     which node this board is (its messages are tagged with it)
     */
    public UsbLink(String portName, NodeId node) {
        this(portName, node, 9600);
    }

    public UsbLink(String portName, NodeId node, int baudRate) {
        this.portName = portName;
        this.node = node;
        this.baudRate = baudRate;
    }

    /** Prints every serial port on this computer; handy for finding the right name. */
    public static void listPorts() {
        SerialPort[] ports = SerialPort.getCommPorts();
        if (ports.length == 0) {
            System.out.println("No serial ports found. Is the board plugged in (and the CH340/FTDI driver installed)?");
        }
        for (SerialPort p : ports) {
            System.out.println(p.getSystemPortPath() + "   (" + p.getDescriptivePortName() + ")");
        }
    }

    @Override
    public void setReceiver(LineReceiver receiver) {
        this.receiver = receiver;
    }

    @Override
    public void start() throws IOException {
        port = SerialPort.getCommPort(portName);
        port.setBaudRate(baudRate);
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 200, 0);
        if (!port.openPort()) {
            throw new IOException("Could not open " + portName + ". Close the Arduino Serial Monitor and check the name.");
        }
        out = port.getOutputStream();
        running = true;
        readerThread = new Thread(this::readLoop, "usb-reader-" + node);
        readerThread.setDaemon(true);
        readerThread.start();
        // Opening the port resets most Arduinos; give the bootloader time to finish.
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Reads bytes, splits them into lines, hands each line to the receiver. */
    private void readLoop() {
        StringBuilder line = new StringBuilder();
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
                char c = (char) b;
                if (c == '\r') {
                    continue;
                }
                if (c == '\n') {
                    String text = line.toString().trim();
                    line.setLength(0);
                    LineReceiver r = receiver;
                    if (!text.isEmpty() && r != null) {
                        r.onLine(node, text);
                    }
                } else if (line.length() < 64) {
                    line.append(c);
                } else {
                    line.setLength(0); // garbage: drop it
                }
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("USB link to " + node + " lost: " + e.getMessage());
            }
        }
    }

    @Override
    public synchronized void send(NodeId target, String line) {
        if (target != node || out == null) {
            return; // this link only reaches its own board
        }
        try {
            out.write((line + "\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
        } catch (IOException e) {
            System.err.println("Could not send to " + node + ": " + e.getMessage());
        }
    }

    @Override
    public void stop() {
        running = false;
        if (port != null) {
            port.closePort();
        }
    }
}
