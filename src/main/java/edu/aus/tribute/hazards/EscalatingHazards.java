package edu.aus.tribute.hazards;

import edu.aus.tribute.state.GameController;

/** The arena closes in: gaps shrink from the maximum toward the minimum as the match goes on. */
public class EscalatingHazards implements HazardStrategy {

    @Override
    public int secondsUntilNext(GameController game) {
        int min = game.config().hazardMinGapSeconds();
        int max = Math.max(min, game.config().hazardMaxGapSeconds());
        double elapsed = 1.0 - (double) game.secondsLeft() / Math.max(1, game.config().matchSeconds());
        return (int) Math.round(max - (max - min) * Math.min(1.0, Math.max(0.0, elapsed)));
    }
}
