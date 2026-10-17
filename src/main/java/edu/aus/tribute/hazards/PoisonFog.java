package edu.aus.tribute.hazards;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.state.GameController;

/** One corner station is fogged: its LED blinks and tapping it hurts instead of helping. */
public class PoisonFog implements Hazard {

    private static final NodeId[] STATIONS = {NodeId.CAVE, NodeId.RIVER};
    private NodeId fogged;

    @Override public String name()        { return "Poison fog"; }
    @Override public String description() { return fogged == null ? "A station is fogged" : fogged + " is fogged - avoid it"; }
    @Override public int durationSeconds(MatchConfig config) { return config.fogSeconds(); }

    @Override
    public void onStart(GameController game) {
        fogged = STATIONS[game.random().nextInt(STATIONS.length)];
        game.setFoggedStation(fogged);
        game.out().fog(fogged, true);
        game.log("Poison fog covers the " + fogged);
    }

    @Override
    public void onEnd(GameController game) {
        if (fogged != null) {
            game.out().fog(fogged, false);
            game.log("The fog over the " + fogged + " clears");
        }
        game.setFoggedStation(null);
        fogged = null;
    }
}
