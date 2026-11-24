package edu.aus.tribute.app;

import edu.aus.tribute.ammo.UniformRoll;
import edu.aus.tribute.comm.CompositeLink;
import edu.aus.tribute.comm.MessageParser;
import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.comm.SimulatedLink;
import edu.aus.tribute.comm.UsbLink;
import edu.aus.tribute.comm.XBeeLink;
import edu.aus.tribute.events.EventBus;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.hazards.EscalatingHazards;
import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.output.MatchLogger;
import edu.aus.tribute.output.NodeCommander;
import edu.aus.tribute.output.LobbyMusic;
import edu.aus.tribute.output.PcSpeaker;
import edu.aus.tribute.services.GameClock;
import edu.aus.tribute.state.GameController;
import edu.aus.tribute.ui.Dashboard;
import edu.aus.tribute.ui.SimulatorWindow;
import edu.aus.tribute.util.TimeSource;
import edu.aus.tribute.weapons.WeaponRegistry;

import javax.swing.SwingUtilities;
import java.io.File;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

// this starts the game controller.

/*
 * Starts the game controller.
 *
 * <pre>
 *   (no arguments)                     everything simulated
 *   --list-ports                       print serial ports and exit
 *   --sound-test                       play every game sound through the PC speakers and exit
 *   --usb &lt;port&gt; &lt;NODE&gt; [--usb ...]     those nodes are real boards on USB,
 *                                      the rest stay simulated
 *   --xbee &lt;port&gt; &lt;NODE&gt; [--xbee ...]   those nodes talk over ZigBee through the
 *                                      coordinator XBee on that port
 *   --xbee &lt;port&gt; ALL                  every node over ZigBee (the final setup)
 * </pre>
 * Examples: --usb /dev/cu.usbserial-A10K1Q POD1
 *           --xbee /dev/cu.usbserial-D30H1234 CORNUCOPIA --xbee /dev/cu.usbserial-D30H1234 CAVE
 * In Eclipse: Run As > Run Configurations > Arguments.
 */
public final class TributeApp {

    private TributeApp() {
    }

