package edu.aus.tribute.services;

import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;
import edu.aus.tribute.model.WeaponKind;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.state.GameController;

/**
 * Handles a weapon tag read on an armband. Java tells the three cases apart by
 * who owns the weapon:
 *   unowned            -> the wearer picks it up
 *   wearer's own       -> nothing
 *   opponent's melee   -> the wearer was stabbed (handed to CombatService)
 */
public class ArmoryService {

    private final GameController game;

    public ArmoryService(GameController game) {
        this.game = game;
    }

    public void onArmbandTap(Tribute wearer, String uid) {
        Weapon weapon = game.weapons().find(uid);
        if (weapon == null) {
            game.log("Unknown tag " + uid + " on " + wearer.armband() + " - add it to weapons.properties");
            return;
        }
        if (!wearer.isAlive()) {
            return;
        }
        Tribute owner = weapon.owner();
        if (owner == null) {
            pickUp(wearer, weapon);
        } else if (owner == wearer) {
            game.log(wearer + " tapped their own " + weapon.name());
        } else if (weapon.kind() == WeaponKind.MELEE) {
            game.combat().onMelee(owner, weapon, wearer);
        } else {
            game.log(owner + "'s " + weapon.name() + " touched " + wearer + "'s armband (ranged weapons only hit by IR)");
        }
    }

    /** Takes an unowned weapon. Carrying limit: one ranged + one melee; the old one is dropped. */
    public void pickUp(Tribute wearer, Weapon weapon) {
        Weapon previous;
        if (weapon.kind() == WeaponKind.RANGED) {
            previous = wearer.ranged();
            wearer.setRanged(weapon);
        } else {
            previous = wearer.melee();
            wearer.setMelee(weapon);
        }
        if (previous != null) {
            previous.setOwner(null);
            game.log(wearer + " dropped the " + previous.name());
        }
        weapon.setOwner(wearer);
        game.out().feedback(wearer.armband(), Feedback.PICKUP);
        game.refreshArmband(wearer);
        game.log(wearer + " picked up the " + weapon.name()
                + (weapon.kind() == WeaponKind.RANGED ? " (" + weapon.ammo() + " shots)" : ""));
    }

    /** On elimination: every weapon the tribute held becomes free to loot. */
    public void dropAll(Tribute tribute) {
        for (Weapon w : game.weapons().ownedBy(tribute)) {
            w.setOwner(null);
        }
        tribute.setRanged(null);
        tribute.setMelee(null);
    }
}
