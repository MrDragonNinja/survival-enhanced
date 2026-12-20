package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockGrowEvent;

public class CropGrowthListener implements Listener {

    @EventHandler
    public void onCropGrowth(BlockGrowEvent event) {
        Block block = event.getBlock();
        String biome = block.getBiome().getKey().getKey();

        double growthChance; // 1.0 - 0.0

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

        if (Math.random() > growthChance) {
            event.setCancelled(true);
        }
    }
}
