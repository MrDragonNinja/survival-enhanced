package com.mrdragon.enhancedminecraft;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.UUID;

public final class EnhancedMinecraft extends JavaPlugin {
    HashMap<UUID, PlayerProfile> profiles = new HashMap<>();

    private static final Logger log = LogManager.getLogger(EnhancedMinecraft.class);

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(new PlayerListener(profiles), this);

        getLogger().info("\n\n---------------\nPlugin has started!\n---------------\n");



    }

    @Override
    public void onDisable() {
        getLogger().info("Plugin has stopped!");
    }

}
