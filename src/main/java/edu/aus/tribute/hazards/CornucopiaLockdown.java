package edu.aus.tribute.hazards;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.state.GameController;

// No reloads for a while
public class CornucopiaLockdown implements Hazard {

    // The name shown in the log and the dashboard.
    @Override public String name()        { return "Cornucopia lockdown"; }
    @Override public String description() { return "No reloads at the Cornucopia"; }
    
    // How long the lockdown lasts. 
    // It is read from the settings.
    @Override public int durationSeconds(MatchConfig config) { return config.lockdownSeconds(); }

    @Override
    public void onStart(GameController game) {
        // While this is true, CornucopiaService refuses every reload.
        game.setLockdown(true);
        game.log("The Cornucopia is locked down");
    }

    @Override
    // The lockdown time is over so reloads work again.
    public void onEnd(GameController game) {
        game.setLockdown(false);
        game.log("The Cornucopia reopens");
    }
}
