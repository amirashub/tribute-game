package edu.aus.tribute.model;

import edu.aus.tribute.comm.NodeId;

// One player: their armband, health, weapons and active effects.
public class Tribute {

    // Which pod this player wears (POD1 or POD2).
    private final NodeId armband;
    private String name;

    private int hp;
    private boolean alive;
    private Weapon ranged;
    private Weapon melee;
    private int kills;

    // The time when the Cave shelter ends.
    private long rangedImmuneUntil;
    
    // When the player last healed at the River (for the cooldown).
    private long lastHealAt;
    
    // True once the player used their reload for this refresh period.
    private boolean reloadedThisRound;

    // The shot this tribute fired most recently (to match against hits).
    private long lastShotAt;
    private long lastFiredAt;// not cleared when a shot lands, so it can time the cooldown
    private Weapon lastShotWeapon;

    public Tribute(NodeId armband, String name) {
        this.armband = armband;
        this.name = name;
    }

    // Fresh state at the start of a match.
    // Called at the start of every match. Puts everything back to the beginning.
    public void reset(int startHp) {
        hp = startHp;
        alive = true;
        ranged = null;
        melee = null;
        kills = 0;
        rangedImmuneUntil = 0;
        
        // A very old time, so the first heal is allowed straight away.
        lastHealAt = Long.MIN_VALUE / 2;
        reloadedThisRound = false;
        lastShotAt = Long.MIN_VALUE / 2;
        lastFiredAt = Long.MIN_VALUE / 2;
        lastShotWeapon = null;
    }

    public NodeId armband()                 { return armband; }
    public String name()                    { return name; }
    
    // Players can be renamed in the lobby, so matches use real names.
    public void setName(String name)        { this.name = name; }
    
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

    // Ammo of the equipped ranged weapon (0 if none).
    public int ammo() {
        return ranged == null ? 0 : ranged.ammo();
    }

    // True while the Cave shelter is still on.
    public boolean isRangedImmune(long now)       { return now < rangedImmuneUntil; }
    public long rangedImmuneUntil()               { return rangedImmuneUntil; }
    public void setRangedImmuneUntil(long t)      { rangedImmuneUntil = t; }
    public long lastHealAt()                      { return lastHealAt; }
    public void setLastHealAt(long t)             { lastHealAt = t; }
    public boolean reloadedThisRound()            { return reloadedThisRound; }
    public void setReloadedThisRound(boolean b)   { reloadedThisRound = b; }
    public long lastShotAt()                      { return lastShotAt; }
    
    // When this player last pulled the trigger on a loaded weapon. 
    public long lastFiredAt()                     { return lastFiredAt; }
    public Weapon lastShotWeapon()                { return lastShotWeapon; }

    // Remember the shot so the hit message that follows can be matched to it.
    public void recordShot(long now, Weapon weapon) {
        lastShotAt = now;
        lastFiredAt = now;
        lastShotWeapon = weapon;
    }

    // One shot can only hit once.
    // Mark the shot as used, so it cannot hit twice.
    public void consumeShot() {
        lastShotAt = Long.MIN_VALUE / 2;
    }

    @Override
    public String toString() {
        return name;
    }
}
