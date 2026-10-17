package edu.aus.tribute.ui;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.comm.SimulatedLink;
import edu.aus.tribute.model.Weapon;
import edu.aus.tribute.weapons.WeaponRegistry;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Pretends to be the hardware. Each button sends exactly the message the real
 * node would send, and each panel shows what Java told that node to display,
 * so the whole game can be played and tested without any boards.
 */
@SuppressWarnings("serial")
public class SimulatorWindow extends JFrame {

    private final SimulatedLink link;
    private final Map<NodeId, ArmbandPanel> armbands = new EnumMap<>(NodeId.class);
    private final JLabel needle = new JLabel("Needle: 180");
    private final JLabel sound = new JLabel("Buzzer: -");
    private final JLabel caveFog = new JLabel("Cave: clear");
    private final JLabel riverFog = new JLabel("River: clear");
    private final JTextArea commandLog = new JTextArea(8, 40);

    public SimulatorWindow(SimulatedLink link, WeaponRegistry weapons, Set<NodeId> simulated) {
        super("Tribute - hardware simulator");
        this.link = link;
        setLayout(new BorderLayout(8, 8));

        String[] weaponChoices = weapons.all().stream()
                .map(w -> w.name() + " (" + w.tagUid() + ")")
                .toArray(String[]::new);

        // ---- armbands ----
        JPanel armbandRow = new JPanel(new GridLayout(1, 2, 8, 0));
        for (NodeId pod : new NodeId[]{NodeId.POD1, NodeId.POD2}) {
            if (simulated.contains(pod)) {
                ArmbandPanel panel = new ArmbandPanel(pod, weaponChoices);
                armbands.put(pod, panel);
                armbandRow.add(panel);
            } else {
                JLabel real = new JLabel(pod + " is the real board on USB");
                real.setBorder(BorderFactory.createTitledBorder(pod.name()));
                armbandRow.add(real);
            }
        }
        add(armbandRow, BorderLayout.NORTH);

        // ---- stations ----
        JPanel stations = new JPanel(new BorderLayout());
        stations.setBorder(BorderFactory.createTitledBorder("Stations - tap a weapon"));
        JComboBox<String> stationWeapon = new JComboBox<>(weaponChoices);
        JPanel tapRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        tapRow.add(stationWeapon);
        for (NodeId station : new NodeId[]{NodeId.CORNUCOPIA, NodeId.CAVE, NodeId.RIVER}) {
            JButton tap = new JButton("Tap on " + station);
            tap.setEnabled(simulated.contains(station));
            tap.addActionListener(e -> send(station, "T," + uidOf(stationWeapon)));
            tapRow.add(tap);
        }
        JPanel stationStatus = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 0));
        stationStatus.add(needle);
        stationStatus.add(sound);
        stationStatus.add(caveFog);
        stationStatus.add(riverFog);
        stations.add(tapRow, BorderLayout.NORTH);
        stations.add(stationStatus, BorderLayout.SOUTH);
        add(stations, BorderLayout.CENTER);

        // ---- raw messages + command log ----
        JPanel bottom = new JPanel(new BorderLayout());
        JPanel raw = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JComboBox<NodeId> rawNode = new JComboBox<>(NodeId.values());
        JTextField rawLine = new JTextField("R,POD1", 14);
        JButton rawSend = new JButton("Send raw line");
        rawSend.addActionListener(e -> send((NodeId) rawNode.getSelectedItem(), rawLine.getText().trim()));
        raw.add(new JLabel("From"));
        raw.add(rawNode);
        raw.add(rawLine);
        raw.add(rawSend);
        commandLog.setEditable(false);
        JScrollPane scroll = new JScrollPane(commandLog);
        scroll.setBorder(BorderFactory.createTitledBorder("Commands Java sent to the nodes"));
        bottom.add(raw, BorderLayout.NORTH);
        bottom.add(scroll, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        link.addOutgoingListener((node, line) -> SwingUtilities.invokeLater(() -> onCommand(node, line)));

        setSize(760, 500);
        setLocation(860, 40);
    }

    private static String uidOf(JComboBox<String> box) {
        String s = (String) box.getSelectedItem();
        return s == null ? "" : s.substring(s.indexOf('(') + 1, s.indexOf(')'));
    }

    private void send(NodeId from, String line) {
        if (!line.isEmpty()) {
            link.inject(from, line);
        }
    }

    /** Shows what Java told a node to do, like the real hardware would. */
    private void onCommand(NodeId node, String line) {
        commandLog.insert(node + " <- " + line + "\n", 0);
        String value = line.length() > 2 ? line.substring(2) : "";
        ArmbandPanel panel = armbands.get(node);
        if (panel != null) {
            panel.apply(line.charAt(0), value);
        } else if (node == NodeId.CORNUCOPIA && line.startsWith("S,")) {
            needle.setText("Needle: " + value);
        } else if (node == NodeId.CORNUCOPIA && line.startsWith("Z,")) {
            String[] names = {"?", "HAZARD beeps", "CANNON", "refresh trill", "granted", "denied"};
            int code = parse(value);
            sound.setText("Buzzer: " + (code > 0 && code < names.length ? names[code] : value));
        } else if (line.startsWith("G,")) {
            String text = node + ": " + ("1".equals(value) ? "FOGGED" : "clear");
            if (node == NodeId.CAVE) {
                caveFog.setText(text);
            } else if (node == NodeId.RIVER) {
                riverFog.setText(text);
            }
        }
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** One simulated armband: an LED, an ammo counter, a trigger and a reader. */
    @SuppressWarnings("serial")
    private final class ArmbandPanel extends JPanel {
        private final NodeId pod;
        private final JLabel led = new JLabel("    ");
        private final JLabel status = new JLabel();
        private final JLabel lastFeedback = new JLabel("Feedback: -");
        private int ammo;
        private boolean locked = true;

        ArmbandPanel(NodeId pod, String[] weaponChoices) {
            this.pod = pod;
            setLayout(new GridLayout(0, 1, 2, 2));
            setBorder(BorderFactory.createTitledBorder(pod + " armband (simulated)"));

            led.setOpaque(true);
            led.setBackground(Color.DARK_GRAY);
            led.setPreferredSize(new Dimension(30, 16));
            JPanel ledRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
            ledRow.add(new JLabel("HP light"));
            ledRow.add(led);
            ledRow.add(status);
            add(ledRow);
            add(lastFeedback);

            NodeId other = pod == NodeId.POD1 ? NodeId.POD2 : NodeId.POD1;
            JPanel fireRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
            JButton fireHit = new JButton("Fire - hit " + other);
            JButton fireMiss = new JButton("Fire - miss");
            fireHit.addActionListener(e -> fire(other, true));
            fireMiss.addActionListener(e -> fire(other, false));
            fireRow.add(fireHit);
            fireRow.add(fireMiss);
            add(fireRow);

            JComboBox<String> weapon = new JComboBox<>(weaponChoices);
            JButton tap = new JButton("Tap on this armband");
            tap.addActionListener(e -> send(pod, "M," + uidOf(weapon)));
            JPanel tapRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
            tapRow.add(weapon);
            tapRow.add(tap);
            add(tapRow);
            refreshStatus();
        }

        /** Mirrors the real firmware: dry-fire locally if locked or out of ammo. */
        private void fire(NodeId target, boolean hits) {
            if (locked || ammo <= 0) {
                lastFeedback.setText("Feedback: *click* (dry fire)");
                return;
            }
            ammo--;
            refreshStatus();
            send(pod, "F");
            if (hits) {
                send(target, "H," + pod.podNumber());
            }
        }

        void apply(char type, String value) {
            switch (type) {
                case 'A':
                    ammo = parse(value);
                    break;
                case 'L':
                    locked = "1".equals(value);
                    break;
                case 'C':
                    led.setBackground(colourFor(value));
                    break;
                case 'V':
                    String[] names = {"?", "HIT", "hazard", "picked up", "healed", "denied", "immune", "blocked"};
                    int code = parse(value);
                    lastFeedback.setText("Feedback: " + (code > 0 && code < names.length ? names[code] : value));
                    break;
                default:
                    break;
            }
            refreshStatus();
        }

        private void refreshStatus() {
            status.setText("Ammo: " + ammo + (locked ? "   (trigger locked)" : ""));
        }

        private Color colourFor(String code) {
            switch (code) {
                case "g": return new Color(0x2E7D32);
                case "y": return new Color(0xF9A825);
                case "r": return new Color(0xC62828);
                case "b": return new Color(0xFF5252);
                default:  return Color.DARK_GRAY;
            }
        }
    }
}
