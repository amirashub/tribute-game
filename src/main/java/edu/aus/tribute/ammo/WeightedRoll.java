package edu.aus.tribute.ammo;

import java.util.Random;

/**
 * Leans toward small reloads: rolls twice and keeps the lower result,
 * so a big reload feels lucky. Swap it in for UniformRoll to make ammo scarcer.
 */
public class WeightedRoll implements AmmoRoll {

    private final UniformRoll base;

    public WeightedRoll(int min, int max) {
        this.base = new UniformRoll(min, max);
    }

    @Override
    public int roll(Random random) {
        return Math.min(base.roll(random), base.roll(random));
    }
}
