package edu.aus.tribute.ammo;

import java.util.Random;

// interface - strategy for how many shots a Cornucopia reload gives.
public interface AmmoRoll {
    int roll(Random random);
}
