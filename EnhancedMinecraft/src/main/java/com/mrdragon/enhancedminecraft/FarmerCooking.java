package com.mrdragon.enhancedminecraft;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.FoodProperties;

final class FarmerCooking implements Listener, CommandExecutor {
    private final EnhancedMinecraft plugin;
    private final NamespacedKey ovenKey, pieKey, recipeKey;
    private final Map<UUID, Menu> active = new HashMap<>();
    private final Set<UUID> harvesting = new HashSet<>();
    private final java.util.function.Consumer<Player> back;
    private static final long SLOT_NS = 700_000_000L;
    private static final Skill SMOKER = new Skill("farmer_smoker", "Smoker XP", "+10% Farmer XP from smoker cooking", 1, 2, Material.SMOKER);
    private static final Skill ADJ = new Skill("farmer_adjacent", "Adjacent Harvest", "Harvest mature crops within 1 / 2 / 3 blocks", 3, 1, Material.IRON_HOE, null, 0, SMOKER);
    private static final Skill YIELD = new Skill("farmer_yield", "Double Yield", "10% / 20% / 30% chance of double crop drops", 3, 1, Material.WHEAT, null, 0, ADJ);
    private static final Skill PIE = new Skill("farmer_pie", "Pie Making", "Unlock Pie Oven and specialty pies", 1, 1, Material.PUMPKIN_PIE, null, 0, YIELD);
    private static final Skill INVIS = new Skill("farmer_invisibility", "Invisibility Pie", "Invisibility I: 1 / 2 / 3 minutes", 3, 1, Material.POTION, null, 0, PIE);
    private static final Skill HASTE = new Skill("farmer_haste", "Haste Pie", "Haste I: 1 / 3 / 5 minutes", 3, 1, Material.GOLDEN_PICKAXE, null, 0, PIE);
    private static final Skill REGEN = new Skill("farmer_regeneration", "Regeneration Pie", "Regeneration I: 30 / 60 / 90 seconds", 3, 1, Material.GHAST_TEAR, null, 0, PIE);
    private static final Skill RANCH = new Skill("farmer_ranch_xp", "Rancher XP", "+10% Farmer XP from killing animals", 1, 1, Material.COOKED_BEEF);
    private static final Skill FISH = new Skill("farmer_fish_xp", "Fisher XP", "+10% Farmer XP from fishing", 1, 1, Material.FISHING_ROD);
    private static final Map<Integer,Skill> TREE = Map.of(37,SMOKER,28,ADJ,19,YIELD,10,PIE,1,INVIS,2,HASTE,3,REGEN,40,RANCH,43,FISH);
    private static final Skill[] EFFECTS = {null, INVIS, HASTE, REGEN};
    private static final String[] EFFECT_NAMES = {"None", "Invisibility", "Haste", "Regeneration"};
    private static final Map<Material,Integer> INGREDIENTS = Map.of(Material.WHEAT,6,Material.SWEET_BERRIES,1,Material.SUGAR,1,Material.MILK_BUCKET,1);
    private static final Set<Material> CROPS = Set.of(Material.WHEAT,Material.CARROTS,Material.POTATOES,Material.BEETROOTS,Material.NETHER_WART);

    private static final class Menu implements InventoryHolder {
        final Player player;
        final String type;
        final Inventory inv;
        final Block oven;
        int effect, seconds, target, marker = -1;
        boolean running, finished;
        long start;
        Menu(Player player,String type,Block oven) {
            this.player=player; this.type=type; this.oven=oven;
            inv=Bukkit.createInventory(this,type.equals("tree")?54:36,Component.text(switch(type){case "tree" -> "Farmer Skill Tree"; case "recipes" -> "Farmer Recipes"; default -> "Pie Oven";}));
        }
        @Override public Inventory getInventory(){return inv;}
    }

