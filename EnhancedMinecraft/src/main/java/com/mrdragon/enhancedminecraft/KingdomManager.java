package com.mrdragon.enhancedminecraft;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class KingdomManager {

    private final Set<Kingdom> kingdoms = new HashSet<>();

    public Kingdom createKingdom(String name, String tag, UUID king) {
        for (Kingdom kingdom : kingdoms) {
            if (kingdom.getMembers().contains(king)) {
                return null;
            }
        }

        Kingdom newKingdom = new Kingdom(name, tag, king);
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

        return kingdom.getMembers().remove(player);
    }
}