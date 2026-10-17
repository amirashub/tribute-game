package edu.aus.tribute;

import edu.aus.tribute.ammo.AmmoRoll;
import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.comm.NodeLink;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.hazards.RandomHazards;
import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.output.NodeCommander;
import edu.aus.tribute.services.Scheduler;
import edu.aus.tribute.state.GameController;
import edu.aus.tribute.util.TimeSource;
import edu.aus.tribute.weapons.WeaponRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Fakes that let tests drive the game without hardware, threads or waiting. */
public final class TestSupport {

    private TestSupport() {
    }

    /** A clock the test moves by hand. */
    public static final class FakeTime implements TimeSource {
        private long now = 1_000_000;

        @Override
        public long now() {
            return now;
        }

        public void advanceMs(long ms) {
            now += ms;
        }

        public void advanceSeconds(long s) {
            now += s * 1000;
        }
    }

    /** Records every command the game sends. */
    public static final class RecordingLink implements NodeLink {
        public final List<String> sent = new ArrayList<>();

        @Override public void setReceiver(LineReceiver receiver) { }
        @Override public void start() { }
        @Override public void stop() { }

        @Override
        public void send(NodeId target, String line) {
            sent.add(target + ":" + line);
        }

        /** True if {@code target} was sent {@code line} at some point. */
        public boolean wasSent(NodeId target, String line) {
            return sent.contains(target + ":" + line);
        }

        /** The most recent line sent to {@code target} starting with {@code prefix}. */
        public String last(NodeId target, String prefix) {
            for (int i = sent.size() - 1; i >= 0; i--) {
                String s = sent.get(i);
                if (s.startsWith(target + ":" + prefix)) {
                    return s.substring(target.name().length() + 1);
                }
            }
            return null;
        }

        public void clear() {
            sent.clear();
        }
    }

    /** Records scheduled events instead of running timers. */
    public static final class RecordingScheduler implements Scheduler {
        public boolean timersStarted;
        public final List<GameEvent> scheduled = new ArrayList<>();

        @Override public void startMatchTimers(MatchConfig config) { timersStarted = true; }
        @Override public void after(long delayMs, GameEvent event) { scheduled.add(event); }
        @Override public void cancelAll() { scheduled.clear(); }

        public <T extends GameEvent> T lastOf(Class<T> type) {
            for (int i = scheduled.size() - 1; i >= 0; i--) {
                if (type.isInstance(scheduled.get(i))) {
                    return type.cast(scheduled.get(i));
                }
            }
            return null;
        }
    }

    /** Everything a test needs, wired together. */
    public static final class Harness {
        public final MatchConfig config = MatchConfig.defaults();
        public final FakeTime time = new FakeTime();
        public final RecordingLink link = new RecordingLink();
        public final RecordingScheduler scheduler = new RecordingScheduler();
        public final WeaponRegistry weapons = new WeaponRegistry(config);
        public final GameController game;

        public Harness() {
            this(r -> 4);
        }

        public Harness(AmmoRoll roll) {
            weapons.add("GUN01", "gun");
            weapons.add("BOW01", "bow");
            weapons.add("KNIFE01", "knife");
            weapons.add("AXE01", "axe");
            weapons.add("KNIFE02", "knife");
            game = new GameController(config, weapons, new NodeCommander(link), scheduler, time,
                    new Random(42), new RandomHazards(), roll);
        }

        public void send(GameEvent event) {
            game.onEvent(event);
        }
    }
}
