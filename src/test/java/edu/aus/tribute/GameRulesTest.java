package edu.aus.tribute;

import edu.aus.tribute.comm.NodeId;
import edu.aus.tribute.events.ArmbandTagEvent;
import edu.aus.tribute.events.HitEvent;
import edu.aus.tribute.events.ShotFiredEvent;
import edu.aus.tribute.events.StationTagEvent;
import edu.aus.tribute.events.TimerEvents;
import edu.aus.tribute.hazards.MuttationAttack;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.model.Weapon;
import edu.aus.tribute.output.Led;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Game rules, tested without hardware: events in, state and commands out.
class GameRulesTest {

    private TestSupport.Harness h;
    private Tribute p1;
    private Tribute p2;

    @BeforeEach
    void startMatch() {
        h = new TestSupport.Harness();
        h.send(new TimerEvents.StartMatch());
        p1 = h.game.tribute(NodeId.POD1);
        p2 = h.game.tribute(NodeId.POD2);
        h.time.advanceSeconds(h.config.graceSeconds() + 1);   // move past the opening no-damage grace period
    }

    @Test
    void noPlayerDamageDuringGracePeriod() {
        TestSupport.Harness g = new TestSupport.Harness();
        g.send(new TimerEvents.StartMatch());
        g.send(new ArmbandTagEvent(NodeId.POD1, "GUN01"));
        g.send(new ShotFiredEvent(NodeId.POD1));
        g.send(new HitEvent(NodeId.POD2, 1));
        assertEquals(100, g.game.tribute(NodeId.POD2).hp());
    }

    // ---- helpers ----
    private void tapArmband(NodeId armband, String uid) {
        h.send(new ArmbandTagEvent(armband, uid));
    }

    private void tapStation(NodeId station, String uid) {
        h.send(new StationTagEvent(station, uid));
    }

    private void shoot(NodeId shooter, NodeId target) {
        h.send(new ShotFiredEvent(shooter));
        h.send(new HitEvent(target, shooter.podNumber()));
    }

    // ---- match start ----
    @Test
    void startMatchBeginsBloodbathAndUnlocksTriggers() {
        assertEquals("Bloodbath", h.game.state().name());
        assertTrue(h.scheduler.timersStarted);
        assertTrue(h.link.wasSent(NodeId.POD1, "L,0"));
        assertTrue(h.link.wasSent(NodeId.CORNUCOPIA, "S,180"));
    }

    @Test
    void lobbyIgnoresCombat() {
        TestSupport.Harness lobby = new TestSupport.Harness();
        lobby.send(new ArmbandTagEvent(NodeId.POD1, "GUN01"));
        assertNull(lobby.game.tribute(NodeId.POD1).ranged());
        assertEquals("Lobby", lobby.game.state().name());
    }

    // ---- weapons ----
    @Test
    void tappingUnownedWeaponPicksItUp() {
        tapArmband(NodeId.POD1, "GUN01");
        Weapon gun = h.weapons.find("GUN01");
        assertSame(gun, p1.ranged());
        assertSame(p1, gun.owner());
        assertEquals("A,6", h.link.last(NodeId.POD1, "A,"));
    }

    @Test
    void pickingUpSecondRangedDropsTheFirst() {
        tapArmband(NodeId.POD1, "GUN01");
        tapArmband(NodeId.POD1, "BOW01");
        assertSame(h.weapons.find("BOW01"), p1.ranged());
        assertNull(h.weapons.find("GUN01").owner());
    }

    @Test
    void unknownTagIsReportedNotCrashing() {
        tapArmband(NodeId.POD1, "DEADBEEF");
        assertTrue(h.game.snapshot().recentLog().get(0).contains("Unknown tag DEADBEEF"));
    }

    // ---- ranged combat ----
    @Test
    void rangedShotHitsForWeaponDamage() {
        tapArmband(NodeId.POD1, "GUN01");
        shoot(NodeId.POD1, NodeId.POD2);
        assertEquals(85, p2.hp());
        assertEquals(5, p1.ammo());
        assertTrue(h.link.wasSent(NodeId.POD2, "V,1"));
    }

    @Test
    void hitWithoutRecentShotIsIgnored() {
        tapArmband(NodeId.POD1, "GUN01");
        h.send(new HitEvent(NodeId.POD2, 1));
        assertEquals(100, p2.hp());

        h.send(new ShotFiredEvent(NodeId.POD1));
        h.time.advanceMs(2000); // beyond the 1.5 s window
        h.send(new HitEvent(NodeId.POD2, 1));
        assertEquals(100, p2.hp());
    }

