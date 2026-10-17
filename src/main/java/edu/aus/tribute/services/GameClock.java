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

/**
 * The scheduler thread. It never changes game state itself: when a timer
 * fires it just publishes an event, which the game-logic thread then handles
 * in order with everything else.
 */
public class GameClock implements Scheduler {

    private final EventBus bus;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "game-clock");
        t.setDaemon(true);
        return t;
    });
    private final List<ScheduledFuture<?>> pending = new CopyOnWriteArrayList<>();

    public GameClock(EventBus bus) {
        this.bus = bus;
    }

    @Override
    public void startMatchTimers(MatchConfig config) {
        int tick = Math.max(1, config.clockTickSeconds());
        int refresh = Math.max(1, config.refreshSeconds());
        pending.add(executor.scheduleAtFixedRate(() -> bus.publish(new TimerEvents.ClockTick()), tick, tick, TimeUnit.SECONDS));
        pending.add(executor.scheduleAtFixedRate(() -> bus.publish(new TimerEvents.Refresh()), refresh, refresh, TimeUnit.SECONDS));
        after(config.bloodbathSeconds() * 1000L, new TimerEvents.BloodbathOver());
        after(config.matchSeconds() * 1000L, new TimerEvents.TimeUp());
    }

    @Override
    public void after(long delayMs, GameEvent event) {
        pending.add(executor.schedule(() -> bus.publish(event), Math.max(0, delayMs), TimeUnit.MILLISECONDS));
    }

    @Override
    public void cancelAll() {
        for (ScheduledFuture<?> f : pending) {
            f.cancel(false);
        }
        pending.clear();
    }

    public void shutdown() {
        cancelAll();
        executor.shutdownNow();
    }
}
