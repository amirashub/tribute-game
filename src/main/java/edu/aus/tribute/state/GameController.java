package edu.aus.tribute.state;

import edu.aus.tribute.ammo.AmmoRoll;
import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.GameEvent;
import edu.aus.tribute.events.GameEventListener;
import edu.aus.tribute.hazards.HazardDirector;
import edu.aus.tribute.hazards.HazardStrategy;
import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;
import edu.aus.tribute.output.Feedback;
import edu.aus.tribute.output.Led;
import edu.aus.tribute.output.NodeCommander;
import edu.aus.tribute.output.Sound;
import edu.aus.tribute.services.ArmoryService;
import edu.aus.tribute.services.CaveService;
import edu.aus.tribute.services.CombatService;
import edu.aus.tribute.services.CornucopiaService;
import edu.aus.tribute.services.HealingService;
import edu.aus.tribute.services.Scheduler;
import edu.aus.tribute.util.TimeSource;
import edu.aus.tribute.weapons.WeaponRegistry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The centre of the game. It subscribes to the EventBus (Observer), passes
 * every event to the current {@link GameState} (State), and owns the shared
 * match data and services that the states and hazards use.
 *
 * All of its methods run on the single game-logic thread.
 */
public final class GameController implements GameEventListener {

    private static final int LOG_SIZE = 60;

    private final MatchConfig config;
    private final WeaponRegistry weapons;
    private final NodeCommander out;
    private final Scheduler scheduler;
    private final TimeSource time;
    private final Random random;

    private final Map<NodeId, Tribute> tributes = new EnumMap<>(NodeId.class);

    private final ArmoryService armory;
    private final CombatService combat;
    private final CornucopiaService cornucopia;
    private final CaveService cave;
    private final HealingService healing;
    private final HazardDirector hazards;

    private GameState state;
    private long matchStartedAt;
    private NodeId foggedStation;
    private boolean lockdown;
    private String hazardStatus = "";
    private String result = "";

    private final Deque<String> recentLog = new ArrayDeque<>();
    private final List<Consumer<String>> logSinks = new CopyOnWriteArrayList<>();
    private final List<Consumer<MatchSnapshot>> observers = new CopyOnWriteArrayList<>();

    public GameController(MatchConfig config, WeaponRegistry weapons, NodeCommander out, Scheduler scheduler,
                          TimeSource time, Random random, HazardStrategy hazardStrategy, AmmoRoll ammoRoll) {
        this.config = config;
        this.weapons = weapons;
        this.out = out;
        this.scheduler = scheduler;
        this.time = time;
        this.random = random;

        tributes.put(NodeId.POD1, new Tribute(NodeId.POD1, "Tribute 1"));
        tributes.put(NodeId.POD2, new Tribute(NodeId.POD2, "Tribute 2"));
        for (Tribute t : tributes.values()) {
            t.reset(config.startHp());
        }

        armory = new ArmoryService(this);
        combat = new CombatService(this);
        cornucopia = new CornucopiaService(this, ammoRoll);
        cave = new CaveService(this);
        healing = new HealingService(this);
        hazards = new HazardDirector(this, hazardStrategy);

        state = new LobbyState();
        state.enter(this);
    }

    // ================= event handling =================

    /** Every event from the bus lands here, then goes to the current state. */
    @Override
    public void onEvent(GameEvent event) {
        state.handle(this, event);
        publishSnapshot();
    }

    public void transitionTo(GameState next) {
        state.exit(this);
        state = next;
        log("--- " + next.name() + " ---");
        next.enter(this);
    }

    // ================= match lifecycle =================

    /** Resets everything and starts the Bloodbath. */
    public void beginMatch() {
        scheduler.cancelAll();
        weapons.resetAll();
        hazards.reset();
        for (Tribute t : tributes.values()) {
            t.reset(config.startHp());
        }
        matchStartedAt = time.now();
        foggedStation = null;
        lockdown = false;
        hazardStatus = "";
        result = "";

        out.fog(NodeId.CAVE, false);
        out.fog(NodeId.RIVER, false);
        out.needle(180);
        for (Tribute t : tributes.values()) {
            out.lockTrigger(t.armband(), false);
            refreshArmband(t);
        }
        out.sound(Sound.REFRESH);
        scheduler.startMatchTimers(config);
        transitionTo(new BloodbathState());
    }

    public boolean isMatchRunning() {
        return state instanceof ActiveMatchState;
    }

    public int secondsLeft() {
        if (!isMatchRunning()) {
            return state instanceof GameOverState ? 0 : config.matchSeconds();
        }
        long elapsed = (time.now() - matchStartedAt) / 1000;
        return (int) Math.max(0, config.matchSeconds() - elapsed);
    }

    /** Needle shows time left in the whole match: 180 at the start, 0 at time-up. */
    public void updateNeedle() {
        out.needle((int) Math.round(180.0 * secondsLeft() / Math.max(1, config.matchSeconds())));
    }

    /** The timer ran out: highest HP wins, or a draw. */
    public void timeUp() {
        List<Tribute> alive = aliveTributes();
        alive.sort((a, b) -> Integer.compare(b.hp(), a.hp()));
        String text;
        if (alive.isEmpty()) {
            text = "Time up - no survivors";
        } else if (alive.size() > 1 && alive.get(0).hp() == alive.get(1).hp()) {
            text = "Time up - draw at " + alive.get(0).hp() + " HP";
        } else {
            text = "Time up - " + alive.get(0) + " wins with " + alive.get(0).hp() + " HP";
        }
        transitionTo(new GameOverState(text));
    }

