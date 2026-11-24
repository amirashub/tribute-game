package edu.aus.tribute.comm;

/*
 * Every hardware node in the game. The name matches what each board sends
 * in its boot message, e.g. "R,POD1" or "R,CAVE".
 */
public enum NodeId {
    // The number is the player number that goes in the IR beam. Stations have 0.
    POD1(1), POD2(2), CORNUCOPIA(0), CAVE(0), RIVER(0);

    // Player number carried in IR beams (1 or 2); 0 for stations.
    private final int podNumber;

    NodeId(int podNumber) {
        this.podNumber = podNumber;
    }

    public int podNumber() {
        return podNumber;
    }

    // True for the two player armbands.
    public boolean isArmband() {
        return podNumber > 0;
    }

    // True for the Cornucopia, Cave and River.
    public boolean isStation() {
        return podNumber == 0;
    }

    // Looks up an armband by the player number an IR beam carried.
    // Used when a hit arrives: "H,1" means the shot came from POD1.
    public static NodeId fromPodNumber(int number) {
        for (NodeId id : values()) {
            if (id.podNumber == number && id.isArmband()) {
                return id;
            }
        }
        return null;
    }

    // Parses a node name such as "pod1" or "CAVE"; returns null if unknown.
    public static NodeId fromName(String name) {
        if (name == null) {
            return null;
        }
        try {
            return valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
