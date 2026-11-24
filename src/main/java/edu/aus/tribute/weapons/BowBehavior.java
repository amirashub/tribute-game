package edu.aus.tribute.weapons;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.WeaponKind;

// Ranged: few arrows, high damage.
public class BowBehavior implements WeaponBehavior {

    // The settings file. Damage, ammo and cooldown are read from it, so they can be changed without editing code.
    private final MatchConfig config;

    public BowBehavior(MatchConfig config) {
        this.config = config;
    }

    // These methods are what the combat code asks every weapon. This class answers for the bow.
    @Override public String name()       { return "bow"; }
    @Override public WeaponKind kind()   { return WeaponKind.RANGED; }
    @Override public int damage()        { return config.weaponStat("bow", "damage", 35); }
    @Override public int startingAmmo()  { return config.weaponStat("bow", "ammo", 3); }
    // Ranged weapons have no cooldown here. The shot cooldown is handled in CombatService.
    @Override public int cooldownMs()    { return 0; }
}
