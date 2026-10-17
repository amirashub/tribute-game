package edu.aus.tribute.ammo;

import java.util.Random;

/** Strategy for how many shots a Cornucopia reload gives. */
public interface AmmoRoll {
    int roll(Random random);
}
