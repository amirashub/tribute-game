package edu.aus.tribute.state;

import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.TimerEvents;

/** The main phase: everything from the Bloodbath, plus Gamemaker hazards. */
public class SurvivalState extends ActiveMatchState {

    @Override
    public String name() {
        return "Survival";
    }

    @Override
    public void enter(GameController game) {
        game.hazards().scheduleNext();
    }

    @Override
    protected void handleMore(GameController game, GameEvent event) {
        if (event instanceof TimerEvents.HazardWarning) {
            game.hazards().onWarning(((TimerEvents.HazardWarning) event).hazard());
        } else if (event instanceof TimerEvents.HazardStart) {
            game.hazards().onStart(((TimerEvents.HazardStart) event).hazard());
        } else if (event instanceof TimerEvents.HazardEnd) {
            game.hazards().onEnd(((TimerEvents.HazardEnd) event).hazard());
        }
    }
}
