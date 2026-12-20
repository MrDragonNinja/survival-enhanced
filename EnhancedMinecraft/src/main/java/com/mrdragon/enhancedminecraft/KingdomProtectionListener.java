package com.mrdragon.enhancedminecraft;

import org.bukkit.Chunk;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;

public class KingdomProtectionListener implements Listener {

    private final KingdomManager kingdomManager;

    public KingdomProtectionListener(KingdomManager kingdomManager) {
        this.kingdomManager = kingdomManager;
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Chunk chunk = event.getBlock().getChunk();

        Kingdom kingdom = kingdomManager.getKingdomAtChunk(
                chunk.getWorld().getName(),
                chunk.getX(),
                chunk.getZ()
        );

        if (kingdom == null) {
            return;
        }

        if (!kingdom.getMembers().contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        Chunk chunk = event.getBlock().getChunk();

        Kingdom kingdom = kingdomManager.getKingdomAtChunk(
                chunk.getWorld().getName(),
                chunk.getX(),
                chunk.getZ()
        );

        if (kingdom == null) {
            return;
        }

        if (!kingdom.getMembers().contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }
}