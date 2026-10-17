package edu.aus.tribute.comm;

/**
 * The wireless link through the XBee coordinator on the XBee Explorer.
 *
 * NOT IMPLEMENTED YET: it will be written once the XBee modules arrive and
 * can be tested. Plan:
 *  - Open the Explorer's serial port (jSerialComm), coordinator in API mode 2.
 *  - Parse incoming "ZigBee Receive Packet" frames (type 0x90): the frame says
 *    which 64-bit address sent the data, and the data is our text line.
 *  - Keep a NodeRegistry: address -> NodeId, learned from each node's "R,NAME".
 *  - send(): wrap the line in a "Transmit Request" frame (type 0x10) to that
 *    node's address.
 * Because it implements NodeLink, nothing else in the program changes.
 */
public class XBeeLink implements NodeLink {

    private final String portName;

    public XBeeLink(String portName) {
        this.portName = portName;
    }

    @Override
    public void setReceiver(LineReceiver receiver) {
        // Will store the receiver.
    }

    @Override
    public void start() {
        throw new UnsupportedOperationException(
                "XBeeLink is not written yet (port " + portName + "). Use --sim or --usb for now.");
    }

    @Override
    public void send(NodeId target, String line) {
        // Will wrap the line in an API transmit frame.
    }

    @Override
    public void stop() {
        // Will close the port.
    }
}
