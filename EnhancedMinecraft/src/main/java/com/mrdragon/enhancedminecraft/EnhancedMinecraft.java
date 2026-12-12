package com.mrdragon.enhancedminecraft;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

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
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command!");
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("stats")) {
            UUID playerID = player.getUniqueId();
            PlayerProfile profile = profiles.get(playerID);
            if (profile == null) {
                player.sendMessage("You do not have a profile yet!");
                return true;
            }
            player.sendMessage("-----Profession Statistics-----\n" + "Profession: "
                    + profile.profession + "\nLevel: " + profile.level + "\nXP: "
                    + profile.xp + "/" + profile.calculateRequiredXP()
                    + "\n--------------------");
        }
        else {
            sender.sendMessage("Unknown command!");
        }
        return true;
    }

    @Override
    public void onDisable() {
        getLogger().info("Plugin has stopped!");
    }

}
