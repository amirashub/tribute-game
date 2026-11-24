package edu.aus.tribute.output;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.GameEventListener;
import edu.aus.tribute.events.TimerEvents;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/*
 * Writes everything that happens to logs/match-&lt;date&gt;.log: incoming events,
 * outgoing commands and game messages. 
 * Useful for debugging, the report and the video. 
 * Subscribed to the EventBus like any other listener (Observer).
 */
public class MatchLogger implements GameEventListener {

    // How times are written in the log, for example 14:03:22.517.
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    
    // The log file. It stays null if the file could not be created.
    private PrintWriter file;

    public MatchLogger() {
        try {
            
        	// One new file for every run, in the logs folder, named with the date and time.
            Path dir = Path.of("logs");
            Files.createDirectories(dir);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            file = new PrintWriter(Files.newBufferedWriter(dir.resolve("match-" + stamp + ".log")), true);
        } catch (IOException e) {
            System.err.println("Logging to file disabled: " + e.getMessage());
        }
    }

    @Override
    public void onEvent(GameEvent event) {
        if (event instanceof TimerEvents.UiRefresh) {
            return; // once a second, not worth logging
        }
        // IN = an event that arrived from a node or a timer.
        write("IN   " + event);
    }

    // OUT = a command the game sent to a node.
    public void commandSent(NodeId target, String line) {
        write("OUT  " + target + " <- " + line);
    }

    // GAME = a line from the game log.
    public void message(String text) {
        write("GAME " + text);
    }

    // Every line gets a timestamp. synchronized because several threads write to the log.
    private synchronized void write(String text) {
        if (file != null) {
            file.println(LocalTime.now().format(TIME) + "  " + text);
        }
    }
}
