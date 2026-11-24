package edu.aus.tribute.model;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/*
 * Every tunable number in the game, loaded from match.properties so the
 * team can rebalance after playtesting without recompiling.
 *
 * Looks for match.properties in the folder the program runs from first,
 * then falls back to the copy packaged in src/main/resources.
 */
public class MatchConfig {

    // All the settings, loaded from match.properties.
    private final Properties props = new Properties();

    // Read match.properties. If a setting is missing, the default in the methods below is used.
    public static MatchConfig load() {
        MatchConfig config = new MatchConfig();
        
        // Look for the file next to the program first, then inside the jar.
        Path local = Path.of("match.properties");
        try {
            if (Files.exists(local)) {
                try (InputStream in = Files.newInputStream(local)) {
                    config.props.load(in);
                }
            } else {
                try (InputStream in = MatchConfig.class.getResourceAsStream("/match.properties")) {
                    if (in != null) {
                        config.props.load(in);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Could not read match.properties, using defaults: " + e.getMessage());
        }
        return config;
    }

    // Defaults only; used by tests.
    // A config with only defaults. The tests use this.
    public static MatchConfig defaults() {
        return new MatchConfig();
    }

    // Overrides one value (tests, or a dashboard setting later). 
    // Change one setting in code. The tests use it too.
    public MatchConfig set(String key, Object value) {
        props.setProperty(key, String.valueOf(value));
        return this;
    }

    // Read a number setting. If it is missing or not a number, use the default.
    public int getInt(String key, int defaultValue) {
        String v = props.getProperty(key);
        if (v == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    //named settings, with defaults
    // Same as getInt, but for text.
    public String getString(String key, String defaultValue) {
        String v = props.getProperty(key);
        return v == null || v.isBlank() ? defaultValue : v.trim();
    }

    // One method per setting. The number at the end is the default.
    public int startHp()                { return getInt("player.hp", 100); }
    public int matchSeconds()           { return getInt("match.seconds", 600); }
    public int bloodbathSeconds()       { return getInt("match.bloodbath.seconds", 30); }
    public int clockTickSeconds()       { return getInt("match.tick.seconds", 5); }
    public int refreshSeconds()         { return getInt("cornucopia.refresh.seconds", 300); }
    public int reloadMin()              { return getInt("cornucopia.reload.min", 2); }
    public int reloadMax()              { return getInt("cornucopia.reload.max", 6); }
    public int maxAmmo()                { return getInt("weapon.ammo.max", 12); }
    public int hitWindowMs()            { return getInt("combat.hit.window.ms", 1500); }
    
    // Shortest gap between two shots from the same player, like laser tag.
    public int shotCooldownMs()         { return getInt("combat.shot.cooldown.ms", 2000); }
    
    // Opening seconds of a match when nobody can be damaged: grab weapons first.
    public int graceSeconds()           { return getInt("match.grace.seconds", 10); }
    public int caveImmunitySeconds()    { return getInt("cave.immunity.seconds", 30); }
    
    // The River heals a random amount between these two numbers (inclusive). 
    public int healMin()                { return getInt("river.heal.min", 15); }
    public int healMax()                { return Math.max(healMin(), getInt("river.heal.max", 35)); }
    public int healCooldownSeconds()    { return getInt("river.heal.cooldown.seconds", 30); }
    public int hazardWarningSeconds()   { return getInt("hazard.warning.seconds", 10); }
    public int hazardMinGapSeconds()    { return getInt("hazard.gap.min.seconds", 90); }
    public int hazardMaxGapSeconds()    { return getInt("hazard.gap.max.seconds", 180); }
    public int muttationDamage()        { return getInt("hazard.muttation.damage", 20); }
    public int fogDamage()              { return getInt("hazard.fog.damage", 15); }
    public int fogSeconds()             { return getInt("hazard.fog.seconds", 60); }
    public String pcSoundMode()         { return getString("pc.sound", "room"); }
    public int pcSoundVolume()          { return getInt("pc.sound.volume", 80); }
    public int lockdownSeconds()        { return getInt("hazard.lockdown.seconds", 60); }

    // Per-weapon numbers, e.g. weaponStat("gun", "damage", 15). 
    // A setting for one weapon, for example weapon.gun.damage.
    public int weaponStat(String weapon, String stat, int defaultValue) {
        return getInt("weapon." + weapon + "." + stat, defaultValue);
    }
}
