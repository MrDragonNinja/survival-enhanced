package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;

public record Trait(String id, String name, String description, int cost, Material icon, Stat stat, double bonus, String group) {}
