package edu.aus.tribute.ui;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.EventBus;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.state.MatchSnapshot;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

/*
 * The Gamemaker's screen on the laptop: phase, time left, each Tribute's HP and
 * gear, the current hazard, and a running log. Buttons start and reset matches.
 *
 * Runs on the Swing UI thread. It never touches game objects: it receives
 * read-only {@link MatchSnapshot}s and sends requests as events on the bus.
 */
@SuppressWarnings("serial")
public class Dashboard extends JFrame {

    private final JLabel phase = new JLabel("Lobby");
    private final JLabel clock = new JLabel("10:00");
    private final JLabel hazard = new JLabel(" ");
    private final JLabel result = new JLabel(" ");
    private final List<TributeCard> cards = new ArrayList<>();
    private final DefaultListModel<String> logModel = new DefaultListModel<>();
    private final JTextField[] nameFields = { new JTextField("Tribute 1", 10), new JTextField("Tribute 2", 10) };
    private static final NodeId[] ARMBANDS = { NodeId.POD1, NodeId.POD2 };

    public Dashboard(EventBus bus) {
        super("Tribute - Gamemaker dashboard");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));

        // ---- top: phase, clock, hazard, buttons ----
        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(10, 12, 0, 12));
        JPanel status = new JPanel();
        status.setLayout(new BoxLayout(status, BoxLayout.Y_AXIS));
        phase.setFont(phase.getFont().deriveFont(Font.BOLD, 22f));
        clock.setFont(clock.getFont().deriveFont(Font.BOLD, 36f));
        hazard.setForeground(new Color(0xB3261E));
        hazard.setFont(hazard.getFont().deriveFont(Font.BOLD, 15f));
        result.setFont(result.getFont().deriveFont(Font.BOLD, 18f));
        result.setForeground(new Color(0x1B5E20));
        status.add(phase);
        status.add(clock);
        status.add(hazard);
        status.add(result);
        top.add(status, BorderLayout.CENTER);

        JPanel buttons = new JPanel();
        JButton start = new JButton("Start match");
        JButton reset = new JButton("Reset");
        start.addActionListener(e -> bus.publish(new TimerEvents.StartMatch()));
        reset.addActionListener(e -> bus.publish(new TimerEvents.Reset()));
        buttons.add(start);
        buttons.add(reset);
        top.add(buttons, BorderLayout.EAST);

        // ---- player names: typed in the lobby, used everywhere after that ----
        JPanel names = new JPanel();
        names.setBorder(BorderFactory.createEmptyBorder(6, 0, 4, 0));
        names.add(new JLabel("Player 1:"));
        names.add(nameFields[0]);
        names.add(Box.createHorizontalStrut(14));
        names.add(new JLabel("Player 2:"));
        names.add(nameFields[1]);
        JButton applyNames = new JButton("Set names");
        applyNames.addActionListener(e -> sendNames(bus));
        names.add(applyNames);
        for (JTextField field : nameFields) {          // Enter works too
            field.addActionListener(e -> sendNames(bus));
        }
        top.add(names, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        // ---- centre: one card per Tribute ----
        JPanel players = new JPanel(new GridLayout(1, 2, 12, 0));
        players.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        for (int i = 0; i < 2; i++) {
            TributeCard card = new TributeCard();
            cards.add(card);
            players.add(card);
        }
        add(players, BorderLayout.CENTER);

        // ---- bottom: event log ----
        JList<String> log = new JList<>(logModel);
        JScrollPane scroll = new JScrollPane(log);
        scroll.setPreferredSize(new Dimension(700, 200));
        scroll.setBorder(BorderFactory.createTitledBorder("What's happening (newest first)"));
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(BorderFactory.createEmptyBorder(0, 12, 12, 12));
        bottom.add(scroll);
        add(bottom, BorderLayout.SOUTH);

        // Ask for a fresh snapshot once a second so the countdown keeps moving.
        new Timer(1000, e -> bus.publish(new TimerEvents.UiRefresh())).start();

        setSize(820, 620);
        setLocationByPlatform(true);
    }

    // Sends whatever is typed in the two name boxes to the game.
    private void sendNames(EventBus bus) {
        for (int i = 0; i < nameFields.length; i++) {
            String typed = nameFields[i].getText().trim();
            if (!typed.isEmpty()) {
                bus.publish(new TimerEvents.RenamePlayer(ARMBANDS[i], typed));
            }
        }
    }

    // Called from the game thread; hops to the UI thread before touching Swing.
    public void show(MatchSnapshot snap) {
        javax.swing.SwingUtilities.invokeLater(() -> render(snap));
    }

    private void render(MatchSnapshot snap) {
        phase.setText(snap.phase());
        int s = snap.secondsLeft();
        clock.setText(String.format("%d:%02d", s / 60, s % 60));
        hazard.setText(snap.hazardStatus().isEmpty() ? " " : snap.hazardStatus());
        result.setText(snap.result().isEmpty() ? " " : snap.result());
        for (int i = 0; i < cards.size() && i < snap.tributes().size(); i++) {
            cards.get(i).render(snap.tributes().get(i));
            // Show the real name, unless the user is typing in that box right now.
            JTextField field = nameFields[i];
            String actual = snap.tributes().get(i).name();
            if (!field.isFocusOwner() && !field.getText().equals(actual)) {
                field.setText(actual);
            }
        }
        logModel.clear();
        for (String line : snap.recentLog()) {
            logModel.addElement(line);
        }
    }

    // One player's panel.
    @SuppressWarnings("serial")
    private static final class TributeCard extends JPanel {
        private final JLabel name = new JLabel();
        private final JProgressBar hp = new JProgressBar();
        private final JLabel ranged = new JLabel();
        private final JLabel melee = new JLabel();
        private final JLabel effects = new JLabel();
        private final JLabel kills = new JLabel();

        TributeCard() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(Color.GRAY),
                    BorderFactory.createEmptyBorder(10, 10, 10, 10)));
            name.setFont(name.getFont().deriveFont(Font.BOLD, 18f));
            hp.setStringPainted(true);
            hp.setAlignmentX(LEFT_ALIGNMENT);
            add(name);
            add(Box.createVerticalStrut(8));
            add(hp);
            add(Box.createVerticalStrut(8));
            add(ranged);
            add(melee);
            add(effects);
            add(kills);
        }

        void render(MatchSnapshot.TributeView t) {
            name.setText(t.name() + "  (" + t.armband() + ")" + (t.alive() ? "" : "  - FALLEN"));
            hp.setMaximum(t.maxHp());
            hp.setValue(t.hp());
            hp.setString(t.hp() + " / " + t.maxHp() + " HP");
            double f = (double) t.hp() / Math.max(1, t.maxHp());
            hp.setForeground(f > 0.6 ? new Color(0x2E7D32) : f > 0.3 ? new Color(0xF9A825) : new Color(0xC62828));
            ranged.setText("Ranged: " + t.ranged() + ("-".equals(t.ranged()) ? "" : "  (" + t.ammo() + " shots)"));
            melee.setText("Melee: " + t.melee());
            String fx = t.immuneSecondsLeft() > 0 ? "In the Cave: " + t.immuneSecondsLeft() + " s" : "";
            if (t.reloadedThisRound()) {
                fx += (fx.isEmpty() ? "" : "   ") + "Reloaded this round";
            }
            effects.setText(fx.isEmpty() ? " " : fx);
            kills.setText("Eliminations: " + t.kills());
        }
    }
}
