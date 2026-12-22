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
            new Trait("slow_miner", "Slow Miner", "-10% mining speed", -2, Material.WOODEN_PICKAXE, Stat.MINING_SPEED, -.10, "mining")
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
