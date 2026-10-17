package edu.aus.tribute.services;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.state.GameController;

/**
 * Ranged and melee combat rules.
 *
 * Ranged: the shooter's armband reports "F" when the trigger fires, and the
 * target's armband reports "H,n" when a beam lands. A hit only counts if
 * shooter n really fired within the hit window, and each shot can hit once.
 * Damage comes from the weapon that fired (its WeaponBehavior).
 */
public class CombatService {

    private final GameController game;

    public CombatService(GameController game) {
        this.game = game;
    }

    public void onShotFired(Tribute shooter) {
        if (!shooter.isAlive()) {
            return;
        }
        Weapon gun = shooter.ranged();
        if (gun == null || gun.ammo() <= 0) {
            // The armband should have dry-fired locally; resync its ammo count.
            game.out().feedback(shooter.armband(), Feedback.DENIED);
            game.refreshArmband(shooter);
            return;
        }
        gun.setAmmo(gun.ammo() - 1);
        shooter.recordShot(game.now(), gun);
        game.out().ammo(shooter.armband(), gun.ammo());
        game.log(shooter + " fired the " + gun.name() + " (" + gun.ammo() + " left)");
    }

    public void onHit(Tribute target, int shooterNumber) {
        Tribute shooter = game.tribute(NodeId.fromPodNumber(shooterNumber));
        if (shooter == null || shooter == target || !shooter.isAlive() || !target.isAlive()) {
            return;
        }
        long now = game.now();
        if (now - shooter.lastShotAt() > game.config().hitWindowMs()) {
            game.log("Ignored a hit on " + target + ": " + shooter + " hasn't fired recently");
            return;
        }
        Weapon weapon = shooter.lastShotWeapon();
        shooter.consumeShot();
        if (target.isRangedImmune(now)) {
            game.out().feedback(target.armband(), Feedback.BLOCKED);
            game.log(target + " is in the Cave - shot from " + shooter + " blocked");
            return;
        }
        game.damage(target, weapon.behavior().damage(), shooter, weapon.name());
    }

    public void onMelee(Tribute attacker, Weapon weapon, Tribute target) {
        if (!attacker.isAlive() || !target.isAlive()) {
            return;
        }
        long now = game.now();
        if (now - weapon.lastUsedAt() < weapon.behavior().cooldownMs()) {
            game.out().feedback(attacker.armband(), Feedback.DENIED);
            game.log(attacker + "'s " + weapon.name() + " is still recovering");
            return;
        }
        weapon.setLastUsedAt(now);
        // Cave immunity only blocks ranged shots, so melee always lands.
        game.damage(target, weapon.behavior().damage(), attacker, weapon.name());
    }
}
