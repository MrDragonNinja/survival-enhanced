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
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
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
    private final NamespacedKey ovenKey, pieKey, recipeKey, stationKey, stationRecipeKey, grillRecipeKey, sushiRecipeKey, specialtyKey;
    private final Set<UUID> feeding = new HashSet<>();
    private final OvenDecor decor;
    private final Map<UUID, Menu> active = new HashMap<>();
    private final Set<UUID> harvesting = new HashSet<>();
    private final Map<Location, SmokeInput> smokeInputs = new HashMap<>();
    private final Map<Location, Object> pendingSmokeInputs = new HashMap<>();
    private record SmokeInput(UUID owner, Material material, int count) {}
    static int spentPoints(PlayerProfile p){return TREE.values().stream().mapToInt(s->s.spentAtRank(p.getSkillLevel(s.id))).sum();}
    static void migrateSkills(PlayerProfile p){
        SkillMigration.fit(p,TREE.values());
    }
    private final java.util.function.Consumer<Player> back;
    private static final long SLOT_NS = 500_000_000L;
    private static final Skill START = new Skill("farmer_starter", "Farmer Starter", "" + Balance.text("farmer.hunger-saving-percent") + "% slower hunger depletion", 1, 0, Material.BREAD);
    private static final Skill SMOKER = new Skill("farmer_smoker", "Agricultural Expertise", "+" + Balance.text("farmer.path-xp-percent") + "% Farmer XP from harvesting crops", 1, 2, Material.WHEAT, null, 0, START);
    private static final Skill ADJ = new Skill("farmer_adjacent", "Adjacent Harvest", "Harvest mature crops within 1 / 2 / 3 blocks", 3, 1, Material.IRON_HOE, null, 0, SMOKER);
    private static final Skill YIELD = new Skill("farmer_yield", "More Yield", "Chance of double crop drops", 3, 1, Material.WHEAT, null, 0, ADJ);
    private static final Skill PIE = new Skill("farmer_pie", "Pie Making", "Unlock Pie Oven and specialty pies", 1, 2, Material.PUMPKIN_PIE, null, 0, YIELD);
    private static final Skill INVIS = new Skill("farmer_invisibility", "Invisibility Pie", "Invisibility I: 20 / 40 / 60 seconds", 3, 1, Material.POTION, null, 0, PIE);
    private static final Skill HASTE = new Skill("farmer_haste", "Haste Pie", "Haste I: 30 / 60 / 90 seconds", 3, 1, Material.GOLDEN_PICKAXE, null, 0, PIE);
    private static final Skill REGEN = new Skill("farmer_regeneration", "Regeneration Pie", "Regeneration I: 5 / 10 / 15 seconds", 3, 1, Material.APPLE, null, 0, PIE);
    private static final Skill RANCH = new Skill("farmer_ranch_xp", "Rancher XP", "+" + Balance.text("farmer.path-xp-percent") + "% Farmer XP from breeding and killing adult farm animals", 1, 2, Material.COOKED_BEEF, null, 0, START);
    private static final Skill LOOTING = new Skill("farmer_looting", "Looting", "Craft Looting I / II / III books", 3, 1, Material.ENCHANTED_BOOK, null, 0, RANCH);
    private static final Skill GROWTH = new Skill("farmer_animal_growth", "Animal Growth", "Reduce remaining growth time when feeding young animals", 3, 1, Material.WHEAT, null, 0, LOOTING);
    private static final Skill WAGYU = new Skill("farmer_wagyu", "Wagyu Making", "Unlock Wagyu Grill and wagyu", 1, 2, Material.COOKED_BEEF, null, 0, GROWTH);
    private static final Skill FIRE = new Skill("farmer_fire_resistance", "Fire Resistance Wagyu", "Fire Resistance I: 30 / 60 / 90 seconds", 3, 1, Material.FLINT, null, 0, WAGYU);
    private static final Skill SPEED = new Skill("farmer_swiftness", "Swiftness Wagyu", "Swiftness I: 20 / 40 / 60 seconds", 3, 1, Material.SUGAR, null, 0, WAGYU);
    private static final Skill STRENGTH = new Skill("farmer_strength", "Strength Wagyu", "Strength I: 10 / 20 / 30 seconds", 3, 1, Material.IRON_INGOT, null, 0, WAGYU);
    private static final Skill FISH = new Skill("farmer_fish_xp", "Fisher XP", "+" + Balance.text("farmer.path-xp-percent") + "% Farmer XP from fishing", 1, 2, Material.FISHING_ROD, null, 0, START);
    private static final Skill LURE = new Skill("farmer_lure", "Lure", "Craft Lure I / II / III books", 3, 1, Material.ENCHANTED_BOOK, null, 0, FISH);
    private static final Skill SEA = new Skill("farmer_luck_of_the_sea", "Luck of the Sea", "Craft Luck of the Sea I / II / III books", 3, 1, Material.ENCHANTED_BOOK, null, 0, LURE);
    private static final Skill SUSHI = new Skill("farmer_sushi", "Sushi Making", "Unlock Sushi Preparation Station and sushi", 1, 2, Material.COOKED_COD, null, 0, SEA);
    private static final Skill WATER = new Skill("farmer_water_breathing", "Water Breathing Sushi", "Water Breathing I: 60 / 120 / 180 seconds", 3, 1, Material.WATER_BUCKET, null, 0, SUSHI);
    private static final Skill LUCK = new Skill("farmer_luck", "Luck Sushi", "Luck I: 60 / 120 / 180 seconds", 3, 1, Material.RABBIT_FOOT, null, 0, SUSHI);
    private static final Skill ABSORB = new Skill("farmer_absorption", "Absorption Sushi", "2 / 4 / 6 extra hearts for 120 seconds", 3, 1, Material.GOLDEN_APPLE, null, 0, SUSHI);
    private static final Map<Integer,Skill> TREE = Map.ofEntries(
        Map.entry(37,SMOKER),Map.entry(28,ADJ),Map.entry(19,YIELD),Map.entry(10,PIE),Map.entry(0,INVIS),Map.entry(1,HASTE),Map.entry(2,REGEN),
        Map.entry(40,RANCH),Map.entry(31,LOOTING),Map.entry(22,GROWTH),Map.entry(13,WAGYU),Map.entry(3,FIRE),Map.entry(4,SPEED),Map.entry(5,STRENGTH),
        Map.entry(43,FISH),Map.entry(34,LURE),Map.entry(25,SEA),Map.entry(16,SUSHI),Map.entry(6,WATER),Map.entry(7,LUCK),Map.entry(8,ABSORB));
    private enum Dish {
        PIE("Specialty Pie", "Pie Oven", Material.FURNACE, Material.PUMPKIN_PIE, Material.BRICKS, FarmerCooking.PIE, new Skill[]{INVIS,HASTE,REGEN}, new String[]{"Invisibility","Haste","Regeneration"}, new int[]{20,30,5}, 12,4,
            Map.of(Material.WHEAT,6,Material.SWEET_BERRIES,3,Material.SUGAR,2,Material.MILK_BUCKET,1)),
        WAGYU("Wagyu", "Wagyu Grill", Material.SMOKER, Material.COOKED_BEEF, Material.BRICKS, FarmerCooking.WAGYU, new Skill[]{FIRE,SPEED,STRENGTH}, new String[]{"Fire Resistance","Swiftness","Strength"}, new int[]{30,20,10},10,16,
            Map.of(Material.CARROT,2,Material.POTATO,2,Material.BEEF,2)),
        SUSHI("Sushi", "Sushi Preparation Station", Material.BARREL, Material.COOKED_COD, Material.OAK_PLANKS, FarmerCooking.SUSHI, new Skill[]{WATER,LUCK,ABSORB}, new String[]{"Water Breathing","Luck","Absorption"}, new int[]{60,60,120},12,10,
            Map.of(Material.KELP,6,Material.SALMON,3));
        final String food, station;
        final Material block, icon, casing;
        final Skill unlock;
        final Skill[] effects;
        final String[] names;
        final int[] seconds;
        final int hunger, saturation;
        final Map<Material,Integer> ingredients;
        Dish(String food,String station,Material block,Material icon,Material casing,Skill unlock,Skill[] effects,String[] names,int[] seconds,int hunger,int saturation,Map<Material,Integer> ingredients){
            this.food=food;this.station=station;this.block=block;this.icon=icon;this.casing=casing;this.unlock=unlock;this.effects=effects;this.names=names;this.seconds=seconds;this.hunger=hunger;this.saturation=saturation;this.ingredients=ingredients;
        }
        Map<Material,Integer> extra(int effect){
            if(effect==0)return Map.of();
            return switch(this){
                case PIE -> switch(effect){case 1->Map.of(Material.INK_SAC,2,Material.SPIDER_EYE,1);case 2->Map.of(Material.GOLD_INGOT,2);default->Map.of(Material.APPLE,2);};
                case WAGYU -> switch(effect){case 1->Map.of(Material.FLINT,4);case 2->Map.of(Material.SUGAR,4);default->Map.of(Material.IRON_INGOT,4);};
                case SUSHI -> switch(effect){case 1->Map.of(Material.WATER_BUCKET,1);case 2->Map.of(Material.EMERALD,2);default->Map.of(Material.GOLD_INGOT,2);};
            };
        }
        Map<Material,Integer> requirements(int effect){Map<Material,Integer> result=new EnumMap<>(Material.class);result.putAll(ingredients);extra(effect).forEach((k,v)->result.merge(k,v,Integer::sum));return result;}
        int duration(int effect,int rank){return effect==0?0:this==SUSHI&&effect==3?120:seconds[effect-1]*rank;}
        int amplifier(int effect,int rank){return this==SUSHI&&effect==3?Math.max(0,rank-1):0;}
        String effectName(int effect){return effect==0?"None":names[effect-1];}
        String foodRecipe(){return name().toLowerCase(Locale.ROOT)+"FoodRecipe";}
        String blockRecipe(){return name().toLowerCase(Locale.ROOT)+"BlockRecipe";}
        static Dish of(Material mat){for(Dish d:values())if(d.block==mat)return d;return null;}
    }
    private enum BookType {
        LOOT("Looting", LOOTING, Enchantment.LOOTING), FISH_LURE("Lure", LURE, Enchantment.LURE), SEA_LUCK("Luck of the Sea", SEA, Enchantment.LUCK_OF_THE_SEA);
        final String label;final Skill skill;final Enchantment enchantment;
        BookType(String label,Skill skill,Enchantment enchantment){this.label=label;this.skill=skill;this.enchantment=enchantment;}
        String recipe(){return name().toLowerCase(Locale.ROOT)+"BookRecipe";}
        Map<Material,Integer> ingredients(int rank){return Map.of(Material.BOOK,1,Material.LAPIS_LAZULI,4*rank,Material.EMERALD,rank);}
    }
    private static final Set<Material> CROPS = Set.of(Material.WHEAT,Material.CARROTS,Material.POTATOES,Material.BEETROOTS,Material.NETHER_WART);

    private static final class Menu implements InventoryHolder {
        final Player player;
        final String type;
        final Inventory inv;
        final Block oven;
        final Dish dish;
        int effect, seconds, amplifier, target, marker = -1;
        boolean running, finished;
        long start;
        Menu(Player player,String type,Block oven) {
            this.player=player; this.type=type; this.oven=oven;
            dish=oven==null?null:Dish.of(oven.getType());
            String title=switch(type){case "tree" -> "Farmer Skill Tree";case "recipes" -> "Custom Recipes";case "stationRecipe" -> "Character Station Recipe";case "oven" -> dish.station;default -> "Recipe";};
            for(Dish d:Dish.values())if(type.equals(d.foodRecipe()))title=d.food+" Recipe";else if(type.equals(d.blockRecipe()))title=d.station+" Recipe";
            for(BookType book:BookType.values())if(type.equals(book.recipe()))title=book.label+" Books";
            inv=Bukkit.createInventory(this,type.equals("tree")?54:type.equals("recipes")?45:36,Component.text(title));
        }
        @Override public Inventory getInventory(){return inv;}
    }

    FarmerCooking(EnhancedMinecraft plugin,java.util.function.Consumer<Player> back) {
        this.plugin=plugin; this.back=back;
        ovenKey=new NamespacedKey(plugin,"pie_oven"); pieKey=new NamespacedKey(plugin,"specialty_pie"); recipeKey=new NamespacedKey(plugin,"pie_oven_recipe");
        stationKey=new NamespacedKey(plugin,"character_station"); stationRecipeKey=new NamespacedKey(plugin,"character_station_recipe");
        grillRecipeKey=new NamespacedKey(plugin,"wagyu_grill_recipe");sushiRecipeKey=new NamespacedKey(plugin,"sushi_station_recipe");specialtyKey=new NamespacedKey(plugin,"specialty_food");
        decor=new OvenDecor(plugin,this::oven,this::station,b->active.values().stream().anyMatch(m->b.equals(m.oven)));
        Bukkit.getPluginManager().registerEvents(decor,plugin);
        ShapedRecipe station=new ShapedRecipe(stationRecipeKey,stationItem());
        station.shape("PPP","PBP","PPP"); station.setIngredient('P',Material.OAK_PLANKS); station.setIngredient('B',Material.BOOK);
        Bukkit.removeRecipe(stationRecipeKey); Bukkit.addRecipe(station);
        for(Dish d:Dish.values()){
            NamespacedKey key=recipeKey(d);ShapedRecipe recipe=new ShapedRecipe(key,ovenItem(d));
            recipe.shape("BBB","BFB","BIB");recipe.setIngredient('B',d.casing);recipe.setIngredient('F',d.block);recipe.setIngredient('I',Material.IRON_INGOT);
            Bukkit.removeRecipe(key);Bukkit.addRecipe(recipe);
        }
    }
    private NamespacedKey recipeKey(Dish d){return switch(d){case PIE->recipeKey;case WAGYU->grillRecipeKey;case SUSHI->sushiRecipeKey;};}
    private Dish recipeDish(Recipe r){if(r instanceof Keyed k)for(Dish d:Dish.values())if(recipeKey(d).equals(k.getKey()))return d;return null;}
    private PlayerProfile profile(Player p){PlayerProfile f=plugin.profiles.get(p.getUniqueId());return f!=null&&f.profession==Profession.FARMER&&!plugin.isHellraiser(p.getUniqueId())?f:null;}
    private int rank(Player p,Skill skill){PlayerProfile f=profile(p);return f==null?0:Math.max(0,Math.min(skill.maxLevel,f.getSkillLevel(skill.id)));}
    private ItemStack item(Material m,String name,String... lore){ItemStack i=new ItemStack(m);ItemMeta meta=i.getItemMeta();meta.displayName(Component.text(name,NamedTextColor.GOLD).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false));meta.lore(Arrays.stream(lore).map(s->Component.text(s,NamedTextColor.GRAY).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false)).toList());i.setItemMeta(meta);return i;}
    private ItemStack ovenItem(Dish dish){ItemStack i=item(dish.block,dish.station,"Prepare "+dish.food);var meta=i.getItemMeta();meta.getPersistentDataContainer().set(ovenKey,PersistentDataType.BYTE,(byte)1);i.setItemMeta(meta);return i;}
    private boolean ovenItem(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(ovenKey,PersistentDataType.BYTE);}
    private boolean oven(Block b){return b!=null&&Dish.of(b.getType())!=null&&b.getState() instanceof TileState t&&t.getPersistentDataContainer().has(ovenKey,PersistentDataType.BYTE);}
    private boolean available(Menu m){return m.player.isOnline()&&!m.player.isDead()&&m.dish!=null&&rank(m.player,m.dish.unlock)>0&&oven(m.oven)&&Dish.of(m.oven.getType())==m.dish&&m.player.getWorld().equals(m.oven.getWorld())&&m.player.getLocation().distanceSquared(m.oven.getLocation().add(.5,.5,.5))<=64;}
    private void give(Player p,ItemStack i){for(ItemStack left:p.getInventory().addItem(i).values())p.getWorld().dropItemNaturally(p.getLocation(),left);}
    private void open(Menu m){m.player.openInventory(m.inv);}
    void openTree(Player p){if(profile(p)==null)return;Menu m=new Menu(p,"tree",null);drawTree(m);open(m);}
    private void frame(Menu m){m.inv.clear();for(int i=0;i<m.inv.getSize();i++)if(i%9==0||i%9==8||i/9==0||i/9==m.inv.getSize()/9-1)m.inv.setItem(i,item(Material.GRAY_STAINED_GLASS_PANE," "));}
    private void drawTree(Menu m){
        PlayerProfile f=profile(m.player);if(f==null)return;m.inv.clear();
        for(int i:new int[]{9,11,12,14,15,17,18,20,21,23,24,26,27,29,30,32,33,35,36,38,39,41,42,44})m.inv.setItem(i,item(i%9<3?Material.GREEN_STAINED_GLASS_PANE:i%9<6?Material.ORANGE_STAINED_GLASS_PANE:Material.LIGHT_BLUE_STAINED_GLASS_PANE," "));
        for(int i:new int[]{46,47,48,50,51,52})m.inv.setItem(i,item(Material.LIME_STAINED_GLASS_PANE,"Farmer branch connection"));
        m.inv.setItem(49,SkillTooltip.create(START,rank(m.player,START),f,"Use less hunger while performing actions.",r->Balance.text("farmer.hunger-saving-percent")+"% less hunger exhaustion",null,false));
        m.inv.setItem(45,item(Material.ARROW,"Back"));m.inv.setItem(53,item(Material.BOOK,"Recipes"));
        for(var e:TREE.entrySet()){
            Skill skill=e.getValue();int r=rank(m.player,skill);
            m.inv.setItem(e.getKey(),SkillTooltip.create(skill,r,f,farmerDescription(skill),v->farmerRank(skill,v),null,false));
        }
    }
    private String farmerDescription(Skill s){
        if(s==ADJ)return "Harvest nearby mature crops at once.";
        if(s==YIELD)return "Chance to double mature crop drops.";
        if(s==SMOKER)return "Earn more XP from harvesting crops.";
        if(s==RANCH)return "Earn more XP from breeding and killing adult farm animals.";
        if(s==FISH)return "Earn more XP from fishing.";
        if(s==GROWTH)return "Feeding a young animal reduces its remaining growth time further.";
        for(BookType b:BookType.values())if(s==b.skill)return "Craft enchanted books in /recipes. Apply them with an anvil.";
        for(Dish d:Dish.values()){
            if(s==d.unlock)return "Craft a "+d.station+" and prepare "+d.food+".";
            for(Skill effect:d.effects)if(s==effect)return "Select this effect when preparing "+d.food+".";
        }
        return s.description;
    }
    private String farmerRank(Skill s,int r){
        if(s==ADJ)return r+" block radius";
        if(s==YIELD)return Balance.format(r*Balance.get("farmer.yield-per-rank-percent"))+"% double yield chance";
        if(s==GROWTH)return Balance.format(r*Balance.get("farmer.growth-per-rank-percent"))+"% less remaining growth time after feeding";
        for(BookType b:BookType.values())if(s==b.skill)return b.label+" "+roman(r)+" books";
        for(Dish d:Dish.values()){
            if(s==d.unlock)return d.station+" and "+d.food+" unlocked";
            for(int i=0;i<3;i++)if(s==d.effects[i])return effectDetail(d,i+1,r);
        }
        return "+" + Balance.text("farmer.path-xp-percent") + "% XP";
    }
    private static String roman(int r){return switch(r){case 1->"I";case 2->"II";case 3->"III";default->Integer.toString(r);};}
    private static String effectDetail(Dish dish,int effect,int rank){return dish==Dish.SUSHI&&effect==3?(2*rank)+" extra hearts / 120s":dish.effectName(effect)+" I / "+dish.duration(effect,rank)+"s";}
    private ItemStack stationItem(){ItemStack i=item(Material.BEEHIVE,"Character Station","Right-click to open your character menu");var meta=i.getItemMeta();meta.getPersistentDataContainer().set(stationKey,PersistentDataType.BYTE,(byte)1);i.setItemMeta(meta);i.setData(DataComponentTypes.TOOLTIP_DISPLAY,io.papermc.paper.datacomponent.item.TooltipDisplay.tooltipDisplay().addHiddenComponents(Registry.DATA_COMPONENT_TYPE.getOrThrow(NamespacedKey.minecraft("bees")),DataComponentTypes.BLOCK_DATA).build());return i;}
    private boolean stationItem(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(stationKey,PersistentDataType.BYTE);}
    private boolean station(Block b){return b!=null&&b.getType()==Material.BEEHIVE&&b.getState() instanceof TileState t&&t.getPersistentDataContainer().has(stationKey,PersistentDataType.BYTE);}
    void recipes(Player p){Menu m=new Menu(p,"recipes",null);frame(m);
        int[] blocks={10,13,16};int[] foods={19,22,25};int i=0;
        for(Dish d:Dish.values()){m.inv.setItem(blocks[i],ovenItem(d));m.inv.setItem(foods[i],item(d.icon,d.food,"Click to view ingredients"));i++;}
        m.inv.setItem(2,stationItem());
        m.inv.setItem(6,plugin.forgeStation.item());
        m.inv.setItem(28,item(Material.ENCHANTED_BOOK,"Looting Books","Click to view recipes"));
        m.inv.setItem(31,item(Material.ENCHANTED_BOOK,"Lure Books","Click to view recipes"));
        m.inv.setItem(34,item(Material.ENCHANTED_BOOK,"Luck of the Sea Books","Click to view recipes"));
        m.inv.setItem(40,item(Material.ARROW,"Back"));open(m);
    }
    private String materialName(Material m){String name=m.name().toLowerCase(Locale.ROOT).replace('_',' ');return Character.toUpperCase(name.charAt(0))+name.substring(1);}
    private ItemStack ingredient(Material m,int amount){ItemStack stack=item(m,amount+" x "+materialName(m));stack.setAmount(Math.min(amount,stack.getMaxStackSize()));return stack;}
    private List<Map.Entry<Material,Integer>> ingredients(Map<Material,Integer> map){return map.entrySet().stream().sorted(java.util.Comparator.comparing(e->e.getKey().name())).toList();}
    private void showIngredients(Menu m,Map<Material,Integer> map,int[] slots){int i=0;for(var e:ingredients(map))m.inv.setItem(slots[i++],ingredient(e.getKey(),e.getValue()));}
    private String ingredientText(Map<Material,Integer> map){return ingredients(map).stream().map(e->e.getValue()+" "+materialName(e.getKey())).reduce((a,b)->a+", "+b).orElse("");}
    private ItemStack bookItem(BookType type,int rank){ItemStack stack=new ItemStack(Material.ENCHANTED_BOOK);EnchantmentStorageMeta meta=(EnchantmentStorageMeta)stack.getItemMeta();meta.addStoredEnchant(type.enchantment,rank,false);stack.setItemMeta(meta);return stack;}
    private void recipe(Player p,String type){Menu m=new Menu(p,type,null);frame(m);m.inv.setItem(31,item(Material.ARROW,"Back to recipes"));
        for(BookType b:BookType.values())if(type.equals(b.recipe())){
            for(int r=1;r<=3;r++){int slot=10+(r-1)*3;boolean unlocked=rank(p,b.skill)>=r;ItemStack book=bookItem(b,r);var meta=book.getItemMeta();meta.displayName(Component.text(b.label+" "+roman(r),NamedTextColor.GOLD).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false));meta.lore(List.of(Component.text(ingredientText(b.ingredients(r)),NamedTextColor.GRAY),Component.text(unlocked?"Click to craft":"Requires "+b.label+" "+roman(r),unlocked?NamedTextColor.GREEN:NamedTextColor.RED)));book.setItemMeta(meta);m.inv.setItem(slot,book);}
            open(m);return;
        }
        for(Dish d:Dish.values())if(type.equals(d.foodRecipe())){showIngredients(m,d.ingredients,new int[]{10,11,19,20});m.inv.setItem(13,item(Material.ARROW,"Prepare at "+d.station));for(int effect=1;effect<=3;effect++)m.inv.setItem(5+effect,item(Material.POTION,d.effectName(effect),"Extra: "+ingredientText(d.extra(effect))));m.inv.setItem(15,item(d.icon,d.food,"Optional effects require extra ingredients","Failure: 6 bone meal","Hunger: "+d.hunger+" / Saturation: "+d.saturation));open(m);return;}
        Dish dish=null;for(Dish d:Dish.values())if(type.equals(d.blockRecipe()))dish=d;
        if(type.equals("forgeRecipe")){int[] slots={1,2,3,10,11,12,19,20,21};for(int i=0;i<9;i++)m.inv.setItem(slots[i],new ItemStack(i==4?Material.SMITHING_TABLE:i==7?Material.ANVIL:Material.IRON_INGOT));m.inv.setItem(13,item(Material.ARROW,"Crafting result"));m.inv.setItem(15,plugin.forgeStation.item());open(m);return;}
        boolean st=type.equals("stationRecipe");if(!st&&dish==null)return;
        int[] grid={1,2,3,10,11,12,19,20,21};for(int i=0;i<9;i++){Material mat=st?(i==4?Material.BOOK:Material.OAK_PLANKS):(i==4?dish.block:i==7?Material.IRON_INGOT:dish.casing);m.inv.setItem(grid[i],new ItemStack(mat));}
        m.inv.setItem(13,item(Material.ARROW,"Crafting result"));m.inv.setItem(15,st?stationItem():ovenItem(dish));open(m);
    }
    @Override public boolean onCommand(CommandSender s,Command c,String label,String[] args){if(s instanceof Player p)recipes(p);else s.sendMessage("Use /recipes in game.");return true;}
    private static final int[] EFFECT_SLOTS={10,12,14,16};
    private void ready(Menu m){frame(m);m.running=false;m.finished=false;Dish d=m.dish;
        m.inv.setItem(4,item(d.icon,d.food,"Choose no effect or a potion effect","Hunger: "+d.hunger+" / Saturation: "+d.saturation));
        for(int i=0;i<4;i++){int r=i==0?1:rank(m.player,d.effects[i-1]);m.inv.setItem(EFFECT_SLOTS[i],item(r==0?Material.BARRIER:m.effect==i?Material.LIME_DYE:i==0?Material.PAPER:Material.POTION,d.effectName(i)+(m.effect==i?" (selected)":""),r==0?"Locked":i==0?"No potion effect":effectDetail(d,i,r),(i==0?"":"Extra: "+ingredientText(d.extra(i))+" | ")+Balance.text(i==0?"farmer.plain-dish":"farmer.enhanced-dish")+" base XP"));}
        showIngredients(m,d.requirements(m.effect),new int[]{18,19,20,21,22,23,24,25,26});
        boolean enough=d.requirements(m.effect).entrySet().stream().allMatch(e->Arrays.stream(m.player.getInventory().getStorageContents()).filter(s->s!=null&&matches(s,e.getKey())).mapToInt(ItemStack::getAmount).sum()>=e.getValue());
        m.inv.setItem(31,item(enough?Material.LIME_WOOL:Material.RED_WOOL,"Start Cooking",enough?"Ingredients ready":"Missing ingredients","Consumes ingredients when clicked"));m.inv.setItem(35,item(Material.BOOK,"View recipe"));
    }
    private ItemStack cooked(Dish d,int effect,int seconds,int amplifier){
        ItemStack i=item(d.icon,effect==0?d.food:d.effectName(effect)+" "+d.food,"Hunger: "+d.hunger+" / Saturation: "+d.saturation,effect==0?"No potion effect":d.effectName(effect)+" "+roman(amplifier+1)+": "+seconds+" seconds");
        var meta=i.getItemMeta();meta.getPersistentDataContainer().set(pieKey,PersistentDataType.STRING,(effect==0?0:d.ordinal()*3+effect)+":"+seconds+":"+amplifier);meta.getPersistentDataContainer().set(specialtyKey,PersistentDataType.BYTE,(byte)1);i.setItemMeta(meta);
        i.setData(DataComponentTypes.FOOD,FoodProperties.food().nutrition(d.hunger).saturation(d.saturation).build());return i;
    }
    private boolean matches(ItemStack stack,Material type){return stack!=null&&SurvivalRules.plainFoodMatch(plugin,stack,type);}
    private boolean pay(Player p,Map<Material,Integer> ingredients){ItemStack[] stacks=p.getInventory().getStorageContents();
        for(var e:ingredients.entrySet()){int total=0;ItemStack plain=new ItemStack(e.getKey());for(ItemStack stack:stacks)if(stack!=null&&matches(stack,e.getKey()))total+=stack.getAmount();if(total<e.getValue()){p.sendMessage("Missing ingredients: "+ingredientText(ingredients));return false;}}
        for(var e:ingredients.entrySet()){int left=e.getValue();ItemStack plain=new ItemStack(e.getKey());for(int i=0;i<stacks.length&&left>0;i++){ItemStack stack=stacks[i];if(stack==null||!matches(stack,e.getKey()))continue;int take=Math.min(left,stack.getAmount());left-=take;if(take==stack.getAmount())stacks[i]=null;else stack.setAmount(stack.getAmount()-take);}}
        p.getInventory().setStorageContents(stacks);return true;
    }
    private void craftBook(Player p,BookType b,int r){if(rank(p,b.skill)<r){p.sendMessage("Unlock "+b.label+" "+roman(r)+" first.");return;}if(pay(p,b.ingredients(r)))give(p,bookItem(b,r));}
    private void start(Menu m){if(!available(m)||active.containsKey(m.player.getUniqueId()))return;Dish d=m.dish;int r=m.effect==0?0:rank(m.player,d.effects[m.effect-1]);if(m.effect>0&&r==0){ready(m);return;}Map<Material,Integer> requirements=d.requirements(m.effect);if(!pay(m.player,requirements))return;int buckets=requirements.getOrDefault(Material.MILK_BUCKET,0)+requirements.getOrDefault(Material.WATER_BUCKET,0);if(buckets>0)give(m.player,new ItemStack(Material.BUCKET,buckets));m.seconds=d.duration(m.effect,r);m.amplifier=d.amplifier(m.effect,r);m.target=ThreadLocalRandom.current().nextInt(13,17);m.running=true;m.start=System.nanoTime();m.inv.clear();for(int i=0;i<9;i++)m.inv.setItem(i,item(Material.BLACK_STAINED_GLASS_PANE," "));m.inv.setItem(4,item(d.icon,"Preparing "+d.food,"Stop when the marker reaches green"));m.inv.setItem(31,item(Material.LIME_WOOL,"Finish Cooking"));active.put(m.player.getUniqueId(),m);drawTrack(m,0);}
    private void drawTrack(Menu m,int marker){m.marker=marker;for(int i=0;i<18;i++)m.inv.setItem(i+9, item(i==marker?(i==m.target?Material.LIME_WOOL:Material.WHITE_WOOL):i==m.target?Material.LIME_STAINED_GLASS_PANE:i<marker?Material.ORANGE_STAINED_GLASS_PANE:Material.GRAY_STAINED_GLASS_PANE,i==marker?"Current position":i==m.target?"Perfect timing":" "));}
    private void finish(Menu m,boolean success,String detail){if(!active.remove(m.player.getUniqueId(),m))return;m.running=false;m.finished=true;give(m.player,success?cooked(m.dish,m.effect,m.seconds,m.amplifier):new ItemStack(Material.BONE_MEAL,6));if(success)xp(m.player,Balance.get(m.effect==0?"farmer.plain-dish":"farmer.enhanced-dish"),null);m.player.sendMessage(detail+(success?" - "+m.dish.food+" received.":" - received 6 bone meal."));m.inv.clear();m.inv.setItem(13,item(success?Material.LIME_WOOL:Material.RED_WOOL,detail));m.inv.setItem(31,item(Material.ARROW,"Cook another portion"));}
    void tick(){long now=System.nanoTime();for(Menu m:List.copyOf(active.values())){if(!available(m)){finish(m,false,"Cooking interrupted");continue;}int marker=(int)((now-m.start)/SLOT_NS);if(marker>=18)finish(m,false,"Overcooked");else if(marker!=m.marker)drawTrack(m,marker);}}
    void shutdown(){for(Menu m:List.copyOf(active.values()))finish(m,false,"Cooking interrupted");for(Dish d:Dish.values())Bukkit.removeRecipe(recipeKey(d));Bukkit.removeRecipe(stationRecipeKey);decor.shutdown();}
    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;e.setCancelled(true);
        if(!e.getWhoClicked().equals(m.player)||e.getRawSlot()<0||e.getRawSlot()>=m.inv.getSize()||(e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.RIGHT))return;
        int slot=e.getRawSlot();
        if(m.type.equals("tree")){PlayerProfile f=profile(m.player);if(f==null)return;if(slot==45){later(m,()->back.accept(m.player));return;}if(slot==53){later(m,()->recipes(m.player));return;}
            Skill s=slot==49?START:TREE.get(slot);if(s!=null){if(spentPoints(f)+s.costForRank(rank(m.player,s)+1)<=f.maxLevel()&&f.upgradeSkill(s)){for(Dish d:Dish.values())if(s==d.unlock)m.player.discoverRecipe(recipeKey(d));plugin.savePlayerData();drawTree(m);}else m.player.sendMessage("Skill locked, maxed, or not enough skill points.");}return;}
        if(m.type.equals("recipes")){String type=switch(slot){case 2->"stationRecipe";case 6->"forgeRecipe";case 10->Dish.PIE.blockRecipe();case 13->Dish.WAGYU.blockRecipe();case 16->Dish.SUSHI.blockRecipe();case 19->Dish.PIE.foodRecipe();case 22->Dish.WAGYU.foodRecipe();case 25->Dish.SUSHI.foodRecipe();case 28->BookType.LOOT.recipe();case 31->BookType.FISH_LURE.recipe();case 34->BookType.SEA_LUCK.recipe();default->null;};if(type!=null)later(m,()->recipe(m.player,type));else if(slot==40)later(m,()->plugin.openCharacterMenu(m.player));return;}
        if(m.type.endsWith("Recipe")){if(slot==31){later(m,()->recipes(m.player));return;}for(BookType b:BookType.values())if(m.type.equals(b.recipe())&&(slot==10||slot==13||slot==16)){craftBook(m.player,b,(slot-10)/3+1);return;}return;}
        if(m.running){if(slot==31){int marker=(int)((System.nanoTime()-m.start)/SLOT_NS);boolean pass=available(m)&&marker==m.target;finish(m,pass,pass?"Perfect cook":marker<m.target?"Undercooked":"Overcooked");}return;}
        if(m.finished){if(slot==31&&available(m))ready(m);return;}if(!available(m))return;
        for(int effect=0;effect<4;effect++)if(slot==EFFECT_SLOTS[effect]){if(effect==0||rank(m.player,m.dish.effects[effect-1])>0){m.effect=effect;ready(m);}return;}
        if(slot==31)start(m);else if(slot==35)later(m,()->recipe(m.player,m.dish.foodRecipe()));
    }
    private void later(Menu m,Runnable task){Bukkit.getScheduler().runTask(plugin,()->{if(m.player.isOnline()&&m.player.getOpenInventory().getTopInventory()==m.inv)task.run();});}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    @EventHandler public void close(InventoryCloseEvent e){if(e.getInventory().getHolder() instanceof Menu m&&m.running)finish(m,false,"Cooking interrupted");}
    @EventHandler public void quit(PlayerQuitEvent e){Menu m=active.get(e.getPlayer().getUniqueId());if(m!=null)finish(m,false,"Cooking interrupted");}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e){Dish d=recipeDish(e.getRecipe());if(d!=null&&(!(e.getWhoClicked() instanceof Player p)||rank(p,d.unlock)==0))e.setCancelled(true);}
    @EventHandler public void prepare(PrepareItemCraftEvent e){Dish d=recipeDish(e.getRecipe());if(d!=null&&(!(e.getView().getPlayer() instanceof Player p)||rank(p,d.unlock)==0))e.getInventory().setResult(null);}
    @EventHandler(ignoreCancelled=true) public void crafter(CrafterCraftEvent e){if(ovenItem(e.getResult())||stationItem(e.getResult()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void place(BlockPlaceEvent e){if(e.getBlockPlaced().getState() instanceof TileState t){if(ovenItem(e.getItemInHand())){t.getPersistentDataContainer().set(ovenKey,PersistentDataType.BYTE,(byte)1);t.update();decor.refresh(e.getBlockPlaced());}else if(stationItem(e.getItemInHand())){t.getPersistentDataContainer().set(stationKey,PersistentDataType.BYTE,(byte)1);t.update();decor.refresh(e.getBlockPlaced());}}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void interact(PlayerInteractEvent e){if(e.getAction()!=Action.RIGHT_CLICK_BLOCK)return;if(station(e.getClickedBlock())){e.setCancelled(true);if(e.getHand()==EquipmentSlot.HAND)plugin.openCharacterMenu(e.getPlayer());return;}if(!oven(e.getClickedBlock()))return;e.setCancelled(true);if(e.getHand()!=EquipmentSlot.HAND)return;Player p=e.getPlayer();Dish d=Dish.of(e.getClickedBlock().getType());if(rank(p,d.unlock)==0){p.sendMessage("Unlock "+d.unlock.name+" first.");return;}Menu m=new Menu(p,"oven",e.getClickedBlock());ready(m);open(m);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void breakOven(BlockBreakEvent e){boolean st=station(e.getBlock());if(!st&&!oven(e.getBlock()))return;e.setDropItems(false);decor.remove(e.getBlock());if(e.getPlayer().getGameMode()!=GameMode.CREATIVE&&(st||e.getBlock().isPreferredTool(e.getPlayer().getInventory().getItemInMainHand())))e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation(),st?stationItem():ovenItem(Dish.of(e.getBlock().getType())));}
    @EventHandler(ignoreCancelled=true) public void openVanilla(InventoryOpenEvent e){if(e.getInventory().getHolder() instanceof BlockState b&&oven(b.getBlock()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void move(InventoryMoveItemEvent e){if(e.getDestination().getHolder() instanceof BlockState b&&oven(b.getBlock())||e.getSource().getHolder() instanceof BlockState s&&oven(s.getBlock()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void burn(FurnaceBurnEvent e){if(oven(e.getBlock()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void eat(PlayerItemConsumeEvent e){
        ItemStack i=e.getItem();if(!i.hasItemMeta())return;String data=i.getItemMeta().getPersistentDataContainer().get(pieKey,PersistentDataType.STRING);if(data==null)return;
        try{String[] parts=data.split(":");int effect=Integer.parseInt(parts[0]),seconds=Integer.parseInt(parts[1]),amp=parts.length>2?Integer.parseInt(parts[2]):0;
            PotionEffectType type=switch(effect){case 1->PotionEffectType.INVISIBILITY;case 2->PotionEffectType.HASTE;case 3->PotionEffectType.REGENERATION;case 4->PotionEffectType.FIRE_RESISTANCE;case 5->PotionEffectType.SPEED;case 6->PotionEffectType.STRENGTH;case 7->PotionEffectType.WATER_BREATHING;case 8->PotionEffectType.LUCK;case 9->PotionEffectType.ABSORPTION;default->null;};
            if(type!=null&&seconds>0&&seconds<=300&&amp>=0&&amp<=(effect==9?2:0)){Player p=e.getPlayer();Bukkit.getScheduler().runTask(plugin,()->{if(!e.isCancelled()&&p.isOnline()&&!p.isDead())p.addPotionEffect(new PotionEffect(type,seconds*20,amp));});}
        }catch(RuntimeException ignored){}
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void feedYoung(PlayerInteractEntityEvent e){
        if(!(e.getRightClicked() instanceof Animals a)||a.isAdult()||!farmAnimal(a)||a.getAge()>=0)return;
        Player p=e.getPlayer();int r=rank(p,GROWTH);if(r==0||p.getGameMode()!=GameMode.SURVIVAL)return;
        ItemStack held=e.getHand()==EquipmentSlot.HAND?p.getInventory().getItemInMainHand():p.getInventory().getItemInOffHand();
        if(held==null||!a.isBreedItem(held)||!feeding.add(a.getUniqueId()))return;
        int before=a.getAge();Bukkit.getScheduler().runTask(plugin,()->{feeding.remove(a.getUniqueId());if(a.isValid()&&!a.isAdult()&&a.getAge()>before+2)a.setAge((int)Math.ceil(a.getAge()*(1-r*Balance.percent("farmer.growth-per-rank-percent"))));});
    }
    private boolean mature(Block b){return CROPS.contains(b.getType())&&b.getBlockData() instanceof Ageable a&&a.getAge()==a.getMaximumAge();}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void harvest(BlockBreakEvent e){Player p=e.getPlayer();PlayerProfile f=profile(p);if(f==null||p.getGameMode()!=GameMode.SURVIVAL||!e.isDropItems())return;
        Block origin = e.getBlock();
        if (!mature(origin)) {
            String key = switch (origin.getType()) {
                case PUMPKIN -> "pumpkin";
                case MELON -> "melon";
                case SUGAR_CANE -> "sugar-cane";
                case BAMBOO -> "bamboo";
                case KELP, KELP_PLANT -> "kelp";
                case SWEET_BERRY_BUSH -> origin.getBlockData() instanceof Ageable age
                        && age.getAge()==age.getMaximumAge() ? "berries" : null;
                default -> null;
            };
            if (key != null && !plugin.placedBlocks.farmPlaced(origin)) xp(p, Balance.get("farmer." + key), SMOKER);
            return;
        }
        String crop = origin.getType().name().toLowerCase(Locale.ROOT).replace('_','-');
        xp(p, Balance.get("farmer." + crop), SMOKER);
        int radius = rank(p, ADJ);
        if (radius == 0 || !harvesting.add(p.getUniqueId())) return;
        try {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x == 0 && z == 0) continue;
                    Block next = origin.getRelative(x,0,z);
                    if (mature(next) && plugin.canBreakKingdomBlock(p,next)) p.breakBlock(next);
                }
            }
        } finally {
            harvesting.remove(p.getUniqueId());
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cropDrops(BlockDropItemEvent e){if(!CROPS.contains(e.getBlockState().getType())||!(e.getBlockState().getBlockData() instanceof Ageable a)||a.getAge()!=a.getMaximumAge()||e.getPlayer().getGameMode()!=GameMode.SURVIVAL)return;int r=rank(e.getPlayer(),YIELD);if(r==0||ThreadLocalRandom.current().nextDouble()>=r*Balance.percent("farmer.yield-per-rank-percent"))return;for(Item entity:e.getItems()){ItemStack stack=entity.getItemStack();int total=stack.getAmount()*2;stack.setAmount(Math.min(total,stack.getMaxStackSize()));entity.setItemStack(stack);if(total>stack.getAmount()){ItemStack extra=stack.clone();extra.setAmount(total-stack.getAmount());entity.getWorld().dropItemNaturally(entity.getLocation(),extra);}}}
    private void xp(Player p,double base,Skill bonus){
        PlayerProfile f=profile(p);if(f==null||p.getGameMode()!=GameMode.SURVIVAL||f.level>=f.maxLevel())return;
        int earned=(int)Math.round(base*(bonus!=null&&rank(p,bonus)>0?100+Balance.get("farmer.path-xp-percent"):100)*plugin.professionXpMultiplier(p));
        int units=earned+f.farmerXpHundredths;
        f.farmerXpHundredths=units%100;
        plugin.awardProfessionXP(p,f,units/100,earned);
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
        Player p=Bukkit.getPlayer(known.owner());if(p!=null)xp(p,Balance.get("farmer.smoker"),null);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerBreak(BlockBreakEvent e){if(e.getBlock().getType()==Material.SMOKER){smokeInputs.remove(e.getBlock().getLocation());pendingSmokeInputs.remove(e.getBlock().getLocation());}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerExplode(EntityExplodeEvent e){for(Block b:e.blockList()){smokeInputs.remove(b.getLocation());pendingSmokeInputs.remove(b.getLocation());}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smokerExplode(BlockExplodeEvent e){for(Block b:e.blockList()){smokeInputs.remove(b.getLocation());pendingSmokeInputs.remove(b.getLocation());}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void berries(PlayerHarvestBlockEvent e){if(e.getHarvestedBlock().getType()==Material.SWEET_BERRY_BUSH)xp(e.getPlayer(),Balance.get("farmer.berries"),SMOKER);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void breed(EntityBreedEvent e){if(e.getBreeder() instanceof Player p&&farmAnimal(e.getEntity()))xp(p,Balance.get("farmer.breed"),RANCH);}
    private boolean farmAnimal(LivingEntity e){return switch(e.getType().name()){case "COW","MOOSHROOM","PIG","SHEEP","CHICKEN","RABBIT","GOAT","HORSE","DONKEY","MULE","LLAMA","CAMEL"->true;default->false;};}
    @EventHandler(ignoreCancelled=true) public void animal(EntityDeathEvent e){if(e.getEntity() instanceof Animals a&&a.isAdult()&&farmAnimal(a)&&a.getKiller()!=null)xp(a.getKiller(),Balance.get("farmer.adult-kill"),RANCH);}
    @EventHandler(ignoreCancelled=true) public void fish(PlayerFishEvent e){if(e.getState()==PlayerFishEvent.State.CAUGHT_FISH&&e.getCaught() instanceof Item i){double value=switch(i.getItemStack().getType()){case COD,SALMON,TROPICAL_FISH,PUFFERFISH->Balance.get("farmer.fish");case BOW,FISHING_ROD,ENCHANTED_BOOK,NAME_TAG,NAUTILUS_SHELL,SADDLE->Balance.get("farmer.treasure");default->Balance.get("farmer.junk");};xp(e.getPlayer(),value,FISH);}}
    @EventHandler(ignoreCancelled=true) public void hunger(EntityExhaustionEvent e){if(e.getEntity() instanceof Player p&&rank(p,START)>0)e.setExhaustion(e.getExhaustion()*(float)(1-Balance.percent("farmer.hunger-saving-percent")));}
    @EventHandler(ignoreCancelled=true) public void beeEnter(EntityEnterBlockEvent e){if(station(e.getBlock()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void stationPiston(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(b->station(b)||oven(b)))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void stationRetract(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(b->station(b)||oven(b)))e.setCancelled(true);}
    @EventHandler public void join(PlayerJoinEvent e){e.getPlayer().discoverRecipe(stationRecipeKey);for(Dish d:Dish.values())if(rank(e.getPlayer(),d.unlock)>0)e.getPlayer().discoverRecipe(recipeKey(d));else e.getPlayer().undiscoverRecipe(recipeKey(d));}
}
