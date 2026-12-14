package com.mrdragon.enhancedminecraft;


import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import java.io.File;
import org.bukkit.configuration.file.YamlConfiguration;
import java.util.HashMap;
import java.util.UUID;
import java.io.IOException;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;

public final class EnhancedMinecraft extends JavaPlugin {
    HashMap<UUID, PlayerProfile> profiles = new HashMap<>();

    boolean dataLoadedSuccessfully = false;

    @Override
    public void onEnable() {
        loadPlayerData();
        if (!dataLoadedSuccessfully) {
            getLogger().severe("Player data could not be loaded. Disabling plugin!");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getPluginManager().registerEvents(new PlayerListener(profiles), this);
        getLogger().info("\n\n---------------\nPlugin has started!\n---------------\n");
    }

    private final File playerFile = new File(getDataFolder(), "players.yml");


    public void savePlayerData() {
        if (!dataLoadedSuccessfully) {
            getLogger().warning("Cannot save player data because loading failed!");
            return;
        }

        YamlConfiguration playerData = new YamlConfiguration();
        playerData.createSection("players");

        for (UUID playerID : profiles.keySet()) {
            PlayerProfile profile = profiles.get(playerID);
            String path = "players." + playerID.toString() + ".";
            playerData.set(path + "profession", profile.profession.name());
            playerData.set(path + "level", profile.level);
            playerData.set(path + "xp", profile.xp);
        }

        try {
            playerData.save(playerFile);
            getLogger().info("Player data saved!");
        } catch (IOException e) {
            getLogger().warning("Unable to save file: " + e.getMessage());
        }
    }

    public void loadPlayerData() {
        dataLoadedSuccessfully = false;

        if (!playerFile.exists()) {
            dataLoadedSuccessfully = true;
            return;
        }

        YamlConfiguration playerData = new YamlConfiguration();
        try {
            playerData.load(playerFile);
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().warning("Unable to load file: " + e.getMessage());
            return;
        }

        ConfigurationSection players = playerData.getConfigurationSection("players");
        if (players == null) {
            getLogger().warning("Missing players section in players.yml!");
            return;
        }

        for (String playerID : players.getKeys(false)) {
            String profession = players.getString(playerID + ".profession");
            int level = players.getInt(playerID + ".level");
            int xp = players.getInt(playerID + ".xp");
            if (profession == null
                    || level < 1
                    || xp < 0
                    || !players.isInt(playerID + ".level")
                    || !players.isInt(playerID + ".xp")) {
                getLogger().warning("Player profile invalid: " + playerID);
                return;
            }

            UUID uuid;
            Profession savedProfession;

            try {
                uuid = UUID.fromString(playerID);
                savedProfession = Profession.valueOf(profession);
            } catch (IllegalArgumentException e) {
                getLogger().warning("Failed to load player profiles: " + e.getMessage());
                return;
            }

            PlayerProfile savedProfile = new PlayerProfile(savedProfession, level);
            savedProfile.xp = xp;
            profiles.put(uuid, savedProfile);
        }
        dataLoadedSuccessfully = true;
        getLogger().info("Player profiles loaded successfully!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command!");
            return true;
        }
        UUID playerID = player.getUniqueId();
        PlayerProfile profile = profiles.get(playerID);
        if (args.length == 1 && args[0].equalsIgnoreCase("stats")) {
            if (profile == null) {
                player.sendMessage("You do not have a profile yet!");
                return true;
            }
            player.sendMessage("-----Profession Statistics-----\n" + "Profession: "
                    + profile.profession + "\nLevel: " + profile.level + "\nXP: "
                    + profile.xp + "/" + profile.calculateRequiredXP()
                    + "\n--------------------");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
            if (profile == null) {
                try {
                    Profession selectedProfile = Profession.valueOf(args[1].toUpperCase());
                    profiles.put(playerID, new PlayerProfile(selectedProfile, 1));
                } catch (IllegalArgumentException e) {
                    player.sendMessage("Profession does not exist!");
                    return true;
                }
                player.sendMessage("You have selected " + args[1].toLowerCase() + "!");
            }
            else {
                player.sendMessage("You cannot change your profile!");
            }

        } else {
            sender.sendMessage("Unknown command!");
        }
        return true;
    }

    @Override
    public void onDisable() {
        savePlayerData();
        getLogger().info("Plugin has stopped!");
    }

}
