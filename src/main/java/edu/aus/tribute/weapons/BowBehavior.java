package edu.aus.tribute.weapons;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.WeaponKind;

/** Ranged: few arrows, high damage. */
public class BowBehavior implements WeaponBehavior {

    private final MatchConfig config;

    public BowBehavior(MatchConfig config) {
        this.config = config;
    }

    @Override public String name()       { return "bow"; }
    @Override public WeaponKind kind()   { return WeaponKind.RANGED; }
    @Override public int damage()        { return config.weaponStat("bow", "damage", 35); }
    @Override public int startingAmmo()  { return config.weaponStat("bow", "ammo", 3); }
    @Override public int cooldownMs()    { return 0; }
}
