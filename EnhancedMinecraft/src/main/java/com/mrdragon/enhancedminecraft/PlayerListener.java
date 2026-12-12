package com.mrdragon.enhancedminecraft;

import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.Material;

public class PlayerListener implements Listener {

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        player.sendMessage("Hello, " + player.getName() + "!");
    }

    @EventHandler
    public void onBreakBlock(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Material blockType = event.getBlock().getType();

        switch (blockType) {
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE -> player.sendMessage("You earned 20 XP!");
            case IRON_ORE, DEEPSLATE_IRON_ORE -> player.sendMessage("You earned 10 XP!");
            case COAL_ORE, DEEPSLATE_COAL_ORE -> player.sendMessage("You earned 5 XP!");
            default -> {}
        }
    }
}