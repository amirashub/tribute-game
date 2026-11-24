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
import edu.aus.tribute.output.LobbyMusic;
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

/*
 * The centre of the game. It subscribes to the EventBus (Observer), passes
 * every event to the current {@link GameState} (State), and owns the shared
 * match data and services that the states and hazards use.
 *
 * All of its methods run on the single game-logic thread.
 */
public final class GameController implements GameEventListener {

    // How many log lines the dashboard keeps.
    private static final int LOG_SIZE = 60;

    // The settings, the weapons, the command sender, the timers, the clock and the random numbers.
    // The services reach all of them through this class.
    private final MatchConfig config;
    private final WeaponRegistry weapons;
    private final NodeCommander out;
    private final Scheduler scheduler;
    private final TimeSource time;
    private final Random random;

    // The two players, found by their pod.
    private final Map<NodeId, Tribute> tributes = new EnumMap<>(NodeId.class);
    private LobbyMusic lobbyMusic;        // optional background music for the lobby

    // One service for each job in the game. Each keeps a link back to this controller.
    private final ArmoryService armory;
    private final CombatService combat;
    private final CornucopiaService cornucopia;
    private final CaveService cave;
    private final HealingService healing;
    private final HazardDirector hazards;

    // The current phase (State pattern). transitionTo() swaps it.
    private GameState state;
    // When the match began. Used for the clock and the 10 second no-damage period.
    private long matchStartedAt;
    // The station that has poison fog right now, or null.
    private NodeId foggedStation;
    // True while the Cornucopia is locked down (no reloads).
    private boolean lockdown;
    private String hazardStatus = "";
    private String result = "";

    // The newest log lines, newest first. Shown on the dashboard.
    private final Deque<String> recentLog = new ArrayDeque<>();
    // Other places that also get every log line (the logger).
    private final List<Consumer<String>> logSinks = new CopyOnWriteArrayList<>();
    // Windows that get a fresh copy of the game after every event (the dashboard).
    private final List<Consumer<MatchSnapshot>> observers = new CopyOnWriteArrayList<>();

    // Builds the two players and every service, then starts in the Lobby.
    public GameController(MatchConfig config, WeaponRegistry weapons, NodeCommander out, Scheduler scheduler,
                          TimeSource time, Random random, HazardStrategy hazardStrategy, AmmoRoll ammoRoll) {
        this.config = config;
        this.weapons = weapons;
        this.out = out;
        this.scheduler = scheduler;
        this.time = time;
        this.random = random;

        // One player for each pod.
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

        // The game always starts in the lobby.
        state = new LobbyState();
        state.enter(this);
    }

    // ================= event handling =================

    // Every event from the bus lands here, then goes to the current state.
    @Override
    public void onEvent(GameEvent event) {
        // A rename is handled here because it works in any phase. Every other event goes to the current state.
        if (event instanceof edu.aus.tribute.events.TimerEvents.RenamePlayer rename) {
            renamePlayer(rename.armband(), rename.playerName());
        } else {
            state.handle(this, event);
        }
        // After every event, send the dashboard a fresh copy of the game.
        publishSnapshot();
    }

    // Gives one player a new name; ignored once a match is under way.
    public void renamePlayer(NodeId armband, String name) {
        Tribute t = tributes.get(armband);
        if (t == null || name == null || name.isBlank() || isMatchRunning()) {
            return;
        }
        String old = t.name();
        t.setName(name.trim());
        log(old + " is now called " + t.name());
    }

    // ================= lobby music =================

    // Gives the controller a music player; call before the first match.
    public void setLobbyMusic(LobbyMusic music) {
        this.lobbyMusic = music;
    }

    public void playLobbyMusic() {
        if (lobbyMusic != null) {
            lobbyMusic.start();
        }
    }

    public void stopLobbyMusic() {
        if (lobbyMusic != null) {
            lobbyMusic.stop();
        }
    }

    // Change phase: leave the old one, write the new name in the log, then enter the new one.
    public void transitionTo(GameState next) {
        state.exit(this);
        state = next;
        log("--- " + next.name() + " ---");
        next.enter(this);
    }

    // ================= match lifecycle =================

    // Resets everything and starts the Bloodbath.
    public void beginMatch() {
        stopLobbyMusic();
        scheduler.cancelAll();
        // Every weapon goes back to the Cornucopia.
        weapons.resetAll();
        hazards.reset();
        for (Tribute t : tributes.values()) {
            t.reset(config.startHp());
        }
        // Remember when the match started.
        matchStartedAt = time.now();
        foggedStation = null;
        lockdown = false;
        hazardStatus = "";
        result = "";

        out.fog(NodeId.CAVE, false);
        out.fog(NodeId.RIVER, false);
        // Gauge command from the first design. The firmware ignores it now because there is no servo.
        out.needle(180);
        for (Tribute t : tributes.values()) {
            // Unlock the triggers so the players can shoot.
            out.lockTrigger(t.armband(), false);
            refreshArmband(t);
        }
        out.sound(Sound.REFRESH);
        // Start the match timers: clock, Cornucopia refresh, end of Bloodbath and time up.
        scheduler.startMatchTimers(config);
        // The match always begins with the Bloodbath.
        transitionTo(new BloodbathState());
    }

