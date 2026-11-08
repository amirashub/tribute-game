package edu.aus.tribute.comm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XBeeLinkTest {

    @Test
    void buildsTransmitFrameWithCorrectChecksum() {
        // Digi's documented TX16 example: frame id 1, address 0x0001, data "A" (0x41)
        // 7E 00 06 01 01 00 01 00 41 -> checksum 0xFF - (01+01+00+01+00+41) = 0xBB
        byte[] f = XBeeLink.txFrame(1, 1, "A");
        int[] expected = {0x7E, 0x00, 0x06, 0x01, 0x01, 0x00, 0x01, 0x00, 0x41, 0xBB};
        assertEquals(expected.length, f.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], f[i] & 0xFF);
        }
    }

    @Test
    void readsLinesFromAddressedNodesEvenWhenSplit() {
        List<String> got = new ArrayList<>();
        XBeeLink link = new XBeeLink("test-port");
        link.setReceiver((node, line) -> got.add(node + " " + line));
        link.addNode(NodeId.CAVE);

        // CAVE (MY=2) sends "T,04A2" then "B91C\n" in two packets
        receive(link, rx16(2, "T,04A2"));
        assertTrue(got.isEmpty());
        receive(link, rx16(2, "B91C\n"));
        assertEquals(List.of("CAVE T,04A2B91C"), got);

        // RIVER (MY=3) is not on this link (still simulated): ignored
        receive(link, rx16(3, "T,AXE01\n"));
        assertEquals(1, got.size());
    }

    @Test
    void dropsCorruptedFrames() {
        byte[] frame = rx16(2, "F\n");
        frame[frame.length - 1] ^= 0x01; // break the checksum
        assertNull(decode(frame));
        assertTrue(decode(rx16(2, "F\n")) != null);
    }

    private static void receive(XBeeLink link, byte[] frame) {
        byte[] data = decode(frame);
        if (data != null) {
            link.onFrame(data);
        }
    }

    private static byte[] decode(byte[] frame) {
        XBeeLink.FrameReader reader = new XBeeLink.FrameReader();
        byte[] result = null;
        for (byte b : frame) {
            byte[] r = reader.feed(b);
            if (r != null) {
                result = r;
            }
        }
        return result;
    }

    /** A complete RX 16-bit frame as the coordinator would send it to the PC. */
    private static byte[] rx16(int source, String text) {
        byte[] payload = text.getBytes();
        byte[] data = new byte[5 + payload.length];
        data[0] = (byte) 0x81;
        data[1] = (byte) (source >> 8);
        data[2] = (byte) source;
        data[3] = 0x28; // signal strength
        data[4] = 0x00; // options
        System.arraycopy(payload, 0, data, 5, payload.length);
        return XBeeLink.wrap(data);
    }
}