    FarmerCooking(EnhancedMinecraft plugin,java.util.function.Consumer<Player> back) {
        this.plugin=plugin; this.back=back;
        ovenKey=new NamespacedKey(plugin,"pie_oven"); pieKey=new NamespacedKey(plugin,"specialty_pie"); recipeKey=new NamespacedKey(plugin,"pie_oven_recipe");
        ShapedRecipe recipe=new ShapedRecipe(recipeKey,ovenItem());
        recipe.shape("BBB","BFB","BIB"); recipe.setIngredient('B',Material.BRICKS); recipe.setIngredient('F',Material.FURNACE); recipe.setIngredient('I',Material.IRON_INGOT);
        Bukkit.removeRecipe(recipeKey); Bukkit.addRecipe(recipe);
    }
    private PlayerProfile profile(Player p){PlayerProfile f=plugin.profiles.get(p.getUniqueId());return f!=null&&f.profession==Profession.FARMER&&!plugin.isHellraiser(p.getUniqueId())?f:null;}
    private int rank(Player p,Skill skill){PlayerProfile f=profile(p);return f==null?0:Math.max(0,Math.min(skill.maxLevel,f.getSkillLevel(skill.id)));}
    private ItemStack item(Material m,String name,String... lore){ItemStack i=new ItemStack(m);ItemMeta meta=i.getItemMeta();meta.displayName(Component.text(name,NamedTextColor.GOLD));meta.lore(Arrays.stream(lore).map(s->Component.text(s,NamedTextColor.GRAY)).toList());i.setItemMeta(meta);return i;}
    private ItemStack ovenItem(){ItemStack i=item(Material.FURNACE,"Pie Oven","Specialty pie workstation");var meta=i.getItemMeta();meta.getPersistentDataContainer().set(ovenKey,PersistentDataType.BYTE,(byte)1);i.setItemMeta(meta);return i;}
    private boolean ovenItem(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(ovenKey,PersistentDataType.BYTE);}
    private boolean oven(Block b){return b!=null&&b.getType()==Material.FURNACE&&b.getState() instanceof TileState t&&t.getPersistentDataContainer().has(ovenKey,PersistentDataType.BYTE);}
    private boolean available(Menu m){return m.player.isOnline()&&!m.player.isDead()&&rank(m.player,PIE)>0&&oven(m.oven)&&m.player.getWorld().equals(m.oven.getWorld())&&m.player.getLocation().distanceSquared(m.oven.getLocation().add(.5,.5,.5))<=64;}
    private void give(Player p,ItemStack i){for(ItemStack left:p.getInventory().addItem(i).values())p.getWorld().dropItemNaturally(p.getLocation(),left);}
    private void open(Menu m){m.player.openInventory(m.inv);}
    void openTree(Player p){if(profile(p)==null)return;Menu m=new Menu(p,"tree",null);drawTree(m);open(m);}
    private void drawTree(Menu m){PlayerProfile f=profile(m.player);if(f==null)return;m.inv.clear();m.inv.setItem(49,item(Material.BREAD,"Farmer Starter","Free: 15% less hunger exhaustion","Tokens: "+f.skillToken));m.inv.setItem(45,item(Material.ARROW,"Back"));m.inv.setItem(53,item(Material.BOOK,"Recipes"));for(var e:TREE.entrySet()){Skill s=e.getValue();int r=rank(m.player,s);m.inv.setItem(e.getKey(),item(s.icon,s.name,s.description,"Rank: "+r+" / "+s.maxLevel,"Cost per rank: "+s.cost,r>=s.maxLevel?"MAXED":!s.meetsPrerequisite(f)?"Locked: requires "+s.prerequisite.name:"Click to upgrade"));}}
    void recipes(Player p){Menu m=new Menu(p,"recipes",null);m.inv.setItem(0,item(Material.BRICKS,"Brick Block"));m.inv.setItem(1,item(Material.BRICKS,"Brick Block"));m.inv.setItem(2,item(Material.BRICKS,"Brick Block"));m.inv.setItem(9,item(Material.BRICKS,"Brick Block"));m.inv.setItem(10,item(Material.FURNACE,"Furnace"));m.inv.setItem(11,item(Material.BRICKS,"Brick Block"));m.inv.setItem(18,item(Material.BRICKS,"Brick Block"));m.inv.setItem(19,item(Material.IRON_INGOT,"Iron Ingot"));m.inv.setItem(20,item(Material.BRICKS,"Brick Block"));m.inv.setItem(13,ovenItem());m.inv.setItem(15,item(Material.PUMPKIN_PIE,"Specialty Pie","Use the Pie Oven, not a crafting table","6 wheat, 1 sweet berries, 1 sugar, 1 milk bucket","Returns empty bucket","Select up to one unlocked effect","Fail: 6 bone meal"));m.inv.setItem(24,item(Material.WHEAT,"6 Wheat"));m.inv.setItem(25,item(Material.SWEET_BERRIES,"1 Sweet Berries"));m.inv.setItem(26,item(Material.SUGAR,"1 Sugar"));m.inv.setItem(33,item(Material.MILK_BUCKET,"1 Milk Bucket"));m.inv.setItem(27,item(Material.ARROW,"Back to Farmer Tree"));open(m);}
    @Override public boolean onCommand(CommandSender s,Command c,String label,String[] args){if(s instanceof Player p)recipes(p);else s.sendMessage("Use /recipes in game.");return true;}
    private void ready(Menu m){m.inv.clear();m.running=false;m.finished=false;m.inv.setItem(4,item(Material.PUMPKIN_PIE,"Specialty Pie","6 wheat, 1 sweet berries, 1 sugar, 1 milk bucket","High hunger, low saturation"));for(int i=0;i<4;i++){int r=i==0?1:rank(m.player,EFFECTS[i]);m.inv.setItem(10+i,item(i==0?Material.PAPER:r==0?Material.BARRIER:Material.POTION,EFFECT_NAMES[i]+(m.effect==i?" (selected)":""),r==0?"Locked":i==0?"No potion effect":"Duration: "+duration(i,r)+" seconds"));}m.inv.setItem(22,item(Material.LIME_WOOL,"Start Baking","Consumes ingredients only when clicked"));m.inv.setItem(31,item(Material.BOOK,"View recipe"));}
    private static int duration(int effect,int r){return switch(effect){case 1 -> 60*r;case 2 -> 60*(2*r-1);case 3 -> 30*r;default -> 0;};}
    private ItemStack pie(int effect,int seconds){ItemStack i=item(Material.PUMPKIN_PIE,effect==0?"Specialty Pie":EFFECT_NAMES[effect]+" Pie","Restores high hunger with low saturation",effect==0?"No potion effect":EFFECT_NAMES[effect]+" I: "+seconds+" seconds");var meta=i.getItemMeta();meta.getPersistentDataContainer().set(pieKey,PersistentDataType.STRING,effect+":"+seconds);i.setItemMeta(meta);i.setData(DataComponentTypes.FOOD,FoodProperties.food().nutrition(14).saturation(2.0f).build());return i;}
    private void start(Menu m){if(!available(m))return;if(m.effect>0&&rank(m.player,EFFECTS[m.effect])==0){ready(m);return;}for(var e:INGREDIENTS.entrySet())if(!m.player.getInventory().containsAtLeast(new ItemStack(e.getKey()),e.getValue())){m.player.sendMessage("Missing ingredients: 6 wheat, 1 sweet berries, 1 sugar, 1 milk bucket.");return;}if(active.containsKey(m.player.getUniqueId()))return;for(var e:INGREDIENTS.entrySet())m.player.getInventory().removeItem(new ItemStack(e.getKey(),e.getValue()));give(m.player,new ItemStack(Material.BUCKET));m.seconds=m.effect==0?0:duration(m.effect,rank(m.player,EFFECTS[m.effect]));m.target=ThreadLocalRandom.current().nextInt(13,17);m.running=true;m.start=System.nanoTime();m.inv.clear();m.inv.setItem(31,item(Material.STONE_BUTTON,"Take Pie Out"));active.put(m.player.getUniqueId(),m);drawTrack(m,0);}
    private void drawTrack(Menu m,int marker){m.marker=marker;for(int i=0;i<18;i++)m.inv.setItem(i, item(i==marker?(i==m.target?Material.LIME_WOOL:Material.WHITE_WOOL):i==m.target?Material.LIME_STAINED_GLASS_PANE:i<marker?Material.ORANGE_STAINED_GLASS_PANE:Material.GRAY_STAINED_GLASS_PANE,i==marker?"Current position":i==m.target?"Perfect timing":" "));}
    private void finish(Menu m,boolean success,String detail){if(!active.remove(m.player.getUniqueId(),m))return;m.running=false;m.finished=true;give(m.player,success?pie(m.effect,m.seconds):new ItemStack(Material.BONE_MEAL,6));if(success){PlayerProfile f=profile(m.player);if(f!=null)plugin.awardProfessionXP(m.player,f,10);}m.player.sendMessage(detail+(success?" - pie received.":" - received 6 bone meal."));m.inv.clear();m.inv.setItem(13,item(success?Material.LIME_WOOL:Material.RED_WOOL,detail));m.inv.setItem(31,item(Material.ARROW,"Bake another pie"));}
    void tick(){long now=System.nanoTime();for(Menu m:List.copyOf(active.values())){if(!available(m)){finish(m,false,"Baking interrupted");continue;}int marker=(int)((now-m.start)/SLOT_NS);if(marker>=18)finish(m,false,"Burnt pie");else if(marker!=m.marker)drawTrack(m,marker);}}
    void shutdown(){for(Menu m:List.copyOf(active.values()))finish(m,false,"Baking interrupted");Bukkit.removeRecipe(recipeKey);}
    @EventHandler public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;e.setCancelled(true);if(!e.getWhoClicked().equals(m.player)||e.getRawSlot()<0||e.getRawSlot()>=m.inv.getSize()||(e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.RIGHT))return;int slot=e.getRawSlot();if(m.type.equals("tree")){PlayerProfile f=profile(m.player);if(f==null)return;if(slot==45){later(m,()->back.accept(m.player));return;}if(slot==53){later(m,()->recipes(m.player));return;}Skill s=TREE.get(slot);if(s!=null){if(f.upgradeSkill(s)){if(s==PIE)m.player.discoverRecipe(recipeKey);plugin.savePlayerData();drawTree(m);}else m.player.sendMessage("Skill locked, maxed, or not enough tokens.");}return;}if(m.type.equals("recipes")){if(slot==27&&profile(m.player)!=null)later(m,()->openTree(m.player));return;}if(m.running){if(slot==31){int marker=(int)((System.nanoTime()-m.start)/SLOT_NS);boolean pass=available(m)&&marker==m.target;finish(m,pass,pass?"Perfect pie":marker<m.target?"Undercooked pie":"Burnt pie");}return;}if(m.finished){if(slot==31&&available(m))ready(m);return;}if(!available(m))return;if(slot>=10&&slot<=13){int effect=slot-10;if(effect==0||rank(m.player,EFFECTS[effect])>0){m.effect=effect;ready(m);}}else if(slot==22)start(m);else if(slot==31)later(m,()->recipes(m.player));}
    private void later(Menu m,Runnable task){Bukkit.getScheduler().runTask(plugin,()->{if(m.player.isOnline()&&m.player.getOpenInventory().getTopInventory()==m.inv)task.run();});}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    @EventHandler public void close(InventoryCloseEvent e){if(e.getInventory().getHolder() instanceof Menu m&&m.running)finish(m,false,"Baking interrupted");}
    @EventHandler public void quit(PlayerQuitEvent e){Menu m=active.get(e.getPlayer().getUniqueId());if(m!=null)finish(m,false,"Baking interrupted");}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e){if(e.getRecipe() instanceof Keyed k&&k.getKey().equals(recipeKey)&&(!(e.getWhoClicked() instanceof Player p)||rank(p,PIE)==0))e.setCancelled(true);}
    @EventHandler public void prepare(PrepareItemCraftEvent e){if(e.getRecipe() instanceof Keyed k&&k.getKey().equals(recipeKey)&&(!(e.getView().getPlayer() instanceof Player p)||rank(p,PIE)==0))e.getInventory().setResult(null);}
    @EventHandler(ignoreCancelled=true) public void crafter(CrafterCraftEvent e){if(ovenItem(e.getResult()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void place(BlockPlaceEvent e){if(ovenItem(e.getItemInHand())&&e.getBlockPlaced().getState() instanceof TileState t){t.getPersistentDataContainer().set(ovenKey,PersistentDataType.BYTE,(byte)1);t.update();}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void interact(PlayerInteractEvent e){if(e.getAction()!=Action.RIGHT_CLICK_BLOCK||!oven(e.getClickedBlock()))return;e.setCancelled(true);if(e.getHand()!=EquipmentSlot.HAND)return;Player p=e.getPlayer();if(rank(p,PIE)==0){p.sendMessage("Unlock Pie Making first.");return;}Menu m=new Menu(p,"oven",e.getClickedBlock());ready(m);open(m);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void breakOven(BlockBreakEvent e){if(!oven(e.getBlock()))return;e.setDropItems(false);if(e.getPlayer().getGameMode()!=GameMode.CREATIVE&&e.getBlock().isPreferredTool(e.getPlayer().getInventory().getItemInMainHand()))e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation(),ovenItem());}
    @EventHandler(ignoreCancelled=true) public void move(InventoryMoveItemEvent e){if(e.getDestination().getHolder() instanceof BlockState b&&oven(b.getBlock())||e.getSource().getHolder() instanceof BlockState s&&oven(s.getBlock()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void burn(FurnaceBurnEvent e){if(oven(e.getBlock()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void eat(PlayerItemConsumeEvent e){ItemStack i=e.getItem();if(!i.hasItemMeta())return;String data=i.getItemMeta().getPersistentDataContainer().get(pieKey,PersistentDataType.STRING);if(data==null)return;String[] parts=data.split(":");try{int effect=Integer.parseInt(parts[0]),seconds=Integer.parseInt(parts[1]);PotionEffectType type=switch(effect){case 1->PotionEffectType.INVISIBILITY;case 2->PotionEffectType.HASTE;case 3->PotionEffectType.REGENERATION;default->null;};if(type!=null&&seconds>0&&seconds<=300){Player p=e.getPlayer();Bukkit.getScheduler().runTask(plugin,()->{if(!e.isCancelled()&&p.isOnline()&&!p.isDead())p.addPotionEffect(new PotionEffect(type,seconds*20,0));});}}catch(RuntimeException ignored){}}
    private boolean mature(Block b){return CROPS.contains(b.getType())&&b.getBlockData() instanceof Ageable a&&a.getAge()==a.getMaximumAge();}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void harvest(BlockBreakEvent e){Player p=e.getPlayer();PlayerProfile f=profile(p);if(f==null||p.getGameMode()!=GameMode.SURVIVAL||!e.isDropItems()||!mature(e.getBlock()))return;plugin.awardProfessionXP(p,f,5);int radius=rank(p,ADJ);if(radius==0||!harvesting.add(p.getUniqueId()))return;Block origin=e.getBlock();try{for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){if(x==0&&z==0)continue;Block b=origin.getRelative(x,0,z);if(mature(b)&&plugin.canBreakKingdomBlock(p,b))p.breakBlock(b);}}finally{harvesting.remove(p.getUniqueId());}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cropDrops(BlockDropItemEvent e){if(!CROPS.contains(e.getBlockState().getType())||!(e.getBlockState().getBlockData() instanceof Ageable a)||a.getAge()!=a.getMaximumAge()||e.getPlayer().getGameMode()!=GameMode.SURVIVAL)return;int r=rank(e.getPlayer(),YIELD);if(r==0||ThreadLocalRandom.current().nextDouble()>=r*.1)return;for(Item entity:e.getItems()){ItemStack stack=entity.getItemStack();int total=stack.getAmount()*2;stack.setAmount(Math.min(total,stack.getMaxStackSize()));entity.setItemStack(stack);if(total>stack.getAmount()){ItemStack extra=stack.clone();extra.setAmount(total-stack.getAmount());entity.getWorld().dropItemNaturally(entity.getLocation(),extra);}}}
    private void xp(Player p,int base,Skill bonus){PlayerProfile f=profile(p);if(f==null||p.getGameMode()!=GameMode.SURVIVAL)return;double amount=base*(rank(p,bonus)>0?1.1:1);plugin.awardProfessionXP(p,f,(int)amount+(ThreadLocalRandom.current().nextDouble()<amount-(int)amount?1:0));}
    @EventHandler(ignoreCancelled=true) public void smoker(FurnaceExtractEvent e){if(e.getBlock().getType()==Material.SMOKER)xp(e.getPlayer(),5*e.getItemAmount(),SMOKER);}
    @EventHandler(ignoreCancelled=true) public void animal(EntityDeathEvent e){if(e.getEntity() instanceof Animals&&e.getEntity().getKiller()!=null)xp(e.getEntity().getKiller(),5,RANCH);}
    @EventHandler(ignoreCancelled=true) public void fish(PlayerFishEvent e){if(e.getState()==PlayerFishEvent.State.CAUGHT_FISH&&e.getCaught() instanceof Item)xp(e.getPlayer(),5,FISH);}
    @EventHandler(ignoreCancelled=true) public void hunger(EntityExhaustionEvent e){if(e.getEntity() instanceof Player p&&profile(p)!=null)e.setExhaustion(e.getExhaustion()*.85f);}
    @EventHandler public void join(PlayerJoinEvent e){if(rank(e.getPlayer(),PIE)>0)e.getPlayer().discoverRecipe(recipeKey);else e.getPlayer().undiscoverRecipe(recipeKey);}
}
