package edu.aus.tribute.ammo;

import java.util.Random;

// uniformroll ->  Every amount between min and max is equally likely.
public class UniformRoll implements AmmoRoll {

    private final int min;
    private final int max;

    public UniformRoll(int min, int max) {
        this.min = Math.min(min, max);
        this.max = Math.max(min, max);
    }

    @Override
    public int roll(Random random) {
        return min + random.nextInt(max - min + 1);
    }
}
