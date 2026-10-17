package edu.aus.tribute.hazards;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.state.GameController;

/** No reloads for a while: every shot counts. */
public class CornucopiaLockdown implements Hazard {

    @Override public String name()        { return "Cornucopia lockdown"; }
    @Override public String description() { return "No reloads at the Cornucopia"; }
    @Override public int durationSeconds(MatchConfig config) { return config.lockdownSeconds(); }

    @Override
    public void onStart(GameController game) {
        game.setLockdown(true);
        game.log("The Cornucopia is locked down");
    }

    @Override
    public void onEnd(GameController game) {
        game.setLockdown(false);
        game.log("The Cornucopia reopens");
    }
}
