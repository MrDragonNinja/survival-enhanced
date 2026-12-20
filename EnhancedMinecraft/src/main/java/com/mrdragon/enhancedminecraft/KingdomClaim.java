package com.mrdragon.enhancedminecraft;

public class KingdomClaim {

    private String world;
    private int x;
    private int z;

    public KingdomClaim(String world, int x, int z) {
        this.world = world;
        this.x = x;
        this.z = z;
    }

    public String getWorld() {
        return world;
    }

    public int getX() {
        return x;
    }

    public int getZ() {
        return z;
    }

}