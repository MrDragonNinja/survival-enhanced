package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.StructureGrowEvent;

public class CropGrowthListener implements Listener {
    private final KingdomManager manager;
    private final Set<Location> fertilized = new HashSet<>();
    private int fertilizerTick = Integer.MIN_VALUE;
    CropGrowthListener(KingdomManager manager){this.manager=manager;}

    private void checkTick(){int now=Bukkit.getCurrentTick();if(now!=fertilizerTick){fertilized.clear();fertilizerTick=now;}}
    private void mark(Block b){checkTick();fertilized.add(b.getLocation());}
    private boolean fertilized(Block b){checkTick();for(Location l:fertilized)if(l.getWorld().equals(b.getWorld())&&Math.abs(l.getBlockX()-b.getX())<=4&&Math.abs(l.getBlockY()-b.getY())<=4&&Math.abs(l.getBlockZ()-b.getZ())<=4)return true;return false;}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void fertilize(PlayerInteractEvent e){if(e.getAction()==Action.RIGHT_CLICK_BLOCK&&e.getItem()!=null&&e.getItem().getType()==Material.BONE_MEAL&&e.getClickedBlock()!=null)mark(e.getClickedBlock());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void dispense(BlockDispenseEvent e){if(e.getItem().getType()==Material.BONE_MEAL&&e.getBlock().getBlockData() instanceof org.bukkit.block.data.Directional d)mark(e.getBlock().getRelative(d.getFacing()));}
    private boolean plant(Material m){String n=m.name();return Tag.SAPLINGS.isTagged(m)||n.endsWith("_STEM")||n.endsWith("_VINES")||n.endsWith("_VINES_PLANT")||n.endsWith("_MUSHROOM")||n.endsWith("_FUNGUS")||n.endsWith("_BUSH")||switch(n){case "WHEAT","CARROTS","POTATOES","BEETROOTS","NETHER_WART","PUMPKIN","MELON","SUGAR_CANE","CACTUS","BAMBOO","BAMBOO_SAPLING","KELP","KELP_PLANT","COCOA","VINE","GLOW_LICHEN","CHORUS_FLOWER","CHORUS_PLANT","CAVE_VINES","CAVE_VINES_PLANT","GRASS_BLOCK","MYCELIUM","MOSS_BLOCK","PALE_MOSS_BLOCK","PALE_HANGING_MOSS","BIG_DRIPLEAF","SMALL_DRIPLEAF","SEA_PICKLE","SEAGRASS","TALL_SEAGRASS","TORCHFLOWER","TORCHFLOWER_CROP","PITCHER_CROP","PITCHER_PLANT","PINK_PETALS","WILDFLOWERS","FIREFLY_BUSH","CACTUS_FLOWER"->true;default->false;};}
    private boolean slow(Block b){double chance=.5;Kingdom k=manager.getKingdomAtChunk(b.getWorld().getName(),b.getX()>>4,b.getZ()>>4);if(k!=null)chance=Math.min(1,chance*(1+.05*k.upgradeRank(KingdomUpgrade.GRANARY)));return Math.random()>=chance;}
    @EventHandler(ignoreCancelled=true)
    public void grow(BlockGrowEvent e){Block b=e.getBlock();Material m=e.getNewState().getType();boolean age=e.getNewState().getBlockData() instanceof Ageable&&!m.name().endsWith("EGG");if((age||plant(m)||plant(b.getType()))&&!fertilized(b)&&slow(b))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true)
    public void spread(BlockSpreadEvent e){if(plant(e.getNewState().getType())&&!fertilized(e.getBlock())&&slow(e.getBlock()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true)
    public void structure(StructureGrowEvent e){if(!e.isFromBonemeal()&&!fertilized(e.getLocation().getBlock())&&slow(e.getLocation().getBlock()))e.setCancelled(true);}
}
