package edu.aus.tribute.state;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.model.Tribute;

/** The match is over: everything locked, the result shown, waiting for a reset. */
public class GameOverState implements GameState {

    private final String result;

    public GameOverState(String result) {
        this.result = result;
    }

    @Override
    public String name() {
        return "Game over";
    }

    @Override
    public void enter(GameController game) {
        game.scheduler().cancelAll();
        game.setResult(result);
        game.setHazardStatus("");
        game.setLockdown(false);
        if (game.foggedStation() != null) {
            game.out().fog(game.foggedStation(), false);
            game.setFoggedStation(null);
        }
        for (Tribute t : game.tributes()) {
            game.out().lockTrigger(t.armband(), true);
        }
        game.out().needle(0);
        game.log(result);
    }

    @Override
    public void handle(GameController game, GameEvent event) {
        if (event instanceof TimerEvents.Reset) {
            game.transitionTo(new LobbyState());
        } else if (event instanceof TimerEvents.StartMatch) {
            game.beginMatch();
        } else if (event.source() == NodeId.CORNUCOPIA) {
            // ignore late taps
        }
    }
}
