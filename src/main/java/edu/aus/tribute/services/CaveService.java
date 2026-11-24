package edu.aus.tribute.services;

import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.state.GameController;

// The Cave: immunity to ranged shots (and shelter from muttations) for a while.
public class CaveService {

    // The game, so this class can read the settings and change the game state.
    private final GameController game;

    public CaveService(GameController game) {
        this.game = game;
    }

    public void onTap(Tribute tribute) {
        
    	// The current time. Immunity is stored as an end time, so we compare against it.
        long now = game.now();
        
        // One person at a time: while someone else is still sheltered, refuse.
        // Look at every other player in the game.
        for (Tribute other : game.tributes()) {
            
        	// If another living player is still protected, this player is refused.
            if (other != tribute && other.isAlive() && other.isRangedImmune(now)) {
                game.out().feedback(tribute.armband(), Feedback.DENIED);
                game.log(tribute + " cannot enter the Cave: " + other + " is sheltered there ("
                        + (other.rangedImmuneUntil() - now + 999) / 1000 + " s left)");
                return;
            }
        }
        
        // This player is already sheltered, so a second tap does nothing.
        if (tribute.isRangedImmune(now)) {
            game.log(tribute + " is already sheltered in the Cave");
            return;
        }
        
        // The Cave is free: how long the shelter lasts (30 s from the settings).
        int seconds = game.config().caveImmunitySeconds();
        
        // Store the time when the shelter ends.
        tribute.setRangedImmuneUntil(now + seconds * 1000L);
        game.out().feedback(tribute.armband(), Feedback.IMMUNE);
        game.log(tribute + " sheltered in the Cave (" + seconds + " s of ranged immunity)");
    }
}
