package edu.aus.tribute.state;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.ArmbandTagEvent;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.NodeReadyEvent;
import edu.aus.tribute.events.StationTagEvent;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;

/**
 * Before a match: triggers locked, needle at full. Tag taps just report which
 * weapon they are, which doubles as a tag-registration tool: tap a new tag
 * and copy its UID into weapons.properties.
 */
public class LobbyState implements GameState {

    @Override
    public String name() {
        return "Lobby";
    }

    @Override
    public void enter(GameController game) {
        game.scheduler().cancelAll();
        for (Tribute t : game.tributes()) {
            game.out().lockTrigger(t.armband(), true);
        }
        game.out().needle(180);
        game.out().fog(NodeId.CAVE, false);
        game.out().fog(NodeId.RIVER, false);
    }

    @Override
    public void handle(GameController game, GameEvent event) {
        if (event instanceof TimerEvents.StartMatch) {
            game.beginMatch();
        } else if (event instanceof NodeReadyEvent) {
            game.log(event.source() + " is ready");
            game.out().lockTrigger(event.source(), true);
        } else if (event instanceof ArmbandTagEvent) {
            describeTag(game, ((ArmbandTagEvent) event).uid(), event.source());
        } else if (event instanceof StationTagEvent) {
            describeTag(game, ((StationTagEvent) event).uid(), event.source());
        }
    }

    private void describeTag(GameController game, String uid, NodeId where) {
        Weapon w = game.weapons().find(uid);
        game.log(w == null
                ? "Unknown tag " + uid + " on " + where + " - add it to weapons.properties"
                : "Tag " + uid + " on " + where + " is the " + w.name());
    }
}
