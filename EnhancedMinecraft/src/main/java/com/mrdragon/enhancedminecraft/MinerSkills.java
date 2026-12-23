package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import java.util.List;

public final class MinerSkills {
    private MinerSkills() {}

    public static final Skill STARTER = new Skill("miner_starter", "Miner's Foundation", "Unlock +5% mining speed and a one-time stone pickaxe", 1, 0, Material.COAL_BLOCK, Stat.MINING_SPEED, 0.05, null);
    public static final Skill ORE_SPEED = new Skill("miner_ore_speed", "Metals Expert", "+15% ore mining speed per rank", 3, 1, Material.COAL, Stat.ORE_MINING_SPEED, 0.15, null);
    public static final Skill MINING_SPEED = new Skill("miner_general_speed", "Miner's Gift", "+10% general mining speed per rank", 3, 1, Material.COAL, Stat.MINING_SPEED, 0.10, null);
    public static final Skill DURABILITY = new Skill("miner_durability", "Maintenance Expert", "+5% chance per rank to prevent pickaxe durability loss", 3, 1, Material.COAL, Stat.PICKAXE_DURABILITY, 0.05, null);
    public static final Skill DOUBLE_ORE = new Skill("miner_double_ore", "Double Ore", "+10% chance to double ore drops per rank", 3, 1, Material.REDSTONE, Stat.MINING_FORTUNE, 0.10, ORE_SPEED);
    public static final Skill TOOL_DURABILITY = new Skill("miner_tool_durability", "Tool Preservation", "+10% chance per rank to prevent pickaxe durability loss", 3, 1, Material.GOLD_INGOT, Stat.PICKAXE_DURABILITY, 0.10, MINING_SPEED);
    public static final Skill MINECART_SPEED = new Skill("miner_minecart_speed", "Minecart Speed", "+20% minecart maximum speed per rank", 5, 1, Material.EMERALD, Stat.MINECART_SPEED, 0.20, DURABILITY);
    public static final Skill EYE_FOR_ORE = new Skill("miner_eye_for_ore", "Eye for Ore", "Shift-right-click a pickaxe to locate common ores", 1, 1, Material.REDSTONE, null, 0, DOUBLE_ORE);
    public static final Skill BETTER_ORE = new Skill("miner_better_ore", "Better Ore", "+14% double ore chance per rank", 5, 1, Material.REDSTONE, Stat.MINING_FORTUNE, 0.14, EYE_FOR_ORE);
    public static final Skill JEWELERS_VISION = new Skill("miner_jewelers_vision", "Jeweler's Vision", "Unlock lapis/redstone, emerald, then diamond detection", 3, 1, Material.REDSTONE, null, 0, BETTER_ORE);
    public static final Skill TRIPLE_ORE = new Skill("miner_triple_ore", "Triple Ore", "+25% triple ore chance per rank", 4, 1, Material.REDSTONE, Stat.TRIPLE_ORE_CHANCE, 0.25, JEWELERS_VISION);
    public static final Skill QUADRUPLE_ORE = new Skill("miner_quadruple_ore", "Quadruple Ore", "+25% quadruple ore chance per rank", 4, 1, Material.REDSTONE, Stat.QUADRUPLE_ORE_CHANCE, 0.25, TRIPLE_ORE);
    public static final Skill EXCAVATE = new Skill("miner_excavate", "Excavate", "Shift-right-click a pickaxe to mine a 3x3x3 cube", 1, 1, Material.GOLD_INGOT, null, 0, TOOL_DURABILITY);
    public static final Skill EXPERT_MINER = new Skill("miner_expert_miner", "Expert Miner", "+20% mining speed per rank", 3, 1, Material.GOLD_INGOT, Stat.MINING_SPEED, 0.20, EXCAVATE);
    public static final Skill HEAT_RESISTANCE = new Skill("miner_heat_resistance", "Heat Resistance", "+10% lava damage resistance per rank", 5, 1, Material.GOLD_INGOT, Stat.LAVA_RESISTANCE, 0.10, EXPERT_MINER);
    public static final Skill EXCAVATE_FASTER = new Skill("miner_excavate_faster", "Excavate: Faster", "Reduce Excavate cooldown by 2 seconds per rank", 5, 1, Material.GOLD_INGOT, null, 0, HEAT_RESISTANCE);
    public static final Skill EXCAVATE_LARGER = new Skill("miner_excavate_larger", "Excavate: Larger", "Increase cube side length by 2 blocks per rank", 3, 1, Material.GOLD_INGOT, null, 0, HEAT_RESISTANCE);
    public static final List<Skill> RED = List.of(DOUBLE_ORE, EYE_FOR_ORE, BETTER_ORE, JEWELERS_VISION, TRIPLE_ORE, QUADRUPLE_ORE);
    public static final List<Skill> GOLD = List.of(TOOL_DURABILITY, EXCAVATE, EXPERT_MINER, HEAT_RESISTANCE, EXCAVATE_FASTER, EXCAVATE_LARGER);
    public static final List<Skill> SPECIALIZATIONS = List.of(DOUBLE_ORE, TOOL_DURABILITY, MINECART_SPEED);
    public static final List<Skill> ALL = List.of(STARTER, ORE_SPEED, MINING_SPEED, DURABILITY, DOUBLE_ORE, TOOL_DURABILITY, MINECART_SPEED, EYE_FOR_ORE, BETTER_ORE, JEWELERS_VISION, TRIPLE_ORE, QUADRUPLE_ORE, EXCAVATE, EXPERT_MINER, HEAT_RESISTANCE, EXCAVATE_FASTER, EXCAVATE_LARGER);

    public static int refundObsoleteSkills(PlayerProfile profile) {
        int refund = 0;
        for (String id : List.of("miner_coal_yield", "miner_coal_durability")) {
            refund += Math.min(3, profile.getSkillLevel(id));
            profile.skills.remove(id);
        }
        return refund;
    }

    public static boolean specializationAllowed(PlayerProfile profile, Skill skill) {
        Skill root = RED.contains(skill) ? DOUBLE_ORE : GOLD.contains(skill) ? TOOL_DURABILITY : skill;
        if (!SPECIALIZATIONS.contains(root)) return true;
        for (Skill other : SPECIALIZATIONS) {
            if (other != root && profile.getSkillLevel(other.id) > 0) return false;
        }
        return true;
    }

    public static int refundConflictingSpecializations(PlayerProfile profile) {
        long selected = SPECIALIZATIONS.stream().filter(skill -> profile.getSkillLevel(skill.id) > 0).count();
        if (selected <= 1) return 0;
        int refund = 0;
        for (Skill skill : ALL) {
            if (!RED.contains(skill) && !GOLD.contains(skill) && skill != MINECART_SPEED) continue;
            refund += skill.cost * Math.min(skill.maxLevel, profile.getSkillLevel(skill.id));
            profile.skills.remove(skill.id);
        }
        return refund;
    }
}
