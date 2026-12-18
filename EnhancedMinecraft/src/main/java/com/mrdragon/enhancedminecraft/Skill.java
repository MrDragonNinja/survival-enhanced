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

    // Retain this constructor for future skills that do not directly modify a stat.
    public Skill(String id, String name, String description, int maxLevel, int cost, Material icon) {
        this(id, name, description, maxLevel, cost, icon, null, 0, null);
    }

    public Skill(String id, String name, String description, int maxLevel, int cost,
                 Material icon, Stat stat, double bonusPerLevel, Skill prerequisite) {
        if (maxLevel < 1 || cost < 1 || !Double.isFinite(bonusPerLevel)) {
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

    public boolean meetsPrerequisite(PlayerProfile profile) {
        return prerequisite == null
                || profile.getSkillLevel(prerequisite.id) >= prerequisite.maxLevel;
    }
}
