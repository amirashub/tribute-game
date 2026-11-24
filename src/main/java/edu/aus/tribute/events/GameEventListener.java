package edu.aus.tribute.events;

// Observer interface: anything that wants to react to game events.
@FunctionalInterface
public interface GameEventListener {
    // The one method a listener must have. 
	// The bus calls it for every event.
    void onEvent(GameEvent event);
}
