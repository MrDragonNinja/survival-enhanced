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
import net.kyori.adventure.text.minimessage.MiniMessage;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class EnhancedMinecraft extends JavaPlugin {
    HashMap<UUID, PlayerProfile> profiles = new HashMap<>();

    private final MiniMessage mm = MiniMessage.miniMessage();
    private StatManager statManager;
    private MinerSkillTree minerSkillTree;
    private CharacterMenu characterMenu;
    boolean dataLoadedSuccessfully = false;

    @Override
    public void onEnable() {
        loadPlayerData();
        if (!dataLoadedSuccessfully) {
            getLogger().severe("Player data could not be loaded. Disabling plugin!");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        statManager = new StatManager(this, profiles);
        minerSkillTree = new MinerSkillTree(profiles, statManager);
        characterMenu = new CharacterMenu(this, statManager, minerSkillTree);
        minerSkillTree.setBackAction(this, characterMenu::open);
        getServer().getPluginManager().registerEvents(characterMenu, this);
        getServer().getPluginManager().registerEvents(new PlayerListener(profiles, statManager, this), this);
        getServer().getPluginManager().registerEvents(minerSkillTree, this);
        // Reapply transient attributes after respawns and expire temporary bonuses.
        getServer().getScheduler().runTaskTimer(this, () -> {
            statManager.pruneExpiredModifiers();
            getServer().getOnlinePlayers().forEach(player -> {
                statManager.refresh(player);
                characterMenu.tick(player);
            });
        }, 1L, 20L);
        getLogger().info("\n\n---------------\nPlugin has started!\n---------------\n");
    }

    private final File playerFile = new File(getDataFolder(), "players.yml");


    public void savePlayerData() {
        writePlayerData();
    }

    private boolean writePlayerData() {
        if (!dataLoadedSuccessfully) {
            getLogger().warning("Cannot save player data because loading failed!");
            return false;
        }

        YamlConfiguration playerData = new YamlConfiguration();
        playerData.createSection("players");

        for (UUID playerID : profiles.keySet()) {
            PlayerProfile profile = profiles.get(playerID);
            String path = "players." + playerID.toString() + ".";
            playerData.set(path + "profession", profile.profession.name());
            playerData.set(path + "level", profile.level);
            playerData.set(path + "xp", profile.xp);
            playerData.set(path + "skillToken", profile.skillToken);
            ConfigurationSection skillSection = playerData.createSection(path + "skills");
            for (Map.Entry<String, Integer> entry : profile.skills.entrySet()) {
                skillSection.set(entry.getKey(), entry.getValue());
            }
        }

        try {
            java.nio.file.Path target = playerFile.toPath();
            java.nio.file.Files.createDirectories(target.getParent());
            java.nio.file.Path temp = java.nio.file.Files.createTempFile(target.getParent(), "players-", ".tmp");
            try {
                playerData.save(temp.toFile());
                java.nio.file.Files.move(temp, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                try { java.nio.file.Files.deleteIfExists(temp); } catch (IOException cleanup) {
                    getLogger().warning("Unable to clean temporary save: " + cleanup.getMessage());
                }
            }
            getLogger().info("Player data saved!");
            return true;
        } catch (IOException e) {
            getLogger().warning("Unable to save file: " + e.getMessage());
            return false;
        }
    }

    boolean retireCharacter(Player player, PlayerProfile expected) {
        UUID id = player.getUniqueId();
        if (!dataLoadedSuccessfully || profiles.get(id) != expected) return false;
        profiles.remove(id);
        if (!writePlayerData()) {
            profiles.put(id, expected);
            return false;
        }
        statManager.clearCharacterModifiers(player);
        return true;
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

        HashMap<UUID, PlayerProfile> loadedProfiles = new HashMap<>();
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
            String tokenPath = playerID + ".skillToken";
            String skillsPath = playerID + ".skills";
            if (!players.contains(tokenPath) && !players.contains(skillsPath)) {
                // Legacy saves predate skill storage; grant the tokens earned from prior levels.
                savedProfile.skillToken = level - 1;
            } else {
                ConfigurationSection skillSection = players.getConfigurationSection(skillsPath);
                if (!players.isInt(tokenPath) || players.getInt(tokenPath) < 0 || skillSection == null) {
                    getLogger().warning("Invalid skill data: " + playerID);
                    return;
                }
                savedProfile.skillToken = players.getInt(tokenPath);
                for (String skillID : skillSection.getKeys(false)) {
                    if (!skillID.matches("[a-z0-9_]+") || !skillSection.isInt(skillID)
                            || skillSection.getInt(skillID) < 0) {
                        getLogger().warning("Invalid skill rank: " + playerID + " / " + skillID);
                        return;
                    }
                    savedProfile.skills.put(skillID, skillSection.getInt(skillID));
                }
            }
            loadedProfiles.put(uuid, savedProfile);
        }
        profiles.clear();
        profiles.putAll(loadedProfiles);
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
        if (args.length == 0) {
            characterMenu.open(player);
        } else if (args.length == 1 && args[0].equalsIgnoreCase("stats")) {
            if (profile == null) {
                player.sendMessage(mm.deserialize("<red>You do not have a profile yet!"));
                return true;
            }
            player.sendMessage(mm.deserialize(
                    "<gold>-----Profession Statistics-----\n"
                            + "<gray>Profession: <aqua>" + profile.profession
                            + "\n<gray>Level: <green>" + profile.level
                            + "\n<gray>XP: <yellow>" + profile.xp + "/" + profile.calculateRequiredXP()
                            + "\n<gray>Skill tokens: <white>" + profile.skillToken
                            + "\n<gray>Mining speed bonus: <green>" + formatPercent(statManager.getBonus(player, Stat.MINING_SPEED))
                            + "\n<gray>Mining fortune: <green>" + formatPercent(statManager.getBonus(player, Stat.MINING_FORTUNE))
            ));
        } else if (args.length == 1 && args[0].equalsIgnoreCase("skills")) {
            if (profile == null) {
                player.sendMessage(mm.deserialize("<red>You do not have a profile yet!"));
                return true;
            }
            if (profile.profession == Profession.MINER) {
                minerSkillTree.open(player, profile);
            } else {
                player.sendMessage(mm.deserialize("<gray>Your skill tree is not implemented yet."));
            }

        } else if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
            if (profile == null) {
                try {
                    Profession selectedProfile = Profession.valueOf(args[1].toUpperCase(Locale.ROOT));
                    profiles.put(playerID, new PlayerProfile(selectedProfile, 1));
                } catch (IllegalArgumentException e) {
                    player.sendMessage(mm.deserialize("<red>Profession does not exist!"));
                    return true;
                }
                player.sendMessage(mm.deserialize("You have selected " + args[1].toLowerCase(Locale.ROOT) + "!"));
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
        if (args.length == 1) {
            return List.of("select", "stats", "skills");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
            return List.of("miner", "farmer", "warrior");
        }
        return List.of();

    }

    private String formatPercent(double fraction) {
        return String.format(Locale.ROOT, "%+.1f%%", fraction * 100);
    }

    @Override
    public void onDisable() {
        if (statManager != null) {
            getServer().getOnlinePlayers().forEach(statManager::clearAppliedModifiers);
        }
        savePlayerData();
        getLogger().info("Plugin has stopped!");
    }

}
