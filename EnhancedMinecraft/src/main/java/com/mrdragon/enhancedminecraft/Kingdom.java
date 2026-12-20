package com.mrdragon.enhancedminecraft;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class Kingdom {

    private String name;
    private String tag;
    private UUID king;
    private Set<UUID> members;

    public Kingdom(String newName, String newTag, UUID newKing) {
        name = newName;
        tag = newTag;
        king = newKing;
        members = new HashSet<>();
        members.add(king);
    }

    public String getName() {
        return name;
    }

    public String getTag() {
        return tag;
    }

    public UUID getKing() {
        return king;
    }

    public Set<UUID> getMembers() {
        return members;
    }
}