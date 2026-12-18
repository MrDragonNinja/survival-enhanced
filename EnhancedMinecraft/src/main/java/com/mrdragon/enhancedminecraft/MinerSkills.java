package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import java.util.List;

public final class MinerSkills {
    private MinerSkills() {}

    public static final Skill MINING_SPEED = new Skill(
            "mining_speed",
            "Mining Speed",
            "Increases mining speed by 25% per level",
            5,
            1,
            Material.COAL,
            Stat.MINING_SPEED,
            0.25,
            null
    );

    public static final Skill MINING_FORTUNE = new Skill(
            "mining_fortune",
            "Mining Fortune",
            "5% chance per level to double normal ore drops",
            5,
            1,
            Material.EMERALD,
            Stat.MINING_FORTUNE,
            0.05,
            MINING_SPEED
    );

    public static final List<Skill> ALL = List.of(MINING_SPEED, MINING_FORTUNE);
}
