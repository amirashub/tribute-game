package edu.aus.tribute.services;

import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;
import edu.aus.tribute.model.WeaponKind;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.state.GameController;

/*
 * Handles a weapon tag read on an armband. Java tells the three cases apart by
 * who owns the weapon:
 *   unowned -> the wearer picks it up
 *   wearer's own -> nothing
 *   opponent's melee -> the wearer was stabbed (handed to CombatService)
 */
public class ArmoryService {

    // The game, so this class can read the settings and change the game state.
    private final GameController game;

    public ArmoryService(GameController game) {
        this.game = game;
    }

    public void onArmbandTap(Tribute wearer, String uid) {
        // Find which weapon this card belongs to.
        Weapon weapon = game.weapons().find(uid);
        if (weapon == null) {
            game.log("Unknown tag " + uid + " on " + wearer.armband() + " - add it to weapons.properties");
            return;
        }
        // A dead player cannot do anything.
        if (!wearer.isAlive()) {
            return;
        }
        // Who owns the weapon decides what the tap means. See the three cases above.
        Tribute owner = weapon.owner();
        if (owner == null) {
            
        	// Nobody owns it: the wearer takes it.
            pickUp(wearer, weapon);
        } else if (owner == wearer) {
            
        	// Their own weapon: nothing happens.
            game.log(wearer + " tapped their own " + weapon.name());
        } else if (weapon.kind() == WeaponKind.MELEE) {
            
        	// Someone else's melee weapon: the owner stabs the wearer.
            game.combat().onMelee(owner, weapon, wearer);
        } else {
            
        	// Someone else's ranged weapon: no effect, ranged weapons only hit with IR.
            game.log(owner + "'s " + weapon.name() + " touched " + wearer + "'s armband (ranged weapons only hit by IR)");
        }
    }

    // Takes an unowned weapon. Carrying limit: one ranged + one melee; the old one is dropped.
    public void pickUp(Tribute wearer, Weapon weapon) {
        
    	// The weapon being replaced, if there is one.
        Weapon previous;
        
        // A player holds one ranged and one melee weapon. Taking a new one of the same kind drops the old one.
        if (weapon.kind() == WeaponKind.RANGED) {
            previous = wearer.ranged();
            wearer.setRanged(weapon);
        } else {
            previous = wearer.melee();
            wearer.setMelee(weapon);
        }
        if (previous != null) {
            
        	// The dropped weapon is free for anyone to take.
            previous.setOwner(null);
            game.log(wearer + " dropped the " + previous.name());
        }
        
        // Mark the new weapon as theirs.
        weapon.setOwner(wearer);
        
        // Blue blink on the pod so the player knows the pickup worked.
        game.out().feedback(wearer.armband(), Feedback.PICKUP);
        
        // Send the new weapon and ammo to the pod.
        game.refreshArmband(wearer);
        game.log(wearer + " picked up the " + weapon.name()
                + (weapon.kind() == WeaponKind.RANGED ? " (" + weapon.ammo() + " shots)" : ""));
    }

    // On elimination: every weapon the tribute held becomes free to loot.
    public void dropAll(Tribute tribute) {
        
    	// Free every weapon the player had, so the other player can loot them.
        for (Weapon w : game.weapons().ownedBy(tribute)) {
            w.setOwner(null);
        }
        tribute.setRanged(null);
        tribute.setMelee(null);
    }
}