    public static void main(String[] args) throws Exception {
    	
    	//print serial ports and exit
        if (args.length > 0 && "--list-ports".equals(args[0])) {
            UsbLink.listPorts();
            return;
        }

        // read match.properties (match length, cave time, heal range, etc)
        MatchConfig config = MatchConfig.load();
        
        //play every game sound through the PC speakers and exit
        if (args.length > 0 && "--sound-test".equals(args[0])) {
            new PcSpeaker("all", config.pcSoundVolume(), new File("sounds")).playAllAndWait();
            return;
        }
        
        
        // build every weapon from weapons.properties (the Simple Factory)
        WeaponRegistry weapons = WeaponRegistry.load(config);
        

        // hardware link 
        // by defaiult, the simulator screen will show
        // real USB boards will replace certain parts when requested
        SimulatedLink sim = new SimulatedLink();// fake nodes that are used for anything not on real hardware
        CompositeLink link = new CompositeLink(sim);// routes each node to the simulator, a USB board or an XBee
        Set<NodeId> simulated = EnumSet.allOf(NodeId.class);// starts as all five nodes and the real ones are removed below
        Map<String, XBeeLink> radios = new HashMap<>();// one XBeeLink per serial port that is shared by its nodes
        
        // the command line arguments are read in groups of three: flag, port, node
        for (int i = 0; i < args.length; i++) {
        	
            if ("--xbee".equals(args[i]) && i + 2 < args.length) {
            	
                // reuse the radio if this port was already opened by an earlier --xbee
            	
            	
                XBeeLink radio = radios.computeIfAbsent(args[i + 1], XBeeLink::new);
                
                // ALL means every node 
                // otherwise start empty and add the one named
                Set<NodeId> chosen = "ALL".equalsIgnoreCase(args[i + 2])
                        ? EnumSet.allOf(NodeId.class) : EnumSet.noneOf(NodeId.class);
                if (chosen.isEmpty()) {
                    NodeId node = NodeId.fromName(args[i + 2]);
                    if (node == null) {
                        System.err.println("Unknown node " + args[i + 2] + " (use POD1, POD2, CORNUCOPIA, CAVE, RIVER or ALL)");
                        return;
                    }
                    chosen.add(node);
                }
                for (NodeId node : chosen) {
                    radio.addNode(node);// the radio now knows this node's address
                    link.route(node, radio);// game commands for this node go out over XBee
                    simulated.remove(node);// this node is real, so it is no longer simulated
                }
                i += 2;// skip the port and node arguments we just used
                continue;
            }
            
            if ("--usb".equals(args[i]) && i + 2 < args.length) {
                NodeId node = NodeId.fromName(args[i + 2]);
                if (node == null) {
                    System.err.println("Unknown node " + args[i + 2] + " (use POD1, POD2, CORNUCOPIA, CAVE or RIVER)");
                    return;
                }
                link.route(node, new UsbLink(args[i + 1], node));// wired option where the node talks over USB serial
                simulated.remove(node);
                i += 2;
            }
        }

        //the event pipeline: link -> parser -> bus -> listeners
        EventBus bus = EventBus.async();// the Observer subject where events are handled on their own thread
        MessageParser parser = new MessageParser();// turns a text line like "T,1" into an event object
        MatchLogger logger = new MatchLogger();
        
        // every line a node sends back arrives here
        link.setReceiver((node, line) -> {
            GameEvent event = parser.parse(node, line);
            if (event == null) {
            	
                // not part of our protocol (noise, or a debug print), so skip it
                System.out.println("[link] ignored from " + node + ": " + line);
            } else {
                bus.publish(event);// hand it to everything subscribed to the bus
            }
        });

        NodeCommander out = new NodeCommander(link);// the one place that sends commands to nodes
        out.addSentListener(logger::commandSent);// log every command that goes out
        PcSpeaker speaker = new PcSpeaker(config.pcSoundMode(), config.pcSoundVolume(), new File("sounds"));
        out.addSoundListener(speaker);// game sounds also play through the PC speakers
        GameClock clock = new GameClock(bus);// timers (match, hazards, refresh) post events on the bus

        // the game
        GameController game = new GameController(config, weapons, out, clock, TimeSource.SYSTEM, new Random(),
                new EscalatingHazards(), new UniformRoll(config.reloadMin(), config.reloadMax()));
        
        //load the lobby music
        LobbyMusic music = new LobbyMusic(new File("sounds"));
        
        // set the lobby music
        game.setLobbyMusic(music);
        
        if (music.isAvailable()) {
            music.start();// we open in the lobby
        } else {
            System.out.println("No lobby music: put a file called lobby.mp3 (or .wav) in the sounds folder.");
        }
        
        game.addLogSink(logger::message);// game log lines also go to the logger
        bus.subscribe(logger);// the logger listens to every event
        bus.subscribe(game);// the game reacts to every event (taps, shots, hits, timers)

        // WINDOWS
        // Swing windows must be created on the Swing thread
        SwingUtilities.invokeLater(() -> {
            Dashboard dashboard = new Dashboard(bus);
            game.addObserver(dashboard::show);// the dashboard redraws whenever the game state changes
            dashboard.setVisible(true);
            
            if (!simulated.isEmpty()) {
                // only show the simulator if some nodes are not real hardware
                new SimulatorWindow(sim, weapons, simulated).setVisible(true);
            }
            bus.publish(new TimerEvents.UiRefresh());
        });

        link.start();// start listening on the serial ports
        
        // on exit, stop every thread and close the ports cleanly
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            clock.shutdown();
            music.stop();
            speaker.shutdown();
            link.stop();
            bus.shutdown();
        }));
    }
}
