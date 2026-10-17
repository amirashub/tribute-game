package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

/** A node booted and said "R,NAME". */
public class NodeReadyEvent extends GameEvent {
    private final String announcedName;

    public NodeReadyEvent(NodeId source, String announcedName) {
        super(source);
        this.announcedName = announcedName;
    }

    public String announcedName() {
        return announcedName;
    }
}
