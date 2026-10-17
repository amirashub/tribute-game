package edu.aus.tribute.events;

import edu.aus.tribute.hazards.Hazard;

/**
 * Events created by the clock or the dashboard rather than by hardware.
 * Treating them as ordinary events means timers and hardware messages go
 * through the same queue and are handled one at a time.
 */
public final class TimerEvents {

    private TimerEvents() {
    }

    /** Dashboard "Start match" button. */
    public static final class StartMatch extends GameEvent {
        public StartMatch() {
            super(null);
        }
    }

    /** Dashboard "Reset" button: back to the lobby. */
    public static final class Reset extends GameEvent {
        public Reset() {
            super(null);
        }
    }

    /** Dashboard asks for a fresh snapshot (once a second, for the countdown). */
    public static final class UiRefresh extends GameEvent {
        public UiRefresh() {
            super(null);
        }
    }

    /** Every few seconds: update the needle and the dashboard. */
    public static final class ClockTick extends GameEvent {
        public ClockTick() {
            super(null);
        }
    }

    /** The opening rush is over; hazards may start. */
    public static final class BloodbathOver extends GameEvent {
        public BloodbathOver() {
            super(null);
        }
    }

    /** The Cornucopia refreshes: everyone may reload once more. */
    public static final class Refresh extends GameEvent {
        public Refresh() {
            super(null);
        }
    }

    /** The match timer ran out. */
    public static final class TimeUp extends GameEvent {
        public TimeUp() {
            super(null);
        }
    }

    /** Base for the three hazard moments. */
    public abstract static class HazardEvent extends GameEvent {
        private final Hazard hazard;

        protected HazardEvent(Hazard hazard) {
            super(null);
            this.hazard = hazard;
        }

        public Hazard hazard() {
            return hazard;
        }

        @Override
        public String toString() {
            return getClass().getSimpleName() + "[" + hazard.name() + "]";
        }
    }

    /** Warning beeps: the hazard hits in a few seconds. */
    public static final class HazardWarning extends HazardEvent {
        public HazardWarning(Hazard hazard) {
            super(hazard);
        }
    }

    /** The hazard takes effect. */
    public static final class HazardStart extends HazardEvent {
        public HazardStart(Hazard hazard) {
            super(hazard);
        }
    }

    /** A timed hazard wears off. */
    public static final class HazardEnd extends HazardEvent {
        public HazardEnd(Hazard hazard) {
            super(hazard);
        }
    }
}
