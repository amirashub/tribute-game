package edu.aus.tribute.services;

import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.state.GameController;

import java.util.concurrent.ThreadLocalRandom;

// The River: restores some HP, with a cooldown so it can't be spammed.
public class HealingService {

    // The game, so this class can read the settings and change the game state.
    private final GameController game;

    public HealingService(GameController game) {
        this.game = game;
    }

    public void onTap(Tribute tribute) {
        long now = game.now();
        // How much of the 30 second cooldown is left. Zero or less means the player can heal.
        long waitMs = game.config().healCooldownSeconds() * 1000L - (now - tribute.lastHealAt());
        if (waitMs > 0) {
            game.out().feedback(tribute.armband(), Feedback.DENIED);
            game.log(tribute + " must wait " + (waitMs + 999) / 1000 + " s to heal again");
            return;
        }
        // The River heals a random amount between the minimum and maximum (15 to 35).
        int min = game.config().healMin();
        int amount = ThreadLocalRandom.current().nextInt(min, game.config().healMax() + 1);
        
        // Remember the HP before healing, for the log.
        int before = tribute.hp();
        
        // Add the HP but never go above the starting HP (100).
        int after = Math.min(game.config().startHp(), before + amount);
        tribute.setHp(after);
        
        // Start the 30 second cooldown.
        tribute.setLastHealAt(now);
        game.out().feedback(tribute.armband(), Feedback.HEALED);
        game.refreshArmband(tribute);
        game.log(tribute + " healed at the River: " + before + " -> " + after + " HP");
    }
}
