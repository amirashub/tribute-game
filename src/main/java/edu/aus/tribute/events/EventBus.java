package edu.aus.tribute.events;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

//The Observer pattern's subject. 
//the listeners subscribe and every published event is delivered to all of them.
 
/* when the game is running, the delivery happens on ONE dedicated "game-logic" thread.
 * Events from the serial reader thread, the timer thread and the UI thread all
 * queue up here and are handled one at a time, in order, so game state never
 * needs locks. Tests use the synchronous version, which delivers immediately.
 */
public class EventBus {

    // The list of everyone who wants to hear about events (the game, the logger).
    // This list type is safe even if someone subscribes while events are being sent.
    private final List<GameEventListener> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService executor; // null = deliver immediately on the caller's thread

    // Private so nobody can create a bus directly. Use async() or synchronous() below.
    private EventBus(ExecutorService executor) {
        this.executor = executor;
    }

    // The normal game bus 
    // one background thread processes events in order
    public static EventBus async() {
    	
        // One worker thread with a queue
    	// events wait in line and are handled one at a time.
        return new EventBus(Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "game-logic");
            
            // Daemon thread - it does not stop the program from closing.
            t.setDaemon(true);
            return t;
        }));
    }

    // Delivers on the publishing thread (for tests)
    public static EventBus synchronous() {
        return new EventBus(null);
    }

    // Add a listener. 
    // From now on it receives every event.
    public void subscribe(GameEventListener listener) {
        listeners.add(listener);
    }

    // Queues an event for every listener. 
    // makes it safe to call from any thread
    public void publish(GameEvent event) {
        if (executor == null) {
        	
            // Test mode: handle the event right away.
            dispatch(event);
        } else {
        	
            // Game mode: put the event in the queue for the game thread.
            executor.execute(() -> dispatch(event));
        }
    }

    // Gives one event to every listener, one after another.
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

    // Called when the program closes. 
    // Stops taking new events and waits up to 1 second for the queue to empty.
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
