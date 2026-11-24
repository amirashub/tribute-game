package edu.aus.tribute.weapons;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.WeaponKind;

// Ranged: more shots, lower damage.
public class GunBehavior implements WeaponBehavior {

    // The settings file. Damage, ammo and cooldown are read from it, so they can be changed without editing code.
    private final MatchConfig config;

    public GunBehavior(MatchConfig config) {
        this.config = config;
    }

    // These methods are what the combat code asks every weapon. This class answers for the gun.
    @Override public String name()       { return "gun"; }
    @Override public WeaponKind kind()   { return WeaponKind.RANGED; }
    @Override public int damage()        { return config.weaponStat("gun", "damage", 15); }
    @Override public int startingAmmo()  { return config.weaponStat("gun", "ammo", 6); }
    // Ranged weapons have no cooldown here. The shot cooldown is handled in CombatService.
    @Override public int cooldownMs()    { return 0; }
}
