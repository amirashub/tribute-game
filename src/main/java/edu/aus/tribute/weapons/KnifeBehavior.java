package edu.aus.tribute.weapons;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.WeaponKind;

// Melee: quick, low damage.
public class KnifeBehavior implements WeaponBehavior {

    // The settings file. Damage, ammo and cooldown are read from it, so they can be changed without editing code.
    private final MatchConfig config;

    public KnifeBehavior(MatchConfig config) {
        this.config = config;
    }

    // These methods are what the combat code asks every weapon. This class answers for the knife.
    @Override public String name()       { return "knife"; }
    @Override public WeaponKind kind()   { return WeaponKind.MELEE; }
    @Override public int damage()        { return config.weaponStat("knife", "damage", 10); }
    // Melee weapons have no ammo.
    @Override public int startingAmmo()  { return 0; }
    @Override public int cooldownMs()    { return config.weaponStat("knife", "cooldown.ms", 1000); }
}
