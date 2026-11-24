package edu.aus.tribute.model;

import edu.aus.tribute.weapons.WeaponBehavior;

/*
 * One physical weapon prop, identified by the RFID tag inside it.
 * What it does in combat comes from its {@link WeaponBehavior} (Strategy).
 * Ammo belongs to the weapon, so a looted bow keeps its arrows.
 */
public class Weapon {

    // The ID of the RFID card for this weapon.
    private final String tagUid;
    
    // The Strategy object that knows the damage, ammo and cooldown.
    private final WeaponBehavior behavior;

    // Who carries it. Null means it is lying on the Cornucopia.
    private Tribute owner;
    private int ammo;
    
    // Last time a melee hit was made with it (for the cooldown).
    private long lastUsedAt = Long.MIN_VALUE / 2;

    public Weapon(String tagUid, WeaponBehavior behavior) {
        this.tagUid = tagUid;
        this.behavior = behavior;
        resetForNewMatch();
    }

    // Back on the Cornucopia: no owner, full starting ammo.
    // Put the weapon back on the Cornucopia with its starting ammo.
    public final void resetForNewMatch() {
        owner = null;
        ammo = behavior.startingAmmo();
        lastUsedAt = Long.MIN_VALUE / 2;
    }

    public String tagUid()            { return tagUid; }
    public WeaponBehavior behavior()  { return behavior; }
    // Name and kind come from the Strategy object.
    
    public String name()              { return behavior.name(); }
    public WeaponKind kind()          { return behavior.kind(); }
    public Tribute owner()            { return owner; }
    public void setOwner(Tribute t)   { owner = t; }
    public int ammo()                 { return ammo; }
    
    // Ammo can never go below zero.
    public void setAmmo(int ammo)     { this.ammo = Math.max(0, ammo); }
    public long lastUsedAt()          { return lastUsedAt; }
    public void setLastUsedAt(long t) { lastUsedAt = t; }

    @Override
    public String toString() {
        return name() + "(" + tagUid + ")";
    }
}
