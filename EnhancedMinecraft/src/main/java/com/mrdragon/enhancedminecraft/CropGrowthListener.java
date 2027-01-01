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
    private final EnhancedMinecraft plugin;
    private final KingdomManager manager;
    private final Set<Location> vanillaMeal = new HashSet<>();
    private int mealTick = Integer.MIN_VALUE;
    CropGrowthListener(EnhancedMinecraft plugin,KingdomManager manager){this.plugin=plugin;this.manager=manager;}
    private boolean crop(Material type){return switch(type){case WHEAT,CARROTS,POTATOES,BEETROOTS,NETHER_WART,COCOA,SWEET_BERRY_BUSH,PUMPKIN_STEM,MELON_STEM,TORCHFLOWER_CROP,PITCHER_CROP->true;default->false;};}
    private NamespacedKey key(Block b){return new NamespacedKey(plugin,"fertilizer/"+(b.getX()&15)+"/"+b.getY()+"/"+(b.getZ()&15));}
    private boolean fertilized(Block b){return b.getType().name().equals(b.getChunk().getPersistentDataContainer().get(key(b),org.bukkit.persistence.PersistentDataType.STRING));}
    private void clear(Block b){b.getChunk().getPersistentDataContainer().remove(key(b));}
    private void mark(Block b){b.getChunk().getPersistentDataContainer().set(key(b),org.bukkit.persistence.PersistentDataType.STRING,b.getType().name());b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,b.getLocation().add(.5,.6,.5),12,.25,.3,.25,0);}
    private boolean ready(Block b){return crop(b.getType())&&b.getBlockData() instanceof Ageable a&&a.getAge()<a.getMaximumAge();}
    private void checkTick(){int now=Bukkit.getCurrentTick();if(now!=mealTick){vanillaMeal.clear();mealTick=now;}}
    private void vanilla(Block b){checkTick();vanillaMeal.add(b.getLocation());}
    private boolean vanillaBoost(Block b){checkTick();for(Location l:vanillaMeal)if(l.getWorld().equals(b.getWorld())&&Math.abs(l.getBlockX()-b.getX())<=4&&Math.abs(l.getBlockY()-b.getY())<=4&&Math.abs(l.getBlockZ()-b.getZ())<=4)return true;return false;}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void fertilize(PlayerInteractEvent e){
        if(e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getItem()==null||e.getItem().getType()!=Material.BONE_MEAL||e.getClickedBlock()==null)return;
        Block b=e.getClickedBlock();if(!crop(b.getType())){vanilla(b);return;}
        e.setCancelled(true);if(!plugin.canBreakKingdomBlock(e.getPlayer(),b)||!ready(b)||fertilized(b))return;
        if(e.getPlayer().getGameMode()!=GameMode.CREATIVE){var inv=e.getPlayer().getInventory();var stack=e.getHand()==org.bukkit.inventory.EquipmentSlot.OFF_HAND?inv.getItemInOffHand():inv.getItemInMainHand();if(stack.getType()!=Material.BONE_MEAL||stack.getAmount()<1)return;stack.setAmount(stack.getAmount()-1);if(e.getHand()==org.bukkit.inventory.EquipmentSlot.OFF_HAND)inv.setItemInOffHand(stack);else inv.setItemInMainHand(stack);}
        mark(b);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void dispense(BlockDispenseEvent e){
        if(e.getBlock().getType()!=Material.DISPENSER||e.getItem().getType()!=Material.BONE_MEAL||!(e.getBlock().getBlockData() instanceof org.bukkit.block.data.Directional d))return;
        Block target=e.getBlock().getRelative(d.getFacing());if(!crop(target.getType())){vanilla(target);return;}
        e.setCancelled(true);if(!ready(target)||fertilized(target))return;
        Block source=e.getBlock();Bukkit.getScheduler().runTask(plugin,()->{
            if(!ready(target)||fertilized(target)||!(source.getState() instanceof org.bukkit.block.Dispenser dispenser))return;
            var inv=dispenser.getInventory();int slot=inv.first(Material.BONE_MEAL);if(slot<0)return;var stack=inv.getItem(slot);if(stack==null)return;stack.setAmount(stack.getAmount()-1);inv.setItem(slot,stack.getAmount()==0?null:stack);mark(target);
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void broken(BlockBreakEvent e){clear(e.getBlock());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void placed(BlockPlaceEvent e){clear(e.getBlock());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void harvested(org.bukkit.event.player.PlayerHarvestBlockEvent e){clear(e.getHarvestedBlock());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void exploded(org.bukkit.event.entity.EntityExplodeEvent e){e.blockList().forEach(this::clear);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void exploded(BlockExplodeEvent e){e.blockList().forEach(this::clear);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void changed(org.bukkit.event.entity.EntityChangeBlockEvent e){if(e.getTo()!=e.getBlock().getType())clear(e.getBlock());}
    private boolean plant(Material m){String n=m.name();return Tag.SAPLINGS.isTagged(m)||n.endsWith("_STEM")||n.endsWith("_VINES")||n.endsWith("_VINES_PLANT")||n.endsWith("_MUSHROOM")||n.endsWith("_FUNGUS")||n.endsWith("_BUSH")||switch(n){case "WHEAT","CARROTS","POTATOES","BEETROOTS","NETHER_WART","PUMPKIN","MELON","SUGAR_CANE","CACTUS","BAMBOO","BAMBOO_SAPLING","KELP","KELP_PLANT","COCOA","VINE","GLOW_LICHEN","CHORUS_FLOWER","CHORUS_PLANT","CAVE_VINES","CAVE_VINES_PLANT","GRASS_BLOCK","MYCELIUM","MOSS_BLOCK","PALE_MOSS_BLOCK","PALE_HANGING_MOSS","BIG_DRIPLEAF","SMALL_DRIPLEAF","SEA_PICKLE","SEAGRASS","TALL_SEAGRASS","TORCHFLOWER","TORCHFLOWER_CROP","PITCHER_CROP","PITCHER_PLANT","PINK_PETALS","WILDFLOWERS","FIREFLY_BUSH","CACTUS_FLOWER"->true;default->false;};}
    private boolean slow(Block b){double chance=fertilized(b)?1:.5;Kingdom k=manager.getKingdomAtChunk(b.getWorld().getName(),b.getX()>>4,b.getZ()>>4);if(k!=null)chance=Math.min(1,chance*(1+.05*k.upgradeRank(KingdomUpgrade.GRANARY)));return Math.random()>=chance;}
    @EventHandler(ignoreCancelled=true)
    public void grow(BlockGrowEvent e){Block b=e.getBlock();Material m=e.getNewState().getType();boolean age=e.getNewState().getBlockData() instanceof Ageable&&!m.name().endsWith("EGG");if((age||plant(m)||plant(b.getType()))&&(crop(b.getType())||!vanillaBoost(b))&&slow(b))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true)
    public void spread(BlockSpreadEvent e){if(plant(e.getNewState().getType())&&!vanillaBoost(e.getBlock())&&slow(e.getBlock()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true)
    public void structure(StructureGrowEvent e){if(!e.isFromBonemeal()&&!vanillaBoost(e.getLocation().getBlock())&&slow(e.getLocation().getBlock()))e.setCancelled(true);}
}