    @Test
    void oneShotCanOnlyHitOnce() {
        tapArmband(NodeId.POD1, "BOW01");
        h.send(new ShotFiredEvent(NodeId.POD1));
        h.send(new HitEvent(NodeId.POD2, 1));
        h.send(new HitEvent(NodeId.POD2, 1));
        assertEquals(65, p2.hp());
    }

    @Test
    void cannotShootWithoutAmmo() {
        tapArmband(NodeId.POD1, "BOW01");
        for (int i = 0; i < 5; i++) {
            h.send(new ShotFiredEvent(NodeId.POD1));
            h.time.advanceMs(h.config.shotCooldownMs() + 100);   // wait out the shot cooldown
        }
        assertEquals(0, p1.ammo());
    }

    // ---- melee ----
    @Test
    void meleeTapDamagesAndRespectsCooldown() {
        tapArmband(NodeId.POD1, "AXE01");
        tapArmband(NodeId.POD2, "AXE01");      // stab
        assertEquals(75, p2.hp());
        tapArmband(NodeId.POD2, "AXE01");      // too soon
        assertEquals(75, p2.hp());
        h.time.advanceMs(4000);
        tapArmband(NodeId.POD2, "AXE01");
        assertEquals(50, p2.hp());
    }

    // ---- stations ----
    @Test
    void caveBlocksRangedButNotMelee() {
        tapArmband(NodeId.POD1, "GUN01");
        tapArmband(NodeId.POD1, "AXE01");
        tapArmband(NodeId.POD2, "KNIFE01");    // stations identify POD2 by its knife
        assertSame(p2, h.weapons.find("KNIFE01").owner());

        tapStation(NodeId.CAVE, "KNIFE01");
        assertTrue(p2.isRangedImmune(h.time.now()));

        shoot(NodeId.POD1, NodeId.POD2);
        assertEquals(100, p2.hp());            // blocked

        tapArmband(NodeId.POD2, "AXE01");      // melee still lands
        assertEquals(75, p2.hp());

        h.time.advanceSeconds(31);             // immunity wears off (30 s)
        shoot(NodeId.POD1, NodeId.POD2);
        assertEquals(60, p2.hp());
    }

    @Test
    void caveHoldsOnePersonAtATime() {
        tapArmband(NodeId.POD1, "AXE01");
        tapArmband(NodeId.POD2, "KNIFE01");
        tapStation(NodeId.CAVE, "AXE01");
        assertTrue(p1.isRangedImmune(h.time.now()));

        tapStation(NodeId.CAVE, "KNIFE01");    // second player is refused
        assertFalse(p2.isRangedImmune(h.time.now()));

        h.time.advanceSeconds(31);             // first player's shelter ends
        tapStation(NodeId.CAVE, "KNIFE01");
        assertTrue(p2.isRangedImmune(h.time.now()));
    }

    @Test
    void riverHealIsRandomWithinTheRange() {
        h.config.set("river.heal.min", 15).set("river.heal.max", 35);
        tapArmband(NodeId.POD1, "AXE01");
        tapArmband(NodeId.POD2, "KNIFE01");
        for (int i = 0; i < 20; i++) {
            p2.setHp(10);
            p2.setLastHealAt(Long.MIN_VALUE / 2);
            tapStation(NodeId.RIVER, "KNIFE01");
            int healed = p2.hp() - 10;
            assertTrue(healed >= 15 && healed <= 35, "healed " + healed);
        }
    }

    @Test
    void cornucopiaReloadsOncePerRefresh() {
        tapArmband(NodeId.POD1, "GUN01");      // 6 shots
        tapStation(NodeId.CORNUCOPIA, "GUN01");
        assertEquals(10, p1.ammo());           // +4 (fixed roll in tests)
        assertTrue(h.link.wasSent(NodeId.CORNUCOPIA, "Z,4"));

        h.link.clear();
        tapStation(NodeId.CORNUCOPIA, "GUN01");
        assertEquals(10, p1.ammo());
        assertTrue(h.link.wasSent(NodeId.CORNUCOPIA, "Z,5"));

        h.send(new TimerEvents.Refresh());
        tapStation(NodeId.CORNUCOPIA, "GUN01");
        assertEquals(12, p1.ammo());           // capped at weapon.ammo.max
    }

    @Test
    void meleeWeaponsAndLockdownCannotReload() {
        tapArmband(NodeId.POD1, "KNIFE01");
        tapStation(NodeId.CORNUCOPIA, "KNIFE01");
        assertTrue(h.link.wasSent(NodeId.CORNUCOPIA, "Z,5"));

        tapArmband(NodeId.POD1, "GUN01");
        h.game.setLockdown(true);
        tapStation(NodeId.CORNUCOPIA, "GUN01");
        assertEquals(6, p1.ammo());
    }

