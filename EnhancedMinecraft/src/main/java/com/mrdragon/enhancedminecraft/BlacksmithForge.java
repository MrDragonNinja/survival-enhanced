package com.mrdragon.enhancedminecraft;

import io.papermc.paper.event.inventory.ItemCraftedEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.Consumer;

final class BlacksmithForge implements Listener {
    static double categoryMultiplier(int piece) {
        String category = piece < 8 ? "armor" : piece < 16 ? "tool" : "weapon";
        return Balance.get("blacksmith." + category + "-forge-multiplier");
    }
    private static final Skill START = new Skill("smith_starter", "Blacksmith Foundation", "Open the forge and unlock the iron crafting skills.", 1, 0, Material.ANVIL);
    private static final Skill IRON = new Skill("smith_iron_armor", "Iron Armor", "Craft iron armor at a crafting table.", 1, 1, Material.IRON_CHESTPLATE, null, 0, START);
    private static final Skill IRON_TOOLS = new Skill("smith_iron_tools", "Iron Tools", "Craft iron axes, shovels and hoes.", 1, 1, Material.IRON_AXE, null, 0, START);
    private static final Skill IRON_WEAPONS = new Skill("smith_iron_weapons", "Iron Weapons", "Craft iron swords, axes and spears.", 1, 1, Material.IRON_SWORD, null, 0, START);
    private static final Skill ARMOR_XP = new Skill("smith_armor_xp", "Armorsmith XP", "Gain " + Balance.text("blacksmith.path-xp-percent") + "% more XP when crafting or forging armor.", 1, 1, Material.EXPERIENCE_BOTTLE, null, 0, IRON);
    private static final Skill QUALITY = new Skill("smith_armor_quality", "Armor Quality", "Forge iron armor with higher potential durability.", 3, 1, Material.GOLDEN_CHESTPLATE, null, 0, ARMOR_XP);
    private static final Skill DIAMOND = new Skill("smith_diamond_armor", "Diamond Armor", "Craft and quality-forge diamond armor.", 1, 2, Material.DIAMOND_CHESTPLATE, null, 0, QUALITY);
    private static final Skill PROTECTION = new Skill("smith_protection", "Protection", "Add Protection when forging armor.", 3, 1, Material.SHIELD, null, 0, DIAMOND);
    private static final Skill REINFORCEMENT = new Skill("smith_reinforcement", "Reinforcement", "Add Unbreaking when forging armor.", 3, 1, Material.IRON_INGOT, null, 0, DIAMOND);
    private static final Skill UTILITY = new Skill("smith_armor_utility", "Armor Utility", "Helmet: Respiration\nChestplate: Thorns\nLeggings: Swift Sneak\nBoots: Feather Falling", 2, 1, Material.ENCHANTED_BOOK, null, 0, DIAMOND);
    private static final Skill TOOL_XP = new Skill("smith_tool_xp", "Toolsmith XP", "Gain " + Balance.text("blacksmith.path-xp-percent") + "% more XP when crafting or forging tools.", 1, 1, Material.EXPERIENCE_BOTTLE, null, 0, IRON_TOOLS);
    private static final Skill TOOL_QUALITY = new Skill("smith_tool_quality", "Tool Quality", "Forge tools with extra durability.", 3, 1, Material.GOLDEN_PICKAXE, null, 0, TOOL_XP);
    private static final Skill DIAMOND_TOOLS = new Skill("smith_diamond_tools", "Diamond Tools", "Craft and forge diamond tools.", 1, 2, Material.DIAMOND_PICKAXE, null, 0, TOOL_QUALITY);
    private static final Skill EFFICIENCY = new Skill("smith_efficiency", "Efficiency", "Add Efficiency to forged tools.", 3, 1, Material.ENCHANTED_BOOK, null, 0, DIAMOND_TOOLS);
    private static final Skill TOOL_UNBREAKING = new Skill("smith_tool_unbreaking", "Tool Unbreaking", "Add Unbreaking to forged tools.", 3, 1, Material.IRON_INGOT, null, 0, DIAMOND_TOOLS);
    private static final Skill SILK = new Skill("smith_silk", "Silk Touch", "Add Silk Touch to forged tools.", 1, 2, Material.COBWEB, null, 0, DIAMOND_TOOLS);
    private static final Skill WEAPON_XP = new Skill("smith_weapon_xp", "Weaponsmith XP", "Gain " + Balance.text("blacksmith.path-xp-percent") + "% more XP when crafting or forging weapons.", 1, 1, Material.EXPERIENCE_BOTTLE, null, 0, IRON_WEAPONS);
    private static final Skill WEAPON_QUALITY = new Skill("smith_weapon_quality", "Weapon Quality", "Forge weapons with extra durability.", 3, 1, Material.GOLDEN_SWORD, null, 0, WEAPON_XP);
    private static final Skill DIAMOND_WEAPONS = new Skill("smith_diamond_weapons", "Diamond Weapons", "Craft and forge diamond swords, axes and spears.", 1, 2, Material.DIAMOND_SWORD, null, 0, WEAPON_QUALITY);
    private static final Skill SHARPNESS = new Skill("smith_sharpness", "Sharpness", "Add Sharpness to forged weapons.", 3, 1, Material.ENCHANTED_BOOK, null, 0, DIAMOND_WEAPONS);
    private static final Skill WEAPON_UNBREAKING = new Skill("smith_weapon_unbreaking", "Weapon Unbreaking", "Add Unbreaking to forged weapons.", 3, 1, Material.IRON_INGOT, null, 0, DIAMOND_WEAPONS);
    private static final Skill KNOCKBACK = new Skill("smith_knockback", "Knockback", "Add Knockback to forged swords.", 2, 1, Material.PISTON, null, 0, DIAMOND_WEAPONS);
    private static final Map<Integer, Skill> TREE = Map.ofEntries(Map.entry(49,START),Map.entry(37,IRON_TOOLS),Map.entry(40,IRON),Map.entry(43,IRON_WEAPONS),Map.entry(28,TOOL_XP),Map.entry(31,ARMOR_XP),Map.entry(34,WEAPON_XP),Map.entry(19,TOOL_QUALITY),Map.entry(22,QUALITY),Map.entry(25,WEAPON_QUALITY),Map.entry(10,DIAMOND_TOOLS),Map.entry(13,DIAMOND),Map.entry(16,DIAMOND_WEAPONS),Map.entry(0,EFFICIENCY),Map.entry(1,TOOL_UNBREAKING),Map.entry(2,SILK),Map.entry(3,PROTECTION),Map.entry(4,REINFORCEMENT),Map.entry(5,UTILITY),Map.entry(6,SHARPNESS),Map.entry(7,WEAPON_UNBREAKING),Map.entry(8,KNOCKBACK));
    static void migrateSkills(PlayerProfile p) {
        int old=p.getSkillLevel(UTILITY.id);
        if(old>2) {
            p.skills.put(UTILITY.id,2);
            p.skillToken=(int)Math.min(Integer.MAX_VALUE,(long)p.skillToken+1);
        }
        SkillMigration.fit(p,TREE.values());
    }
    static int spentPoints(PlayerProfile p) { return TREE.values().stream().mapToInt(s -> Math.min(s.maxLevel, p.getSkillLevel(s.id))*s.cost).sum(); }
    private static final Material[] ARMOR = {Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, Material.IRON_PICKAXE, Material.IRON_AXE, Material.IRON_SHOVEL, Material.IRON_HOE, Material.DIAMOND_PICKAXE, Material.DIAMOND_AXE, Material.DIAMOND_SHOVEL, Material.DIAMOND_HOE, Material.IRON_SWORD, Material.IRON_SPEAR, Material.IRON_AXE, Material.DIAMOND_SWORD, Material.DIAMOND_SPEAR, Material.DIAMOND_AXE};
    private static final int[] COST = {5,8,7,4,5,8,7,4,3,3,1,2,3,3,1,2,2,1,3,2,1,3};
    private int forgeCost(int piece) { return COST[piece]; }
    private int forgeCost(Menu m) {
        int levels=m.selected.stream().mapToInt(Enchant::level).sum();
        int quality=rank(m.profile,qualitySkill(m.piece));
        return (COST[m.piece]*(10+2*levels+quality)+9)/10;
    }
    private boolean diamond(int piece) { return ARMOR[piece].name().startsWith("DIAMOND_"); }
    private Skill qualitySkill(int piece) { return piece<8?QUALITY:piece<16?TOOL_QUALITY:WEAPON_QUALITY; }
    private double craftingBonus(PlayerProfile p, Material mat) {
        if (!metalEquipment(mat)) return 1;
        String name=mat.name();
        if(name.endsWith("_HELMET")||name.endsWith("_CHESTPLATE")||name.endsWith("_LEGGINGS")||name.endsWith("_BOOTS")) return 1 + Balance.percent("blacksmith.path-xp-percent") * rank(p,ARMOR_XP);
        if(name.endsWith("_AXE")) return 1 + Balance.percent("blacksmith.path-xp-percent") * Math.max(rank(p,TOOL_XP),rank(p,WEAPON_XP));
        if(name.endsWith("_SWORD")||name.endsWith("_SPEAR")) return 1 + Balance.percent("blacksmith.path-xp-percent") * rank(p,WEAPON_XP);
        return 1 + Balance.percent("blacksmith.path-xp-percent") * rank(p,TOOL_XP);
    }
    private double forgeBonus(PlayerProfile p,int piece) { return 1 + Balance.percent("blacksmith.path-xp-percent") * rank(p,piece<8?ARMOR_XP:piece<16?TOOL_XP:WEAPON_XP); }
    private static final String[] QUALITIES = {"Standard", "Good", "Fine", "Exceptional", "Perfect"};
    private static final String[] COLORS = {"gray", "green", "aqua", "light_purple", "gold"};
    private final EnhancedMinecraft plugin;
    private final StatManager stats;
    private final Consumer<Player> back;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final Map<UUID, Session> active = new HashMap<>();
    private final NamespacedKey qualityKey, creatorKey;
    private long ticks;

