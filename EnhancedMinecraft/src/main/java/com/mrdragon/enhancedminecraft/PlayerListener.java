package com.mrdragon.enhancedminecraft;

import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.Material;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.HashSet;
import org.bukkit.Location;
import org.bukkit.event.block.BlockPlaceEvent;

public class PlayerListener implements Listener {
    HashMap<UUID, PlayerProfile> profiles;
    public PlayerListener(HashMap<UUID, PlayerProfile> playerProfiles) {
        profiles = playerProfiles;
    }

    private final HashSet<Location> placedOres = new HashSet<>();
    private static final List<Material> ACCEPTED_BLOCKS = List.of(
            Material.DIAMOND_ORE,
            Material.DEEPSLATE_DIAMOND_ORE,
            Material.IRON_ORE,
            Material.DEEPSLATE_IRON_ORE,
            Material.COAL_ORE,
            Material.DEEPSLATE_COAL_ORE
    );

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerID = player.getUniqueId();
        if (!profiles.containsKey(playerID)) {
            player.sendMessage("You do not have a profile yet!\n" +
                    "Select profile with '/class select [miner/farmer/warrior]'");
        }

    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Material blockType = event.getBlock().getType();
        if (ACCEPTED_BLOCKS.contains(blockType)) {
            placedOres.add(event.getBlockPlaced().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakBlock(BlockBreakEvent event) {
        Location blockLocation = event.getBlock().getLocation();
        if (placedOres.contains(blockLocation)) {
            placedOres.remove(blockLocation);
            return;
        }

        Player player = event.getPlayer();
        UUID playerID = player.getUniqueId();
        PlayerProfile profile = profiles.get(playerID);
        Material blockType = event.getBlock().getType();

        int earnedXP = switch (blockType) {
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE -> 20;
            case IRON_ORE, DEEPSLATE_IRON_ORE -> 10;
            case COAL_ORE, DEEPSLATE_COAL_ORE -> 5;
            default -> 0;
        };


        if (earnedXP > 0 && profile != null && profile.profession == Profession.MINER) {
            int pastLevel = profile.level;
            player.sendMessage("Earned +" + earnedXP + " XP!");
            profile.addXP(earnedXP);
            if (profile.level > pastLevel) {
                player.sendMessage("Level up! You are now Miner level " + profile.level);
            }
        }

    }
}