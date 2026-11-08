package edu.aus.tribute.model;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Every tunable number in the game, loaded from match.properties so the
 * team can rebalance after playtesting without recompiling.
 *
 * Looks for match.properties in the folder the program runs from first,
 * then falls back to the copy packaged in src/main/resources.
 */
public class MatchConfig {

    private final Properties props = new Properties();

    public static MatchConfig load() {
        MatchConfig config = new MatchConfig();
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

    /** Defaults only; used by tests. */
    public static MatchConfig defaults() {
        return new MatchConfig();
    }

    /** Overrides one value (tests, or a dashboard setting later). */
    public MatchConfig set(String key, Object value) {
        props.setProperty(key, String.valueOf(value));
        return this;
    }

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

    // ---- named settings, with defaults ----
    public String getString(String key, String defaultValue) {
        String v = props.getProperty(key);
        return v == null || v.isBlank() ? defaultValue : v.trim();
    }

    public int startHp()                { return getInt("player.hp", 100); }
    public int matchSeconds()           { return getInt("match.seconds", 600); }
    public int bloodbathSeconds()       { return getInt("match.bloodbath.seconds", 30); }
    public int clockTickSeconds()       { return getInt("match.tick.seconds", 5); }
    public int refreshSeconds()         { return getInt("cornucopia.refresh.seconds", 300); }
    public int reloadMin()              { return getInt("cornucopia.reload.min", 2); }
    public int reloadMax()              { return getInt("cornucopia.reload.max", 6); }
    public int maxAmmo()                { return getInt("weapon.ammo.max", 12); }
    public int hitWindowMs()            { return getInt("combat.hit.window.ms", 1500); }
    public int caveImmunitySeconds()    { return getInt("cave.immunity.seconds", 60); }
    public int healAmount()             { return getInt("river.heal.amount", 25); }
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

    /** Per-weapon numbers, e.g. weaponStat("gun", "damage", 15). */
    public int weaponStat(String weapon, String stat, int defaultValue) {
        return getInt("weapon." + weapon + "." + stat, defaultValue);
    }
}
