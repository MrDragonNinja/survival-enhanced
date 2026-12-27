package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import java.util.List;

public final class MinerSkills {
    private MinerSkills() {}

    public static final Skill STARTER = new Skill("miner_starter", "Miner's Foundation", "Gain 5% mining speed.", 1, 0, Material.COAL_BLOCK, Stat.MINING_SPEED, 0.05, null);
    public static final Skill ORE_SPEED = new Skill("miner_ore_speed", "Metals Expert", "+15% ore mining speed per rank", 3, 1, Material.COAL, Stat.ORE_MINING_SPEED, 0.15, null);
    public static final Skill MINING_SPEED = new Skill("miner_general_speed", "Miner's Gift", "+10% general mining speed per rank", 3, 1, Material.COAL, Stat.MINING_SPEED, 0.10, null);
    public static final Skill DURABILITY = new Skill("miner_durability", "Maintenance Expert", "+5% chance per rank to prevent pickaxe durability loss", 3, 1, Material.COAL, Stat.PICKAXE_DURABILITY, 0.05, null);
    public static final Skill DOUBLE_ORE = new Skill("miner_double_ore", "Double Ore", "Adds 1 extra drop when the bonus triggers.", 3, 1, Material.REDSTONE, Stat.MINING_FORTUNE, 0.10, ORE_SPEED);
    public static final Skill TOOL_DURABILITY = new Skill("miner_tool_durability", "Tool Preservation", "+10% chance per rank to prevent pickaxe durability loss", 3, 1, Material.GOLD_INGOT, Stat.PICKAXE_DURABILITY, 0.10, MINING_SPEED);
    public static final Skill EYE_FOR_ORE = new Skill("miner_eye_for_ore", "Eye for Ore", "Sneak and right-click with a pickaxe.\nChoose an ore to highlight the nearest match.", 1, 1, Material.REDSTONE, null, 0, DOUBLE_ORE);
    public static final Skill BETTER_ORE = new Skill("miner_better_ore", "Better Ore", "Adds 4 percentage points per rank to\nyour chance for 1 extra ore drop.", 5, 1, Material.REDSTONE, Stat.MINING_FORTUNE, 0.04, EYE_FOR_ORE);
    public static final Skill JEWELERS_VISION = new Skill("miner_jewelers_vision", "Jeweler's Vision", "Adds more ores to the Eye for Ore menu.", 3, 1, Material.REDSTONE, null, 0, BETTER_ORE);
    public static final Skill TRIPLE_ORE = new Skill("miner_triple_ore", "Triple Ore", "Adds 2 extra drops when the bonus triggers.", 4, 1, Material.REDSTONE, Stat.TRIPLE_ORE_CHANCE, 0.05, JEWELERS_VISION);
    public static final Skill QUADRUPLE_ORE = new Skill("miner_quadruple_ore", "Quadruple Ore", "Adds 3 extra drops when the bonus triggers.", 4, 1, Material.REDSTONE, Stat.QUADRUPLE_ORE_CHANCE, 0.0125, TRIPLE_ORE);
    public static final Skill EXCAVATE = new Skill("miner_excavate", "Excavate", "Sneak and right-click with a pickaxe.\nMines terrain and ore around the targeted block.\nFood cost scales with blocks actually mined.", 1, 1, Material.GOLD_INGOT, null, 0, TOOL_DURABILITY);
    public static final Skill EXPERT_MINER = new Skill("miner_expert_miner", "Expert Miner", "+20% mining speed per rank", 3, 1, Material.GOLD_INGOT, Stat.MINING_SPEED, 0.20, EXCAVATE);
    public static final Skill HEAT_RESISTANCE = new Skill("miner_heat_resistance", "Heat Resistance", "+10% lava damage resistance per rank", 5, 1, Material.GOLD_INGOT, Stat.LAVA_RESISTANCE, 0.10, EXPERT_MINER);
    public static final Skill EXCAVATE_FASTER = new Skill("miner_excavate_faster", "Excavate: Faster", "Reduce Excavate cooldown by 2 seconds per rank", 5, 1, Material.GOLD_INGOT, null, 0, HEAT_RESISTANCE);
    public static final Skill EXCAVATE_LARGER = new Skill("miner_excavate_larger", "Excavate: Larger", "Increase cube side length by 2 blocks per rank", 3, 1, Material.GOLD_INGOT, null, 0, HEAT_RESISTANCE);
    public static final Skill CAVE_AGILITY = new Skill("miner_cave_agility", "Underground Agility", "+5% movement speed underground per rank", 3, 1, Material.EMERALD, null, 0.05, DURABILITY);
    public static final Skill SOFT_LANDING = new Skill("miner_soft_landing", "Soft Landing", "-15% fall damage per rank", 3, 1, Material.EMERALD, null, 0.15, CAVE_AGILITY);
    public static final Skill GUIDING_LIGHT = new Skill("miner_guiding_light", "Guiding Light", "Sneak and right-click with a pickaxe to toggle.\nUses half a drumstick per minute of light,\ndrawing from saturation first.", 3, 1, Material.EMERALD, null, 0.0, SOFT_LANDING);
    public static final Skill DEEP_BREATH = new Skill("miner_deep_breath", "Deep Breath", "+25% underwater breathing time per rank", 3, 1, Material.EMERALD, null, 0.25, GUIDING_LIGHT);
    public static final Skill CAVE_ENDURANCE = new Skill("miner_cave_endurance", "Cave Endurance", "Moving underground drains hunger and\nsaturation 10% slower per rank.", 3, 1, Material.EMERALD, null, 0.10, DEEP_BREATH);
    public static final Skill ADRENALINE = new Skill("miner_adrenaline", "Adrenaline", "Triggers at 30% health or less.\nSprint without draining food for 15 seconds.\n60-second cooldown.", 3, 1, Material.EMERALD, null, 0.10, CAVE_ENDURANCE);
    public static final Skill SURVIVAL_INSTINCT = new Skill("miner_survival_instinct", "Survival Instinct", "-10% incoming damage per rank during Adrenaline", 2, 1, Material.EMERALD, null, 0.10, ADRENALINE);
    public static final List<Skill> GREEN = List.of(CAVE_AGILITY, SOFT_LANDING, GUIDING_LIGHT, DEEP_BREATH, CAVE_ENDURANCE, ADRENALINE, SURVIVAL_INSTINCT);
    public static final List<Skill> RED = List.of(DOUBLE_ORE, EYE_FOR_ORE, BETTER_ORE, JEWELERS_VISION, TRIPLE_ORE, QUADRUPLE_ORE);
    public static final List<Skill> GOLD = List.of(TOOL_DURABILITY, EXCAVATE, EXPERT_MINER, HEAT_RESISTANCE, EXCAVATE_FASTER, EXCAVATE_LARGER);
    public static final List<Skill> SPECIALIZATIONS = List.of(DOUBLE_ORE, TOOL_DURABILITY, CAVE_AGILITY);
    public static final List<Skill> ALL = List.of(STARTER, ORE_SPEED, MINING_SPEED, DURABILITY, DOUBLE_ORE, TOOL_DURABILITY, EYE_FOR_ORE, BETTER_ORE, JEWELERS_VISION, TRIPLE_ORE, QUADRUPLE_ORE, EXCAVATE, EXPERT_MINER, HEAT_RESISTANCE, EXCAVATE_FASTER, EXCAVATE_LARGER, GUIDING_LIGHT, CAVE_AGILITY, SOFT_LANDING, DEEP_BREATH, CAVE_ENDURANCE, ADRENALINE, SURVIVAL_INSTINCT);

