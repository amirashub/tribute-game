package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

/** An armband was hit by an IR beam ("H,n", n = shooter's player number). */
public class HitEvent extends GameEvent {
    private final int shooterNumber;

    public HitEvent(NodeId target, int shooterNumber) {
        super(target);
        this.shooterNumber = shooterNumber;
    }

    public int shooterNumber() {
        return shooterNumber;
    }
}
