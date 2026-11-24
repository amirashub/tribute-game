package edu.aus.tribute.events;

import edu.aus.tribute.hazards.Hazard;

/*
 Events created by the clock or the dashboard rather than by hardware.
 Treating them as ordinary events means timers and hardware messages go
 through the same queue and are handled one at a time.
 */
public final class TimerEvents {

    // Private constructor
	// this class is only a container for the event classes below.
    private TimerEvents() {
    }

    // Dashboard "Start match" button.
    // Fired by the dashboard Start button. 
    // super(null) means no node sent it.
    public static final class StartMatch extends GameEvent {
        public StartMatch() {
            super(null);
        }
    }

    // Dashboard "Reset" button -> back to the lobby.
    public static final class Reset extends GameEvent {
        public Reset() {
            super(null);
        }
    }

    // Dashboard renamed a player in the lobby.
    public static final class RenamePlayer extends GameEvent {
        private final edu.aus.tribute.comm.NodeId armband;
        private final String name;

        public RenamePlayer(edu.aus.tribute.comm.NodeId armband, String name) {
            super(null);
            this.armband = armband;
            this.name = name;
        }

        public edu.aus.tribute.comm.NodeId armband() {
            return armband;
        }

        public String playerName() {
            return name;
        }
    }

    // Dashboard asks for a fresh snapshot (once a second, for the countdown).
    public static final class UiRefresh extends GameEvent {
        public UiRefresh() {
            super(null);
        }
    }

    // Every few seconds it update the needle and the dashboard.
    // Fires on a timer and the game uses it to refresh the clock and the dashboard.
    public static final class ClockTick extends GameEvent {
        public ClockTick() {
            super(null);
        }
    }

    //hazards may start after this
    public static final class BloodbathOver extends GameEvent {
        public BloodbathOver() {
            super(null);
        }
    }

    // The Cornucopia refreshes so everyone may reload 
    public static final class Refresh extends GameEvent {
        public Refresh() {
            super(null);
        }
    }

    // The match timer ran out
    public static final class TimeUp extends GameEvent {
        public TimeUp() {
            super(null);
        }
    }

    // Shared base for the three hazard events. 
    // It remembers which hazard it is about.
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

    // Warning beeps - the hazard hits in a few seconds.
    
    // Step 1 of a hazard: the warning beeps.
    public static final class HazardWarning extends HazardEvent {
        public HazardWarning(Hazard hazard) {
            super(hazard);
        }
    }

    // Step 2 of a hazard where it takes effect.
    public static final class HazardStart extends HazardEvent {
        public HazardStart(Hazard hazard) {
            super(hazard);
        }
    }

    // Step 3 of a hazard where it wears off (fog and cave immunity).
    public static final class HazardEnd extends HazardEvent {
        public HazardEnd(Hazard hazard) {
            super(hazard);
        }
    }
}
