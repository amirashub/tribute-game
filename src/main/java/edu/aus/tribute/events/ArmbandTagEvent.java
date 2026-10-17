package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

/** A weapon tag was read by an armband reader ("M,uid"): a pick-up or a melee hit. */
public class ArmbandTagEvent extends GameEvent {
    private final String uid;

    public ArmbandTagEvent(NodeId armband, String uid) {
        super(armband);
        this.uid = uid;
    }

    public String uid() {
        return uid;
    }
}
