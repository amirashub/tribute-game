package edu.aus.tribute.state;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.ArmbandTagEvent;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.HitEvent;
import edu.aus.tribute.events.NodeReadyEvent;
import edu.aus.tribute.events.ShotFiredEvent;
import edu.aus.tribute.events.StationTagEvent;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;

/**
 * Rules shared by every phase where the match is being played
 * (Bloodbath and Survival). Subclasses add what's different.
 */
public abstract class ActiveMatchState implements GameState {

    @Override
    public void handle(GameController game, GameEvent event) {
        if (event instanceof ShotFiredEvent) {
            game.combat().onShotFired(game.tribute(event.source()));

        } else if (event instanceof HitEvent) {
            game.combat().onHit(game.tribute(event.source()), ((HitEvent) event).shooterNumber());

        } else if (event instanceof ArmbandTagEvent) {
            game.armory().onArmbandTap(game.tribute(event.source()), ((ArmbandTagEvent) event).uid());

        } else if (event instanceof StationTagEvent) {
            onStationTap(game, event.source(), ((StationTagEvent) event).uid());

        } else if (event instanceof TimerEvents.ClockTick) {
            game.updateNeedle();

        } else if (event instanceof TimerEvents.Refresh) {
            game.cornucopia().refresh();

        } else if (event instanceof TimerEvents.TimeUp) {
            game.timeUp();

        } else if (event instanceof TimerEvents.Reset) {
            game.transitionTo(new LobbyState());

        } else if (event instanceof NodeReadyEvent) {
            // A node rebooted mid-match (battery bump?): send it the current state again.
            game.log(event.source() + " reconnected");
            game.resync(event.source());

        } else {
            handleMore(game, event);
        }
    }

    /** Events specific to one phase. */
    protected void handleMore(GameController game, GameEvent event) {
    }

    /** Stations identify the player by the weapon tapped on them. */
    private void onStationTap(GameController game, NodeId station, String uid) {
        Weapon weapon = game.weapons().find(uid);
        if (weapon == null) {
            game.log("Unknown tag " + uid + " on " + station + " - add it to weapons.properties");
            return;
        }
        Tribute owner = weapon.owner();
        if (owner == null || !owner.isAlive()) {
            game.log("The " + weapon.name() + " tapped on " + station + " has no living owner");
            return;
        }
        if (station == game.foggedStation()) {
            game.damage(owner, game.config().fogDamage(), null, "poison fog at the " + station);
            return;
        }
        switch (station) {
            case CORNUCOPIA: game.cornucopia().onTap(owner, weapon); break;
            case CAVE:       game.cave().onTap(owner); break;
            case RIVER:      game.healing().onTap(owner); break;
            default: break;
        }
    }
}
