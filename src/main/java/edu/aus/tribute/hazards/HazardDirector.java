package edu.aus.tribute.hazards;

import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.output.Sound;
import edu.aus.tribute.state.GameController;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs the hazard cycle: warning beeps -> (a few seconds) -> hazard hits ->
 * (if timed) hazard ends. Each step is a scheduled event, so the cycle runs
 * on the game-logic thread like everything else.
 */
public class HazardDirector {

    private final GameController game;
    private final HazardStrategy strategy;
    private final List<Hazard> hazards = new ArrayList<>();
    private final List<Hazard> active = new ArrayList<>();

    public HazardDirector(GameController game, HazardStrategy strategy) {
        this.game = game;
        this.strategy = strategy;
        hazards.add(new MuttationAttack());
        hazards.add(new PoisonFog());
        hazards.add(new CornucopiaLockdown());
    }

    /** New match: forget anything still active. */
    public void reset() {
        active.clear();
    }

    public void scheduleNext() {
        List<Hazard> available = new ArrayList<>(hazards);
        available.removeAll(active);
        if (available.isEmpty()) {
            return;
        }
        Hazard next = strategy.pick(available, game.random());
        int seconds = strategy.secondsUntilNext(game);
        game.scheduler().after(seconds * 1000L, new TimerEvents.HazardWarning(next));
    }

    public void onWarning(Hazard hazard) {
        int warn = game.config().hazardWarningSeconds();
        game.out().sound(Sound.HAZARD);
        for (Tribute t : game.aliveTributes()) {
            game.out().feedback(t.armband(), Feedback.HAZARD);
        }
        game.setHazardStatus("WARNING: " + hazard.name() + " in " + warn + " s");
        game.log("Gamemakers: " + hazard.name() + " in " + warn + " seconds!");
        game.scheduler().after(warn * 1000L, new TimerEvents.HazardStart(hazard));
    }

    public void onStart(Hazard hazard) {
        int duration = hazard.durationSeconds(game.config());
        if (duration > 0) {
            active.add(hazard);
            game.scheduler().after(duration * 1000L, new TimerEvents.HazardEnd(hazard));
        }
        hazard.onStart(game);
        game.setHazardStatus(duration > 0 ? "ACTIVE: " + hazard.description() : "");
        if (game.isMatchRunning()) {
            scheduleNext();
        }
    }

    public void onEnd(Hazard hazard) {
        active.remove(hazard);
        hazard.onEnd(game);
        game.setHazardStatus(active.isEmpty() ? "" : "ACTIVE: " + active.get(0).description());
    }
}
