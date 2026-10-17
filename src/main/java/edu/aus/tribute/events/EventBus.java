package edu.aus.tribute.events;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The Observer pattern's subject. Listeners subscribe; every published event
 * is delivered to all of them.
 *
 * In the running game, delivery happens on ONE dedicated "game-logic" thread.
 * Events from the serial reader thread, the timer thread and the UI thread all
 * queue up here and are handled one at a time, in order, so game state never
 * needs locks. Tests use the synchronous version, which delivers immediately.
 */
public class EventBus {

    private final List<GameEventListener> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService executor; // null = deliver immediately on the caller's thread

    private EventBus(ExecutorService executor) {
        this.executor = executor;
    }

    /** The normal game bus: one background thread processes events in order. */
    public static EventBus async() {
        return new EventBus(Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "game-logic");
            t.setDaemon(true);
            return t;
        }));
    }

    /** Delivers on the publishing thread. For tests. */
    public static EventBus synchronous() {
        return new EventBus(null);
    }

    public void subscribe(GameEventListener listener) {
        listeners.add(listener);
    }

    /** Queues an event for every listener. Safe to call from any thread. */
    public void publish(GameEvent event) {
        if (executor == null) {
            dispatch(event);
        } else {
            executor.execute(() -> dispatch(event));
        }
    }

    private void dispatch(GameEvent event) {
        for (GameEventListener listener : listeners) {
            try {
                listener.onEvent(event);
            } catch (RuntimeException e) {
                // One faulty listener must not stop the game.
                System.err.println("Listener failed on " + event + ": " + e);
                e.printStackTrace();
            }
        }
    }

    public void shutdown() {
        if (executor != null) {
            executor.shutdown();
            try {
                executor.awaitTermination(1, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
