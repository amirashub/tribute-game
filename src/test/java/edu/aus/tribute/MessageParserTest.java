package edu.aus.tribute;

import edu.aus.tribute.comm.MessageParser;
import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.ArmbandTagEvent;
import edu.aus.tribute.events.HitEvent;
import edu.aus.tribute.events.NodeReadyEvent;
import edu.aus.tribute.events.ShotFiredEvent;
import edu.aus.tribute.events.StationTagEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageParserTest {

    private final MessageParser parser = new MessageParser();

    @Test
    void parsesEveryMessageType() {
        assertTrue(parser.parse(NodeId.CAVE, "R,CAVE") instanceof NodeReadyEvent);
        assertTrue(parser.parse(NodeId.POD1, "F") instanceof ShotFiredEvent);

        ArmbandTagEvent tag = (ArmbandTagEvent) parser.parse(NodeId.POD2, "M,04a2b91c");
        assertEquals("04A2B91C", tag.uid());

        StationTagEvent station = (StationTagEvent) parser.parse(NodeId.RIVER, "T,AXE01");
        assertEquals(NodeId.RIVER, station.source());

        HitEvent hit = (HitEvent) parser.parse(NodeId.POD2, "H,1");
        assertEquals(1, hit.shooterNumber());
    }

    @Test
    void ignoresNoiseAndWrongSenders() {
        assertNull(parser.parse(NodeId.POD1, ""));
        assertNull(parser.parse(NodeId.POD1, "garbage"));
        assertNull(parser.parse(NodeId.POD1, "H,x"));
        assertNull(parser.parse(NodeId.CAVE, "F"));          // stations can't fire
        assertNull(parser.parse(NodeId.POD1, "T,GUN01"));    // armbands use M, not T
        assertNull(parser.parse(NodeId.CORNUCOPIA, "M,GUN01"));
    }
}
