package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

// A weapon tag was tapped on a station ("T,uid"): reload, immunity or healing.
public class StationTagEvent extends GameEvent {
	
    // The ID of the weapon card that was tapped on the station.
    private final String uid;

    public StationTagEvent(NodeId station, String uid) {
    	
        // The source of this event is the station (Cornucopia, Cave or River).
        super(station);
        this.uid = uid;
    }

    public String uid() {
        return uid;
    }
}