    private enum Screen { TREE, SELECT, PLAY }
    private static final class Menu implements InventoryHolder {
        final UUID owner;
        final PlayerProfile profile;
        final Screen screen;
        org.bukkit.block.Block station;
        final Inventory inventory;
        int piece;
        int category;
        final List<Enchant> selected = new ArrayList<>();
        Menu(Player p, PlayerProfile profile, Screen screen, String title) {
            this.owner = p.getUniqueId(); this.profile = profile; this.screen = screen;
            inventory = Bukkit.createInventory(this, 54, Component.text(title));
        }
        @Override public @NotNull Inventory getInventory() { return inventory; }
    }
    private record Enchant(Enchantment enchantment, String name, int level) {}
    private static final class Session {
        final Menu menu;
        final int piece, rank;
        final List<Enchant> enchants;
        final int[] hits = {-1,-1,-1};
        int round, position, score;
        long roundStart, deadline, nextStrike;
        Session(Menu menu, int rank, long tick) {
            this.menu = menu; this.piece = menu.piece; this.rank = rank;
            enchants = List.copyOf(menu.selected); roundStart = tick; deadline = tick + 600; nextStrike = tick + 4;
        }
    }
    BlacksmithForge(EnhancedMinecraft plugin, StatManager stats, Consumer<Player> back) {
        this.plugin = plugin; this.stats = stats; this.back = back;
        qualityKey = new NamespacedKey(plugin, "forge_quality"); creatorKey = new NamespacedKey(plugin, "forge_creator");
    }
    private Skill craftingSkill(Material material) {
        return switch (material) {
            case IRON_AXE, IRON_SHOVEL, IRON_HOE -> IRON_TOOLS;
            case IRON_SWORD, IRON_SPEAR -> IRON_WEAPONS;
            case IRON_HELMET, IRON_CHESTPLATE, IRON_LEGGINGS, IRON_BOOTS -> IRON;
            case DIAMOND_PICKAXE, DIAMOND_AXE, DIAMOND_SHOVEL, DIAMOND_HOE -> DIAMOND_TOOLS;
            case DIAMOND_SWORD, DIAMOND_SPEAR -> DIAMOND_WEAPONS;
            case DIAMOND_HELMET, DIAMOND_CHESTPLATE, DIAMOND_LEGGINGS, DIAMOND_BOOTS -> DIAMOND;
            default -> null;
        };
    }
    private boolean canCraft(Player p, Skill skill, Material material) {
        PlayerProfile a = profile(p);
        return a != null && rank(a, START)>0 && (rank(a, skill)>0 || (material==Material.IRON_AXE && rank(a,IRON_WEAPONS)>0) || (material==Material.DIAMOND_AXE && rank(a,DIAMOND_WEAPONS)>0));
    }
    private boolean repairRecipe(Recipe recipe) {
        return recipe instanceof Keyed keyed && keyed.getKey().equals(NamespacedKey.minecraft("repair_item"));
    }
    private ItemStack craftedQuality(ItemStack original, Player p) {
        ItemStack item=original.clone(); ItemMeta meta=item.getItemMeta();
        boolean smith=p!=null && profile(p)!=null;
        if(!smith && meta instanceof Damageable damage) damage.setMaxDamage((int)Math.round(item.getType().getMaxDurability()*0.5));
        List<Component> lore=new ArrayList<>();
        lore.add(text(smith?"<gray>Standard craftsmanship":"<red>Poor craftsmanship"));
        if(!smith) lore.add(text("<red>-50% maximum durability"));
        if(smith) {
            lore.add(Component.text("Crafted by "+p.getName(),net.kyori.adventure.text.format.NamedTextColor.GRAY));
            meta.getPersistentDataContainer().set(creatorKey,PersistentDataType.STRING,p.getUniqueId().toString()); plugin.smithProgress.identify(meta);
        }
        meta.lore(lore); meta.getPersistentDataContainer().set(qualityKey,PersistentDataType.INTEGER,smith?0:-1); item.setItemMeta(meta); return item;
    }
    private boolean customQuality(ItemStack item) {
        return item!=null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(qualityKey,PersistentDataType.INTEGER);
    }
    private boolean alteredQuality(ItemStack item) {
        return customQuality(item) && item.getItemMeta().getPersistentDataContainer().getOrDefault(qualityKey,PersistentDataType.INTEGER,0)!=0;
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void prepareCraft(PrepareItemCraftEvent e) {
        if(e.isRepair()) {
            if(Arrays.stream(e.getInventory().getMatrix()).anyMatch(this::alteredQuality)) e.getInventory().setResult(null);
            return;
        }
        ItemStack result=e.getInventory().getResult();
        if(result==null || result.getType().isAir()) return;
        Player p=e.getView().getPlayer() instanceof Player player?player:null;
        Skill skill=craftingSkill(result.getType());
        if(skill!=null && (p==null || !canCraft(p,skill,result.getType()))) e.getInventory().setResult(null);
        else if(result.getType()==Material.IRON_PICKAXE || (p!=null && profile(p)!=null && metalEquipment(result.getType()))) e.getInventory().setResult(craftedQuality(result,p));
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void restrictCraft(CraftItemEvent e) {
        if(repairRecipe(e.getRecipe())) {
            if(Arrays.stream(e.getInventory().getMatrix()).anyMatch(this::alteredQuality)) e.setCancelled(true);
            return;
        }
        Skill skill=craftingSkill(e.getRecipe().getResult().getType());
        if(skill!=null && (!(e.getWhoClicked() instanceof Player p) || !canCraft(p,skill,e.getRecipe().getResult().getType()))) {
            e.setCancelled(true);
            if(e.getWhoClicked() instanceof Player p) p.sendMessage(text("<red>Requires the Blacksmith's "+skill.name+(e.getRecipe().getResult().getType()==Material.IRON_AXE?" or Iron Weapons":e.getRecipe().getResult().getType()==Material.DIAMOND_AXE?" or Diamond Weapons":"")+" skill."));
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void restrictCrafter(CrafterCraftEvent e) {
        if(repairRecipe(e.getRecipe())) {
            if(e.getBlock().getState() instanceof org.bukkit.block.Crafter crafter && Arrays.stream(crafter.getInventory().getContents()).anyMatch(this::alteredQuality)) e.setCancelled(true);
            return;
        }
        if(craftingSkill(e.getResult().getType())!=null) e.setCancelled(true);
        else if(e.getResult().getType()==Material.IRON_PICKAXE) e.setResult(craftedQuality(e.getResult(),null));
    }
    private boolean metalEquipment(Material material) {
        return material.name().matches("(COPPER|IRON|GOLDEN|DIAMOND)_(PICKAXE|AXE|SHOVEL|HOE|SWORD|SPEAR|HELMET|CHESTPLATE|LEGGINGS|BOOTS)");
    }
    private int craftingXP(Material material, ItemStack[] matrix) {
        switch (material) {
            case SHEARS, BUCKET, SHIELD, FLINT_AND_STEEL, ANVIL, SPYGLASS, COMPASS, CLOCK -> {
                return Balance.integer("blacksmith.craft." + material.name().toLowerCase(Locale.ROOT).replace('_', '-'));
            }
            default -> { }
        }
        if(!metalEquipment(material)) return 0;
        int xp=0;
        for(ItemStack item:matrix) if(item!=null) xp+=switch(item.getType()) {
            case COPPER_INGOT -> Balance.integer("blacksmith.craft.copper");
            case IRON_INGOT -> Balance.integer("blacksmith.craft.iron");
            case GOLD_INGOT -> Balance.integer("blacksmith.craft.gold");
            case DIAMOND -> Balance.integer("blacksmith.craft.diamond");
            default -> 0;
        };
        return xp;
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void craftingExperience(ItemCraftedEvent e) {
        Player p=e.getPlayer(); PlayerProfile a=profile(p);
        if(a==null || a.level>=a.maxLevel() || p.getGameMode()!=GameMode.SURVIVAL) return;
        if(!(p.getOpenInventory().getTopInventory() instanceof CraftingInventory crafting)) return;
        Recipe recipe=crafting.getRecipe();
        if(!(recipe instanceof Keyed keyed) || !keyed.getKey().getNamespace().equals("minecraft") || repairRecipe(recipe)) return;
        ItemStack result=e.getCraftedItem();
        int base=craftingXP(result.getType(),crafting.getMatrix()); if(base<=0) return;
        int xp=(int)Math.round(base*craftingBonus(a,result.getType())*(1+stats.getBonus(p,Stat.XP_GAIN)));
        plugin.awardProfessionXP(p,a,xp);
        if(metalEquipment(result.getType())) plugin.smithProgress.first(p,result.getType(),"craft",Balance.integer("blacksmith.first-craft"));
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void preserveAnvilQuality(PrepareAnvilEvent e) {
        ItemStack first=e.getInventory().getItem(0), second=e.getInventory().getItem(1), result=e.getResult();
        if(alteredQuality(second) && !customQuality(first)) { e.setResult(null); return; }
        if(!customQuality(first) || result==null) return;
        if(second!=null && second.getType()==first.getType() && (alteredQuality(first)||alteredQuality(second))) { e.setResult(null); return; }
        preserveQuality(first,result); e.setResult(result);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void preserveGrindstoneQuality(PrepareGrindstoneEvent e) {
        ItemStack first=e.getInventory().getItem(0), second=e.getInventory().getItem(1), result=e.getResult();
        if(!customQuality(first)&&!customQuality(second)) return;
        if(first!=null && !first.getType().isAir() && second!=null && !second.getType().isAir() && (alteredQuality(first)||alteredQuality(second))) { e.setResult(null); return; }
        if(result!=null) { preserveQuality(customQuality(first)?first:second,result); e.setResult(result); }
    }
    private void preserveQuality(ItemStack source, ItemStack result) {
        ItemMeta original=source.getItemMeta(), meta=result.getItemMeta();
        if(original instanceof Damageable from && meta instanceof Damageable to && from.hasMaxDamage()) {
            to.setMaxDamage(from.getMaxDamage()); to.setDamage(Math.min(to.getDamage(),from.getMaxDamage()-1));
        }
        meta.lore(original.lore());
        var sourceData=original.getPersistentDataContainer(); var resultData=meta.getPersistentDataContainer();
        resultData.set(qualityKey,PersistentDataType.INTEGER,sourceData.getOrDefault(qualityKey,PersistentDataType.INTEGER,0));
        String creator=sourceData.get(creatorKey,PersistentDataType.STRING);
        if(creator!=null) resultData.set(creatorKey,PersistentDataType.STRING,creator);
        plugin.smithProgress.preserve(original,meta);
        result.setItemMeta(meta);
    }
    private Component text(String s) { return mm.deserialize("<!italic>" + s); }
    private ItemStack icon(Material m, String name, String... lore) {
        ItemStack item = new ItemStack(m); ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name)); meta.lore(Arrays.stream(lore).map(this::text).toList()); meta.addItemFlags(ItemFlag.values()); item.setItemMeta(meta); return item;
    }
    private PlayerProfile profile(Player p) {
        PlayerProfile a = plugin.profiles.get(p.getUniqueId());
        return a != null && a.profession == Profession.BLACKSMITH && !plugin.isHellraiser(p.getUniqueId()) ? a : null;
    }
    private int rank(PlayerProfile p, Skill s) { return Math.max(0, Math.min(s.maxLevel, p.getSkillLevel(s.id))); }
    void openTree(Player p) {
        PlayerProfile a = profile(p); if (a == null) return;
        Menu m = new Menu(p,a,Screen.TREE,"Blacksmith Skill Tree"); renderTree(m); p.openInventory(m.inventory);
    }
    private void renderTree(Menu m) {
        Inventory inventory = m.inventory;
        inventory.clear();
        inventory.setItem(47, icon(Material.BOOK,"<gold>Blacksmith Progress","<gray>Level "+m.profile.level+" / "+m.profile.maxLevel(),"<gray>Skill points "+m.profile.skillToken));
        TREE.forEach((slot, skill) -> inventory.setItem(slot, treeIcon(m.profile, skill)));
        inventory.setItem(45, icon(Material.ARROW, "<yellow>Character Overview"));
        inventory.setItem(53, icon(Material.GRINDSTONE, "<gold>Reset Skill Tree",
                "<yellow>Click to preview your new level."));
        
    }

    private ItemStack treeIcon(PlayerProfile profile, Skill skill) {
        int current = rank(profile, skill);
        return SkillTooltip.create(skill,current,profile,skill.description,r->forgeRank(skill,r),null,false);
    }
    private String forgeRank(Skill skill,int rank){
        if(skill==TOOL_QUALITY||skill==WEAPON_QUALITY)return "Up to +"+(rank*10)+"% durability";
        if(skill==TOOL_XP||skill==WEAPON_XP||skill==ARMOR_XP)return "+" + Balance.text("blacksmith.path-xp-percent") + "% XP";
        if(skill==EFFICIENCY)return "Efficiency "+rank;
        if(skill==SHARPNESS)return "Sharpness "+rank;
        if(skill==KNOCKBACK)return "Knockback "+rank;
        if(skill==TOOL_UNBREAKING||skill==WEAPON_UNBREAKING)return "Unbreaking "+rank;
        if(skill==SILK)return "Silk Touch I";
        if(skill==QUALITY)return "Up to +"+(rank*5)+"% durability";
        if(skill==PROTECTION)return "Protection "+rank;
        if(skill==REINFORCEMENT)return "Unbreaking "+rank;
        if(skill==UTILITY)return "Utility "+(rank==2?3:1)+"; Feather Falling "+(rank==2?4:1);
        return "Unlocked";
    }
    void open(Player p, org.bukkit.block.Block block) {
        if(!plugin.forgeStation.available(p,block))return;
        PlayerProfile a = profile(p);
        if (a == null || rank(a,START)==0 || p.getGameMode()!=GameMode.SURVIVAL) { p.sendMessage(text("<red>Requires a survival Blacksmith with the free foundation skill.")); return; }
        Menu m = new Menu(p,a,Screen.SELECT,"Blacksmith Forge"); m.station=block; renderSelect(m); p.openInventory(m.inventory); if(plugin.settings.enabled(p,"forge"))p.playSound(p.getLocation(),"block.smithing_table.use",.9f,1f);
    }
    private Material ingredient(int piece) { return diamond(piece) ? Material.DIAMOND : Material.IRON_INGOT; }
    private boolean canForge(Menu m) { return canForge(m.profile,m.piece); }
    private boolean canForge(PlayerProfile p,int i) { return rank(p,qualitySkill(i))>0 && rank(p,i<8?IRON:i<16?IRON_TOOLS:IRON_WEAPONS)>0 && (!diamond(i)||rank(p,i<8?DIAMOND:i<16?DIAMOND_TOOLS:DIAMOND_WEAPONS)>0); }
    private List<Enchant> options(Menu m) {
        List<Enchant> list = new ArrayList<>();
        if(m.piece>=8) {
            Skill[] skills=m.piece<16?new Skill[]{EFFICIENCY,TOOL_UNBREAKING,SILK}:new Skill[]{SHARPNESS,WEAPON_UNBREAKING,KNOCKBACK};
            Enchantment[] enchantments=m.piece<16?new Enchantment[]{Enchantment.EFFICIENCY,Enchantment.UNBREAKING,Enchantment.SILK_TOUCH}:new Enchantment[]{Enchantment.SHARPNESS,Enchantment.UNBREAKING,Enchantment.KNOCKBACK};
            for(int i=0;i<3;i++) { int r=rank(m.profile,skills[i]); if(r>0 && enchantments[i].canEnchantItem(new ItemStack(ARMOR[m.piece]))) list.add(new Enchant(enchantments[i],skills[i].name,r)); }
            return list;
        }
        int p = rank(m.profile,PROTECTION), r = rank(m.profile,REINFORCEMENT), u = rank(m.profile,UTILITY);
        if (p>0) list.add(new Enchant(Enchantment.PROTECTION,"Protection",p));
        if (r>0) list.add(new Enchant(Enchantment.UNBREAKING,"Unbreaking",r));
        if (u>0) {
            int utilityLevel=u==2?3:1;
            list.add(switch(m.piece%4) {
            case 0 -> new Enchant(Enchantment.RESPIRATION,"Respiration",utilityLevel);
            case 1 -> new Enchant(Enchantment.THORNS,"Thorns",utilityLevel);
            case 2 -> new Enchant(Enchantment.SWIFT_SNEAK,"Swift Sneak",utilityLevel);
            default -> new Enchant(Enchantment.FEATHER_FALLING,"Feather Falling",u==2?4:1);
        });
        }
        return list;
    }
    private static final int[] PIECE_SLOTS={13,14,15,16,22,23,24,25};
    private static final int[] WEAPON_SLOTS={13,14,15,22,23,24};
    private static final int[] ENCHANT_SLOTS={28,29,30};
    private void renderSelect(Menu m) {
        m.inventory.clear();
        m.inventory.setItem(0,icon(Material.ANVIL,"<gold><bold>Blacksmith's Forge","<gray>Choose equipment and enchantments.","<gray>Three timed strikes determine craftsmanship."));
        for(int c=0;c<3;c++) m.inventory.setItem(new int[]{2,4,6}[c],icon(new Material[]{Material.IRON_CHESTPLATE,Material.IRON_PICKAXE,Material.IRON_SWORD}[c],(m.category==c?"<green>":"<gray>")+new String[]{"Armor","Tools","Weapons"}[c]));
        for(int i=m.category*8;i<Math.min(ARMOR.length,m.category*8+8);i++) {
            boolean unlocked=canForge(m.profile,i);
            m.inventory.setItem((m.category==2?WEAPON_SLOTS:PIECE_SLOTS)[i%8],icon(ARMOR[i],(i==m.piece?"<gold>Selected: ":unlocked?"<white>":"<red>Locked: ")+label(ARMOR[i]),"<gray>Base cost: <yellow>"+forgeCost(i)+" "+label(ingredient(i)),unlocked?"<green>Available":"<red>Requires equipment forging skills","<gray>Potential durability: +"+(rank(m.profile,qualitySkill(i))*(i<8?5:10))+"%"));
        }
        m.inventory.setItem(11,icon(ARMOR[m.piece],"<gold>Selected: "+label(ARMOR[m.piece]),"<gray>Select desired enchantments.","<gray>Materials: "+forgeCost(m)+" "+label(ingredient(m.piece))));
        m.inventory.setItem(20,icon(ingredient(m.piece),"<yellow>Material cost: "+forgeCost(m),"<gray>+20% per enchantment level","<gray>+10% per quality rank",
                "<gray>Forge XP multiplier: " + Balance.format(categoryMultiplier(m.piece)) + "x",
                "<gray>Repeat XP: " + Balance.format(100 * plugin.smithProgress.repeatFactor(m.owner, ARMOR[m.piece], false)) + "%"));
        List<Enchant> list=options(m);
        for(int i=0;i<3;i++) {
            if(i>=list.size()) { m.inventory.setItem(ENCHANT_SLOTS[i],icon(Material.GRAY_DYE,"<gray>Locked enchantment")); continue; }
            Enchant e=list.get(i); int order=m.selected.indexOf(e);
            m.inventory.setItem(ENCHANT_SLOTS[i],icon(Material.ENCHANTED_BOOK,(order>=0?"<green>#"+(order+1)+" ":"<gray>")+e.name()+" "+e.level(),"<gray>Click to toggle selection","<gray>Material surcharge: +"+(e.level()*20)+"%"));
        }
        m.inventory.setItem(40,icon(canForge(m)?Material.ANVIL:Material.BARRIER,canForge(m)?"<gold><bold>Begin quality forging":"<red>Quality forging locked","<gray>Three strikes; poor results weaken equipment.","<gray>Materials consumed when you start."));
        m.inventory.setItem(45,icon(Material.ARROW,"<yellow>Character overview"));
        m.inventory.setItem(49,icon(Material.BOOK,"<gold>Forging guide","<gray>Green: 2 points, yellow: 1, red: 0.","<gray>0-1 points: poor craftsmanship.","<gray>Enchantments scale with your score.","<gray>Single-level enchants require 5/6."));
        m.inventory.setItem(53,icon(Material.BARRIER,"<red>Close forge"));
        for(int slot:new int[]{9,17,18,26,27,35,36,44,46,47,48,50,51,52})MenuStyle.empty(m.inventory,slot,Material.GRAY_STAINED_GLASS_PANE);
    }
    private String label(Material m) { return m.name().toLowerCase(Locale.ROOT).replace('_',' '); }
    private boolean pay(Player p, Material material, int cost) {
        ItemStack[] items=p.getInventory().getStorageContents(); int total=0;
        for(ItemStack item:items) if(item!=null && item.getType()==material && !item.hasItemMeta()) total+=item.getAmount();
        if(total<cost) { p.sendMessage(text("<red>You need "+cost+" "+label(material)+".")); return false; }
        for(int i=0;i<items.length && cost>0;i++) if(items[i]!=null && items[i].getType()==material && !items[i].hasItemMeta()) {
            int take=Math.min(cost,items[i].getAmount()); cost-=take; int left=items[i].getAmount()-take;
            if(left==0) items[i]=null; else { items[i]=items[i].clone(); items[i].setAmount(left); }
        }
        p.getInventory().setStorageContents(items); return true;
    }
    private void start(Player p, Menu m) {
        if(!plugin.forgeStation.available(p,m.station)||profile(p)!=m.profile || p.getGameMode()!=GameMode.SURVIVAL || active.containsKey(p.getUniqueId())) return;
        if(!canForge(m)) { p.sendMessage(text("<red>Unlock the required equipment skill first.")); return; }
        m.selected.retainAll(options(m));
        if(!pay(p,ingredient(m.piece),forgeCost(m))) return;
        plugin.recordStat("resources.forging."+ingredient(m.piece).name(),forgeCost(m));
        Menu play=new Menu(p,m.profile,Screen.PLAY,"Forge: time your strikes"); play.station=m.station; play.piece=m.piece; play.selected.addAll(m.selected);
        Session s=new Session(play,rank(m.profile,qualitySkill(m.piece)),ticks); active.put(p.getUniqueId(),s); renderGame(s); p.openInventory(play.inventory); if(plugin.settings.enabled(p,"forge"))p.playSound(p.getLocation(),"block.anvil.use",.8f,1f);
    }
    private void renderGame(Session s) {
        Inventory inv=s.menu.inventory;
        inv.setItem(4,icon(ARMOR[s.piece],"<gold>Strike "+Math.min(3,s.round+1)+"/3","<gray>Click the hammer when the white marker reaches green."));
        for(int i=0;i<9;i++) {
            Material mat=i==4?Material.LIME_STAINED_GLASS_PANE:Math.abs(i-4)==1?Material.YELLOW_STAINED_GLASS_PANE:Material.RED_STAINED_GLASS_PANE;
            inv.setItem(18+i,icon(mat,i==4?"<green>Perfect hit":Math.abs(i-4)==1?"<yellow>Good hit":"<red>Miss"));
            inv.setItem(9+i,i==s.position?icon(Material.WHITE_STAINED_GLASS_PANE,"<white>Current position"):null);
        }
        for(int i=0;i<3;i++) inv.setItem(30+i,icon(s.hits[i]<0?Material.GRAY_DYE:s.hits[i]==2?Material.LIME_DYE:s.hits[i]==1?Material.YELLOW_DYE:Material.RED_DYE,"<white>Strike "+(i+1)+": "+(s.hits[i]<0?"Pending":s.hits[i]+"/2")));
        inv.setItem(40,icon(Material.ANVIL,"<gold>STRIKE!","<gray>Click to hit the metal."));
        inv.setItem(49,icon(Material.BARRIER,"<red>Finish as poor equipment","<gray>Ending early awards no profession XP."));
    }
    void tick() {
        ticks++;
        for(Session s:List.copyOf(active.values())) {
            Player p=Bukkit.getPlayer(s.menu.owner);
            if(p==null) continue;
            if(!plugin.forgeStation.available(p,s.menu.station)||profile(p)!=s.menu.profile || p.getGameMode()!=GameMode.SURVIVAL || p.getOpenInventory().getTopInventory()!=s.menu.inventory || ticks>=s.deadline) { finish(p,s,0); continue; }
            int step=(int)((ticks-s.roundStart)/(diamond(s.piece)?2:3))%16;
            int position=step<=8?step:16-step;
            if(position!=s.position) { s.position=position; renderGame(s); }
        }
    }
    private void strike(Player p, Session s) {
        if(!plugin.forgeStation.available(p,s.menu.station)||ticks<s.nextStrike || s.round>=3 || profile(p)!=s.menu.profile || p.getGameMode()!=GameMode.SURVIVAL) return;
        int distance=Math.abs(s.position-4), hit=distance==0?2:distance==1?1:0;
        s.hits[s.round++]=hit; s.score+=hit;
        if(plugin.settings.enabled(p,"forge"))p.playSound(p.getLocation(),Sound.BLOCK_ANVIL_HIT,0.85f,hit==2?1.5f:hit==1?1.1f:0.6f);
        if(plugin.settings.enabled(p,"forge"))p.playSound(p.getLocation(),hit==2?"block.note_block.pling":hit==1?"block.note_block.hat":"block.note_block.bass",.65f,hit==2?1.6f:.8f);
        if(s.round==3) { int quality=s.score==6?3:s.score>=4?2:s.score>=2?1:0; finish(p,s,quality); navigate(p,s.menu,()->open(p,s.menu.station)); }
        else { s.roundStart=ticks; s.nextStrike=ticks+4; s.position=0; renderGame(s); }
    }
    private void finish(Player p, Session s, int quality) {
        if(!active.remove(p.getUniqueId(),s)) return;
        award(p,s.menu.profile,s.piece,quality,s.rank,s.enchants,s.round==3?s.score:0, s.round==3);
    }
    private int maxForgeLevel(Enchant e) {
        return e.enchantment().equals(Enchantment.FEATHER_FALLING)?4:e.enchantment().equals(Enchantment.SILK_TOUCH)?1:e.enchantment().equals(Enchantment.KNOCKBACK)?2:3;
    }
    private int itemQuality(int piece,int percent, List<Enchant> applied, int score) {
        int maxPercent=piece<8?15:30;
        int possible=piece<8?3:0;
        if(piece>=8) {
            ItemStack item=new ItemStack(ARMOR[piece]);
            for(Enchantment e:piece<16?new Enchantment[]{Enchantment.EFFICIENCY,Enchantment.UNBREAKING,Enchantment.SILK_TOUCH}:new Enchantment[]{Enchantment.SHARPNESS,Enchantment.UNBREAKING,Enchantment.KNOCKBACK}) if(e.canEnchantItem(item)) possible++;
        }
        if(percent==maxPercent && score==6 && applied.size()==possible && applied.stream().allMatch(e->e.level()==maxForgeLevel(e))) return 4;
        int step=maxPercent/3;
        int durabilityTier=percent==0?0:percent<=step?1:percent<=step*2?2:3;
        double enchantProgress=applied.stream().mapToDouble(e->(double)e.level()/maxForgeLevel(e)).sum();
        int enchantTier=(int)Math.ceil(enchantProgress-1e-9);
        return Math.min(3,Math.max(durabilityTier,enchantTier));
    }
    private void award(Player p, PlayerProfile a, int piece, int quality, int rank, List<Enchant> enchants, int score, boolean completed) {
        ItemStack item=new ItemStack(ARMOR[piece]); ItemMeta meta=item.getItemMeta();
        int percent=score<2?-30:(int)Math.round((piece<8?5.0:10.0)*rank*score/6.0);
        if(percent!=0 && meta instanceof Damageable damage) damage.setMaxDamage((int)Math.round(item.getType().getMaxDurability()*(1+percent/100.0)));
        List<Enchant> applied=new ArrayList<>();
        for(Enchant requested:enchants) {
            int level=score<2?0:requested.enchantment().getMaxLevel()==1?(score>=5?1:0):requested.level()*score/6;
            if(level<=0)continue;
            Enchant e=new Enchant(requested.enchantment(),requested.name(),level);
            Enchant candidate=e;
            if(e.enchantment().canEnchantItem(item) && applied.stream().noneMatch(other->other.enchantment().conflictsWith(candidate.enchantment())) && meta.addEnchant(e.enchantment(),e.level(),false)) applied.add(e);
        }
        int tier=quality==0?-1:itemQuality(piece,percent,applied,score);
        String qualityName=tier<0?"Poor":QUALITIES[tier];
        plugin.recordStat("equipment.forged."+ARMOR[piece].name(),1);
        plugin.recordStat("equipment.quality."+qualityName,1);
        plugin.recordStat("equipment.score."+score,1);
        for(Enchant e:applied)plugin.recordStat("equipment.enchantments."+e.enchantment().getKey().getKey()+"_"+e.level(),1);
        List<Component> lore=new ArrayList<>(); lore.add(text("<"+(tier<0?"red":COLORS[tier])+">"+qualityName+" craftsmanship"));
        if(score>=0) lore.add(text("<gray>Forging score: "+score+"/6"));
        if(percent!=0) lore.add(text((percent<0?"<red>":"<green>+")+percent+"% maximum durability"));
        lore.add(Component.text("Forged by "+p.getName(),net.kyori.adventure.text.format.NamedTextColor.GRAY)); meta.lore(lore);
        meta.getPersistentDataContainer().set(qualityKey,PersistentDataType.INTEGER,tier);
        meta.getPersistentDataContainer().set(creatorKey,PersistentDataType.STRING,p.getUniqueId().toString()); plugin.smithProgress.identify(meta); item.setItemMeta(meta);
        p.getInventory().addItem(item).values().forEach(left->p.getWorld().dropItemNaturally(p.getLocation(),left));
        if(profile(p)==a && p.getGameMode()==GameMode.SURVIVAL) {
            if (completed) {
                int rate = Balance.integer(diamond(piece) ? "blacksmith.forge-diamond-xp" : "blacksmith.forge-iron-xp");
                int base = ((COST[piece] * 6 + 4) / 5) * rate;
                double repeat = plugin.smithProgress.repeatFactor(p.getUniqueId(), item.getType(), true);
                int xp = (int)Math.round(base * forgeBonus(a,piece) * (1 + quality * 0.25)
                        * (1 + stats.getBonus(p,Stat.XP_GAIN)) * categoryMultiplier(piece) * repeat);
                if (repeat < 1 && a.level < a.maxLevel())
                    p.sendMessage("Repeated forge awards " + Balance.format(repeat * 100) + "% of normal XP.");
                plugin.awardProfessionXP(p,a,xp);
                if(score>=2)plugin.smithProgress.first(p,item.getType(),"forge",Balance.integer("blacksmith.first-forge"));
                if(score==6)plugin.smithProgress.first(p,item.getType(),"perfect",Balance.integer("blacksmith.first-perfect"));
                plugin.smithProgress.save();
                plugin.savePlayerData();
            }
            p.sendMessage(text("<gold>"+qualityName+" equipment forged!"));
        }
    }
    private void navigate(Player p,Menu m,Runnable task) { plugin.getServer().getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.getOpenInventory().getTopInventory()==m.inventory&&profile(p)==m.profile) task.run();}); }
    @EventHandler public void click(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p)||!m.owner.equals(p.getUniqueId())||profile(p)!=m.profile||e.getClick()!=ClickType.LEFT) return;
        int slot=e.getRawSlot();
        if(m.screen==Screen.TREE) {
            if(slot==45) navigate(p,m,()->back.accept(p)); 
            else if(slot==53) navigate(p,m,()->plugin.openSkillReset(p));
            else { Skill s=TREE.get(slot); if(s!=null && m.profile.upgradeSkill(s)) { plugin.savePlayerData(); renderTree(m); } }
        } else if(m.screen==Screen.SELECT) {
            if(slot==2||slot==4||slot==6) { m.category=(slot-2)/2; m.piece=m.category*8; m.selected.clear(); renderSelect(m); return; }
            int piece=-1, enchant=-1;
            int[] slots=m.category==2?WEAPON_SLOTS:PIECE_SLOTS;
            for(int i=0;i<slots.length;i++) if(slot==slots[i]) piece=i;
            for(int i=0;i<ENCHANT_SLOTS.length;i++) if(slot==ENCHANT_SLOTS[i]) enchant=i;
            if(piece>=0 && m.category*8+piece<ARMOR.length) { m.piece=m.category*8+piece; m.selected.clear(); renderSelect(m); }
            else if(enchant>=0) { List<Enchant> list=options(m); if(enchant<list.size()) { Enchant option=list.get(enchant); if(!m.selected.remove(option)) m.selected.add(option); renderSelect(m); } }
            else if(slot==40) navigate(p,m,()->start(p,m));
            else if(slot==45) navigate(p,m,()->back.accept(p));
            else if(slot==53) navigate(p,m,p::closeInventory);
        } else {
            Session s=active.get(p.getUniqueId()); if(s==null||s.menu!=m) return;
            if(slot==40) strike(p,s); else if(slot==49) { finish(p,s,0); navigate(p,m,()->open(p,s.menu.station)); }
        }
    }
    @EventHandler public void drag(InventoryDragEvent e) { if(e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true); }
    @EventHandler public void close(InventoryCloseEvent e) {
        if(e.getPlayer() instanceof Player p && e.getInventory().getHolder() instanceof Menu m && m.screen==Screen.PLAY) { Session s=active.get(p.getUniqueId()); if(s!=null&&s.menu==m) finish(p,s,0); }
    }
    @EventHandler public void quit(PlayerQuitEvent e) { Session s=active.get(e.getPlayer().getUniqueId()); if(s!=null) finish(e.getPlayer(),s,0); }
    void shutdown() { for(Session s:List.copyOf(active.values())) { Player p=Bukkit.getPlayer(s.menu.owner); if(p!=null) finish(p,s,0); } }
}
