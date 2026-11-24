package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

// An armband was hit by an IR beam ("H,n", n = shooter's player number).

public class HitEvent extends GameEvent {
    // Which player's gun fired the IR beam (1 or 2).
    private final int shooterNumber;

    public HitEvent(NodeId target, int shooterNumber) {
        // The source of this event is the pod that was hit.
        super(target);
        this.shooterNumber = shooterNumber;
    }

    public int shooterNumber() {
        return shooterNumber;
    }
}
