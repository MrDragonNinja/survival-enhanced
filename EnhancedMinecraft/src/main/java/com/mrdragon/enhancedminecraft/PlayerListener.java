package com.mrdragon.enhancedminecraft;

import org.bukkit.GameMode;
import org.bukkit.Location;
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

    private final Set<Location> placedOres = new HashSet<>();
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
            player.sendMessage("You do not have a profile yet!\n" +
                    "Select profile with '/class select [miner/farmer/warrior]'");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (ORE_DROPS.containsKey(event.getBlockPlaced().getType())) {
            placedOres.add(event.getBlockPlaced().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakBlock(BlockBreakEvent event) {
        Location blockLocation = event.getBlock().getLocation();
        Player player = event.getPlayer();
        OreBreak key = new OreBreak(player.getUniqueId(), blockLocation);
        naturalOreBreaks.remove(key);
        if (placedOres.remove(blockLocation)) return;
        if (((EnhancedMinecraft) plugin).isHellraiser(player.getUniqueId())) return;

        PlayerProfile profile = profiles.get(player.getUniqueId());
        Material blockType = event.getBlock().getType();


        if (ORE_DROPS.containsKey(blockType) && event.isDropItems()
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && statManager.getBonus(player, Stat.MINING_FORTUNE) > 0) {
            naturalOreBreaks.add(key);
            plugin.getServer().getScheduler().runTask(plugin, () -> naturalOreBreaks.remove(key));
        }

        int earnedXP = switch (blockType) {
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE -> 20;
            case IRON_ORE, DEEPSLATE_IRON_ORE -> 10;
            case COAL_ORE, DEEPSLATE_COAL_ORE -> 5;
            default -> 0;
        };

        if (earnedXP > 0 && profile != null && profile.profession == Profession.MINER && player.getGameMode() == GameMode.SURVIVAL && event.isDropItems() && profile.level < PlayerProfile.MAX_LEVEL) {
            double adjusted = earnedXP * (1 + statManager.getBonus(player, Stat.XP_GAIN));
            earnedXP = (int) Math.floor(adjusted);
            if (Math.random() < adjusted - earnedXP) earnedXP++;
            int pastLevel = profile.level;
            player.sendMessage("Earned +" + earnedXP + " XP!");
            profile.addXP(earnedXP);
            if (profile.level > pastLevel) {
                player.sendMessage("Level up! You are now Miner level " + profile.level);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOreDrop(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        OreBreak key = new OreBreak(player.getUniqueId(), event.getBlockState().getLocation());
        if (!naturalOreBreaks.remove(key)) return;
        Material expectedDrop = ORE_DROPS.get(event.getBlockState().getType());
        if (expectedDrop == null) return;

        double chance = statManager.getBonus(player, Stat.MINING_FORTUNE);
        if (ThreadLocalRandom.current().nextDouble() >= chance) return;


        for (Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            if (stack.getType() == expectedDrop) {
                stack.setAmount(Math.min(stack.getMaxStackSize(), stack.getAmount() * 2));
                item.setItemStack(stack);
            }
        }
    }
}
