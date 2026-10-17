package edu.aus.tribute.weapons;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.WeaponKind;

/** Melee: heavy hits, long wait between them. */
public class AxeBehavior implements WeaponBehavior {

    private final MatchConfig config;

    public AxeBehavior(MatchConfig config) {
        this.config = config;
    }

    @Override public String name()       { return "axe"; }
    @Override public WeaponKind kind()   { return WeaponKind.MELEE; }
    @Override public int damage()        { return config.weaponStat("axe", "damage", 25); }
    @Override public int startingAmmo()  { return 0; }
    @Override public int cooldownMs()    { return config.weaponStat("axe", "cooldown.ms", 4000); }
}
