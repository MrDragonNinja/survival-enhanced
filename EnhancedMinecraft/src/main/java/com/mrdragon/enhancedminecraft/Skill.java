package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;

public class Skill {
    final String id;
    final String name;
    final String description;
    final int maxLevel;
    final int cost;
    final Material icon;

    public Skill(String selectedID, String selectedName, String selectedDescription, int selectedMaxLevel, int selectedCost, Material selectedIcon) {
        id = selectedID;
        name = selectedName;
        description = selectedDescription;
        maxLevel = selectedMaxLevel;
        cost = selectedCost;
        icon = selectedIcon;
    }
}
