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

    private boolean protectedBlock(org.bukkit.block.Block block) {
        Kingdom k = kingdomManager.getKingdomAtChunk(block.getWorld().getName(), block.getX() >> 4, block.getZ() >> 4);
        return k != null && upkeep.protectedLand(k);
    }

    @EventHandler(ignoreCancelled = true, priority = org.bukkit.event.EventPriority.HIGHEST)
    public void onExplosion(org.bukkit.event.entity.EntityExplodeEvent event) {
        if (event.getEntity() instanceof org.bukkit.entity.TNTPrimed || event.getEntity() instanceof org.bukkit.entity.minecart.ExplosiveMinecart || event.getEntity() instanceof org.bukkit.entity.Creeper) {
            event.blockList().removeIf(this::protectedBlock);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(org.bukkit.event.block.BlockBurnEvent event) {
        if (protectedBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(org.bukkit.event.block.BlockIgniteEvent event) {
        if (protectedBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFireSpread(org.bukkit.event.block.BlockSpreadEvent event) {
        if ((event.getNewState().getType() == org.bukkit.Material.FIRE || event.getNewState().getType() == org.bukkit.Material.SOUL_FIRE) && protectedBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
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
        if (event instanceof org.bukkit.event.block.BlockMultiPlaceEvent multi) {
            for (var state : multi.getReplacedBlockStates()) {
                Kingdom owner = kingdomManager.getKingdomAtChunk(state.getWorld().getName(), state.getX() >> 4, state.getZ() >> 4);
                if (owner != null && upkeep.protectedLand(owner) && !owner.hasPermission(event.getPlayer().getUniqueId(), KingdomPermission.PLACE_BLOCKS)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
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