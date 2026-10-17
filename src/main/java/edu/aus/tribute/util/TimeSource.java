package edu.aus.tribute.util;

/**
 * Where the game gets "now" from. The real game uses the system clock;
 * tests use a fake clock they can move forward by hand, so time-based rules
 * (cooldowns, immunity, hit windows) can be tested without waiting.
 */
@FunctionalInterface
public interface TimeSource {

    /** Current time in milliseconds. */
    long now();

    /** The real wall clock. */
    TimeSource SYSTEM = System::currentTimeMillis;
}