    // ================= combat results =================

    /** Applies damage; eliminates the target at 0 HP. */
    public void damage(Tribute target, int amount, Tribute attacker, String cause) {
        if (!target.isAlive() || amount <= 0) {
            return;
        }
        target.setHp(Math.max(0, target.hp() - amount));
        log(target + " took " + amount + " damage" + (attacker != null ? " from " + attacker : "")
                + " (" + cause + ") -> " + target.hp() + " HP");
        out.feedback(target.armband(), Feedback.HIT);
        if (target.hp() == 0) {
            eliminate(target, attacker);
        } else {
            refreshArmband(target);
        }
    }

    private void eliminate(Tribute fallen, Tribute killer) {
        fallen.setAlive(false);
        armory.dropAll(fallen);
        if (killer != null) {
            killer.addKill();
        }
        out.sound(Sound.CANNON);
        out.lockTrigger(fallen.armband(), true);
        refreshArmband(fallen);
        log("CANNON: " + fallen + " has fallen" + (killer != null ? " to " + killer : "") + ". Their weapons can be looted.");

        List<Tribute> alive = aliveTributes();
        if (alive.size() == 1) {
            transitionTo(new GameOverState(alive.get(0) + " is the victor!"));
        } else if (alive.isEmpty()) {
            transitionTo(new GameOverState("No victor - everyone has fallen"));
        }
    }

    // ================= armband display =================

    /** Sends an armband its current ammo and HP colour. */
    public void refreshArmband(Tribute t) {
        out.ammo(t.armband(), t.ammo());
        out.led(t.armband(), ledFor(t));
    }

    /** HP colour: green above 60%, yellow above 30%, red above 15%, blinking red below. */
    public Led ledFor(Tribute t) {
        if (!t.isAlive()) {
            return Led.OFF;
        }
        double fraction = (double) t.hp() / Math.max(1, config.startHp());
        if (fraction > 0.6) {
            return Led.GREEN;
        } else if (fraction > 0.3) {
            return Led.YELLOW;
        } else if (fraction > 0.15) {
            return Led.RED;
        }
        return Led.BLINK_RED;
    }

    /** Re-sends everything a node should be showing (after it reboots). */
    public void resync(NodeId node) {
        Tribute t = tributes.get(node);
        if (t != null) {
            out.lockTrigger(node, !t.isAlive() || !isMatchRunning());
            refreshArmband(t);
        } else if (node == NodeId.CORNUCOPIA) {
            updateNeedle();
        } else {
            out.fog(node, node == foggedStation);
        }
    }

    // ================= dashboard support =================

    public void addObserver(Consumer<MatchSnapshot> observer) {
        observers.add(observer);
    }

    public void addLogSink(Consumer<String> sink) {
        logSinks.add(sink);
    }

    public void log(String message) {
        System.out.println("[game] " + message);
        recentLog.addFirst(message);
        while (recentLog.size() > LOG_SIZE) {
            recentLog.removeLast();
        }
        for (Consumer<String> sink : logSinks) {
            sink.accept(message);
        }
    }

    public void publishSnapshot() {
        MatchSnapshot snap = snapshot();
        for (Consumer<MatchSnapshot> o : observers) {
            o.accept(snap);
        }
    }

    public MatchSnapshot snapshot() {
        long now = time.now();
        List<MatchSnapshot.TributeView> views = new ArrayList<>();
        for (Tribute t : tributes.values()) {
            Weapon r = t.ranged();
            Weapon m = t.melee();
            int immune = (int) Math.max(0, (t.rangedImmuneUntil() - now + 999) / 1000);
            views.add(new MatchSnapshot.TributeView(t.name(), t.armband().name(), t.hp(), config.startHp(), t.isAlive(),
                    r == null ? "-" : r.name(), t.ammo(), m == null ? "-" : m.name(), immune,
                    t.reloadedThisRound(), t.kills()));
        }
        return new MatchSnapshot(state.name(), secondsLeft(), config.matchSeconds(), hazardStatus, result,
                views, new ArrayList<>(recentLog));
    }

    // ================= accessors for states, services and hazards =================

    public long now()                          { return time.now(); }
    public MatchConfig config()                { return config; }
    public WeaponRegistry weapons()            { return weapons; }
    public NodeCommander out()                 { return out; }
    public Scheduler scheduler()               { return scheduler; }
    public Random random()                      { return random; }
    public GameState state()                   { return state; }
    public ArmoryService armory()              { return armory; }
    public CombatService combat()              { return combat; }
    public CornucopiaService cornucopia()      { return cornucopia; }
    public CaveService cave()                  { return cave; }
    public HealingService healing()            { return healing; }
    public HazardDirector hazards()            { return hazards; }

    public Tribute tribute(NodeId armband)     { return armband == null ? null : tributes.get(armband); }
    public Collection<Tribute> tributes()      { return tributes.values(); }

    public List<Tribute> aliveTributes() {
        List<Tribute> alive = new ArrayList<>();
        for (Tribute t : tributes.values()) {
            if (t.isAlive()) {
                alive.add(t);
            }
        }
        return alive;
    }

    public NodeId foggedStation()              { return foggedStation; }
    public void setFoggedStation(NodeId s)     { foggedStation = s; }
    public boolean isLockdown()                { return lockdown; }
    public void setLockdown(boolean on)        { lockdown = on; }
    public void setHazardStatus(String text)   { hazardStatus = text; }
    public void setResult(String text)         { result = text; }
}
