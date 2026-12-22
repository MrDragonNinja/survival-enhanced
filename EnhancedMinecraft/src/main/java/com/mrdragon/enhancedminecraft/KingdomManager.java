package com.mrdragon.enhancedminecraft;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class KingdomManager {

    private final Set<Kingdom> kingdoms = new HashSet<>();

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