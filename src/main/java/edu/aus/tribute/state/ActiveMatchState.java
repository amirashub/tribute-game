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

/*
 * Rules shared by every phase where the match is being played
 * (Bloodbath and Survival). Subclasses add what's different.
 */
public abstract class ActiveMatchState implements GameState {

    @Override
    // The rules shared by Bloodbath and Survival. Each kind of event goes to the service that handles it.
    public void handle(GameController game, GameEvent event) {
        if (event instanceof ShotFiredEvent) {
            // A trigger was pulled: CombatService records the shot.
            game.combat().onShotFired(game.tribute(event.source()));

        } else if (event instanceof HitEvent) {
            // An IR beam hit a pod: CombatService decides if it counts.
            game.combat().onHit(game.tribute(event.source()), ((HitEvent) event).shooterNumber());

        } else if (event instanceof ArmbandTagEvent) {
            // A card tapped on a pod: pick up a weapon, or a stab if it is the enemy's melee weapon.
            game.armory().onArmbandTap(game.tribute(event.source()), ((ArmbandTagEvent) event).uid());

        } else if (event instanceof StationTagEvent) {
            // A card tapped on a station: handled by onStationTap below.
            onStationTap(game, event.source(), ((StationTagEvent) event).uid());

        } else if (event instanceof TimerEvents.ClockTick) {
            // Refresh the clock display.
            game.updateNeedle();

        } else if (event instanceof TimerEvents.Refresh) {
            // Every refresh period: everyone may reload again.
            game.cornucopia().refresh();

        } else if (event instanceof TimerEvents.TimeUp) {
            // The match timer ran out: decide the result.
            game.timeUp();

        } else if (event instanceof TimerEvents.Reset) {
            game.transitionTo(new LobbyState());

        } else if (event instanceof NodeReadyEvent) {
            // A node rebooted mid-match (battery bump?): send it the current state again.
            game.log(event.source() + " reconnected");
            game.resync(event.source());

        } else {
            // Anything not listed above is left to the phase (Bloodbath or Survival).
            handleMore(game, event);
        }
    }

    // Events specific to one phase.
    // Empty by default. Bloodbath and Survival override it to add their own events.
    protected void handleMore(GameController game, GameEvent event) {
    }

    // Stations identify the player by the weapon tapped on them.
    // A station finds the player from the weapon card that was tapped.
    private void onStationTap(GameController game, NodeId station, String uid) {
        Weapon weapon = game.weapons().find(uid);
        // Unknown card: tell the user to add it to weapons.properties.
        if (weapon == null) {
            game.log("Unknown tag " + uid + " on " + station + " - add it to weapons.properties");
            return;
        }
        Tribute owner = weapon.owner();
        // A card nobody owns (or a dead player's) cannot use a station.
        if (owner == null || !owner.isAlive()) {
            game.log("The " + weapon.name() + " tapped on " + station + " has no living owner");
            return;
        }
        // If this station has fog, tapping it hurts the player instead.
        if (station == game.foggedStation()) {
            game.damage(owner, game.config().fogDamage(), null, "poison fog at the " + station);
            return;
        }
        // Normal station: each one does its own job.
        switch (station) {
            case CORNUCOPIA: game.cornucopia().onTap(owner, weapon); break;
            case CAVE:       game.cave().onTap(owner); break;
            case RIVER:      game.healing().onTap(owner); break;
            default: break;
        }
    }
}
