package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.persistence.PersistentDataType;

final class PlacedBlocks implements Listener {
    private final EnhancedMinecraft plugin;
    private record Broken(UUID player,Location location) {}
    private final Set<Broken> placedBreaks=new HashSet<>();
    PlacedBlocks(EnhancedMinecraft plugin){this.plugin=plugin;}
    private NamespacedKey key(Block b,boolean ore){return new NamespacedKey(plugin,(ore?"placed_ore/":"placed_log/")+(b.getX()&15)+"/"+b.getY()+"/"+(b.getZ()&15));}
    private NamespacedKey farmKey(Block b){return new NamespacedKey(plugin,"placed_farm/"+(b.getX()&15)+"/"+b.getY()+"/"+(b.getZ()&15));}
    boolean farmPlaced(Block b){return b.getChunk().getPersistentDataContainer().has(farmKey(b),PersistentDataType.BYTE);}
    private void farmMark(Block b,boolean value){if(value)b.getChunk().getPersistentDataContainer().set(farmKey(b),PersistentDataType.BYTE,(byte)1);else b.getChunk().getPersistentDataContainer().remove(farmKey(b));}
    private boolean farmMaterial(Material m){return switch(m){case PUMPKIN,MELON,SUGAR_CANE,BAMBOO,KELP,KELP_PLANT->true;default->false;};}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void farmGrow(BlockGrowEvent e){farmMark(e.getBlock(),false);}
    private boolean marked(Block b,boolean ore){return b.getChunk().getPersistentDataContainer().has(key(b,ore),PersistentDataType.BYTE);}
    private void mark(Block b,boolean ore){b.getChunk().getPersistentDataContainer().set(key(b,ore),PersistentDataType.BYTE,(byte)1);}
    private void clear(Block b,boolean ore){b.getChunk().getPersistentDataContainer().remove(key(b,ore));}
    boolean wasPlacedLog(BlockDropItemEvent e){return wasPlaced(e);}
    boolean wasPlaced(BlockDropItemEvent e){return placedBreaks.contains(new Broken(e.getPlayer().getUniqueId(),e.getBlockState().getLocation()));}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void place(BlockPlaceEvent e){Block b=e.getBlockPlaced();clear(b,false);farmMark(b,farmMaterial(b.getType()));if(Tag.LOGS.isTagged(b.getType()))mark(b,false);}
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void prepareBreak(BlockBreakEvent e){
        Block b=e.getBlock();if(!marked(b,true)&&!marked(b,false))return;
        Broken broken=new Broken(e.getPlayer().getUniqueId(),b.getLocation());placedBreaks.add(broken);
        Bukkit.getScheduler().runTask(plugin,()->placedBreaks.remove(broken));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void finishBreak(BlockBreakEvent e){clear(e.getBlock(),false);if(farmMaterial(e.getBlock().getType()))Bukkit.getScheduler().runTask(plugin,()->{if(!farmMaterial(e.getBlock().getType()))farmMark(e.getBlock(),false);});}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void extend(BlockPistonExtendEvent e){move(e.getBlocks(),e.getDirection());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void retract(BlockPistonRetractEvent e){move(e.getBlocks(),e.getDirection());}
    private void move(List<Block> blocks,BlockFace direction){
        Map<Block,boolean[]> marks=new LinkedHashMap<>();
        for(Block b:blocks)if(b.getPistonMoveReaction()!=PistonMoveReaction.BREAK)marks.put(b,new boolean[]{marked(b,true),marked(b,false),farmPlaced(b)});
        for(Block b:blocks){clear(b,true);clear(b,false);farmMark(b,false);}
        marks.forEach((b,m)->{Block dest=b.getRelative(direction);clear(dest,true);clear(dest,false);if(m[0])mark(dest,true);if(m[1])mark(dest,false);farmMark(dest,m[2]);});
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void explode(EntityExplodeEvent e){for(Block b:e.blockList()){clear(b,true);clear(b,false);farmMark(b,false);}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void explode(BlockExplodeEvent e){for(Block b:e.blockList()){clear(b,true);clear(b,false);farmMark(b,false);}}
}
