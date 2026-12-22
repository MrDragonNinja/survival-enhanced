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
    public static final List<Skill> SPECIALIZATIONS = List.of(DOUBLE_ORE, TOOL_DURABILITY, MINECART_SPEED);
    public static final List<Skill> ALL = List.of(STARTER, ORE_SPEED, MINING_SPEED, DURABILITY, DOUBLE_ORE, TOOL_DURABILITY, MINECART_SPEED);

    public static int refundObsoleteSkills(PlayerProfile profile) {
        int refund = 0;
        for (String id : List.of("miner_coal_yield", "miner_coal_durability")) {
            refund += Math.min(3, profile.getSkillLevel(id));
            profile.skills.remove(id);
        }
        return refund;
    }

    public static boolean specializationAllowed(PlayerProfile profile, Skill skill) {
        if (!SPECIALIZATIONS.contains(skill)) return true;
        for (Skill other : SPECIALIZATIONS) {
            if (other != skill && profile.getSkillLevel(other.id) > 0) return false;
        }
        return true;
    }

    public static int refundConflictingSpecializations(PlayerProfile profile) {
        long selected = SPECIALIZATIONS.stream().filter(skill -> profile.getSkillLevel(skill.id) > 0).count();
        if (selected <= 1) return 0;
        int refund = 0;
        for (Skill skill : SPECIALIZATIONS) {
            refund += skill.cost * Math.min(skill.maxLevel, profile.getSkillLevel(skill.id));
            profile.skills.remove(skill.id);
        }
        return refund;
    }
}
