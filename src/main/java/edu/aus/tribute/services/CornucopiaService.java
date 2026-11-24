package edu.aus.tribute.services;

import edu.aus.tribute.ammo.AmmoRoll;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;
import edu.aus.tribute.model.WeaponKind;
import edu.aus.tribute.output.Sound;
import edu.aus.tribute.state.GameController;

// Reloads ranged weapons with a random number of shots, once per player per refresh. 
public class CornucopiaService {

    // The game, so this class can read the settings and change the game state.
    private final GameController game;
    // The Strategy that decides how many shots a reload gives (UniformRoll or WeightedRoll).
    private final AmmoRoll ammoRoll;

    public CornucopiaService(GameController game, AmmoRoll ammoRoll) {
        this.game = game;
        this.ammoRoll = ammoRoll;
    }

    // Called when a weapon card is tapped on the Cornucopia. It checks the rules in order.
    public void onTap(Tribute owner, Weapon weapon) {
        if (game.isLockdown()) {
            deny(owner + " tried to reload during the lockdown");
        } else if (weapon.kind() != WeaponKind.RANGED) {
            deny(owner + " tapped a " + weapon.name() + " - only ranged weapons reload");
        } else if (owner.reloadedThisRound()) {
            deny(owner + " already reloaded this round");
        } else {
            // All checks passed: roll how many shots to add.
            int amount = ammoRoll.roll(game.random());
            // Add them, but never go above the maximum ammo.
            int newAmmo = Math.min(game.config().maxAmmo(), weapon.ammo() + amount);
            weapon.setAmmo(newAmmo);
            // Block further reloads until the next refresh.
            owner.setReloadedThisRound(true);
            game.out().sound(Sound.GRANTED);
            game.refreshArmband(owner);
            game.log(owner + " reloaded the " + weapon.name() + ": +" + amount + " (now " + newAmmo + ")");
        }
    }

    // Refused reload: play the denied sound and write why in the log.
    private void deny(String reason) {
        game.out().sound(Sound.DENIED);
        game.log(reason);
    }

    // Every refresh period: everyone may reload again. 
    public void refresh() {
        for (Tribute t : game.tributes()) {
            t.setReloadedThisRound(false);
        }
        game.out().sound(Sound.REFRESH);
        game.log("The Cornucopia has been restocked");
    }
}
