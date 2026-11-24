package edu.aus.tribute.output;

// Armband HP light colours, sent as "C,<code>". 
public enum Led {
	
    // The letter is what the pod receives as C,x. The pod turns it into a colour.
    GREEN('g'), YELLOW('y'), RED('r'), BLINK_RED('b'), OFF('o');

    final char code;

    Led(char code) {
        this.code = code;
    }

    public char code() {
        return code;
    }
}
