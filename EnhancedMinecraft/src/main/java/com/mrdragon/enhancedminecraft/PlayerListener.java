package com.mrdragon.enhancedminecraft;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class PlayerListener implements Listener {
    private final HashMap<UUID, PlayerProfile> profiles;
    private final StatManager statManager;
    private final JavaPlugin plugin;

    public PlayerListener(HashMap<UUID, PlayerProfile> profiles, StatManager statManager, JavaPlugin plugin) {
        this.profiles = profiles;
        this.statManager = statManager;
        this.plugin = plugin;
    }

    private NamespacedKey placedOreKey(Block block) {
        return new NamespacedKey(plugin, "placed_ore/" + (block.getX() & 15) + "/" + block.getY() + "/" + (block.getZ() & 15));
    }

    private void markPlacedOre(Block block) {
        block.getChunk().getPersistentDataContainer().set(placedOreKey(block), PersistentDataType.BYTE, (byte) 1);
    }

    private boolean removePlacedOre(Block block) {
        var data = block.getChunk().getPersistentDataContainer();
        NamespacedKey key = placedOreKey(block);
        boolean placed = data.has(key, PersistentDataType.BYTE);
        if (placed) data.remove(key);
        return placed;
    }
    private record OreBreak(UUID playerID, Location location) {}
    private final Set<OreBreak> naturalOreBreaks = new HashSet<>();


    private static final Map<Material, Material> ORE_DROPS = Map.ofEntries(
            Map.entry(Material.DIAMOND_ORE, Material.DIAMOND),
            Map.entry(Material.DEEPSLATE_DIAMOND_ORE, Material.DIAMOND),
            Map.entry(Material.IRON_ORE, Material.RAW_IRON),
            Map.entry(Material.DEEPSLATE_IRON_ORE, Material.RAW_IRON),
            Map.entry(Material.COAL_ORE, Material.COAL),
            Map.entry(Material.DEEPSLATE_COAL_ORE, Material.COAL),
            Map.entry(Material.COPPER_ORE, Material.RAW_COPPER),
            Map.entry(Material.DEEPSLATE_COPPER_ORE, Material.RAW_COPPER),
            Map.entry(Material.GOLD_ORE, Material.RAW_GOLD),
            Map.entry(Material.DEEPSLATE_GOLD_ORE, Material.RAW_GOLD),
            Map.entry(Material.EMERALD_ORE, Material.EMERALD),
            Map.entry(Material.DEEPSLATE_EMERALD_ORE, Material.EMERALD),
            Map.entry(Material.REDSTONE_ORE, Material.REDSTONE),
            Map.entry(Material.DEEPSLATE_REDSTONE_ORE, Material.REDSTONE),
            Map.entry(Material.LAPIS_ORE, Material.LAPIS_LAZULI),
            Map.entry(Material.DEEPSLATE_LAPIS_ORE, Material.LAPIS_LAZULI),
            Map.entry(Material.NETHER_QUARTZ_ORE, Material.QUARTZ),
            Map.entry(Material.NETHER_GOLD_ORE, Material.GOLD_NUGGET)
    );

    static boolean isOre(Material material) {
        return ORE_DROPS.containsKey(material) || material == Material.ANCIENT_DEBRIS;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickaxeDamage(org.bukkit.event.player.PlayerItemDamageEvent event) {
        if (!event.getItem().getType().name().endsWith("_PICKAXE")) return;
        double chance = statManager.getBonus(event.getPlayer(), Stat.PICKAXE_DURABILITY);
        if (chance <= 0) return;
        int remaining = event.getDamage();
        for (int i = 0; i < event.getDamage(); i++) {
            if (ThreadLocalRandom.current().nextDouble() < chance) remaining--;
        }
        if (remaining == 0) event.setCancelled(true);
        else event.setDamage(remaining);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        statManager.refresh(player);
        if (!((EnhancedMinecraft) plugin).isHellraiser(player.getUniqueId()) && !profiles.containsKey(player.getUniqueId())) {
            player.sendMessage(net.kyori.adventure.text.Component.text("Welcome!", net.kyori.adventure.text.format.NamedTextColor.GOLD));
            player.sendMessage("Use /class to choose your profession (Miner, Farmer or Blacksmith).");
            player.sendMessage("Use /kingdom to create or join a kingdom, and /help to see how things work.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (isOre(event.getBlockPlaced().getType())) {
            markPlacedOre(event.getBlockPlaced());
        } else {
            removePlacedOre(event.getBlockPlaced());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakBlock(BlockBreakEvent event) {
        Location blockLocation = event.getBlock().getLocation();
        Player player = event.getPlayer();
        OreBreak key = new OreBreak(player.getUniqueId(), blockLocation);
        naturalOreBreaks.remove(key);
        if (removePlacedOre(event.getBlock())) return;
        if (((EnhancedMinecraft) plugin).isHellraiser(player.getUniqueId())) return;

        PlayerProfile profile = profiles.get(player.getUniqueId());
        Material blockType = event.getBlock().getType();


        if (ORE_DROPS.containsKey(blockType) && event.isDropItems()
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && (statManager.getBonus(player, Stat.MINING_FORTUNE) > 0 || statManager.getBonus(player, Stat.TRIPLE_ORE_CHANCE) > 0 || statManager.getBonus(player, Stat.QUADRUPLE_ORE_CHANCE) > 0)) {
            naturalOreBreaks.add(key);
            plugin.getServer().getScheduler().runTask(plugin, () -> naturalOreBreaks.remove(key));
        }

        if (isOre(blockType) && profile != null && profile.profession == Profession.MINER
                && player.getGameMode() == GameMode.SURVIVAL && event.isDropItems()
                && event.getBlock().isPreferredTool(player.getInventory().getItemInMainHand())
                && profile.level < profile.maxLevel()) {
            boolean excavated = ((EnhancedMinecraft)plugin).minerAbilities.excavating(player, event.getBlock());
            double adjusted = oreXp(blockType, profile, event.getBlock().getY(), excavated)
                    * (1 + statManager.getBonus(player, Stat.XP_GAIN));
            int earnedXP = (int)Math.floor(adjusted);
            if (Math.random() < adjusted - earnedXP) earnedXP++;
            ((EnhancedMinecraft)plugin).awardProfessionXP(player,profile,earnedXP);
        }
    }

    static double oreXp(Material type, PlayerProfile profile, int y, boolean excavated) {
        String key = type.name().replace("DEEPSLATE_", "").replace("_ORE", "")
                .toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        double xp = Balance.get("miner.ore-xp." + key);
        if (excavated) return xp * Balance.percent("miner.excavated-xp-percent");
        if (y < 0 && profile.getSkillLevel(MinerSkills.CAVE_AGILITY.id) > 0)
            xp *= 1 + Balance.percent("miner.cave-xp-percent");
        return xp;
    }

    static int oreMultiplier(double twice, double triple, double quadruple) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double roll = random.nextDouble();
        if (roll < quadruple) return 4;
        if (roll < quadruple + triple) return 3;
        if (roll < quadruple + triple + twice) return 2;
        return 1;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOreDrop(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        OreBreak key = new OreBreak(player.getUniqueId(), event.getBlockState().getLocation());
        if (!naturalOreBreaks.remove(key)) return;
        Material expectedDrop = ORE_DROPS.get(event.getBlockState().getType());
        if (expectedDrop == null) return;

        int multiplier = oreMultiplier(statManager.getBonus(player, Stat.MINING_FORTUNE),
                statManager.getBonus(player, Stat.TRIPLE_ORE_CHANCE), statManager.getBonus(player, Stat.QUADRUPLE_ORE_CHANCE));
        if (multiplier == 1) return;


        for (Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            if (stack.getType() == expectedDrop) {
                ((EnhancedMinecraft)plugin).recordStat("resources.bonus."+expectedDrop.name(),multiplier-1);
                int total = stack.getAmount() + multiplier - 1;
                stack.setAmount(Math.min(stack.getMaxStackSize(), total));
                item.setItemStack(stack);
                int extra = total - stack.getAmount();
                while (extra > 0) {
                    ItemStack overflow = stack.clone();
                    overflow.setAmount(Math.min(extra, stack.getMaxStackSize()));
                    item.getWorld().dropItem(item.getLocation(), overflow);
                    extra -= overflow.getAmount();
                }
                break;
            }
        }
    }
}
