package edu.aus.tribute.weapons;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.WeaponKind;

/** Ranged: more shots, lower damage. */
public class GunBehavior implements WeaponBehavior {

    private final MatchConfig config;

    public GunBehavior(MatchConfig config) {
        this.config = config;
    }

    @Override public String name()       { return "gun"; }
    @Override public WeaponKind kind()   { return WeaponKind.RANGED; }
    @Override public int damage()        { return config.weaponStat("gun", "damage", 15); }
    @Override public int startingAmmo()  { return config.weaponStat("gun", "ammo", 6); }
    @Override public int cooldownMs()    { return 0; }
}
