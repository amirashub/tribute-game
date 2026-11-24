package edu.aus.tribute.hazards;

import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.output.Sound;
import edu.aus.tribute.state.GameController;

import java.util.ArrayList;
import java.util.List;

/*
 * Runs the hazard cycle: warning beeps -> wait a few seconds -> hazard hits -> (if timed) hazard ends 
 * Each step is a scheduled event, so the cycle runs on the game logic thread
 */
public class HazardDirector {

    // The director uses the game to schedule timers and to send sounds and lights.
    private final GameController game;
    
    // The Strategy that decides how long to wait before the next hazard.
    private final HazardStrategy strategy;
    
    // Every hazard the game can use.
    private final List<Hazard> hazards = new ArrayList<>();
    
    // Hazards that are on right now. The same one cannot start twice at the same time.
    private final List<Hazard> active = new ArrayList<>();

    public HazardDirector(GameController game, HazardStrategy strategy) {
        this.game = game;
        this.strategy = strategy;
        
        // Register the three hazards.
        hazards.add(new MuttationAttack());
        hazards.add(new PoisonFog());
        hazards.add(new CornucopiaLockdown());
    }

    // New match: forget anything still active.
    public void reset() {
        active.clear();
    }

    // Picks the next hazard and sets a timer. When the timer ends it sends a HazardWarning event.
    public void scheduleNext() {
        List<Hazard> available = new ArrayList<>(hazards);
        
        // Skip hazards that are already on.
        available.removeAll(active);
        if (available.isEmpty()) {
            return;
        }
        Hazard next = strategy.pick(available, game.random());
        int seconds = strategy.secondsUntilNext(game);
        game.scheduler().after(seconds * 1000L, new TimerEvents.HazardWarning(next));
    }

    // Step 1: sound the alarm on the PC and flash all pods. 
    // The real hazard starts after the warning time.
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

    // Step 2: the hazard happens. 
    // If it lasts a while, a timer is set for its end.
    public void onStart(Hazard hazard) {
        int duration = hazard.durationSeconds(game.config());
        if (duration > 0) {
            active.add(hazard);
            game.scheduler().after(duration * 1000L, new TimerEvents.HazardEnd(hazard));
        }
        hazard.onStart(game);
        game.setHazardStatus(duration > 0 ? "ACTIVE: " + hazard.description() : "");
        // Plan the next hazard straight away so they keep coming until the match ends.
        if (game.isMatchRunning()) {
            scheduleNext();
        }
    }

    // Step 3: the hazard is over. Turn it off and update the status line.
    public void onEnd(Hazard hazard) {
        active.remove(hazard);
        hazard.onEnd(game);
        game.setHazardStatus(active.isEmpty() ? "" : "ACTIVE: " + active.get(0).description());
    }
}
