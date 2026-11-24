package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

 //Something that happened 
 //a message from a node, or a timer firing
 //Every event flows through the {@link EventBus} to the game logic.

public abstract class GameEvent {

    // indicates which node sent this event. 
	// Null when it did not come from a node (a timer or a button).
    private final NodeId source;
    
    // The time the event was created, in milliseconds.
    private final long createdAt = System.currentTimeMillis();

    // @param source the node it came from, or null for timer/UI events
    protected GameEvent(NodeId source) {
        this.source = source;
    }

    public NodeId source() {
        return source;
    }

    public long createdAt() {
        return createdAt;
    }

    @Override
    // Used in the logs, for example HitEvent[POD2].
    public String toString() {
        return getClass().getSimpleName() + (source == null ? "" : "[" + source + "]");
    }
}
