package com.mrdragon.enhancedminecraft;

import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.Material;
import java.util.HashMap;
import java.util.UUID;

public class PlayerListener implements Listener {
    HashMap<UUID, PlayerProfile> profiles;
    public PlayerListener(HashMap<UUID, PlayerProfile> playerProfiles) {
        profiles = playerProfiles;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerID = player.getUniqueId();
        if (!profiles.containsKey(playerID)) {
            player.sendMessage("You do not have a profile yet!\n" +
                    "Select profile with '/class select [miner/farmer/warrior]'");
        }

    }

    @EventHandler
    public void onBreakBlock(BlockBreakEvent event) {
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