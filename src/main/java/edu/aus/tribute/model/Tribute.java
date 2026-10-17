package edu.aus.tribute.model;

import edu.aus.tribute.comm.NodeId;

/** One player: their armband, health, weapons and active effects. */
public class Tribute {

    private final NodeId armband;
    private final String name;

    private int hp;
    private boolean alive;
    private Weapon ranged;
    private Weapon melee;
    private int kills;

    private long rangedImmuneUntil;
    private long lastHealAt;
    private boolean reloadedThisRound;

    /** The shot this tribute fired most recently (to match against hits). */
    private long lastShotAt;
    private Weapon lastShotWeapon;

    public Tribute(NodeId armband, String name) {
        this.armband = armband;
        this.name = name;
    }

    /** Fresh state at the start of a match. */
    public void reset(int startHp) {
        hp = startHp;
        alive = true;
        ranged = null;
        melee = null;
        kills = 0;
        rangedImmuneUntil = 0;
        lastHealAt = Long.MIN_VALUE / 2;
        reloadedThisRound = false;
        lastShotAt = Long.MIN_VALUE / 2;
        lastShotWeapon = null;
    }

    public NodeId armband()                 { return armband; }
    public String name()                    { return name; }
    public int hp()                         { return hp; }
    public void setHp(int hp)               { this.hp = hp; }
    public boolean isAlive()                { return alive; }
    public void setAlive(boolean alive)     { this.alive = alive; }
    public Weapon ranged()                  { return ranged; }
    public void setRanged(Weapon w)         { ranged = w; }
    public Weapon melee()                   { return melee; }
    public void setMelee(Weapon w)          { melee = w; }
    public int kills()                      { return kills; }
    public void addKill()                   { kills++; }

    /** Ammo of the equipped ranged weapon (0 if none). */
    public int ammo() {
        return ranged == null ? 0 : ranged.ammo();
    }

    public boolean isRangedImmune(long now)       { return now < rangedImmuneUntil; }
    public long rangedImmuneUntil()               { return rangedImmuneUntil; }
    public void setRangedImmuneUntil(long t)      { rangedImmuneUntil = t; }
    public long lastHealAt()                      { return lastHealAt; }
    public void setLastHealAt(long t)             { lastHealAt = t; }
    public boolean reloadedThisRound()            { return reloadedThisRound; }
    public void setReloadedThisRound(boolean b)   { reloadedThisRound = b; }
    public long lastShotAt()                      { return lastShotAt; }
    public Weapon lastShotWeapon()                { return lastShotWeapon; }

    public void recordShot(long now, Weapon weapon) {
        lastShotAt = now;
        lastShotWeapon = weapon;
    }

    /** One shot can only hit once. */
    public void consumeShot() {
        lastShotAt = Long.MIN_VALUE / 2;
    }

    @Override
    public String toString() {
        return name;
    }
}