    public static int refundObsoleteSkills(PlayerProfile profile) {
        int refund = 0;
        for (String id : List.of("miner_coal_yield", "miner_coal_durability", "miner_minecart_speed")) {
            refund += Math.min(id.equals("miner_minecart_speed") ? 5 : 3, profile.getSkillLevel(id));
            profile.skills.remove(id);
        }
        return refund;
    }

    private static boolean branchSelected(PlayerProfile profile, Skill root) {
        List<Skill> branch = root == DOUBLE_ORE ? RED : root == TOOL_DURABILITY ? GOLD : GREEN;
        return branch.stream().anyMatch(skill -> profile.getSkillLevel(skill.id) > 0);
    }

    public static boolean specializationAllowed(PlayerProfile profile, Skill skill) {
        Skill root = RED.contains(skill) ? DOUBLE_ORE : GOLD.contains(skill) ? TOOL_DURABILITY : GREEN.contains(skill) ? CAVE_AGILITY : skill;
        if (!SPECIALIZATIONS.contains(root)) return true;
        for (Skill other : SPECIALIZATIONS) {
            if (other != root && branchSelected(profile, other)) return false;
        }
        return true;
    }

    public static int refundConflictingSpecializations(PlayerProfile profile) {
        long selected = SPECIALIZATIONS.stream().filter(skill -> branchSelected(profile, skill)).count();
        if (selected <= 1) return 0;
        int refund = 0;
        for (Skill skill : ALL) {
            if (!RED.contains(skill) && !GOLD.contains(skill) && !GREEN.contains(skill)) continue;
            refund += skill.cost * Math.min(skill.maxLevel, profile.getSkillLevel(skill.id));
            profile.skills.remove(skill.id);
        }
        return refund;
    }
}
