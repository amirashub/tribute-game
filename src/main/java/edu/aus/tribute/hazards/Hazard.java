package edu.aus.tribute.hazards;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.state.GameController;

// A Gamemaker hazard. 
//Each hazard is its own class, so adding one is one new class.
public interface Hazard {

    // Name for the log.
    String name();

    // One line for the dashboard.
    String description();

    // How long it lasts; 0 = happens once (no end step).
    int durationSeconds(MatchConfig config);

    // What the hazard does when it begins.
    void onStart(GameController game);

    // What the hazard does when it stops. 
    // Empty for a hazard that only happens once.
    void onEnd(GameController game);
}
