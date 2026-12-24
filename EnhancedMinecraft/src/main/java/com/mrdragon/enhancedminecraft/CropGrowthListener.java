package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockGrowEvent;

public class CropGrowthListener implements Listener {
    private final KingdomManager manager;
    CropGrowthListener(KingdomManager manager){this.manager=manager;}

    @EventHandler
    public void onCropGrowth(BlockGrowEvent event) {
        Block block = event.getBlock();
        String biome = block.getBiome().getKey().getKey();

        double growthChance;

        if (block.getType() == Material.WHEAT) {
            if (biome.equals("plains")) {
                growthChance = 0.5;
            } else {
                growthChance = 0.1;
            }
        } else if (block.getType() == Material.POTATOES) {
            if (biome.equals("taiga")) {
                growthChance = 0.5;
            } else {
                growthChance = 0.1;
            }
        } else if (block.getType() == Material.CARROTS){
            if (biome.equals("forest")) {
                growthChance = 0.5;
            } else {
                growthChance = 0.1;
            }
        } else if (block.getType() == Material.MELON_STEM || block.getType() == Material.PUMPKIN_STEM) {
            if (biome.equals("meadow")) {
                growthChance = 0.5;
            } else {
                growthChance = 0.1;
            }
        } else {
            return;
        }

        Kingdom k=manager.getKingdomAtChunk(block.getWorld().getName(),block.getX()>>4,block.getZ()>>4);
        if(k!=null) growthChance=Math.min(1,growthChance*(1+0.05*k.upgradeRank(KingdomUpgrade.GRANARY)));
        if (Math.random() > growthChance) {
            event.setCancelled(true);
        }
    }
}
