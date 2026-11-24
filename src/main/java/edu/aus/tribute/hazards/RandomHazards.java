package edu.aus.tribute.hazards;

import edu.aus.tribute.state.GameController;

// Steady pacing - a random gap between the configured minimum and maximum. 
public class RandomHazards implements HazardStrategy {

    @Override
    // A second Strategy - any wait between the minimum and maximum, chosen at random. 
    // Used by the tests.
    public int secondsUntilNext(GameController game) {
        int min = game.config().hazardMinGapSeconds();
        int max = Math.max(min, game.config().hazardMaxGapSeconds());
        return min + game.random().nextInt(max - min + 1);
    }
}
