package edu.aus.tribute.output;

/** Cornucopia buzzer patterns, sent as "Z,<code>". Matches the firmware's table. */
public enum Sound {
    HAZARD(1), CANNON(2), REFRESH(3), GRANTED(4), DENIED(5);

    final int code;

    Sound(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
