package edu.aus.tribute.state;

import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.TimerEvents;

/** The opening rush for the weapons on the Cornucopia. Full combat, but no hazards yet. */
public class BloodbathState extends ActiveMatchState {

    @Override
    public String name() {
        return "Bloodbath";
    }

    @Override
    protected void handleMore(GameController game, GameEvent event) {
        if (event instanceof TimerEvents.BloodbathOver) {
            game.transitionTo(new SurvivalState());
        }
    }
}
