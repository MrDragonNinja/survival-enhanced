package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;

public class Skill {
    final String id;
    final String name;
    final String description;
    final int maxLevel;
    final int cost;
    final Material icon;
    final Stat stat;
    final double bonusPerLevel;
    final Skill prerequisite;

    public Skill(String id, String name, String description, int maxLevel, int cost, Material icon) {
        this(id, name, description, maxLevel, cost, icon, null, 0, null);
    }

    public Skill(String id, String name, String description, int maxLevel, int cost,
                 Material icon, Stat stat, double bonusPerLevel, Skill prerequisite) {
        if (maxLevel < 1 || cost < 0 || !Double.isFinite(bonusPerLevel)) {
            throw new IllegalArgumentException("Invalid skill definition: " + id);
        }
        this.id = id;
        this.name = name;
        this.description = description;
        this.maxLevel = maxLevel;
        this.cost = cost;
        this.icon = icon;
        this.stat = stat;
        this.bonusPerLevel = bonusPerLevel;
        this.prerequisite = prerequisite;
    }

    int costForRank(int nextRank) {
        return cost + (nextRank == 3 && (id.equals("farmer_regeneration") || id.equals("farmer_strength") || id.equals("farmer_absorption")) ? 1 : 0);
    }

    int spentAtRank(int rank) {
        int total = 0;
        for (int i = 1; i <= Math.min(maxLevel, rank); i++) total += costForRank(i);
        return total;
    }

    public boolean meetsPrerequisite(PlayerProfile profile) {
        return prerequisite == null
                || profile.getSkillLevel(prerequisite.id) >= 1;
    }
}
