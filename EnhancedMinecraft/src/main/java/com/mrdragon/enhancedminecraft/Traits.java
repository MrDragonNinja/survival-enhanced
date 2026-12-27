package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import java.util.List;
import java.util.Set;
import java.util.HashSet;

public final class Traits {
    public static final int MAX_SELECTED = 5;
    public static final List<Trait> ALL = List.of(
            new Trait("athletic", "Athletic", "+10% movement speed", 3, Material.FEATHER, Stat.MOVEMENT_SPEED, .10, "movement"),
            new Trait("strong", "Strong", "+15% attack damage", 3, Material.IRON_SWORD, Stat.ATTACK_DAMAGE, .15, "attack"),
            new Trait("tough", "Tough", "+2 maximum hearts", 4, Material.GOLDEN_APPLE, Stat.MAX_HEALTH, 4, "health"),
            new Trait("nimble_miner", "Nimble Miner", "+10% mining speed", 2, Material.IRON_PICKAXE, Stat.MINING_SPEED, .10, "mining"),
            new Trait("lucky_miner", "Lucky Miner", "+5% double ore chance", 2, Material.EMERALD, Stat.MINING_FORTUNE, .05, "fortune"),
            new Trait("quick_learner", "Quick Learner", "+10% profession XP", 2, Material.EXPERIENCE_BOTTLE, Stat.XP_GAIN, .10, "xp"),
            new Trait("slow_learner", "Slow Learner", "-10% profession XP", -2, Material.BOOK, Stat.XP_GAIN, -.10, "xp"),
            new Trait("slow", "Slow", "-10% movement speed", -3, Material.SOUL_SAND, Stat.MOVEMENT_SPEED, -.10, "movement"),
            new Trait("weak", "Weak", "-15% attack damage", -3, Material.WOODEN_SWORD, Stat.ATTACK_DAMAGE, -.15, "attack"),
            new Trait("frail", "Frail", "-2 maximum hearts", -4, Material.BONE, Stat.MAX_HEALTH, -4, "health"),
            new Trait("slow_miner", "Slow Miner", "-10% mining speed", -2, Material.WOODEN_PICKAXE, Stat.MINING_SPEED, -.10, "mining"),
            new Trait("sailor", "Sailor", "Row boats 15% faster outside kingdom claims.", 2, Material.OAK_BOAT, null, 0, "sailor"),
            new Trait("trail_rider", "Trail Rider", "Ride horses 15% faster on dirt paths.", 2, Material.SADDLE, null, 0, "trail_rider"),
            new Trait("iron_stomach", "Iron Stomach", "Food cannot give you Hunger or Poison.", 1, Material.ROTTEN_FLESH, null, 0, "iron_stomach"),
            new Trait("last_stand", "Last Stand", "Survive a hit that drops you below 3 hearts\nto gain Resistance I for 4 seconds.\n2-minute cooldown.", 3, Material.SHIELD, null, 0, "last_stand"),
            new Trait("picky_eater", "Picky Eater", "The same food twice in a row restores\n20% less hunger on average.", -2, Material.APPLE, null, 0, "picky_eater"),
            new Trait("clumsy", "Clumsy", "Take 35% more fall damage.", -2, Material.LEATHER_BOOTS, null, 0, "clumsy"),
            new Trait("heavy_armor_aversion", "Heavy Armor Aversion", "Move 10% slower with 3 or more pieces\nof iron, diamond, or netherite armor.", -1, Material.IRON_CHESTPLATE, null, 0, "heavy_armor_aversion")
    );

    public static Trait find(String id) {
        return ALL.stream().filter(t -> t.id().equals(id)).findFirst().orElse(null);
    }

    public static int balance(Set<String> selected) {
        return -selected.stream().map(Traits::find).filter(java.util.Objects::nonNull).mapToInt(Trait::cost).sum();
    }

    public static boolean valid(Set<String> selected) {
        return balance(selected) >= 0 && validSavedSelection(selected);
    }

    public static boolean validSavedSelection(Set<String> selected) {
        if (selected.size() > MAX_SELECTED) return false;
        Set<String> groups = new HashSet<>();
        for (String id : selected) {
            Trait trait = find(id);
            if (trait == null || !groups.add(trait.group())) return false;
        }
        return true;
    }
}
