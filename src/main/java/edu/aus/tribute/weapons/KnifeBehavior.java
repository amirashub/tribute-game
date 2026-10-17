package edu.aus.tribute.weapons;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.WeaponKind;

/** Melee: quick, low damage. */
public class KnifeBehavior implements WeaponBehavior {

    private final MatchConfig config;

    public KnifeBehavior(MatchConfig config) {
        this.config = config;
    }

    @Override public String name()       { return "knife"; }
    @Override public WeaponKind kind()   { return WeaponKind.MELEE; }
    @Override public int damage()        { return config.weaponStat("knife", "damage", 10); }
    @Override public int startingAmmo()  { return 0; }
    @Override public int cooldownMs()    { return config.weaponStat("knife", "cooldown.ms", 1000); }
}
