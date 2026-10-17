package edu.aus.tribute.comm;

import edu.aus.tribute.events.ArmbandTagEvent;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.HitEvent;
import edu.aus.tribute.events.NodeReadyEvent;
import edu.aus.tribute.events.ShotFiredEvent;
import edu.aus.tribute.events.StationTagEvent;

/**
 * Turns one text line from a node into a {@link GameEvent}.
 *
 * Protocol, node to Java:
 * <pre>
 *   R,NAME   node booted            (any node)
 *   M,uid    tag read on armband    (armbands)
 *   F        trigger fired a shot   (armbands)
 *   H,n      hit by pod n's beam    (armbands)
 *   T,uid    tag tapped on station  (stations)
 * </pre>
 * Returns null for anything it doesn't recognise, so radio noise is ignored.
 *
 * Over USB the firmware's debug echo arrives too: protocol lines it sent are
 * echoed as "-> T,04A2B91C", so that prefix is stripped. Other debug text
 * ("RC522 version: 0x92", "<- S,90") is ignored because a message must be a
 * single letter, optionally followed by a comma and a value.
 */
public class MessageParser {

    public GameEvent parse(NodeId source, String rawLine) {
        if (source == null || rawLine == null) {
            return null;
        }
        String line = rawLine.trim();
        if (line.startsWith("->")) {
            line = line.substring(2).trim();   // firmware debug echo over USB
        }
        if (line.isEmpty() || (line.length() > 1 && line.charAt(1) != ',')) {
            return null;                       // not "X" or "X,value": debug text or noise
        }
        char type = Character.toUpperCase(line.charAt(0));
        String value = line.length() > 2 && line.charAt(1) == ',' ? line.substring(2).trim() : "";

        switch (type) {
            case 'R':
                return new NodeReadyEvent(source, value);
            case 'M':
                return source.isArmband() && !value.isEmpty() ? new ArmbandTagEvent(source, value.toUpperCase()) : null;
            case 'T':
                return source.isStation() && !value.isEmpty() ? new StationTagEvent(source, value.toUpperCase()) : null;
            case 'F':
                return source.isArmband() ? new ShotFiredEvent(source) : null;
            case 'H':
                if (!source.isArmband()) {
                    return null;
                }
                try {
                    return new HitEvent(source, Integer.parseInt(value));
                } catch (NumberFormatException e) {
                    return null;
                }
            default:
                return null;
        }
    }
}
