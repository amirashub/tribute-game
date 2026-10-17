package edu.aus.tribute.services;

import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.model.MatchConfig;

/**
 * Something that can post events later. The real one is {@link GameClock};
 * tests use a recording version so they never have to wait.
 */
public interface Scheduler {

    /** Starts the repeating match timers (ticks, refresh, bloodbath end, time-up). */
    void startMatchTimers(MatchConfig config);

    /** Posts {@code event} after {@code delayMs}. */
    void after(long delayMs, GameEvent event);

    /** Cancels everything scheduled (match over or reset). */
    void cancelAll();
}
