package edu.aus.tribute.state;

import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.TimerEvents;

// The opening rush for the weapons on the Cornucopia. Full combat, but no hazards yet.
public class BloodbathState extends ActiveMatchState {

    @Override
    public String name() {
        return "Bloodbath";
    }

    @Override
    // Everything shared is handled in ActiveMatchState. This phase only adds one thing:
    protected void handleMore(GameController game, GameEvent event) {
        if (event instanceof TimerEvents.BloodbathOver) {
            // when the 30 second Bloodbath ends, move on to the Survival phase.
            game.transitionTo(new SurvivalState());
        }
    }
}
