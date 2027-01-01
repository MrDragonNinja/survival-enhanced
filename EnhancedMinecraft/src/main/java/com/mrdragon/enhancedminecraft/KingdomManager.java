package com.mrdragon.enhancedminecraft;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class KingdomManager {

    private final Set<Kingdom> kingdoms = new HashSet<>();
    private final java.util.Map<UUID,Long> creationLocks = new java.util.HashMap<>();
    int buffer = 3;
    int claimPrice = 10;
    double debtPerHour = 10;
    int maxPenaltyHours = 48;

    long lockUntil(UUID id) { return creationLocks.getOrDefault(id,0L); }
    void setLock(UUID id,long until) { if(until<=0) creationLocks.remove(id); else creationLocks.put(id,until); }
    java.util.Map<UUID,Long> activeLocks() {
        var result = new java.util.HashMap<UUID,Long>();
        creationLocks.forEach((id,until)->{if(until>System.currentTimeMillis()) result.put(id,until);});
        return result;
    }
    int penalty(Kingdom k) {
        if(!k.treasury.unpaid()) return 0;
        double value=k.treasury.debt[0]+2*k.treasury.debt[1]+10*k.treasury.debt[2];
        double hours = value / debtPerHour;
        double nearest = Math.rint(hours);
        if (nearest >= 1 && Math.abs(hours - nearest) <= 1e-9) hours = nearest;
        return (int)Math.min(maxPenaltyHours,Math.ceil(hours));
    }
    boolean nearOther(Kingdom own,String world,int x,int z) {
        for(Kingdom other:kingdoms) if(other!=own) for(KingdomClaim c:other.getClaims())
            if(c.getWorld().equals(world)&&Math.max(Math.abs((long)c.getX()-x),Math.abs((long)c.getZ()-z))<=buffer) return true;
        return false;
    }

    void removeEmptyKingdom(Kingdom kingdom) {
        if (kingdom.getClaims().isEmpty() && kingdom.getMembers().size() == 1) kingdoms.remove(kingdom);
    }

    public boolean disband(Kingdom kingdom) { return kingdoms.remove(kingdom); }
    public void restore(Kingdom kingdom) { kingdoms.add(kingdom); }

    public Set<Kingdom> getKingdoms() {
        return Set.copyOf(kingdoms);
    }

    public boolean unclaimChunk(Kingdom kingdom, String world, int x, int z) {
        KingdomClaim target = null;
        for (KingdomClaim claim : kingdom.getClaims()) {
            if (claim.getWorld().equals(world) && claim.getX() == x && claim.getZ() == z) target = claim;
        }
        if (target == null || kingdom.getClaims().size() == 1) return false;
        Set<KingdomClaim> remaining = new HashSet<>(kingdom.getClaims());
        remaining.remove(target);
        Set<KingdomClaim> visited = new HashSet<>();
        java.util.ArrayDeque<KingdomClaim> queue = new java.util.ArrayDeque<>();
        KingdomClaim first = remaining.iterator().next();
        queue.add(first);
        visited.add(first);
        while (!queue.isEmpty()) {
            KingdomClaim current = queue.remove();
            for (KingdomClaim next : remaining) {
                if (current.getWorld().equals(next.getWorld()) && Math.abs(current.getX() - next.getX()) + Math.abs(current.getZ() - next.getZ()) == 1 && visited.add(next)) queue.add(next);
            }
        }
        return visited.size() == remaining.size() && kingdom.getClaims().remove(target);
    }

    public int unclaimAll(Kingdom kingdom) {
        int count = kingdom.getClaims().size();
        kingdom.getClaims().clear();
        return count;
    }

    public Kingdom createKingdom(String name, UUID king) {
        for (Kingdom kingdom : kingdoms) {
            if (kingdom.getMembers().contains(king)) {
                return null;
            }
        }

        Kingdom newKingdom = new Kingdom(name, king);
        kingdoms.add(newKingdom);
        return newKingdom;
    }

    public Kingdom getKingdom(UUID player) {
        for (Kingdom kingdom : kingdoms) {
            if (kingdom.getMembers().contains(player)) {
                return kingdom;
            }
        }

        return null;
    }

    public boolean addMember(Kingdom kingdom, UUID player) {
        if (getKingdom(player) != null) {
            return false;
        }

        kingdom.getMembers().add(player);
        return true;
    }

    public boolean removeMember(Kingdom kingdom, UUID player) {
        if (kingdom.getKing().equals(player)) {
            return false;
        }

        if (!kingdom.getMembers().remove(player)) return false;
        kingdom.clearAssignment(player);
        return true;
    }

    public Kingdom getKingdomAtChunk(String world, int x, int z) {
        for (Kingdom kingdom : kingdoms) {
            for (KingdomClaim claim : kingdom.getClaims()) {
                if (claim.getWorld().equals(world)
                        && claim.getX() == x
                        && claim.getZ() == z) {
                    return kingdom;
                }
            }
        }

        return null;
    }

    public boolean claimChunk(Kingdom kingdom, String world, int x, int z) {
        if(nearOther(kingdom,world,x,z)) return false;
        for (Kingdom otherKingdom : kingdoms) {
            for (KingdomClaim claim : otherKingdom.getClaims()) {
                if (claim.getWorld().equals(world)
                        && claim.getX() == x
                        && claim.getZ() == z) {
                    return false;
                }
            }
        }

        if (kingdom.getClaims().isEmpty()) {
            kingdom.getClaims().add(new KingdomClaim(world, x, z));
            return true;
        }
        boolean adjacent = false;

        for (KingdomClaim claim : kingdom.getClaims()) {
            if (!claim.getWorld().equals(world)) {
                continue;
            }

            boolean touchingX = Math.abs(claim.getX() - x) == 1 && claim.getZ() == z;
            boolean touchingZ = Math.abs(claim.getZ() - z) == 1 && claim.getX() == x;

            if (touchingX || touchingZ) {
                adjacent = true;
                break;
            }
        }

        if (adjacent) {
            kingdom.getClaims().add(new KingdomClaim(world, x, z));
            return true;
        }

        return false;
    }
}