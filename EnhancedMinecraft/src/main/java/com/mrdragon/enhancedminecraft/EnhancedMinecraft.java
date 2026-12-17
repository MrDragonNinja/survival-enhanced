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
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import java.util.List;
import java.util.ArrayList;

public final class EnhancedMinecraft extends JavaPlugin {
    HashMap<UUID, PlayerProfile> profiles = new HashMap<>();

    private final MiniMessage mm = MiniMessage.miniMessage();
    private final MinerSkillTree minerSkillTree = new MinerSkillTree(profiles);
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
        getServer().getPluginManager().registerEvents(minerSkillTree, this);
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
            sender.sendMessage(mm.deserialize("<red>Only players can use this command!"));
            return true;
        }
        UUID playerID = player.getUniqueId();
        PlayerProfile profile = profiles.get(playerID);
        if (args.length == 1 && args[0].equalsIgnoreCase("stats")) {
            if (profile == null) {
                player.sendMessage(mm.deserialize("<red>You do not have a profile yet!"));
                return true;
            }
            player.sendMessage(mm.deserialize(
                    "<gold>-----Profession Statistics-----\n"
                            + "<gray>Profession: <aqua>" + profile.profession
                            + "\n<gray>Level: <green>" + profile.level
                            + "\n<gray>XP: <yellow>" + profile.xp + "/" + profile.calculateRequiredXP()
            ));
        } else if (args.length == 1 && args[0].equalsIgnoreCase("skills")) {
            if (profile == null) {
                return true;
            }
            if (profile.profession == Profession.MINER) {
                minerSkillTree.open(player, profile);
            }

        } else if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
            if (profile == null) {
                try {
                    Profession selectedProfile = Profession.valueOf(args[1].toUpperCase());
                    profiles.put(playerID, new PlayerProfile(selectedProfile, 1));
                } catch (IllegalArgumentException e) {
                    player.sendMessage(mm.deserialize("<red>Profession does not exist!"));
                    return true;
                }
                player.sendMessage(mm.deserialize("You have selected " + args[1].toLowerCase() + "!"));
            }
            else {
                player.sendMessage(mm.deserialize("<red>You cannot change your profile!"));
            }

        } else {
            sender.sendMessage(mm.deserialize("<red>Unknown argument!"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command,
                                      String alias, String[] args) {
        ArrayList<String> suggestions = new ArrayList<>();
        if (args.length == 1) {
            return List.of("select", "stats", "skills");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
            return List.of("miner", "farmer", "warrior");
        }
        return List.of();

    }

    @Override
    public void onDisable() {
        savePlayerData();
        getLogger().info("Plugin has stopped!");
    }

}
