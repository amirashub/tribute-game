package edu.aus.tribute.events;

import edu.aus.tribute.comm.NodeId;

/**
 * Something that happened: a message from a node, or a timer firing.
 * Every event flows through the {@link EventBus} to the game logic.
 */
public abstract class GameEvent {

    private final NodeId source;
    private final long createdAt = System.currentTimeMillis();

    /** @param source the node it came from, or null for timer/UI events */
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
    public String toString() {
        return getClass().getSimpleName() + (source == null ? "" : "[" + source + "]");
    }
}