    @Test
    void riverHealsWithCooldownAndCap() {
        h.config.set("river.heal.min", 25).set("river.heal.max", 25);   // fixed amount for a predictable test
        tapArmband(NodeId.POD1, "AXE01");
        tapArmband(NodeId.POD2, "KNIFE01");
        tapArmband(NodeId.POD2, "AXE01");      // 75
        tapStation(NodeId.RIVER, "KNIFE01");
        assertEquals(100, p2.hp());            // 75 + 25

        h.time.advanceMs(4000);
        tapArmband(NodeId.POD2, "AXE01");      // 75
        tapStation(NodeId.RIVER, "KNIFE01");   // cooldown: 30 s not over
        assertEquals(75, p2.hp());

        h.time.advanceSeconds(30);
        tapStation(NodeId.RIVER, "KNIFE01");
        assertEquals(100, p2.hp());
    }

    @Test
    void fogTurnsAStationHarmful() {
        tapArmband(NodeId.POD2, "KNIFE01");
        h.game.setFoggedStation(NodeId.CAVE);
        tapStation(NodeId.CAVE, "KNIFE01");
        assertEquals(85, p2.hp());
        assertFalse(p2.isRangedImmune(h.time.now()));
    }

    // ---- elimination and winning ----
    @Test
    void eliminationEndsTheMatchAndFreesWeapons() {
        tapArmband(NodeId.POD1, "AXE01");
        tapArmband(NodeId.POD2, "BOW01");
        for (int i = 0; i < 4; i++) {
            tapArmband(NodeId.POD2, "AXE01");
            h.time.advanceMs(4000);
        }
        assertEquals(0, p2.hp());
        assertFalse(p2.isAlive());
        assertNull(h.weapons.find("BOW01").owner());
        assertTrue(h.link.wasSent(NodeId.CORNUCOPIA, "Z,2"));
        assertEquals("Game over", h.game.state().name());
        assertTrue(h.game.snapshot().result().contains("Tribute 1 is the victor"));
        assertEquals(1, p1.kills());
    }

    @Test
    void timeUpHighestHpWinsOrDraw() {
        tapArmband(NodeId.POD1, "AXE01");
        tapArmband(NodeId.POD2, "AXE01");
        h.send(new TimerEvents.TimeUp());
        assertTrue(h.game.snapshot().result().contains("Tribute 1 wins"));

        h.send(new TimerEvents.StartMatch());
        h.send(new TimerEvents.TimeUp());
        assertTrue(h.game.snapshot().result().contains("draw"));
    }

    @Test
    void newMatchResetsEverything() {
        tapArmband(NodeId.POD1, "AXE01");
        tapArmband(NodeId.POD2, "AXE01");
        h.send(new TimerEvents.TimeUp());
        h.send(new TimerEvents.StartMatch());
        assertEquals(100, p2.hp());
        assertNull(h.weapons.find("AXE01").owner());
        assertEquals("Bloodbath", h.game.state().name());
    }

    // ---- hazards ----
    @Test
    void muttationAttackSparesTributesInTheCave() {
        tapArmband(NodeId.POD2, "KNIFE01");
        tapStation(NodeId.CAVE, "KNIFE01");
        new MuttationAttack().onStart(h.game);
        assertEquals(80, p1.hp());
        assertEquals(100, p2.hp());
    }

    @Test
    void hazardCycleWarnsThenStrikes() {
        h.send(new TimerEvents.BloodbathOver());
        assertEquals("Survival", h.game.state().name());
        TimerEvents.HazardWarning warning = h.scheduler.lastOf(TimerEvents.HazardWarning.class);
        assertNotNull(warning);

        h.send(warning);
        assertTrue(h.link.wasSent(NodeId.CORNUCOPIA, "Z,1"));
        TimerEvents.HazardStart start = h.scheduler.lastOf(TimerEvents.HazardStart.class);
        assertNotNull(start);

        h.send(start);
        assertNotNull(h.scheduler.lastOf(TimerEvents.HazardWarning.class)); // next one queued
    }

    // ---- armband light ----
    @Test
    void ledColourFollowsHp() {
        p1.setHp(100);
        assertEquals(Led.GREEN, h.game.ledFor(p1));
        p1.setHp(50);
        assertEquals(Led.YELLOW, h.game.ledFor(p1));
        p1.setHp(20);
        assertEquals(Led.RED, h.game.ledFor(p1));
        p1.setHp(10);
        assertEquals(Led.BLINK_RED, h.game.ledFor(p1));
    }
}
