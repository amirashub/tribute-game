package edu.aus.tribute.hazards;

import edu.aus.tribute.state.GameController;

// The arena closes in: gaps shrink from the maximum toward the minimum as the match goes on.
public class EscalatingHazards implements HazardStrategy {

    @Override
    // The Strategy used in the real game. 
    // The wait between hazards gets shorter as the match goes on.
    public int secondsUntilNext(GameController game) {
        
    	// The shortest and longest wait, from the settings.
        int min = game.config().hazardMinGapSeconds();
        int max = Math.max(min, game.config().hazardMaxGapSeconds());
        
        // How much of the match is over, from 0.0 (start) to 1.0 (end).
        double elapsed = 1.0 - (double) game.secondsLeft() / Math.max(1, game.config().matchSeconds());
        
        // At the start the wait is the maximum. At the end it is the minimum. In between it slides.
        return (int) Math.round(max - (max - min) * Math.min(1.0, Math.max(0.0, elapsed)));
    }
}
