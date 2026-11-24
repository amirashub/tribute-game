package edu.aus.tribute.services;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.state.GameController;

/*
 * Ranged and melee combat rules.
 *
 * Ranged: the shooter's armband reports "F" when the trigger fires, and the
 * target's armband reports "H,n" when a beam lands. A hit only counts if
 * shooter n really fired within the hit window, and each shot can hit once.
 * Damage comes from the weapon that fired (its WeaponBehavior).
 */
public class CombatService {

    // The game, so this class can read the settings and change the game state.
    private final GameController game;

    public CombatService(GameController game) {
        this.game = game;
    }

    // Called when a pod says the trigger was pulled (message F).
    public void onShotFired(Tribute shooter) {
        
    	// Dead players cannot shoot.
        if (!shooter.isAlive()) {
            return;
        }
        long now = game.now();
        
        // How long ago this player last fired.
        long sinceLastShot = now - shooter.lastFiredAt();
        if (sinceLastShot < game.config().shotCooldownMs()) {
            
        	// Laser-tag style cooldown: one shot every few seconds, so a player
            // cannot empty a whole gun into someone before they can run.
            game.out().feedback(shooter.armband(), Feedback.DENIED);
            
            // The armband counted this trigger pull down by itself; put its display back to the real count.
            game.out().ammo(shooter.armband(), shooter.ammo());
            game.log(shooter + "'s weapon is still recharging");
            return;
        }
        // The ranged weapon the player is holding.
        Weapon gun = shooter.ranged();
        if (gun == null || gun.ammo() <= 0) {
            
        	// The armband should have dry-fired locally; resync its ammo count.
            game.out().feedback(shooter.armband(), Feedback.DENIED);
            game.refreshArmband(shooter);
            return;
        }
        
        // The shot is valid: use one bullet.
        gun.setAmmo(gun.ammo() - 1);
        
        // Remember when and with what, so a later hit message can be matched to this shot.
        shooter.recordShot(now, gun);
        
        // Update the ammo number on the shooter's pod.
        game.out().ammo(shooter.armband(), gun.ammo());
        game.log(shooter + " fired the " + gun.name() + " (" + gun.ammo() + " left)");
    }

    // Called when a pod says an IR beam hit it (message H,n where n is the shooter).
    public void onHit(Tribute target, int shooterNumber) {
        
    	// Work out who fired from the number in the message.
        Tribute shooter = game.tribute(NodeId.fromPodNumber(shooterNumber));
        
        // Ignore impossible hits: no shooter, shooting yourself, or a dead player.
        if (shooter == null || shooter == target || !shooter.isAlive() || !target.isAlive()) {
            return;
        }
        long now = game.now();
        
        // The hit only counts if the shooter really fired in the last 1.5 seconds.
        if (now - shooter.lastShotAt() > game.config().hitWindowMs()) {
            game.log("Ignored a hit on " + target + ": " + shooter + " hasn't fired recently");
            return;
        }
        
        // Take the damage from the weapon that was fired.
        Weapon weapon = shooter.lastShotWeapon();
        
        // One shot can only hit once.
        shooter.consumeShot();
        
        // A player in the Cave cannot be hit by a ranged weapon.
        if (target.isRangedImmune(now)) {
            game.out().feedback(target.armband(), Feedback.BLOCKED);
            game.log(target + " is in the Cave - shot from " + shooter + " blocked");
            return;
        }
        
        // Deal the damage. The weapon's Strategy supplies the number.
        game.damage(target, weapon.behavior().damage(), shooter, weapon.name());
    }

    // Called when a player taps the enemy's melee weapon on their own pod: a stab.
    public void onMelee(Tribute attacker, Weapon weapon, Tribute target) {
        if (!attacker.isAlive() || !target.isAlive()) {
            return;
        }
        long now = game.now();
        
        // The weapon must rest between hits (knife 1 s, axe 4 s).
        if (now - weapon.lastUsedAt() < weapon.behavior().cooldownMs()) {
            game.out().feedback(attacker.armband(), Feedback.DENIED);
            game.log(attacker + "'s " + weapon.name() + " is still recovering");
            return;
        }
        
        // Start the weapon's cooldown.
        weapon.setLastUsedAt(now);
        
        // Cave immunity only blocks ranged shots, so melee always lands.
        game.damage(target, weapon.behavior().damage(), attacker, weapon.name());
    }
}
