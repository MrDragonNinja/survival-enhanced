package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.world.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

final class ForgeStation implements Listener {
    private final EnhancedMinecraft plugin;
    private final NamespacedKey itemKey, recipeKey;
    private final Map<Location,ItemDisplay> displays=new HashMap<>();
    ForgeStation(EnhancedMinecraft plugin){this.plugin=plugin;itemKey=new NamespacedKey(plugin,"forge_station");recipeKey=new NamespacedKey(plugin,"forge_station_recipe");ShapedRecipe recipe=new ShapedRecipe(recipeKey,item());recipe.shape("III","IFI","IAI");recipe.setIngredient('I',Material.IRON_INGOT);recipe.setIngredient('F',Material.SMITHING_TABLE);recipe.setIngredient('A',Material.ANVIL);Bukkit.removeRecipe(recipeKey);Bukkit.addRecipe(recipe);Bukkit.getScheduler().runTask(plugin,()->{for(World w:Bukkit.getWorlds())for(Chunk c:w.getLoadedChunks())load(c);});}
    ItemStack item(){ItemStack i=new ItemStack(Material.SMITHING_TABLE);var m=i.getItemMeta();m.displayName(Component.text("Blacksmith Forge",NamedTextColor.GOLD).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false));m.lore(List.of(Component.text("Right-click to forge equipment",NamedTextColor.GRAY)));m.getPersistentDataContainer().set(itemKey,PersistentDataType.BYTE,(byte)1);i.setItemMeta(m);return i;}
    private boolean custom(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(itemKey,PersistentDataType.BYTE);}
    private NamespacedKey key(Block b){return new NamespacedKey(plugin,"forge/"+(b.getX()&15)+"/"+b.getY()+"/"+(b.getZ()&15));}
    private boolean marked(Block b){return b!=null&&b.getType()==Material.SMITHING_TABLE&&b.getChunk().getPersistentDataContainer().has(key(b),PersistentDataType.BYTE);}
    boolean available(Player p,Block b){return b!=null&&p.getWorld().equals(b.getWorld())&&p.getLocation().distanceSquared(b.getLocation().add(.5,.5,.5))<=64&&b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)&&marked(b);}
    private void remove(Block b){ItemDisplay d=displays.remove(b.getLocation());if(d!=null)d.remove();}
    private void refresh(Block b){remove(b);if(!marked(b)||!b.getRelative(BlockFace.UP).getType().isAir())return;ItemDisplay d=b.getWorld().spawn(b.getLocation().add(.5,1.045,.5),ItemDisplay.class,e->{e.setPersistent(false);e.setInvulnerable(true);e.setItemStack(new ItemStack(Material.IRON_INGOT));e.setTransformation(new Transformation(new Vector3f(),new Quaternionf().rotateX((float)Math.PI/2),new Vector3f(.65f),new Quaternionf()));});displays.put(b.getLocation(),d);}
    private void load(Chunk c){if(!c.isLoaded())return;for(NamespacedKey k:c.getPersistentDataContainer().getKeys()){if(!k.getNamespace().equals(itemKey.getNamespace())||!k.getKey().startsWith("forge/"))continue;String[] s=k.getKey().split("/");try{Block b=c.getBlock(Integer.parseInt(s[1]),Integer.parseInt(s[2]),Integer.parseInt(s[3]));if(marked(b))refresh(b);else c.getPersistentDataContainer().remove(k);}catch(RuntimeException ex){c.getPersistentDataContainer().remove(k);}}}
    @EventHandler public void load(ChunkLoadEvent e){Bukkit.getScheduler().runTask(plugin,()->load(e.getChunk()));}
    @EventHandler public void unload(ChunkUnloadEvent e){for(Location l:List.copyOf(displays.keySet()))if(l.getWorld().equals(e.getChunk().getWorld())&&(l.getBlockX()>>4)==e.getChunk().getX()&&(l.getBlockZ()>>4)==e.getChunk().getZ()){ItemDisplay d=displays.remove(l);if(d!=null)d.remove();}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void place(BlockPlaceEvent e){Block b=e.getBlockPlaced();if(custom(e.getItemInHand())){b.getChunk().getPersistentDataContainer().set(key(b),PersistentDataType.BYTE,(byte)1);refresh(b);}else b.getChunk().getPersistentDataContainer().remove(key(b));Block below=b.getRelative(BlockFace.DOWN);if(marked(below))refresh(below);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void broken(BlockBreakEvent e){Block b=e.getBlock();if(marked(b)){e.setDropItems(false);clear(b);if(e.getPlayer().getGameMode()!=GameMode.CREATIVE)b.getWorld().dropItemNaturally(b.getLocation(),item());}Block below=b.getRelative(BlockFace.DOWN);if(marked(below))Bukkit.getScheduler().runTask(plugin,()->refresh(below));}
    private void clear(Block b){remove(b);b.getChunk().getPersistentDataContainer().remove(key(b));}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void explosion(EntityExplodeEvent e){for(Block b:e.blockList())if(marked(b))clear(b);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void explosion(BlockExplodeEvent e){for(Block b:e.blockList())if(marked(b))clear(b);}
    @EventHandler(ignoreCancelled=true) public void piston(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(this::marked))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void piston(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(this::marked))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void interact(PlayerInteractEvent e){if(e.getAction()!=Action.RIGHT_CLICK_BLOCK||!marked(e.getClickedBlock()))return;e.setCancelled(true);if(e.getHand()==EquipmentSlot.HAND)plugin.blacksmith.open(e.getPlayer(),e.getClickedBlock());}
    @EventHandler public void join(PlayerJoinEvent e){e.getPlayer().discoverRecipe(recipeKey);}
    @EventHandler(ignoreCancelled=true) public void crafter(CrafterCraftEvent e){if(custom(e.getResult()))e.setCancelled(true);}
    void shutdown(){Bukkit.removeRecipe(recipeKey);for(ItemDisplay d:displays.values())d.remove();displays.clear();}
}
