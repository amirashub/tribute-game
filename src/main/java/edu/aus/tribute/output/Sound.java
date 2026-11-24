package edu.aus.tribute.output;

// Cornucopia buzzer patterns, sent as "Z,<code>". Matches the firmware's table.
public enum Sound {
    // The number is the buzzer pattern the Cornucopia plays (Z,n).
    HAZARD(1), CANNON(2), REFRESH(3), GRANTED(4), DENIED(5),
    
    // Plays on the laptop only; the Cornucopia buzzer has no pattern for it. 
    HIT(6);

    final int code;

    Sound(int code) {
        this.code = code;
    }

    // True for sounds that only the PC speakers play. 
    public boolean pcOnly() {
        return this == HIT;
    }

    public int code() {
        return code;
    }
}
