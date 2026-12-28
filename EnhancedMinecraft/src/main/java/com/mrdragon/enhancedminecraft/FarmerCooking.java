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
    private final NamespacedKey ovenKey, pieKey, recipeKey, stationKey, stationRecipeKey;
    private final OvenDecor decor;
    private final Map<UUID, Menu> active = new HashMap<>();
    private final Set<UUID> harvesting = new HashSet<>();
    private final Map<Location, SmokeInput> smokeInputs = new HashMap<>();
    private final Map<Location, Object> pendingSmokeInputs = new HashMap<>();
    private record SmokeInput(UUID owner, Material material, int count) {}
    static int spentPoints(PlayerProfile p){return TREE.values().stream().mapToInt(s->s.cost*Math.min(s.maxLevel,p.getSkillLevel(s.id))).sum();}
    private final java.util.function.Consumer<Player> back;
    private static final long SLOT_NS = 500_000_000L;
    private static final Skill SMOKER = new Skill("farmer_smoker", "Smoker XP", "+10% Farmer XP from smoker cooking", 1, 2, Material.SMOKER);
    private static final Skill ADJ = new Skill("farmer_adjacent", "Adjacent Harvest", "Harvest mature crops within 1 / 2 / 3 blocks", 3, 1, Material.IRON_HOE, null, 0, SMOKER);
    private static final Skill YIELD = new Skill("farmer_yield", "More Yield", "10% / 20% / 30% chance of double crop drops", 3, 1, Material.WHEAT, null, 0, ADJ);
    private static final Skill PIE = new Skill("farmer_pie", "Pie Making", "Unlock Pie Oven and specialty pies", 1, 1, Material.PUMPKIN_PIE, null, 0, YIELD);
    private static final Skill INVIS = new Skill("farmer_invisibility", "Invisibility Pie", "Invisibility I: 20 / 40 / 60 seconds", 3, 1, Material.POTION, null, 0, PIE);
    private static final Skill HASTE = new Skill("farmer_haste", "Haste Pie", "Haste I: 30 / 60 / 90 seconds", 3, 1, Material.GOLDEN_PICKAXE, null, 0, PIE);
    private static final Skill REGEN = new Skill("farmer_regeneration", "Regeneration Pie", "Regeneration I: 5 / 10 / 15 seconds", 3, 1, Material.GHAST_TEAR, null, 0, PIE);
    private static final Skill RANCH = new Skill("farmer_ranch_xp", "Rancher XP", "+10% Farmer XP from killing animals", 1, 1, Material.COOKED_BEEF);
    private static final Skill FISH = new Skill("farmer_fish_xp", "Fisher XP", "+10% Farmer XP from fishing", 1, 1, Material.FISHING_ROD);
    private static final Map<Integer,Skill> TREE = Map.of(37,SMOKER,28,ADJ,19,YIELD,10,PIE,0,INVIS,1,HASTE,2,REGEN,40,RANCH,43,FISH);
    private static final Skill[] EFFECTS = {null, INVIS, HASTE, REGEN};
    private static final String[] EFFECT_NAMES = {"None", "Invisibility", "Haste", "Regeneration"};
    private static final Map<Material,Integer> INGREDIENTS = Map.of(Material.WHEAT,18,Material.SWEET_BERRIES,6,Material.SUGAR,6,Material.MILK_BUCKET,1);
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
            inv=Bukkit.createInventory(this,type.equals("tree")?54:36,Component.text(switch(type){case "tree" -> "Farmer Skill Tree"; case "recipes" -> "Custom Recipes"; case "ovenRecipe" -> "Pie Oven Recipe"; case "pieRecipe" -> "Specialty Pie Recipe"; case "stationRecipe" -> "Character Station Recipe"; default -> "Pie Oven";}));
        }
        @Override public Inventory getInventory(){return inv;}
    }

    FarmerCooking(EnhancedMinecraft plugin,java.util.function.Consumer<Player> back) {
        this.plugin=plugin; this.back=back;
        ovenKey=new NamespacedKey(plugin,"pie_oven"); pieKey=new NamespacedKey(plugin,"specialty_pie"); recipeKey=new NamespacedKey(plugin,"pie_oven_recipe");
        stationKey=new NamespacedKey(plugin,"character_station"); stationRecipeKey=new NamespacedKey(plugin,"character_station_recipe");
        decor=new OvenDecor(plugin,this::oven,this::station,b->active.values().stream().anyMatch(m->b.equals(m.oven)));
        Bukkit.getPluginManager().registerEvents(decor,plugin);
        ShapedRecipe station=new ShapedRecipe(stationRecipeKey,stationItem());
        station.shape("PPP","PBP","PPP"); station.setIngredient('P',Material.OAK_PLANKS); station.setIngredient('B',Material.BOOK);
        Bukkit.removeRecipe(stationRecipeKey); Bukkit.addRecipe(station);
        ShapedRecipe recipe=new ShapedRecipe(recipeKey,ovenItem());
        recipe.shape("BBB","BFB","BIB"); recipe.setIngredient('B',Material.BRICKS); recipe.setIngredient('F',Material.FURNACE); recipe.setIngredient('I',Material.IRON_INGOT);
        Bukkit.removeRecipe(recipeKey); Bukkit.addRecipe(recipe);
    }
    private PlayerProfile profile(Player p){PlayerProfile f=plugin.profiles.get(p.getUniqueId());return f!=null&&f.profession==Profession.FARMER&&!plugin.isHellraiser(p.getUniqueId())?f:null;}
    private int rank(Player p,Skill skill){PlayerProfile f=profile(p);return f==null?0:Math.max(0,Math.min(skill.maxLevel,f.getSkillLevel(skill.id)));}
    private ItemStack item(Material m,String name,String... lore){ItemStack i=new ItemStack(m);ItemMeta meta=i.getItemMeta();meta.displayName(Component.text(name,NamedTextColor.GOLD).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false));meta.lore(Arrays.stream(lore).map(s->Component.text(s,NamedTextColor.GRAY).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false)).toList());i.setItemMeta(meta);return i;}
    private ItemStack ovenItem(){ItemStack i=item(Material.FURNACE,"Pie Oven","Specialty pie workstation");var meta=i.getItemMeta();meta.getPersistentDataContainer().set(ovenKey,PersistentDataType.BYTE,(byte)1);i.setItemMeta(meta);return i;}
    private boolean ovenItem(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(ovenKey,PersistentDataType.BYTE);}
    private boolean oven(Block b){return b!=null&&b.getType()==Material.FURNACE&&b.getState() instanceof TileState t&&t.getPersistentDataContainer().has(ovenKey,PersistentDataType.BYTE);}
    private boolean available(Menu m){return m.player.isOnline()&&!m.player.isDead()&&rank(m.player,PIE)>0&&oven(m.oven)&&m.player.getWorld().equals(m.oven.getWorld())&&m.player.getLocation().distanceSquared(m.oven.getLocation().add(.5,.5,.5))<=64;}
    private void give(Player p,ItemStack i){for(ItemStack left:p.getInventory().addItem(i).values())p.getWorld().dropItemNaturally(p.getLocation(),left);}
    private void open(Menu m){m.player.openInventory(m.inv);}
    void openTree(Player p){if(profile(p)==null)return;Menu m=new Menu(p,"tree",null);drawTree(m);open(m);}
    private void frame(Menu m){m.inv.clear();for(int i=0;i<m.inv.getSize();i++)if(i%9==0||i%9==8||i/9==0||i/9==m.inv.getSize()/9-1)m.inv.setItem(i,item(Material.GRAY_STAINED_GLASS_PANE," "));}
    private void preview(Menu m,int slot,Material icon,String name,String detail,int ranks){
        m.inv.setItem(slot,SkillTooltip.preview(icon,name,detail,ranks));
    }
    private void drawTree(Menu m){
        PlayerProfile f=profile(m.player);if(f==null)return;m.inv.clear();
        for(int i:new int[]{9,11,12,14,15,17,18,20,21,23,24,26,27,29,30,32,33,35,36,38,39,41,42,44})m.inv.setItem(i,item(i%9<3?Material.GREEN_STAINED_GLASS_PANE:i%9<6?Material.ORANGE_STAINED_GLASS_PANE:Material.LIGHT_BLUE_STAINED_GLASS_PANE," "));
        for(int i:new int[]{46,47,48,50,51,52})m.inv.setItem(i,item(Material.LIME_STAINED_GLASS_PANE,"Farmer branch connection"));
        m.inv.setItem(49,SkillTooltip.create(new Skill("farmer_starter","Farmer Starter","Use less hunger while performing actions.",1,0,Material.BREAD),1,f,"Use less hunger while performing actions.",r->"15% less hunger exhaustion",null,false));
        m.inv.setItem(45,item(Material.ARROW,"Back"));m.inv.setItem(53,item(Material.BOOK,"Recipes"));
        for(var e:TREE.entrySet()){
            Skill skill=e.getValue();int r=rank(m.player,skill);
            m.inv.setItem(e.getKey(),SkillTooltip.create(skill,r,f,farmerDescription(skill),v->farmerRank(skill,v),null,false));
        }
        preview(m,31,Material.ENCHANTED_BOOK,"Looting","Craft Looting I / II / III",3);
        preview(m,22,Material.WHEAT,"Animal Growth","10% / 20% / 30% faster growth with food",3);
        preview(m,13,Material.COOKED_BEEF,"Wagyu Making","Low hunger, high saturation",1);
        preview(m,3,Material.MAGMA_CREAM,"Fire Resistance Wagyu","Fire resistance",3);
        preview(m,4,Material.SUGAR,"Swiftness Wagyu","Swiftness",3);
        preview(m,5,Material.BLAZE_POWDER,"Strength Wagyu","Strength",3);
        preview(m,34,Material.ENCHANTED_BOOK,"Lure","Craft Lure I / II / III",3);
        preview(m,25,Material.ENCHANTED_BOOK,"Luck of the Sea","Craft Luck of the Sea I / II / III",3);
        preview(m,16,Material.COOKED_COD,"Sushi Making","Medium hunger and saturation",1);
        preview(m,6,Material.PUFFERFISH,"Water Breathing Sushi","Water breathing",3);
        preview(m,7,Material.RABBIT_FOOT,"Luck Sushi","Luck",3);
        preview(m,8,Material.GOLDEN_APPLE,"Absorption Sushi","Absorption",3);
    }
    private String farmerDescription(Skill s){
        if(s==ADJ)return "Harvest nearby mature crops at once.";
        if(s==YIELD)return "Chance to double mature crop drops.";
        if(s==PIE)return "Craft a Pie Oven and bake specialty pies.";
        if(s==INVIS||s==HASTE||s==REGEN)return "Select this effect when baking a pie.";
        if(s==SMOKER)return "Earn more XP from manually smoked food.";
        if(s==RANCH)return "Earn more XP from adult farm animals.";
        return "Earn more XP from fishing.";
    }
    private String farmerRank(Skill s,int r){
        if(s==ADJ)return r+" block radius";
        if(s==YIELD)return (r*10)+"% double yield chance";
        if(s==PIE)return "Pie Oven and pies unlocked";
        if(s==INVIS)return "Invisibility I / "+r*20+"s";
        if(s==HASTE)return "Haste I / "+r*30+"s";
        if(s==REGEN)return "Regeneration I / "+r*5+"s";
        return "+10% XP";
    }
    private ItemStack stationItem(){ItemStack i=item(Material.BEEHIVE,"Character Station","Right-click to open your character menu");var meta=i.getItemMeta();meta.getPersistentDataContainer().set(stationKey,PersistentDataType.BYTE,(byte)1);i.setItemMeta(meta);i.setData(DataComponentTypes.TOOLTIP_DISPLAY,io.papermc.paper.datacomponent.item.TooltipDisplay.tooltipDisplay().addHiddenComponents(Registry.DATA_COMPONENT_TYPE.getOrThrow(NamespacedKey.minecraft("bees")),DataComponentTypes.BLOCK_DATA).build());return i;}
    private boolean stationItem(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(stationKey,PersistentDataType.BYTE);}
    private boolean station(Block b){return b!=null&&b.getType()==Material.BEEHIVE&&b.getState() instanceof TileState t&&t.getPersistentDataContainer().has(stationKey,PersistentDataType.BYTE);}
    void recipes(Player p){Menu m=new Menu(p,"recipes",null);frame(m);m.inv.setItem(11,ovenItem());m.inv.setItem(13,item(Material.PUMPKIN_PIE,"Specialty Pie","Click to view ingredients"));m.inv.setItem(15,stationItem());m.inv.setItem(31,item(Material.ARROW,"Back"));open(m);}
    private void recipe(Player p,String type){Menu m=new Menu(p,type,null);frame(m);m.inv.setItem(31,item(Material.ARROW,"Back to recipes"));
        if(type.equals("pieRecipe")){m.inv.setItem(10,item(Material.WHEAT,"18 Wheat"));m.inv.setItem(11,item(Material.SWEET_BERRIES,"6 Sweet Berries"));m.inv.setItem(19,item(Material.SUGAR,"6 Sugar"));m.inv.setItem(20,item(Material.MILK_BUCKET,"1 Milk Bucket","Empty bucket returned"));m.inv.setItem(13,item(Material.ARROW,"Bake in Pie Oven"));m.inv.setItem(15,item(Material.PUMPKIN_PIE,"Specialty Pie","Choose one unlocked effect","Failure: 6 bone meal"));}
        else{boolean st=type.equals("stationRecipe");int[] grid={1,2,3,10,11,12,19,20,21};for(int i=0;i<9;i++){Material mat=st?(i==4?Material.BOOK:Material.OAK_PLANKS):(i==4?Material.FURNACE:i==7?Material.IRON_INGOT:Material.BRICKS);m.inv.setItem(grid[i],new ItemStack(mat));}m.inv.setItem(13,item(Material.ARROW,"Crafting result"));m.inv.setItem(15,st?stationItem():ovenItem());}open(m);
    }
    @Override public boolean onCommand(CommandSender s,Command c,String label,String[] args){if(s instanceof Player p)recipes(p);else s.sendMessage("Use /recipes in game.");return true;}
    private static final int[] EFFECT_SLOTS={10,12,14,16};
    private void ready(Menu m){frame(m);m.running=false;m.finished=false;
        m.inv.setItem(4,item(Material.PUMPKIN_PIE,"Specialty Pie","Choose one effect below"));
        for(int i=0;i<4;i++){int r=i==0?1:rank(m.player,EFFECTS[i]);m.inv.setItem(EFFECT_SLOTS[i],item(r==0?Material.BARRIER:m.effect==i?Material.LIME_DYE:i==0?Material.PAPER:Material.POTION,EFFECT_NAMES[i]+(m.effect==i?" (selected)":""),r==0?"Locked":i==0?"No potion effect":"Duration: "+duration(i,r)+" seconds"));}
        m.inv.setItem(19,item(Material.WHEAT,"18 Wheat"));m.inv.setItem(21,item(Material.SWEET_BERRIES,"6 Sweet Berries"));m.inv.setItem(23,item(Material.SUGAR,"6 Sugar"));m.inv.setItem(25,item(Material.MILK_BUCKET,"1 Milk Bucket"));
        m.inv.setItem(31,item(Material.LIME_WOOL,"Start Baking","Consumes ingredients when clicked"));m.inv.setItem(35,item(Material.BOOK,"View recipe"));
    }
    private static int duration(int effect,int r){return switch(effect){case 1 -> 20*r;case 2 -> 30*r;case 3 -> 5*r;default -> 0;};}
    private ItemStack pie(int effect,int seconds){ItemStack i=item(Material.PUMPKIN_PIE,effect==0?"Specialty Pie":EFFECT_NAMES[effect]+" Pie","Restores high hunger with low saturation",effect==0?"No potion effect":EFFECT_NAMES[effect]+" I: "+seconds+" seconds");var meta=i.getItemMeta();meta.getPersistentDataContainer().set(pieKey,PersistentDataType.STRING,effect+":"+seconds);i.setItemMeta(meta);i.setData(DataComponentTypes.FOOD,FoodProperties.food().nutrition(14).saturation(2.0f).build());return i;}
    private void start(Menu m){if(!available(m))return;if(m.effect>0&&rank(m.player,EFFECTS[m.effect])==0){ready(m);return;}for(var e:INGREDIENTS.entrySet())if(!m.player.getInventory().containsAtLeast(new ItemStack(e.getKey()),e.getValue())){m.player.sendMessage("Missing ingredients: 18 wheat, 6 sweet berries, 6 sugar, 1 milk bucket.");return;}if(active.containsKey(m.player.getUniqueId()))return;for(var e:INGREDIENTS.entrySet())m.player.getInventory().removeItem(new ItemStack(e.getKey(),e.getValue()));give(m.player,new ItemStack(Material.BUCKET));m.seconds=m.effect==0?0:duration(m.effect,rank(m.player,EFFECTS[m.effect]));m.target=ThreadLocalRandom.current().nextInt(13,17);m.running=true;m.start=System.nanoTime();m.inv.clear();for(int i=0;i<9;i++)m.inv.setItem(i,item(Material.BLACK_STAINED_GLASS_PANE," "));m.inv.setItem(4,item(Material.PUMPKIN_PIE,"Baking Pie","Stop when the marker reaches green"));m.inv.setItem(31,item(Material.LIME_WOOL,"Take Pie Out"));active.put(m.player.getUniqueId(),m);drawTrack(m,0);}
    private void drawTrack(Menu m,int marker){m.marker=marker;for(int i=0;i<18;i++)m.inv.setItem(i+9, item(i==marker?(i==m.target?Material.LIME_WOOL:Material.WHITE_WOOL):i==m.target?Material.LIME_STAINED_GLASS_PANE:i<marker?Material.ORANGE_STAINED_GLASS_PANE:Material.GRAY_STAINED_GLASS_PANE,i==marker?"Current position":i==m.target?"Perfect timing":" "));}
    private void finish(Menu m,boolean success,String detail){if(!active.remove(m.player.getUniqueId(),m))return;m.running=false;m.finished=true;give(m.player,success?pie(m.effect,m.seconds):new ItemStack(Material.BONE_MEAL,6));if(success){PlayerProfile f=profile(m.player);if(f!=null)plugin.awardProfessionXP(m.player,f,50);}m.player.sendMessage(detail+(success?" - pie received.":" - received 6 bone meal."));m.inv.clear();m.inv.setItem(13,item(success?Material.LIME_WOOL:Material.RED_WOOL,detail));m.inv.setItem(31,item(Material.ARROW,"Bake another pie"));}
    void tick(){long now=System.nanoTime();for(Menu m:List.copyOf(active.values())){if(!available(m)){finish(m,false,"Baking interrupted");continue;}int marker=(int)((now-m.start)/SLOT_NS);if(marker>=18)finish(m,false,"Burnt pie");else if(marker!=m.marker)drawTrack(m,marker);}}
    void shutdown(){for(Menu m:List.copyOf(active.values()))finish(m,false,"Baking interrupted");Bukkit.removeRecipe(recipeKey);Bukkit.removeRecipe(stationRecipeKey);decor.shutdown();}
    @EventHandler public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;e.setCancelled(true);if(!e.getWhoClicked().equals(m.player)||e.getRawSlot()<0||e.getRawSlot()>=m.inv.getSize()||(e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.RIGHT))return;int slot=e.getRawSlot();if(m.type.equals("tree")){PlayerProfile f=profile(m.player);if(f==null)return;if(slot==45){later(m,()->back.accept(m.player));return;}if(slot==53){later(m,()->recipes(m.player));return;}Skill s=TREE.get(slot);if(s!=null){if(f.upgradeSkill(s)){if(s==PIE)m.player.discoverRecipe(recipeKey);plugin.savePlayerData();drawTree(m);}else m.player.sendMessage("Skill locked, maxed, or not enough skill points.");}return;}if(m.type.equals("recipes")){String type=switch(slot){case 11->"ovenRecipe";case 13->"pieRecipe";case 15->"stationRecipe";default->null;};if(type!=null)later(m,()->recipe(m.player,type));else if(slot==31)later(m,()->plugin.openCharacterMenu(m.player));return;}if(m.type.endsWith("Recipe")){if(slot==31)later(m,()->recipes(m.player));return;}if(m.running){if(slot==31){int marker=(int)((System.nanoTime()-m.start)/SLOT_NS);boolean pass=available(m)&&marker==m.target;finish(m,pass,pass?"Perfect pie":marker<m.target?"Undercooked pie":"Burnt pie");}return;}if(m.finished){if(slot==31&&available(m))ready(m);return;}if(!available(m))return;for(int effect=0;effect<4;effect++)if(slot==EFFECT_SLOTS[effect]){if(effect==0||rank(m.player,EFFECTS[effect])>0){m.effect=effect;ready(m);}return;}if(slot==31)start(m);else if(slot==35)later(m,()->recipe(m.player,"pieRecipe"));}
    private void later(Menu m,Runnable task){Bukkit.getScheduler().runTask(plugin,()->{if(m.player.isOnline()&&m.player.getOpenInventory().getTopInventory()==m.inv)task.run();});}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    @EventHandler public void close(InventoryCloseEvent e){if(e.getInventory().getHolder() instanceof Menu m&&m.running)finish(m,false,"Baking interrupted");}
    @EventHandler public void quit(PlayerQuitEvent e){Menu m=active.get(e.getPlayer().getUniqueId());if(m!=null)finish(m,false,"Baking interrupted");}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e){if(e.getRecipe() instanceof Keyed k&&k.getKey().equals(recipeKey)&&(!(e.getWhoClicked() instanceof Player p)||rank(p,PIE)==0))e.setCancelled(true);}
    @EventHandler public void prepare(PrepareItemCraftEvent e){if(e.getRecipe() instanceof Keyed k&&k.getKey().equals(recipeKey)&&(!(e.getView().getPlayer() instanceof Player p)||rank(p,PIE)==0))e.getInventory().setResult(null);}
    @EventHandler(ignoreCancelled=true) public void crafter(CrafterCraftEvent e){if(ovenItem(e.getResult())||stationItem(e.getResult()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void place(BlockPlaceEvent e){if(e.getBlockPlaced().getState() instanceof TileState t){if(ovenItem(e.getItemInHand())){t.getPersistentDataContainer().set(ovenKey,PersistentDataType.BYTE,(byte)1);t.update();decor.refresh(e.getBlockPlaced());}else if(stationItem(e.getItemInHand())){t.getPersistentDataContainer().set(stationKey,PersistentDataType.BYTE,(byte)1);t.update();decor.refresh(e.getBlockPlaced());}}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void interact(PlayerInteractEvent e){if(e.getAction()!=Action.RIGHT_CLICK_BLOCK)return;if(station(e.getClickedBlock())){e.setCancelled(true);if(e.getHand()==EquipmentSlot.HAND)plugin.openCharacterMenu(e.getPlayer());return;}if(!oven(e.getClickedBlock()))return;e.setCancelled(true);if(e.getHand()!=EquipmentSlot.HAND)return;Player p=e.getPlayer();if(rank(p,PIE)==0){p.sendMessage("Unlock Pie Making first.");return;}Menu m=new Menu(p,"oven",e.getClickedBlock());ready(m);open(m);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void breakOven(BlockBreakEvent e){boolean st=station(e.getBlock());if(!st&&!oven(e.getBlock()))return;e.setDropItems(false);decor.remove(e.getBlock());if(e.getPlayer().getGameMode()!=GameMode.CREATIVE&&(st||e.getBlock().isPreferredTool(e.getPlayer().getInventory().getItemInMainHand())))e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation(),st?stationItem():ovenItem());}
    @EventHandler(ignoreCancelled=true) public void move(InventoryMoveItemEvent e){if(e.getDestination().getHolder() instanceof BlockState b&&oven(b.getBlock())||e.getSource().getHolder() instanceof BlockState s&&oven(s.getBlock()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void burn(FurnaceBurnEvent e){if(oven(e.getBlock()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void eat(PlayerItemConsumeEvent e){ItemStack i=e.getItem();if(!i.hasItemMeta())return;String data=i.getItemMeta().getPersistentDataContainer().get(pieKey,PersistentDataType.STRING);if(data==null)return;String[] parts=data.split(":");try{int effect=Integer.parseInt(parts[0]),seconds=Integer.parseInt(parts[1]);PotionEffectType type=switch(effect){case 1->PotionEffectType.INVISIBILITY;case 2->PotionEffectType.HASTE;case 3->PotionEffectType.REGENERATION;default->null;};if(type!=null&&seconds>0&&seconds<=300){Player p=e.getPlayer();Bukkit.getScheduler().runTask(plugin,()->{if(!e.isCancelled()&&p.isOnline()&&!p.isDead())p.addPotionEffect(new PotionEffect(type,seconds*20,0));});}}catch(RuntimeException ignored){}}
    private boolean mature(Block b){return CROPS.contains(b.getType())&&b.getBlockData() instanceof Ageable a&&a.getAge()==a.getMaximumAge();}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void harvest(BlockBreakEvent e){Player p=e.getPlayer();PlayerProfile f=profile(p);if(f==null||p.getGameMode()!=GameMode.SURVIVAL||!e.isDropItems())return;
        if(!mature(e.getBlock())){double value=switch(e.getBlock().getType()){case PUMPKIN,MELON->1;case SUGAR_CANE->.5;case BAMBOO,KELP,KELP_PLANT->.25;case SWEET_BERRY_BUSH->e.getBlock().getBlockData() instanceof Ageable a && a.getAge()==a.getMaximumAge()?.5:0;default->0;};if(value>0&&!plugin.placedBlocks.farmPlaced(e.getBlock()))xp(p,value,null);return;}xp(p,e.getBlock().getType()==Material.NETHER_WART?2:1,null);int radius=rank(p,ADJ);if(radius==0||!harvesting.add(p.getUniqueId()))return;Block origin=e.getBlock();try{for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){if(x==0&&z==0)continue;Block b=origin.getRelative(x,0,z);if(mature(b)&&plugin.canBreakKingdomBlock(p,b))p.breakBlock(b);}}finally{harvesting.remove(p.getUniqueId());}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cropDrops(BlockDropItemEvent e){if(!CROPS.contains(e.getBlockState().getType())||!(e.getBlockState().getBlockData() instanceof Ageable a)||a.getAge()!=a.getMaximumAge()||e.getPlayer().getGameMode()!=GameMode.SURVIVAL)return;int r=rank(e.getPlayer(),YIELD);if(r==0||ThreadLocalRandom.current().nextDouble()>=r*.1)return;for(Item entity:e.getItems()){ItemStack stack=entity.getItemStack();int total=stack.getAmount()*2;stack.setAmount(Math.min(total,stack.getMaxStackSize()));entity.setItemStack(stack);if(total>stack.getAmount()){ItemStack extra=stack.clone();extra.setAmount(total-stack.getAmount());entity.getWorld().dropItemNaturally(entity.getLocation(),extra);}}}
    private void xp(Player p,double base,Skill bonus){
        PlayerProfile f=profile(p);if(f==null||p.getGameMode()!=GameMode.SURVIVAL||f.level>=f.maxLevel())return;
        int units=(int)Math.round(base*(bonus!=null&&rank(p,bonus)>0?110:100))+f.farmerXpHundredths;
        f.farmerXpHundredths=units%100;
        plugin.awardProfessionXP(p,f,units/100);
    }
    private ItemStack input(Block b){return b.getState() instanceof Smoker s?s.getInventory().getSmelting():null;}
    private int count(ItemStack i){return i==null||i.getType().isAir()?0:i.getAmount();}
    private void trackInput(Player p,Block b){
        ItemStack old=input(b);int before=count(old);Material type=before==0?Material.AIR:old.getType();Location l=b.getLocation();
        Object ticket=new Object();
        if(pendingSmokeInputs.put(l,ticket)!=null){pendingSmokeInputs.remove(l);smokeInputs.remove(l);return;}
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!pendingSmokeInputs.remove(l,ticket))return;
            if(b.getType()!=Material.SMOKER){smokeInputs.remove(l);return;}
            ItemStack current=input(b);int after=count(current);SmokeInput known=smokeInputs.get(l);
            if(after==0){smokeInputs.remove(l);return;}
            if(before==after&&type==current.getType())return;
            if(profile(p)==null||p.getGameMode()!=GameMode.SURVIVAL){smokeInputs.remove(l);return;}
            if(before==0||type!=current.getType())smokeInputs.put(l,new SmokeInput(p.getUniqueId(),current.getType(),after));
            else if(known!=null&&known.owner().equals(p.getUniqueId())&&known.material()==type&&known.count()==before)smokeInputs.put(l,new SmokeInput(p.getUniqueId(),type,after));
            else smokeInputs.remove(l);
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerInput(InventoryClickEvent e){
        if(e.getWhoClicked() instanceof Player p&&e.getView().getTopInventory().getHolder() instanceof Smoker s&&(e.getRawSlot()==0||e.isShiftClick()))trackInput(p,s.getBlock());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerDrag(InventoryDragEvent e){
        if(e.getWhoClicked() instanceof Player p&&e.getView().getTopInventory().getHolder() instanceof Smoker s&&e.getRawSlots().contains(0))trackInput(p,s.getBlock());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerMove(InventoryMoveItemEvent e){if(e.getDestination().getHolder() instanceof Smoker s){smokeInputs.remove(s.getLocation());pendingSmokeInputs.remove(s.getLocation());}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smoker(FurnaceSmeltEvent e){
        if(e.getBlock().getType()!=Material.SMOKER)return;Location l=e.getBlock().getLocation();SmokeInput known=smokeInputs.get(l);
        if(known==null)return;
        if(known.material()!=e.getSource().getType()||known.count()!=count(input(e.getBlock()))){smokeInputs.remove(l);return;}
        if(known.count()<=1)smokeInputs.remove(l);else smokeInputs.put(l,new SmokeInput(known.owner(),known.material(),known.count()-1));
        Player p=Bukkit.getPlayer(known.owner());if(p!=null)xp(p,.5,SMOKER);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerBreak(BlockBreakEvent e){if(e.getBlock().getType()==Material.SMOKER){smokeInputs.remove(e.getBlock().getLocation());pendingSmokeInputs.remove(e.getBlock().getLocation());}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerExplode(EntityExplodeEvent e){for(Block b:e.blockList()){smokeInputs.remove(b.getLocation());pendingSmokeInputs.remove(b.getLocation());}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerExplode(BlockExplodeEvent e){for(Block b:e.blockList()){smokeInputs.remove(b.getLocation());pendingSmokeInputs.remove(b.getLocation());}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void berries(PlayerHarvestBlockEvent e){if(e.getHarvestedBlock().getType()==Material.SWEET_BERRY_BUSH)xp(e.getPlayer(),.5,null);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void breed(EntityBreedEvent e){if(e.getBreeder() instanceof Player p&&farmAnimal(e.getEntity()))xp(p,5,null);}
    private boolean farmAnimal(LivingEntity e){return switch(e.getType().name()){case "COW","MOOSHROOM","PIG","SHEEP","CHICKEN","RABBIT","GOAT","HORSE","DONKEY","MULE","LLAMA","CAMEL"->true;default->false;};}
    @EventHandler(ignoreCancelled=true) public void animal(EntityDeathEvent e){if(e.getEntity() instanceof Animals a&&a.isAdult()&&farmAnimal(a)&&a.getKiller()!=null)xp(a.getKiller(),3,RANCH);}
    @EventHandler(ignoreCancelled=true) public void fish(PlayerFishEvent e){if(e.getState()==PlayerFishEvent.State.CAUGHT_FISH&&e.getCaught() instanceof Item i){double value=switch(i.getItemStack().getType()){case COD,SALMON,TROPICAL_FISH,PUFFERFISH->6;case BOW,FISHING_ROD,ENCHANTED_BOOK,NAME_TAG,NAUTILUS_SHELL,SADDLE->12;default->2;};xp(e.getPlayer(),value,FISH);}}
    @EventHandler(ignoreCancelled=true) public void hunger(EntityExhaustionEvent e){if(e.getEntity() instanceof Player p&&profile(p)!=null)e.setExhaustion(e.getExhaustion()*.85f);}
    @EventHandler(ignoreCancelled=true) public void beeEnter(EntityEnterBlockEvent e){if(station(e.getBlock()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void stationPiston(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(this::station))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void stationRetract(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(this::station))e.setCancelled(true);}
    @EventHandler public void join(PlayerJoinEvent e){e.getPlayer().discoverRecipe(stationRecipeKey);if(rank(e.getPlayer(),PIE)>0)e.getPlayer().discoverRecipe(recipeKey);else e.getPlayer().undiscoverRecipe(recipeKey);}
}
