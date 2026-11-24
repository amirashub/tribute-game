package edu.aus.tribute.state;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.ArmbandTagEvent;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.NodeReadyEvent;
import edu.aus.tribute.events.StationTagEvent;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;

/*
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
    // On entering the lobby: stop any timers, start the music and reset everything.
    public void enter(GameController game) {
        game.scheduler().cancelAll();
        game.playLobbyMusic();
        for (Tribute t : game.tributes()) {
            // Triggers stay locked so nobody can shoot before the match.
            game.out().lockTrigger(t.armband(), true);
        }
        // Gauge command from the first design. There is no servo now, so nothing happens.
        game.out().needle(180);
        // Make sure both fog lights are off.
        game.out().fog(NodeId.CAVE, false);
        game.out().fog(NodeId.RIVER, false);
    }

    @Override
    // In the lobby only a few events matter: Start, a node booting, and card taps.
    public void handle(GameController game, GameEvent event) {
        if (event instanceof TimerEvents.StartMatch) {
            game.beginMatch();
        } else if (event instanceof NodeReadyEvent) {
            game.log(event.source() + " is ready");
            game.out().lockTrigger(event.source(), true);
        } else if (event instanceof ArmbandTagEvent) {
            // A tap in the lobby does not play the game. It only prints which weapon the card is.
            describeTag(game, ((ArmbandTagEvent) event).uid(), event.source());
        } else if (event instanceof StationTagEvent) {
            describeTag(game, ((StationTagEvent) event).uid(), event.source());
        }
    }

    // Looks the card up and prints its name. Useful to find the ID of a new card.
    private void describeTag(GameController game, String uid, NodeId where) {
        Weapon w = game.weapons().find(uid);
        game.log(w == null
                ? "Unknown tag " + uid + " on " + where + " - add it to weapons.properties"
                : "Tag " + uid + " on " + where + " is the " + w.name());
    }
}
