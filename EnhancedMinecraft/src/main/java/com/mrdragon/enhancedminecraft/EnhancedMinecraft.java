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
    private ProgressionEffects progression;
    private Hellraiser hellraiser;

    boolean isHellraiser(UUID id) { return hellraiser != null && hellraiser.isActive(id); }
    private MinerSkillTree minerSkillTree;
    private CharacterMenu characterMenu;
    BlacksmithForge blacksmith;
    private TraitMenu traitMenu;
    private TraitEffects traitEffects;
    boolean dataLoadedSuccessfully = false;
    private KingdomManager kingdomManager;
    private ProfessionSelection professionSelection;
    private SurvivalRules survivalRules;
    private KingdomProjects kingdomProjects;
    PlacedBlocks placedBlocks;
    private ServerStatistics serverStatistics;
    private HorseRoads horseRoads;
    void recordStat(String key,long amount){if(serverStatistics!=null)serverStatistics.add(key,amount); }
    private MinerAbilities minerAbilities;
    private CaveExplorer caveExplorer;
    void toggleCaveLight(Player player) { if (caveExplorer != null) caveExplorer.toggle(player); }
    private KingdomMenu kingdomMenu;
    KingdomUpkeep kingdomUpkeep;
    private KingdomStorage kingdomStorage;
    private boolean kingdomsLoaded;
    private CookingTests cookingTests;
    FarmerCooking farmerCooking;
    CombatSpecialization combat;
    ForgeStation forgeStation;

    SmithProgress smithProgress;
    PlayerSettings settings;
    private DataBackups backups;
    private boolean startupComplete;

    @Override
    public void onEnable() {
        try {
            backups = new DataBackups(getDataFolder().toPath());
            var snapshot = backups.create("startup");
            getLogger().info("Startup data backup: " + snapshot.getFileName());
            validateSavedFiles();
            startPlugin();
        } catch (Exception e) {
            getLogger().log(java.util.logging.Level.SEVERE, "EnhancedMinecraft startup failed. Existing data will not be overwritten; stopping the server to protect player progress.", e);
            getServer().getPluginManager().disablePlugin(this);
            getServer().shutdown();
        }
    }

    private void validateSavedFiles() throws Exception {
        for (String name : List.of("players.yml", "kingdoms.yml", "combat.yml", "hellraisers.yml", "smith-progress.yml", "config.yml")) {
            File file = new File(getDataFolder(), name);
            if (!file.exists()) continue;
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(file);
            String root = switch (name) {
                case "players.yml", "combat.yml" -> "players";
                case "kingdoms.yml" -> "kingdoms";
                default -> null;
            };
            if (root != null && !yaml.isConfigurationSection(root)) throw new IOException("Missing or invalid " + root + " section in " + name);
            if (name.equals("hellraisers.yml") && !yaml.isList("active")) throw new IOException("Missing or invalid active list in " + name);
            if (name.equals("smith-progress.yml")) for (String key : List.of("first", "smeltFraction", "repairFraction", "repairCap", "items", "cap")) {
                if (yaml.contains(key) && !yaml.isConfigurationSection(key)) throw new IOException("Invalid " + key + " section in " + name);
            }
        }
    }

    private void startPlugin() throws Exception {
        loadPlayerData();
        if (!dataLoadedSuccessfully) {
            throw new IOException("Player data could not be loaded.");
        }
        settings = new PlayerSettings(this);
        smithProgress = new SmithProgress(this);
        getServer().getPluginManager().registerEvents(settings,this);
        getServer().getPluginManager().registerEvents(smithProgress,this);
        getServer().getScheduler().runTaskTimer(this,smithProgress::tick,20L,20L);
        statManager = new StatManager(this, profiles);
        placedBlocks=new PlacedBlocks(this);
        getServer().getPluginManager().registerEvents(placedBlocks,this);
        horseRoads=new HorseRoads(this);
        getServer().getPluginManager().registerEvents(horseRoads,this);
        progression = new ProgressionEffects(this);
        getServer().getScheduler().runTaskTimer(this, progression::tick, 1L, 1L);
        hellraiser = new Hellraiser(this, statManager);
        getServer().getPluginManager().registerEvents(hellraiser, this);
        getServer().getScheduler().runTaskTimer(this, hellraiser::tick, 1L, 20L);
        minerSkillTree = new MinerSkillTree(profiles, statManager);
        characterMenu = new CharacterMenu(this, statManager, minerSkillTree);
        blacksmith = new BlacksmithForge(this, statManager, characterMenu::open);
        getServer().getPluginManager().registerEvents(blacksmith, this);
        combat = new CombatSpecialization(this);
        getServer().getPluginManager().registerEvents(combat,this);
        getServer().getScheduler().runTaskTimer(this,combat::tick,1L,1L);
        forgeStation = new ForgeStation(this);
        getServer().getPluginManager().registerEvents(forgeStation,this);
        getServer().getScheduler().runTaskTimer(this, blacksmith::tick, 1L, 1L);
        kingdomManager = new KingdomManager();
        kingdomStorage = new KingdomStorage(new File(getDataFolder(), "kingdoms.yml"));
        kingdomStorage.load(kingdomManager);
        kingdomsLoaded = true;
        kingdomUpkeep = new KingdomUpkeep(this, kingdomManager);
        kingdomMenu = new KingdomMenu(this, kingdomManager);
        getServer().getScheduler().runTaskTimer(this, () -> kingdomUpkeep.tick(), 1200L, 1200L);
        getServer().getPluginManager().registerEvents(kingdomMenu, this);
        getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler
            public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
                refreshKingdomDisplay();
                Kingdom k=kingdomManager.getKingdom(event.getPlayer().getUniqueId());
                if(k!=null && k.treasury.unpaid()) event.getPlayer().sendMessage("Kingdom upkeep: "+kingdomUpkeep.status(k));
            }
        }, this);
        refreshKingdomDisplay();
        traitMenu = new TraitMenu(this);
        getServer().getPluginManager().registerEvents(traitMenu, this);
        traitEffects = new TraitEffects(this);
        getServer().getPluginManager().registerEvents(traitEffects, this);
        minerSkillTree.setBackAction(this, characterMenu::open);
        getServer().getPluginManager().registerEvents(characterMenu, this);
        getServer().getPluginManager().registerEvents(new PlayerListener(profiles, statManager, this), this);
        minerAbilities = new MinerAbilities(this, profiles, statManager);
        getServer().getPluginManager().registerEvents(minerAbilities, this);
        caveExplorer = new CaveExplorer(this, profiles, statManager);
        getServer().getPluginManager().registerEvents(caveExplorer, this);
        caveExplorer.start();

        getServer().getScheduler().runTaskTimer(this, () -> getServer().getOnlinePlayers().forEach(statManager::refreshOreSpeed), 1L, 1L);
        getServer().getPluginManager().registerEvents(minerSkillTree, this);
        serverStatistics=new ServerStatistics(this,kingdomManager);
        getServer().getPluginManager().registerEvents(serverStatistics,this);
        HelpCommand help = new HelpCommand();
        cookingTests = new CookingTests();
        getServer().getPluginManager().registerEvents(cookingTests, this);
        getServer().getScheduler().runTaskTimer(this, cookingTests::tick, 1L, 1L);
        farmerCooking = new FarmerCooking(this, characterMenu::open);
        getServer().getPluginManager().registerEvents(farmerCooking, this);
        getServer().getScheduler().runTaskTimer(this, farmerCooking::tick, 1L, 1L);
        getCommand("recipes").setExecutor(farmerCooking);
        getCommand("combatadmin").setExecutor(combat);
        getCommand("combatadmin").setTabCompleter(combat);
        getCommand("cooktest").setExecutor(cookingTests);
        getCommand("cooktest").setTabCompleter(cookingTests);
        getCommand("help").setExecutor(help);
        getCommand("help").setTabCompleter(help);
        getCommand("serverstats").setExecutor(serverStatistics);
        getCommand("serverstats").setTabCompleter(serverStatistics);
        getServer().getScheduler().runTaskTimer(this,serverStatistics::sample,1200L,1200L);
        kingdomProjects = new KingdomProjects(this, kingdomManager);
        getServer().getPluginManager().registerEvents(kingdomProjects, this);
        getServer().getScheduler().runTaskTimer(this, kingdomProjects::tick, 1L, 1L);
        survivalRules = new SurvivalRules(this, traitEffects);
        getServer().getPluginManager().registerEvents(survivalRules, this);
        getServer().getScheduler().runTaskTimer(this, survivalRules::tick, 20L, 20L);
        professionSelection = new ProfessionSelection(this);
        getServer().getPluginManager().registerEvents(professionSelection, this);
        getServer().getPluginManager().registerEvents(new CropGrowthListener(this, kingdomManager), this);

        getServer().getScheduler().runTaskTimer(this, () -> {
            statManager.pruneExpiredModifiers();
            getServer().getOnlinePlayers().forEach(player -> {
                statManager.refresh(player);
                characterMenu.tick(player);
            });
        }, 1L, 20L);

        getServer().getPluginManager().registerEvents(
                new KingdomProtectionListener(kingdomManager, kingdomUpkeep),
                this
        );

        getServer().getScheduler().runTaskTimer(this, this::autosave, 600L, 600L);
        getCommand("embackup").setExecutor((sender, command, label, args) -> {
            if (!sender.hasPermission("enhancedminecraft.backup")) return true;
            createBackup("manual", sender);
            return true;
        });
        getServer().getScheduler().runTaskTimer(this, () -> createBackup("auto", null), 36000L, 36000L);
        startupComplete = true;
        getLogger().info("\n\n---------------\nPlugin has started!\n---------------\n");
    }

    private boolean autosave() {
        boolean ok = smithProgress != null && smithProgress.save();
        ok = writePlayerData() && ok;
        ok = saveKingdoms() && ok;
        ok = (combat != null && combat.save()) && ok;
        return ok;
    }

    private void createBackup(String kind, CommandSender sender) {
        try {
            if (!startupComplete || !autosave() || !serverStatistics.sample()) throw new IOException("Data checkpoint failed; backup not created.");
            var snapshot = backups.create(kind);
            getLogger().info("Data backup created: " + snapshot.getFileName());
            if (sender != null) sender.sendMessage("Backup created: " + snapshot.getFileName());
            try {
                backups.daily(snapshot);
                backups.prune();
            } catch (IOException e) {
                getLogger().log(java.util.logging.Level.WARNING, "Backup saved, but daily copy or retention failed.", e);
            }
        } catch (Exception e) {
            getLogger().log(java.util.logging.Level.SEVERE, "EnhancedMinecraft backup failed.", e);
            if (sender != null) sender.sendMessage("Backup failed. Check the server console.");
        }
    }

    double professionXpMultiplier(Player player) { return 1 + statManager.getBonus(player, Stat.XP_GAIN); }

    private final File playerFile = new File(getDataFolder(), "players.yml");


    public void savePlayerData() {
        writePlayerData();
    }

    boolean writePlayerData() {
        if (!dataLoadedSuccessfully) {
            getLogger().warning("Cannot save player data because loading failed!");
            return false;
        }

        YamlConfiguration playerData = new YamlConfiguration();
        playerData.set("professionXpCurve", 2);
        playerData.createSection("players");

        for (UUID playerID : profiles.keySet()) {
            PlayerProfile profile = profiles.get(playerID);
            String path = "players." + playerID.toString() + ".";
            playerData.set(path + "profession", profile.profession.name());
            playerData.set(path + "level", profile.level);
            playerData.set(path + "xp", profile.xp);
            playerData.set(path + "farmerXpHundredths", profile.farmerXpHundredths);
            playerData.set(path + "skillToken", profile.skillToken);
            playerData.set(path + "minerTokenSchedule", 2);
            playerData.set(path + "skillResetAvailableAt", profile.skillResetAvailableAt);
            playerData.set(path + "minerStarterRewardClaimed", profile.minerStarterRewardClaimed);
            playerData.set(path + "traitsConfirmed", profile.traitsConfirmed);
            playerData.set(path + "traits", new java.util.ArrayList<>(profile.traits));
            ConfigurationSection skillSection = playerData.createSection(path + "skills");
            for (Map.Entry<String, Integer> entry : profile.skills.entrySet()) {
                skillSection.set(entry.getKey(), entry.getValue());
            }
        }

        try {
            SafeYaml.save(playerData, playerFile);
            return true;
        } catch (IOException e) {
            getLogger().warning("Unable to save file: " + e.getMessage());
            return false;
        }
    }

    void openCharacterMenu(Player player) { if (!isHellraiser(player.getUniqueId())) characterMenu.open(player); }
    void openProfessionSelection(Player player) { if (professionSelection != null) professionSelection.open(player); }
    void beginProfession(Player player, Profession profession) {
        if (!isHellraiser(player.getUniqueId()) && profiles.get(player.getUniqueId()) == null && ProfessionSelection.available(profession)) traitMenu.open(player, profession, null);
    }
    boolean sameKingdom(Player first, Player second) {
        if (kingdomManager == null) return false;
        Kingdom kingdom = kingdomManager.getKingdom(first.getUniqueId());
        return kingdom != null && kingdom == kingdomManager.getKingdom(second.getUniqueId());
    }

    int kingdomRank(Player player, KingdomUpgrade upgrade, boolean territoryOnly) {
        if (kingdomManager == null || isHellraiser(player.getUniqueId())) return 0;
        Kingdom k = kingdomManager.getKingdom(player.getUniqueId());
        if (k == null) return 0;
        if (territoryOnly && kingdomManager.getKingdomAtChunk(player.getWorld().getName(), player.getLocation().getBlockX() >> 4, player.getLocation().getBlockZ() >> 4) != k) return 0;
        return k.upgradeRank(upgrade);
    }

    void openTraits(Player player) {
        if (isHellraiser(player.getUniqueId())) return;
        PlayerProfile profile = profiles.get(player.getUniqueId());
        if (profile == null) {
            player.sendMessage(mm.deserialize("<yellow>Choose a profession with /class select first."));
            return;
        }
        traitMenu.open(player, profile.profession, profile);
    }

    void openSkillReset(Player player) {
        characterMenu.openSkillReset(player);
    }

    boolean hasTrait(Player player, String trait) {
        UUID id = player.getUniqueId();
        PlayerProfile profile = profiles.get(id);
        return profile != null && profile.traitsConfirmed && profile.traits.contains(trait) && !isHellraiser(id);
    }

    boolean confirmTraits(Player player, Profession profession, PlayerProfile expected, java.util.Set<String> selected) {
        UUID id = player.getUniqueId();
        if (isHellraiser(id) || !dataLoadedSuccessfully || profiles.get(id) != expected || !Traits.valid(selected)
                || (expected == null && !ProfessionSelection.available(profession))
                || (expected != null && (expected.traitsConfirmed || expected.profession != profession))) return false;
        PlayerProfile profile = expected == null ? new PlayerProfile(profession, 0) : expected;
        profile.traits.addAll(selected);
        profile.traitsConfirmed = true;
        profiles.put(id, profile);
        if (!writePlayerData()) {
            profile.traits.clear();
            profile.traitsConfirmed = false;
            if (expected == null) profiles.remove(id);
            return false;
        }
        statManager.refresh(player);
        return true;
    }

    boolean retireCharacter(Player player, PlayerProfile expected) {
        UUID id = player.getUniqueId();
        if (isHellraiser(id) || !dataLoadedSuccessfully || profiles.get(id) != expected) return false;
        profiles.remove(id);
        if (!writePlayerData()) {
            profiles.put(id, expected);
            return false;
        }
        statManager.clearCharacterModifiers(player);
        traitEffects.clearCharacterData(player);
        return true;
    }

    boolean resetSkills(Player player, PlayerProfile profile, PlayerProfile.SkillReset preview) {
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (isHellraiser(id) || !dataLoadedSuccessfully || profiles.get(id) != profile
                || now < profile.skillResetAvailableAt || !profile.previewSkillReset().equals(preview)) return false;

        int oldLevel = profile.level, oldXp = profile.xp, oldTokens = profile.skillToken;
        int oldFraction = profile.farmerXpHundredths;
        long oldCooldown = profile.skillResetAvailableAt;
        var oldSkills = new HashMap<>(profile.skills);
        profile.level = preview.level();
        profile.xp = preview.xp();
        profile.farmerXpHundredths = 0;
        profile.skillToken = preview.tokens();
        profile.skills.clear();
        profile.skillResetAvailableAt = now + java.time.Duration.ofDays(1).toMillis();
        if (!writePlayerData()) {
            profile.level = oldLevel;
            profile.xp = oldXp;
            profile.farmerXpHundredths = oldFraction;
            profile.skillToken = oldTokens;
            profile.skills.putAll(oldSkills);
            profile.skillResetAvailableAt = oldCooldown;
            return false;
        }
        if (profile.profession == Profession.MINER) caveExplorer.clear(player);
        statManager.refresh(player);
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
                    || level < 0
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
            savedProfile.farmerXpHundredths = Math.max(0, Math.min(99, players.getInt(playerID + ".farmerXpHundredths")));
            if (!playerData.contains("professionXpCurve")) savedProfile.convertLegacyXp();
            else if(playerData.getInt("professionXpCurve") == 1) {
                int oldStep = savedProfession == Profession.MINER ? 28 : savedProfession == Profession.BLACKSMITH ? 40 : 25;
                savedProfile.xp = (int)((long)xp * savedProfile.calculateRequiredXP() / ((level+2)*oldStep));
                if(savedProfession != Profession.MINER && savedProfession != Profession.BLACKSMITH) savedProfile.xp=xp;
            }
            String tokenPath = playerID + ".skillToken";
            String skillsPath = playerID + ".skills";
            if (!players.contains(tokenPath) && !players.contains(skillsPath)) {

                savedProfile.skillToken = Math.max(0, savedProfile.level);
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
            if (savedProfession == Profession.MINER) {
                savedProfile.minerStarterRewardClaimed = players.getBoolean(playerID + ".minerStarterRewardClaimed")
                        || savedProfile.getSkillLevel(MinerSkills.STARTER.id) > 0;
                if (players.getInt(playerID + ".minerTokenSchedule", 0) == 1) savedProfile.level = Math.min(savedProfile.maxLevel(), savedProfile.level + PlayerProfile.bonusTokensThrough(savedProfile.level));
                int refund = Math.min(5, savedProfile.getSkillLevel("mining_speed")) + Math.min(5, savedProfile.getSkillLevel("mining_fortune"));
                savedProfile.skills.remove("mining_speed");
                savedProfile.skills.remove("mining_fortune");
                refund += MinerSkills.refundObsoleteSkills(savedProfile);
                refund += MinerSkills.refundConflictingSpecializations(savedProfile);
                savedProfile.skillToken = (int) Math.min(Integer.MAX_VALUE, (long) savedProfile.skillToken + refund);
            }
            if (savedProfession == Profession.BLACKSMITH) {
                BlacksmithForge.migrateSkills(savedProfile);
                savedProfile.skillToken = Math.min(Math.max(savedProfile.skillToken, savedProfile.level - BlacksmithForge.spentPoints(savedProfile)), Math.max(0, savedProfile.maxLevel() - BlacksmithForge.spentPoints(savedProfile)));
            }
            if (savedProfession == Profession.FARMER) {
                FarmerCooking.migrateSkills(savedProfile);
                int spent = FarmerCooking.spentPoints(savedProfile);
                savedProfile.skillToken = Math.min(Math.max(savedProfile.skillToken, savedProfile.level - spent), Math.max(0, savedProfile.maxLevel() - spent));
            }
            savedProfile.skillResetAvailableAt = Math.max(0L, players.getLong(playerID + ".skillResetAvailableAt"));
            if (savedProfile.level >= savedProfile.maxLevel()) savedProfile.xp = 0;
            else {
                int carriedXP = savedProfile.xp;
                savedProfile.xp = 0;
                savedProfile.addXP(carriedXP);
            }
            String confirmedPath = playerID + ".traitsConfirmed";
            String traitsPath = playerID + ".traits";
            if (players.contains(confirmedPath) || players.contains(traitsPath)) {
                if (!players.isBoolean(confirmedPath) || !players.isList(traitsPath)) {
                    getLogger().warning("Invalid trait data: " + playerID);
                    return;
                }
                savedProfile.traitsConfirmed = players.getBoolean(confirmedPath);
                for (Object value : players.getList(traitsPath)) {
                    if (!(value instanceof String id) || Traits.find(id) == null || !savedProfile.traits.add(id)) {
                        getLogger().warning("Invalid trait ID: " + playerID);
                        return;
                    }
                }
                if ((!savedProfile.traitsConfirmed && !savedProfile.traits.isEmpty()) || !Traits.validSavedSelection(savedProfile.traits)) {
                    getLogger().warning("Invalid trait selection: " + playerID);
                    return;
                }
            }
            loadedProfiles.put(uuid, savedProfile);
        }
        profiles.clear();
        profiles.putAll(loadedProfiles);
        dataLoadedSuccessfully = true;
        getLogger().info("Player profiles loaded successfully!");
    }

    boolean canBreakKingdomBlock(Player player, org.bukkit.block.Block block) {
        Kingdom owner = kingdomManager.getKingdomAtChunk(block.getWorld().getName(), block.getX() >> 4, block.getZ() >> 4);
        return owner == null || !kingdomUpkeep.protectedLand(owner) || owner.hasPermission(player.getUniqueId(), KingdomPermission.BREAK_BLOCKS);
    }

    void awardProfessionXP(Player player, PlayerProfile profile, int amount) {
        awardProfessionXP(player,profile,amount,amount*100L);
    }

    void awardProfessionXP(Player player, PlayerProfile profile, int amount, long earnedHundredths) {
        if(profile.level>=profile.maxLevel() || earnedHundredths<=0) return;
        if(amount<=0) { progression.xpHundredths(player,profile.profession,earnedHundredths); return; }
        int oldLevel=profile.level, oldTokens=profile.skillToken;
        profile.addXP(amount);
        recordStat("professions.xp."+profile.profession.name(),amount);
        for(int level=oldLevel+1;level<=profile.level;level++)recordStat("professions.levelups."+profile.profession.name()+"_"+level,1);
        progression.xpHundredths(player,profile.profession,earnedHundredths);
        if(profile.level>oldLevel) { progression.level(player,profile.profession,oldLevel,profile.level,profile.skillToken-oldTokens,false); savePlayerData(); }
    }

    private boolean previewProgression(CommandSender sender, String[] args) {
        if(!(sender instanceof Player player)) { sender.sendMessage("Run this preview in game."); return true; }
        try {
            if(args.length==4 && args[2].equalsIgnoreCase("xp")) {
                int amount=Integer.parseInt(args[3]); if(amount<1 || amount>100000) throw new IllegalArgumentException();
                PlayerProfile profile=profiles.get(player.getUniqueId());
                progression.xp(player,profile==null?Profession.MINER:profile.profession,amount);
                return true;
            }
            if(args.length==4 && args[2].equalsIgnoreCase("sound")) {
                progression.previewSound(player,args[3].toLowerCase(Locale.ROOT));
                return true;
            }
            if((args.length==4 || args.length==5) && args[2].equalsIgnoreCase("levelsound")) {
                Profession profession=Profession.valueOf(args[3].toUpperCase(Locale.ROOT));
                int level=args.length==5?Integer.parseInt(args[4]):2;
                if(level<1 || level>PlayerProfile.maxLevel(profession)) throw new IllegalArgumentException();
                progression.levelSound(player,profession,level);
                return true;
            }
            if((args.length==5 || args.length==6) && args[2].equalsIgnoreCase("animation")) {
                Profession profession=Profession.valueOf(args[3].toUpperCase(Locale.ROOT));
                int level=args.length==6?Integer.parseInt(args[5]):2;
                if(level<1 || level>PlayerProfile.maxLevel(profession)) throw new IllegalArgumentException();
                progression.animation(player,profession,level,args[4].toLowerCase(Locale.ROOT));
                return true;
            }
            if(args.length==5 && args[2].equalsIgnoreCase("levelup")) {
                Profession profession=Profession.valueOf(args[3].toUpperCase(Locale.ROOT)); int level=Integer.parseInt(args[4]);
                if(level<1 || level>PlayerProfile.maxLevel(profession)) throw new IllegalArgumentException();
                progression.level(player,profession,level-1,level,PlayerProfile.tokensAtLevel(profession,level),true);
                return true;
            }
        } catch(IllegalArgumentException ignored) { }
        sender.sendMessage("/class admin test xp <amount> | levelup <profession> <1-max level>");
        sender.sendMessage("/class admin test sound <tap|chime|layered>");
        sender.sendMessage("/class admin test levelsound <profession> [level]");
        sender.sendMessage("/class admin test animation <profession> <ring|spiral|burst|aura|combined> [level]"); return true;
    }

    private boolean setMaxClass(CommandSender sender, String[] args) {
        if (args.length != 4) { sender.sendMessage("Usage: /class admin setclass <player> <miner|blacksmith|farmer>"); return true; }
        Player target = getServer().getPlayerExact(args[2]);
        if (target == null) { sender.sendMessage("Player must be online."); return true; }
        UUID id = target.getUniqueId();
        if (!dataLoadedSuccessfully || isHellraiser(id)) { sender.sendMessage("Target must not be a Hellraiser and player data must be loaded."); return true; }
        Profession profession;
        try { profession = Profession.valueOf(args[3].toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { sender.sendMessage("Choose miner, blacksmith or farmer."); return true; }
        if (!ProfessionSelection.available(profession)) { sender.sendMessage("Choose miner, blacksmith or farmer."); return true; }
        PlayerProfile old = profiles.get(id);
        PlayerProfile replacement = new PlayerProfile(profession, PlayerProfile.maxLevel(profession));
        replacement.skillToken = replacement.level;
        if (old != null) {
            replacement.traits.addAll(old.traits);
            replacement.traitsConfirmed = old.traitsConfirmed;
            replacement.minerStarterRewardClaimed = old.minerStarterRewardClaimed;
        } else replacement.traitsConfirmed = true;
        profiles.put(id, replacement);
        if (!writePlayerData()) {
            if (old == null) profiles.remove(id); else profiles.put(id, old);
            sender.sendMessage("Could not save character changes."); return true;
        }
        target.closeInventory();
        caveExplorer.clear(target);
        statManager.refresh(target);
        String result = target.getName() + " is now " + profession.name() + " level " + replacement.level + " with " + replacement.skillToken + " unspent skill points.";
        sender.sendMessage(result);
        if (!sender.equals(target)) target.sendMessage(result);
        return true;
    }

    private boolean classAdmin(CommandSender sender, String[] args) {
        if (!sender.isOp()) { sender.sendMessage("Only operators can use class admin commands."); return true; }
        if(args.length>=2 && args[1].equalsIgnoreCase("test")) return previewProgression(sender,args);
        if(args.length>=2 && args[1].equalsIgnoreCase("setclass")) return setMaxClass(sender,args);
        if (args.length != 4 || !List.of("tokens", "level", "xp").contains(args[1].toLowerCase(Locale.ROOT))) {
            sender.sendMessage("Usage: /class admin <tokens|level|xp> <player> <amount> or /class admin setclass <player> <profession>"); return true;
        }
        Player target = getServer().getPlayerExact(args[2]);
        if (target == null) { sender.sendMessage("Player must be online."); return true; }
        PlayerProfile profile = profiles.get(target.getUniqueId());
        if (profile == null || isHellraiser(target.getUniqueId())) { sender.sendMessage("Target needs an active normal character."); return true; }
        int amount;
        try { amount = Integer.parseInt(args[3]); } catch (NumberFormatException e) { sender.sendMessage("Enter a positive whole number."); return true; }
        if (amount < 0 || (amount == 0 && !args[1].equalsIgnoreCase("level"))) { sender.sendMessage("Enter a non-negative whole number."); return true; }
        int oldLevel = profile.level, oldXP = profile.xp, oldTokens = profile.skillToken;
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "tokens" -> {
                if (profile.profession == Profession.BLACKSMITH && (long) oldTokens + amount + BlacksmithForge.spentPoints(profile) > 15) { sender.sendMessage("Blacksmith has a 15 skill point cap."); return true; }
                if (profile.profession == Profession.FARMER && (long) oldTokens + amount + FarmerCooking.spentPoints(profile) > 20) { sender.sendMessage("Farmer has a 20 skill point cap."); return true; }
                if ((long) oldTokens + amount > Integer.MAX_VALUE - PlayerProfile.MAX_LEVEL) { sender.sendMessage("Too many tokens."); return true; }
                profile.skillToken += amount;
            }
            case "level" -> {
                if (amount < oldLevel || amount > profile.maxLevel()) { sender.sendMessage("Level must be between current level and " + profile.maxLevel() + "."); return true; }
                profile.skillToken = (int) Math.min(Integer.MAX_VALUE, (long) oldTokens + amount - oldLevel);
                profile.level = amount;
                if (profile.profession == Profession.BLACKSMITH) profile.skillToken = Math.min(profile.skillToken, Math.max(0, 15 - BlacksmithForge.spentPoints(profile)));
                if (profile.profession == Profession.FARMER) profile.skillToken = Math.min(profile.skillToken, Math.max(0, 20 - FarmerCooking.spentPoints(profile)));
                if (amount != oldLevel) profile.xp = 0;
            }
            case "xp" -> profile.addXP(amount);
        }
        if (!writePlayerData()) {
            profile.level = oldLevel; profile.xp = oldXP; profile.skillToken = oldTokens;
            sender.sendMessage("Could not save character changes."); return true;
        }
        statManager.refresh(target);
        if(args[1].equalsIgnoreCase("xp") && oldLevel<profile.maxLevel()) progression.xp(target,profile.profession,amount);
        if(profile.level>oldLevel) progression.level(target,profile.profession,oldLevel,profile.level,profile.skillToken-oldTokens,false);
        String result = target.getName() + ": level " + profile.level + ", XP " + profile.xp + ", skill tokens " + profile.skillToken;
        sender.sendMessage(result);
        if (!sender.equals(target)) target.sendMessage(result);
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {
        if (command.getName().equalsIgnoreCase("hellraiser")) {
            hellraiser.command(sender, args);
            return true;
        }
        if (command.getName().equalsIgnoreCase("class") && args.length > 0 && args[0].equalsIgnoreCase("admin")) return classAdmin(sender, args);
        if (!(sender instanceof Player player)) {
            sender.sendMessage(mm.deserialize("<red>Only players can use this command!"));
            return true;
        }
        if (command.getName().equalsIgnoreCase("kingdom")) {
            kingdomMenu.command(player, args);
            return true;
        }
        UUID playerID = player.getUniqueId();
        if (isHellraiser(playerID)) {
            player.sendMessage(mm.deserialize("<dark_red>Hellraiser <gray>| 20 hearts | No traits or profession abilities"));
            return true;
        }
        PlayerProfile profile = profiles.get(playerID);
        if (args.length == 0) {
            characterMenu.open(player);
        } else if (args.length == 1 && args[0].equalsIgnoreCase("traits")) {
            openTraits(player);
        } else if (args.length == 1 && args[0].equalsIgnoreCase("combat")) {
            combat.open(player);
        } else if (args.length == 1 && args[0].equalsIgnoreCase("stats")) {
            if (profile == null) {
                player.sendMessage(mm.deserialize("<red>You do not have a profile yet!"));
                return true;
            }
            StringBuilder message=new StringBuilder("<gold>-----Profession Statistics-----\n"
                    + "<gray>Profession: <aqua>" + profile.profession
                    + "\n<gray>Level: <green>" + profile.level
                    + "\n<gray>XP: <yellow>" + (profile.level >= profile.maxLevel() ? "MAX" : profile.xp + "/" + profile.calculateRequiredXP())
                    + "\n<gray>Skill points: <white>" + profile.skillToken);
            for(Stat stat:Stat.values()) {
                String line=statManager.displayBonus(player,stat);
                if(!line.isEmpty()) message.append("\n").append(line);
            }
            player.sendMessage(mm.deserialize(message.toString()));
        } else if (args.length == 1 && args[0].equalsIgnoreCase("skills")) {
            if (profile == null) {
                player.sendMessage(mm.deserialize("<red>You do not have a profile yet!"));
                return true;
            }
            if (profile.profession == Profession.MINER) {
                minerSkillTree.open(player, profile);
            } else if (profile.profession == Profession.BLACKSMITH) {
                blacksmith.openTree(player);
            } else if (profile.profession == Profession.FARMER) {
                farmerCooking.openTree(player);
            } else {
                player.sendMessage(mm.deserialize("<gray>Your skill tree is not implemented yet."));
            }

        } else if (args[0].equalsIgnoreCase("select")) {
            if (profile == null) openProfessionSelection(player);
            else player.sendMessage(mm.deserialize("<red>You cannot change your profile!"));

        } else {
            sender.sendMessage(mm.deserialize("<red>Unknown argument!"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command,
                                      String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("hellraiser")) return hellraiser.complete(sender, args);
        if (command.getName().equalsIgnoreCase("kingdom")) {
            if (args.length == 1 && sender instanceof Player player) {
                Kingdom kingdom = kingdomManager.getKingdom(player.getUniqueId());
                List<String> options = new java.util.ArrayList<>(List.of("map", "borders"));
                if (kingdom == null) options.addAll(List.of("create", "accept"));
                else {
                    UUID id = player.getUniqueId();
                    if (kingdom.getKing().equals(id)) options.addAll(List.of("unclaimall", "role", "disband")); else options.add("leave");
                    if (kingdom.hasPermission(id, KingdomPermission.CLAIM_TERRITORY)) options.add("claim");
                    if (kingdom.hasPermission(id, KingdomPermission.UNCLAIM_TERRITORY)) options.add("unclaim");
                    if (kingdom.hasPermission(id, KingdomPermission.CHANGE_NAME)) options.add("rename");
                    if (kingdom.hasPermission(id, KingdomPermission.CHANGE_TAG)) options.add("tag");
                    if (kingdom.hasPermission(id, KingdomPermission.INVITE_MEMBERS)) options.add("invite");
                }
                return options.stream().filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("map")) return List.of("once").stream().filter(v -> v.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if (args.length == 2 && args[0].equalsIgnoreCase("role") && sender instanceof Player player) {
                Kingdom k = kingdomManager.getKingdom(player.getUniqueId());
                if (k != null && k.getKing().equals(player.getUniqueId())) return List.of("create", "rename").stream().filter(v -> v.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("unclaimall") && sender instanceof Player player) {
                Kingdom kingdom = kingdomManager.getKingdom(player.getUniqueId());
                if (kingdom != null && kingdom.getKing().equals(player.getUniqueId()) && "confirm".startsWith(args[1].toLowerCase(Locale.ROOT))) return List.of("confirm");
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("invite") && sender instanceof Player player) {
                Kingdom kingdom = kingdomManager.getKingdom(player.getUniqueId());
                if (kingdom != null && kingdom.hasPermission(player.getUniqueId(), KingdomPermission.INVITE_MEMBERS)) return getServer().getOnlinePlayers().stream().filter(target -> kingdomManager.getKingdom(target.getUniqueId()) == null).map(Player::getName).filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            }
            return List.of();
        }
        if (args.length == 1) {
            return sender.isOp() ? List.of("select", "stats", "skills", "traits", "combat", "admin") : List.of("select", "stats", "skills", "traits", "combat");
        } else if (sender.isOp() && args.length > 0 && args[0].equalsIgnoreCase("admin")) {
            if (args.length == 2) return List.of("tokens", "level", "xp", "test", "setclass").stream().filter(v -> v.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length>=3 && args[1].equalsIgnoreCase("test")) {
                String test=args[2].toLowerCase(Locale.ROOT);
                List<String> choices=List.of();
                if(args.length==3) choices=List.of("xp","levelup","sound","levelsound","animation");
                else if(args.length==4) choices=switch(test) {
                    case "xp" -> List.of("5","15","50","100","200");
                    case "sound" -> List.of("tap","chime","layered");
                    case "levelup","levelsound","animation" -> List.of("miner","blacksmith","farmer","warrior");
                    default -> List.of();
                };
                else if(args.length==5 && test.equals("animation")) choices=List.of("ring","spiral","burst","aura","combined");
                else if((args.length==5 && (test.equals("levelup")||test.equals("levelsound")))||(args.length==6 && test.equals("animation"))) choices=List.of("1","5","10","15","20","25");
                return choices.stream().filter(v->v.startsWith(args[args.length-1].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 4 && args[1].equalsIgnoreCase("setclass")) return List.of("miner", "blacksmith", "farmer").stream().filter(v -> v.startsWith(args[3].toLowerCase(Locale.ROOT))).toList();
            if (args.length == 3) return getServer().getOnlinePlayers().stream().map(Player::getName).filter(v -> v.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
        } else if (args.length == 2 && args[0].equalsIgnoreCase("select")) {
            return List.of();
        }
        return List.of();

    }

    boolean saveKingdoms() {
        if (!kingdomsLoaded) return false;
        try {
            kingdomStorage.save(kingdomManager);
            return true;
        } catch (Exception e) {
            getLogger().severe("Could not save kingdoms: " + e.getMessage());
            return false;
        }
    }

    void refreshKingdomDisplay() {
        for (Player player : getServer().getOnlinePlayers()) {
            Kingdom kingdom = kingdomManager.getKingdom(player.getUniqueId());
            String tag = kingdom == null ? null : kingdom.getTag();
            var display = tag == null ? net.kyori.adventure.text.Component.text(player.getName()) : net.kyori.adventure.text.Component.text("[" + tag + "] ", kingdom.textColor()).append(net.kyori.adventure.text.Component.text(player.getName(), net.kyori.adventure.text.format.NamedTextColor.WHITE));
            player.displayName(display);
            player.playerListName(display);
        }
    }

    private String formatPercent(double fraction) {
        return String.format(Locale.ROOT, "%+.1f%%", fraction * 100);
    }

    @Override
    public void onDisable() {
        if (!startupComplete) return;
        if(smithProgress!=null) smithProgress.save();
        if (combat != null) combat.shutdown();
        if (forgeStation != null) forgeStation.shutdown();
        if (farmerCooking != null) farmerCooking.shutdown();
        if (cookingTests != null) cookingTests.shutdown();
        if (blacksmith != null) blacksmith.shutdown();
        if (minerAbilities != null) minerAbilities.shutdown();
        if (caveExplorer != null) caveExplorer.shutdown();
        if (kingdomProjects != null) kingdomProjects.shutdown();
        if(horseRoads!=null)horseRoads.shutdown();
        if (hellraiser != null) hellraiser.shutdown();
        if (kingdomUpkeep != null) kingdomUpkeep.tick();
        if (statManager != null) {
            getServer().getOnlinePlayers().forEach(statManager::clearAppliedModifiers);
        }
        savePlayerData();
        if(kingdomsLoaded) saveKingdoms();
        if(serverStatistics!=null)serverStatistics.sample();
        getLogger().info("Plugin has stopped!");
    }

}
