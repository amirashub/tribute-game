package edu.aus.tribute.output;

/** Armband HP light colours, sent as "C,<code>". */
public enum Led {
    GREEN('g'), YELLOW('y'), RED('r'), BLINK_RED('b'), OFF('o');

    final char code;

    Led(char code) {
        this.code = code;
    }

    public char code() {
        return code;
    }
}
