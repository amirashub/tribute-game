package edu.aus.tribute.services;

import edu.aus.tribute.events.EventBus;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.model.MatchConfig;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/*
 * The scheduler thread. It never changes game state itself: when a timer
 * fires it just publishes an event, which the game-logic thread then handles
 * in order with everything else.
 */
public class GameClock implements Scheduler {

    // Timers post their events here instead of changing the game themselves.
    private final EventBus bus;
    // A thread that waits and runs tasks at the right time.
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "game-clock");
        t.setDaemon(true);
        return t;
    });
    // Every timer that has not fired yet, so cancelAll() can stop them.
    private final List<ScheduledFuture<?>> pending = new CopyOnWriteArrayList<>();

    public GameClock(EventBus bus) {
        this.bus = bus;
    }

    @Override
    // Called when a match starts. Creates every timer the match needs.
    public void startMatchTimers(MatchConfig config) {
        
    	// Time between clock ticks, and between Cornucopia refreshes (both from the settings).
        int tick = Math.max(1, config.clockTickSeconds());
        int refresh = Math.max(1, config.refreshSeconds());
        
        // Repeating timer: a ClockTick every few seconds.
        pending.add(executor.scheduleAtFixedRate(() -> bus.publish(new TimerEvents.ClockTick()), tick, tick, TimeUnit.SECONDS));
        
        // Repeating timer: a Refresh every 300 seconds.
        pending.add(executor.scheduleAtFixedRate(() -> bus.publish(new TimerEvents.Refresh()), refresh, refresh, TimeUnit.SECONDS));
        
        // One-off timer: the Bloodbath ends after 30 seconds.
        after(config.bloodbathSeconds() * 1000L, new TimerEvents.BloodbathOver());
        
        // One-off timer: time is up after 600 seconds.
        after(config.matchSeconds() * 1000L, new TimerEvents.TimeUp());
    }

    @Override
    // Run one event after a delay. Hazards use this.
    public void after(long delayMs, GameEvent event) {
        pending.add(executor.schedule(() -> bus.publish(event), Math.max(0, delayMs), TimeUnit.MILLISECONDS));
    }

    @Override
    // Cancel every timer that is still waiting (match over or reset).
    public void cancelAll() {
        for (ScheduledFuture<?> f : pending) {
            f.cancel(false);
        }
        pending.clear();
    }

    // Stop the clock thread when the program closes.
    public void shutdown() {
        cancelAll();
        executor.shutdownNow();
    }
}
