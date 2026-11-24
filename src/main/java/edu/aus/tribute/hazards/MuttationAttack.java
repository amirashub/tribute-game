package edu.aus.tribute.hazards;

import edu.aus.tribute.model.MatchConfig;
import edu.aus.tribute.model.Tribute;
import edu.aus.tribute.state.GameController;

import java.util.ArrayList;

// Every Tribute takes damage, unless they're sheltering in the Cave.
public class MuttationAttack implements Hazard {

    @Override public String name()        { return "Muttation attack"; }
    @Override public String description() { return "Everyone outside the Cave takes damage"; }
    
    // 0 means it happens once and has no end.
    @Override public int durationSeconds(MatchConfig config) { return 0; }

    @Override
    public void onStart(GameController game) {
        // The current time, used to check who is protected in the Cave.
        long now = game.now();
        
        // Copy the list: damage can end the match while we loop.
        for (Tribute t : new ArrayList<>(game.aliveTributes())) {
        	
            // A player who is sheltered in the Cave takes no damage.
            if (t.isRangedImmune(now)) {
                game.log(t + " was safe in the Cave from the muttations");
            } else {
            	
                // null means no attacker, so the opening 10 second protection does not block it.
                game.damage(t, game.config().muttationDamage(), null, "muttation attack");
            }
        }
    }

    @Override
    // Nothing to do.
    public void onEnd(GameController game) {
        // Instant hazard: nothing to undo.
    }
}
