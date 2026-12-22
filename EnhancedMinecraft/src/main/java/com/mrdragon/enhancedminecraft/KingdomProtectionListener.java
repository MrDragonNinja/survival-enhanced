package com.mrdragon.enhancedminecraft;

import org.bukkit.Chunk;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;

public class KingdomProtectionListener implements Listener {

    private final KingdomManager kingdomManager;
    private final KingdomUpkeep upkeep;

    public KingdomProtectionListener(KingdomManager kingdomManager, KingdomUpkeep upkeep) {
        this.kingdomManager = kingdomManager;
        this.upkeep = upkeep;
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Chunk chunk = event.getBlock().getChunk();

        Kingdom kingdom = kingdomManager.getKingdomAtChunk(
                chunk.getWorld().getName(),
                chunk.getX(),
                chunk.getZ()
        );

        if (kingdom == null || !upkeep.protectedLand(kingdom)) {
            return;
        }

        if (!kingdom.hasPermission(event.getPlayer().getUniqueId(), KingdomPermission.BREAK_BLOCKS)) {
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

        if (kingdom == null || !upkeep.protectedLand(kingdom)) {
            return;
        }

        if (!kingdom.hasPermission(event.getPlayer().getUniqueId(), KingdomPermission.PLACE_BLOCKS)) {
            event.setCancelled(true);
        }
    }
}