package edu.aus.tribute.weapons;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Knows every weapon prop in the game, looked up by RFID tag.
 *
 * Factory pattern: {@link #createBehavior} turns a type name from
 * weapons.properties ("gun", "axe", ...) into the right WeaponBehavior,
 * so the rest of the program never uses "new GunBehavior()" directly.
 */
public class WeaponRegistry {

    private final MatchConfig config;
    private final Map<String, Weapon> byUid = new LinkedHashMap<>();

    public WeaponRegistry(MatchConfig config) {
        this.config = config;
    }

    /** Loads weapons.properties (local file first, then the packaged default). */
    public static WeaponRegistry load(MatchConfig config) {
        WeaponRegistry registry = new WeaponRegistry(config);
        Properties props = new Properties();
        Path local = Path.of("weapons.properties");
        try {
            if (Files.exists(local)) {
                try (InputStream in = Files.newInputStream(local)) {
                    props.load(in);
                }
            } else {
                try (InputStream in = WeaponRegistry.class.getResourceAsStream("/weapons.properties")) {
                    if (in != null) {
                        props.load(in);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Could not read weapons.properties: " + e.getMessage());
        }
        for (String uid : props.stringPropertyNames()) {
            registry.add(uid, props.getProperty(uid));
        }
        return registry;
    }

    /** Factory method: type name -> behavior. */
    public WeaponBehavior createBehavior(String type) {
        switch (type.trim().toLowerCase()) {
            case "gun":   return new GunBehavior(config);
            case "bow":   return new BowBehavior(config);
            case "knife": return new KnifeBehavior(config);
            case "axe":   return new AxeBehavior(config);
            default: throw new IllegalArgumentException("Unknown weapon type: " + type);
        }
    }

    /** Registers one prop. */
    public Weapon add(String uid, String type) {
        Weapon weapon = new Weapon(uid.trim().toUpperCase(), createBehavior(type));
        byUid.put(weapon.tagUid(), weapon);
        return weapon;
    }

    /** The weapon with this tag, or null if the tag isn't registered. */
    public Weapon find(String uid) {
        return uid == null ? null : byUid.get(uid.trim().toUpperCase());
    }

    public Collection<Weapon> all() {
        return byUid.values();
    }

    /** Every weapon owned by {@code tribute}. */
    public List<Weapon> ownedBy(Tribute tribute) {
        List<Weapon> result = new ArrayList<>();
        for (Weapon w : byUid.values()) {
            if (w.owner() == tribute) {
                result.add(w);
            }
        }
        return result;
    }

    /** Start of a match: every weapon back on the Cornucopia. */
    public void resetAll() {
        for (Weapon w : byUid.values()) {
            w.resetForNewMatch();
        }
    }
}
