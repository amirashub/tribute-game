package edu.aus.tribute.hazards;

import edu.aus.tribute.state.GameController;

import java.util.List;
import java.util.Random;

/*
 * Strategy pattern: decides WHICH hazard comes next and WHEN.
 * The hazards themselves decide what they DO. Swapping the strategy changes
 * the pacing of a match without touching any hazard or game code.
 */
public interface HazardStrategy {

    // Seconds from now until the next hazard warning. 
    // Each Strategy answers how many seconds until the next hazard?
    int secondsUntilNext(GameController game);

    // Picks one of the hazards not currently active.
    // The default: choose any hazard that is not already on, at random.
    default Hazard pick(List<Hazard> available, Random random) {
        return available.get(random.nextInt(available.size()));
    }
}
