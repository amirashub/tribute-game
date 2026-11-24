package edu.aus.tribute.state;

import edu.aus.tribute.events.GameEvent;

/*
 * State pattern: each phase of a match is its own class, and the same event
 * can mean different things in different phases (a tag tap in the lobby only
 * prints its ID; in a match it picks up a weapon or lands a hit).
 */
public interface GameState {

    // Shown on the dashboard.
    // The phase name shown on the dashboard.
    String name();

    // Runs once when the game moves into this phase. Does nothing unless a phase overrides it.
    default void enter(GameController game) {
    }

    // Every phase must say what to do with each event. This is where the phases differ.
    void handle(GameController game, GameEvent event);

    // Runs once when the game leaves this phase. Does nothing unless a phase overrides it.
    default void exit(GameController game) {
    }
}