    public boolean isMatchRunning() {
        return state instanceof ActiveMatchState;
    }

    // Seconds left in the match. Full time before it starts, 0 once it is over.
    public int secondsLeft() {
        if (!isMatchRunning()) {
            return state instanceof GameOverState ? 0 : config.matchSeconds();
        }
        long elapsed = (time.now() - matchStartedAt) / 1000;
        return (int) Math.max(0, config.matchSeconds() - elapsed);
    }

    // Needle shows time left in the whole match: 180 at the start, 0 at time-up.
    // Gauge command from the first design. The firmware ignores it now, but the clock logic is still here.
    public void updateNeedle() {
        out.needle((int) Math.round(180.0 * secondsLeft() / Math.max(1, config.matchSeconds())));
    }

    // The timer ran out: highest HP wins, or a draw.
    public void timeUp() {
        List<Tribute> alive = aliveTributes();
        // Highest HP first.
        alive.sort((a, b) -> Integer.compare(b.hp(), a.hp()));
        String text;
        if (alive.isEmpty()) {
            text = "Time up - no survivors";
        // The top two have the same HP, so it is a draw.
        } else if (alive.size() > 1 && alive.get(0).hp() == alive.get(1).hp()) {
            text = "Time up - draw at " + alive.get(0).hp() + " HP";
        } else {
            text = "Time up - " + alive.get(0) + " wins with " + alive.get(0).hp() + " HP";
        }
        transitionTo(new GameOverState(text));
    }

    // ================= combat results =================

    // Applies damage; eliminates the target at 0 HP.
    public void damage(Tribute target, int amount, Tribute attacker, String cause) {
        // Nothing to do if the player is already dead or the damage is zero.
        if (!target.isAlive() || amount <= 0) {
            return;
        }
        // Opening seconds: weapons only, no damage, so nobody is killed at the Cornucopia.
        if (attacker != null && inGracePeriod()) {
            out.feedback(target.armband(), Feedback.BLOCKED);
            log(target + " is safe: no damage in the first " + config.graceSeconds() + " seconds");
            return;
        }
        // Take off the HP, but never go below 0.
        target.setHp(Math.max(0, target.hp() - amount));
        log(target + " took " + amount + " damage" + (attacker != null ? " from " + attacker : "")
                + " (" + cause + ") -> " + target.hp() + " HP");
        // Flash the hit signal on the victim's pod.
        out.feedback(target.armband(), Feedback.HIT);
        out.sound(Sound.HIT);                    // everyone in the room hears that someone was hit
        // At 0 HP the player is eliminated. Otherwise just update their display.
        if (target.hp() == 0) {
            eliminate(target, attacker);
        } else {
            refreshArmband(target);
        }
    }

    private void eliminate(Tribute fallen, Tribute killer) {
        fallen.setAlive(false);
        // Their weapons are now free to loot.
        armory.dropAll(fallen);
        if (killer != null) {
            killer.addKill();
        }
        // The cannon sound tells everyone a player has fallen.
        out.sound(Sound.CANNON);
        // A dead player's trigger is locked.
        out.lockTrigger(fallen.armband(), true);
        refreshArmband(fallen);
        log("CANNON: " + fallen + " has fallen" + (killer != null ? " to " + killer : "") + ". Their weapons can be looted.");

        List<Tribute> alive = aliveTributes();
        // Only one player left: they are the victor and the match ends.
        if (alive.size() == 1) {
            transitionTo(new GameOverState(alive.get(0) + " is the victor!"));
        } else if (alive.isEmpty()) {
            transitionTo(new GameOverState("No victor - everyone has fallen"));
        }
    }

    // ================= armband display =================

    // Sends an armband its current ammo and HP colour.
    public void refreshArmband(Tribute t) {
        out.ammo(t.armband(), t.ammo());
        out.led(t.armband(), ledFor(t));
    }

    // HP colour: green above 60%, yellow above 30%, red above 15%, blinking red below.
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

    // Re-sends everything a node should be showing (after it reboots).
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

    // One log call does three things: print to the console, keep for the dashboard, and give to the logger.
    public void log(String message) {
        System.out.println("[game] " + message);
        recentLog.addFirst(message);
        // Keep only the newest lines.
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

    // Builds the frozen copy of the game that the dashboard shows.
    public MatchSnapshot snapshot() {
        long now = time.now();
        List<MatchSnapshot.TributeView> views = new ArrayList<>();
        for (Tribute t : tributes.values()) {
            Weapon r = t.ranged();
            Weapon m = t.melee();
            // Seconds of Cave shelter left, rounded up.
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
    // True during the opening seconds of a match, when nobody can be damaged.
    public boolean inGracePeriod() {
        return isMatchRunning() && time.now() - matchStartedAt < config.graceSeconds() * 1000L;
    }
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
