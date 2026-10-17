package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

/** A weapon tag was tapped on a station ("T,uid"): reload, immunity or healing. */
public class StationTagEvent extends GameEvent {
    private final String uid;

    public StationTagEvent(NodeId station, String uid) {
        super(station);
        this.uid = uid;
    }

    public String uid() {
        return uid;
    }
}
