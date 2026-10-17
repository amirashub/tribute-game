package edu.aus.tribute.services;

import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.state.GameController;

/** The Cave: immunity to ranged shots (and shelter from muttations) for a while. */
public class CaveService {

    private final GameController game;

    public CaveService(GameController game) {
        this.game = game;
    }

    public void onTap(Tribute tribute) {
        int seconds = game.config().caveImmunitySeconds();
        tribute.setRangedImmuneUntil(game.now() + seconds * 1000L);
        game.out().feedback(tribute.armband(), Feedback.IMMUNE);
        game.log(tribute + " sheltered in the Cave (" + seconds + " s of ranged immunity)");
    }
}
