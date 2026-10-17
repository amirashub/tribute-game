package edu.aus.tribute.services;

import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.state.GameController;

/** The River: restores some HP, with a cooldown so it can't be spammed. */
public class HealingService {

    private final GameController game;

    public HealingService(GameController game) {
        this.game = game;
    }

    public void onTap(Tribute tribute) {
        long now = game.now();
        long waitMs = game.config().healCooldownSeconds() * 1000L - (now - tribute.lastHealAt());
        if (waitMs > 0) {
            game.out().feedback(tribute.armband(), Feedback.DENIED);
            game.log(tribute + " must wait " + (waitMs + 999) / 1000 + " s to heal again");
            return;
        }
        int before = tribute.hp();
        int after = Math.min(game.config().startHp(), before + game.config().healAmount());
        tribute.setHp(after);
        tribute.setLastHealAt(now);
        game.out().feedback(tribute.armband(), Feedback.HEALED);
        game.refreshArmband(tribute);
        game.log(tribute + " healed at the River: " + before + " -> " + after + " HP");
    }
}
