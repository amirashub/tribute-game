package edu.aus.tribute.output;

/**
 * Short private signals to one armband, sent as "V,<code>".
 * For now the armband flashes its LED; when vibration motors are added,
 * the same codes become vibration patterns with no Java changes.
 */
public enum Feedback {
    HIT(1), HAZARD(2), PICKUP(3), HEALED(4), DENIED(5), IMMUNE(6), BLOCKED(7);

    final int code;

    Feedback(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
