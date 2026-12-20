package com.mrdragon.enhancedminecraft;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class Kingdom {

    private Set<KingdomClaim> claims;


    private String name;
    private String tag;
    private UUID king;
    private Set<UUID> members;

    public Kingdom(String newName, UUID newKing) {
        name = newName;
        tag = null;
        king = newKing;
        members = new HashSet<>();
        members.add(king);
        claims = new HashSet<>();
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTag() {
        return tag;
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    public UUID getKing() {
        return king;
    }

    public Set<UUID> getMembers() {
        return members;
    }

    public Set<KingdomClaim> getClaims() {
        return claims;
    }
}