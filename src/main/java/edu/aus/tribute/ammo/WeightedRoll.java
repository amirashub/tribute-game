package edu.aus.tribute.ammo;

import java.util.Random;

/*
 * foavours small reloads. it rolls twice and keeps the lower number 
 * so it gives smaller reloads on average, therefore ammo becomes scarcer.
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
