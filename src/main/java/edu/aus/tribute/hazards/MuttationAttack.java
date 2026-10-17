package edu.aus.tribute.hazards;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.state.GameController;

import java.util.ArrayList;

/** Every Tribute takes damage, unless they're sheltering in the Cave. */
public class MuttationAttack implements Hazard {

    @Override public String name()        { return "Muttation attack"; }
    @Override public String description() { return "Everyone outside the Cave takes damage"; }
    @Override public int durationSeconds(MatchConfig config) { return 0; }

    @Override
    public void onStart(GameController game) {
        long now = game.now();
        // Copy the list: damage can end the match while we loop.
        for (Tribute t : new ArrayList<>(game.aliveTributes())) {
            if (t.isRangedImmune(now)) {
                game.log(t + " was safe in the Cave from the muttations");
            } else {
                game.damage(t, game.config().muttationDamage(), null, "muttation attack");
            }
        }
    }

    @Override
    public void onEnd(GameController game) {
        // Instant hazard: nothing to undo.
    }
}
