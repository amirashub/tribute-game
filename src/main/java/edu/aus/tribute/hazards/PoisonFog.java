package edu.aus.tribute.hazards;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.state.GameController;

// One corner station is fogged: its LED blinks and tapping it hurts instead of helping.
public class PoisonFog implements Hazard {

    // The stations that fog can land on.
    private static final NodeId[] STATIONS = {NodeId.CAVE, NodeId.RIVER};
    
    // Which station is fogged right now, or null.
    private NodeId fogged;
    

    @Override public String name()        { return "Poison fog"; }
    @Override public String description() { return fogged == null ? "A station is fogged" : fogged + " is fogged - avoid it"; }
    // How long the fog stays, from the settings.
    @Override public int durationSeconds(MatchConfig config) { return config.fogSeconds(); }
    

    @Override
    public void onStart(GameController game) {
        // Choose one station at random.
        fogged = STATIONS[game.random().nextInt(STATIONS.length)];
        
        // The game now treats a tap on that station as damage.
        game.setFoggedStation(fogged);
        
        // Tell the station to blink its LED.
        game.out().fog(fogged, true);
        
        game.log("Poison fog covers the " + fogged);
    }

    @Override
    // Fog is over so turn the LED off and make the station safe again.
    public void onEnd(GameController game) {
        if (fogged != null) {
            game.out().fog(fogged, false);
            game.log("The fog over the " + fogged + " clears");
        }
        game.setFoggedStation(null);
        fogged = null;
    }
}
