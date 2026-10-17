package edu.aus.tribute.state;

import edu.aus.tribute.events.GameEvent;

/**
 * State pattern: each phase of a match is its own class, and the same event
 * can mean different things in different phases (a tag tap in the lobby only
 * prints its ID; in a match it picks up a weapon or lands a hit).
 */
public interface GameState {

    /** Shown on the dashboard. */
    String name();

    default void enter(GameController game) {
    }

    void handle(GameController game, GameEvent event);

    default void exit(GameController game) {
    }
}
