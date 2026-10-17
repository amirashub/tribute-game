package edu.aus.tribute.weapons;

import edu.aus.tribute.model.WeaponKind;

/**
 * Strategy pattern: each weapon type plugs in its own combat rules.
 * Combat code only ever calls these methods, so adding a new weapon
 * (say a spear) is one new class, with no changes to combat code.
 */
public interface WeaponBehavior {

    String name();

    WeaponKind kind();

    /** Damage dealt per hit. */
    int damage();

    /** Shots it starts with (ranged); 0 for melee. */
    int startingAmmo();

    /** Minimum time between two hits (melee); 0 for ranged. */
    int cooldownMs();
}
