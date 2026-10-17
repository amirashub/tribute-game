package edu.aus.tribute.app;

import edu.aus.tribute.ammo.UniformRoll;
import edu.aus.tribute.comm.CompositeLink;
import edu.aus.tribute.comm.MessageParser;
import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.comm.SimulatedLink;
import edu.aus.tribute.comm.UsbLink;
import edu.aus.tribute.events.EventBus;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.hazards.EscalatingHazards;
import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.output.MatchLogger;
import edu.aus.tribute.output.NodeCommander;
import edu.aus.tribute.services.GameClock;
import edu.aus.tribute.state.GameController;
import edu.aus.tribute.ui.Dashboard;
import edu.aus.tribute.ui.SimulatorWindow;
import edu.aus.tribute.util.TimeSource;
import edu.aus.tribute.weapons.WeaponRegistry;

import javax.swing.SwingUtilities;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;

/**
 * Starts the game controller.
 *
 * <pre>
 *   (no arguments)                     everything simulated
 *   --list-ports                       print serial ports and exit
 *   --usb &lt;port&gt; &lt;NODE&gt; [--usb ...]     those nodes are real boards on USB,
 *                                      the rest stay simulated
 * </pre>
 * Example: --usb /dev/cu.usbserial-A10K1Q POD1
 * In Eclipse: Run As > Run Configurations > Arguments.
 */
public final class TributeApp {

    private TributeApp() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && "--list-ports".equals(args[0])) {
            UsbLink.listPorts();
            return;
        }

        MatchConfig config = MatchConfig.load();
        WeaponRegistry weapons = WeaponRegistry.load(config);

        // ---- hardware link: simulator by default, real USB boards where requested ----
        SimulatedLink sim = new SimulatedLink();
        CompositeLink link = new CompositeLink(sim);
        Set<NodeId> simulated = EnumSet.allOf(NodeId.class);
        for (int i = 0; i < args.length; i++) {
            if ("--usb".equals(args[i]) && i + 2 < args.length) {
                NodeId node = NodeId.fromName(args[i + 2]);
                if (node == null) {
                    System.err.println("Unknown node " + args[i + 2] + " (use POD1, POD2, CORNUCOPIA, CAVE or RIVER)");
                    return;
                }
                link.route(node, new UsbLink(args[i + 1], node));
                simulated.remove(node);
                i += 2;
            }
        }

        // ---- the event pipeline: link -> parser -> bus -> listeners ----
        EventBus bus = EventBus.async();
        MessageParser parser = new MessageParser();
        MatchLogger logger = new MatchLogger();
        link.setReceiver((node, line) -> {
            GameEvent event = parser.parse(node, line);
            if (event == null) {
                System.out.println("[link] ignored from " + node + ": " + line);
            } else {
                bus.publish(event);
            }
        });

        NodeCommander out = new NodeCommander(link);
        out.addSentListener(logger::commandSent);
        GameClock clock = new GameClock(bus);

        GameController game = new GameController(config, weapons, out, clock, TimeSource.SYSTEM, new Random(),
                new EscalatingHazards(), new UniformRoll(config.reloadMin(), config.reloadMax()));
        game.addLogSink(logger::message);
        bus.subscribe(logger);
        bus.subscribe(game);

        // ---- windows ----
        SwingUtilities.invokeLater(() -> {
            Dashboard dashboard = new Dashboard(bus);
            game.addObserver(dashboard::show);
            dashboard.setVisible(true);
            if (!simulated.isEmpty()) {
                new SimulatorWindow(sim, weapons, simulated).setVisible(true);
            }
            bus.publish(new TimerEvents.UiRefresh());
        });

        link.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            clock.shutdown();
            link.stop();
            bus.shutdown();
        }));
    }
}
