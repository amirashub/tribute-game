package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

/** An armband reports its trigger fired a shot ("F"). */
public class ShotFiredEvent extends GameEvent {
    public ShotFiredEvent(NodeId armband) {
        super(armband);
    }
}
