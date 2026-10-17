package edu.aus.tribute.state;

import java.util.List;

/**
 * A frozen copy of the game for the dashboard. Built on the game-logic thread
 * and handed to the UI thread, so the UI never reads live game objects.
 */
public record MatchSnapshot(
        String phase,
        int secondsLeft,
        int matchSeconds,
        String hazardStatus,
        String result,
        List<TributeView> tributes,
        List<String> recentLog) {

    /** What the dashboard shows for one player. */
    public record TributeView(
            String name,
            String armband,
            int hp,
            int maxHp,
            boolean alive,
            String ranged,
            int ammo,
            String melee,
            int immuneSecondsLeft,
            boolean reloadedThisRound,
            int kills) {
    }
}
