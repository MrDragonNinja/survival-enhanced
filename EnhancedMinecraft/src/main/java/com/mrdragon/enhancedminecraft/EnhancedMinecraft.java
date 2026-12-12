package com.mrdragon.enhancedminecraft;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;

public final class EnhancedMinecraft extends JavaPlugin {

    private static final Logger log = LogManager.getLogger(EnhancedMinecraft.class);

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(new PlayerListener(), this);

        getLogger().info("\n\n---------------\nPlugin has started!\n---------------\n");

        HashMap<String, PlayerProfile> profiles = new HashMap<>();

        profiles.put("Dragon", new PlayerProfile(Profession.MINER, 1));
        profiles.put("Mike", new PlayerProfile(Profession.FARMER, 1));
        profiles.put("Alex", new PlayerProfile(Profession.WARRIOR, 1));

        profiles.get("Dragon").addXP(600);

        getLogger().info("Level: " + profiles.get("Dragon").level + ", XP: " + profiles.get("Dragon").xp);

    }

    @Override
    public void onDisable() {
        getLogger().info("Plugin has stopped!");
    }

}
