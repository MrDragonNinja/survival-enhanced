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
    private static final Skill START = new Skill("smith_starter", "Blacksmith Foundation", "Open the forge and unlock the iron crafting skills.", 1, 0, Material.ANVIL);
    private static final Skill IRON = new Skill("smith_iron_armor", "Iron Armor", "Craft iron armor at a crafting table.", 1, 1, Material.IRON_CHESTPLATE, null, 0, START);
    private static final Skill IRON_TOOLS = new Skill("smith_iron_tools", "Iron Tools", "Craft iron axes, shovels and hoes.", 1, 1, Material.IRON_AXE, null, 0, START);
    private static final Skill IRON_WEAPONS = new Skill("smith_iron_weapons", "Iron Weapons", "Craft iron swords and spears.", 1, 1, Material.IRON_SWORD, null, 0, START);
    private static final Skill QUALITY = new Skill("smith_armor_quality", "Armor Quality", "Forge iron armor with higher potential durability.", 3, 1, Material.GOLDEN_CHESTPLATE, null, 0, IRON);
    private static final Skill PROTECTION = new Skill("smith_protection", "Protection", "Add Protection when forging armor.", 3, 1, Material.SHIELD, null, 0, QUALITY);
    private static final Skill DIAMOND = new Skill("smith_diamond_armor", "Diamond Armor", "Craft and quality-forge diamond armor.", 1, 1, Material.DIAMOND_CHESTPLATE, null, 0, PROTECTION);
    private static final Skill REINFORCEMENT = new Skill("smith_reinforcement", "Reinforcement", "Add Unbreaking when forging armor.", 3, 1, Material.IRON_INGOT, null, 0, DIAMOND);
    private static final Skill UTILITY = new Skill("smith_armor_utility", "Armor Utility", "Unlock a forge enchantment for each armor piece.", 3, 1, Material.ENCHANTED_BOOK, null, 0, DIAMOND);
    private static final Skill DIAMOND_TOOLS = new Skill("smith_diamond_tools", "Diamond Tools", "Future Toolsmith skill.", 1, 1, Material.DIAMOND_PICKAXE, null, 0, IRON_TOOLS);
    private static final Skill DIAMOND_WEAPONS = new Skill("smith_diamond_weapons", "Diamond Weapons", "Future Weaponsmith skill.", 1, 1, Material.DIAMOND_SWORD, null, 0, IRON_WEAPONS);
    private static final Map<Integer, Skill> TREE = Map.of(
            49, START, 37, IRON_TOOLS, 40, IRON, 43, IRON_WEAPONS,
            31, QUALITY, 22, PROTECTION, 13, DIAMOND, 3, REINFORCEMENT, 5, UTILITY
    );
    private static final Material[] ARMOR = {Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS};
    private static final int[] COST = {5, 8, 7, 4};
    private int forgeCost(int piece) { return (COST[piece%4]*6+4)/5; }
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
        final Inventory inventory;
        int piece;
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
    private boolean canCraft(Player p, Skill skill) {
        PlayerProfile a = profile(p);
        return a != null && rank(a, START)>0 && rank(a, skill)>0;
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
            meta.getPersistentDataContainer().set(creatorKey,PersistentDataType.STRING,p.getUniqueId().toString());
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
        if(skill!=null && (p==null || !canCraft(p,skill))) e.getInventory().setResult(null);
        else if(result.getType()==Material.IRON_PICKAXE || (p!=null && profile(p)!=null && metalEquipment(result.getType()))) e.getInventory().setResult(craftedQuality(result,p));
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void restrictCraft(CraftItemEvent e) {
        if(repairRecipe(e.getRecipe())) {
            if(Arrays.stream(e.getInventory().getMatrix()).anyMatch(this::alteredQuality)) e.setCancelled(true);
            return;
        }
        Skill skill=craftingSkill(e.getRecipe().getResult().getType());
        if(skill!=null && (!(e.getWhoClicked() instanceof Player p) || !canCraft(p,skill))) {
            e.setCancelled(true);
            if(e.getWhoClicked() instanceof Player p) p.sendMessage(text("<red>Requires the Blacksmith's "+skill.name+" skill."));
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
        int fixed=switch(material) {
            case SHEARS -> 3; case BUCKET, SHIELD -> 5; case FLINT_AND_STEEL -> 2;
            case ANVIL -> 25; case SPYGLASS -> 3; case COMPASS, CLOCK -> 4;
            default -> 0;
        };
        if(fixed>0) return fixed;
        if(!metalEquipment(material)) return 0;
        int xp=0;
        for(ItemStack item:matrix) if(item!=null) xp+=switch(item.getType()) {
            case COPPER_INGOT -> 2; case IRON_INGOT -> 5; case GOLD_INGOT -> 3; case DIAMOND -> 20; default -> 0;
        };
        return xp;
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void craftingExperience(ItemCraftedEvent e) {
        Player p=e.getPlayer(); PlayerProfile a=profile(p);
        if(a==null || a.level>=PlayerProfile.MAX_LEVEL || p.getGameMode()!=GameMode.SURVIVAL) return;
        if(!(p.getOpenInventory().getTopInventory() instanceof CraftingInventory crafting)) return;
        Recipe recipe=crafting.getRecipe();
        if(!(recipe instanceof Keyed keyed) || !keyed.getKey().getNamespace().equals("minecraft") || repairRecipe(recipe)) return;
        ItemStack result=e.getCraftedItem();
        int base=craftingXP(result.getType(),crafting.getMatrix()); if(base<=0) return;
        int xp=(int)Math.round(base*(1+stats.getBonus(p,Stat.XP_GAIN)));
        plugin.awardProfessionXP(p,a,xp);
        plugin.savePlayerData();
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
        result.setItemMeta(meta);
    }
    private Component text(String s) { return mm.deserialize("<!italic>" + s); }
    private ItemStack icon(Material m, String name, String... lore) {
        ItemStack item = new ItemStack(m); ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name)); meta.lore(Arrays.stream(lore).map(this::text).toList()); item.setItemMeta(meta); return item;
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
        ItemStack shared = icon(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<gray>Shared iron recipes");
        for (int slot : new int[]{46, 47, 48, 50, 51, 52}) inventory.setItem(slot, shared);
        inventory.setItem(4, icon(Material.ORANGE_STAINED_GLASS_PANE, "<gold>Armorsmith",
                "<gray>Diamond Armor opens both upgrades."));
        ItemStack planned = icon(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>Planned specialization");
        inventory.setItem(28, planned);
        inventory.setItem(34, planned);
        inventory.setItem(19, icon(Material.DIAMOND_PICKAXE, "<gray>Toolsmith", "<yellow>In development",
                "<gray>Tool quality, Efficiency, diamond tools", "<gray>and utility recipes."));
        inventory.setItem(25, icon(Material.DIAMOND_SWORD, "<gray>Weaponsmith", "<yellow>In development",
                "<gray>Weapon quality, diamond weapons, bows,", "<gray>crossbows, shields and maces."));
        inventory.setItem(0, icon(Material.BOOK, "<gold>Blacksmith Progress",
                "<gray>Level <white>" + m.profile.level + " / " + m.profile.maxLevel(),
                "<gray>Skill tokens <yellow>" + m.profile.skillToken,
                "<gray>Earn XP by crafting metal gear", "<gray>or forging armor."));
        TREE.forEach((slot, skill) -> inventory.setItem(slot, treeIcon(m.profile, skill)));
        inventory.setItem(45, icon(Material.ARROW, "<yellow>Character Overview"));
        inventory.setItem(8, icon(Material.GRINDSTONE, "<gold>Reset Skill Tree",
                "<yellow>Click to preview your new level."));
        boolean forgeUnlocked = rank(m.profile, START) > 0;
        inventory.setItem(53, icon(Material.SMITHING_TABLE, forgeUnlocked ? "<gold>Open Forge" : "<gray>Forge Locked",
                forgeUnlocked ? "<yellow>Click to open in Survival" : "<red>Requires Blacksmith Foundation"));
    }

    private ItemStack treeIcon(PlayerProfile profile, Skill skill) {
        int current = rank(profile, skill);
        boolean maxed = current >= skill.maxLevel;
        boolean canUnlock = skill.meetsPrerequisite(profile) && profile.skillToken >= skill.cost;
        List<String> lore = new ArrayList<>();
        lore.add("<gray>" + skill.description);
        lore.add("<gray>Rank <white>" + current + " / " + skill.maxLevel);
        if (current > 0) addForgeRank(lore, skill, current, "<green>Unlocked");
        if (!maxed) {
            addForgeRank(lore, skill, current + 1, "<yellow>Next rank");
            lore.add(skill.cost == 0 ? "<yellow>Free unlock" : "<yellow>Cost: " + skill.cost + " skill token");
            if (!skill.meetsPrerequisite(profile)) lore.add("<red>Requires " + skill.prerequisite.name + " rank 1");
            else if (!canUnlock) lore.add("<red>Need " + (skill.cost - profile.skillToken) + " more skill token");
            else lore.add(current == 0 ? "<green>Click to unlock" : "<green>Click to upgrade");
        } else {
            lore.add("<green>" + (skill.maxLevel == 1 ? "Unlocked" : "Max rank"));
        }
        String color = maxed ? "<green>" : canUnlock ? "<gold>" : "<gray>";
        ItemStack item = icon(skill.icon, color + skill.name, lore.toArray(String[]::new));
        ItemMeta meta = item.getItemMeta();
        meta.setEnchantmentGlintOverride(maxed);
        item.setItemMeta(meta);
        return item;
    }

    private void addForgeRank(List<String> lore, Skill skill, int rank, String heading) {
        if (skill == QUALITY) lore.add(heading + "<gray>: up to +" + rank * 5 + "% durability");
        if (skill == PROTECTION) lore.add(heading + "<gray>: Protection " + rank);
        if (skill == REINFORCEMENT) lore.add(heading + "<gray>: Unbreaking " + rank);
        if (skill == UTILITY) {
            lore.add(heading);
            lore.add("<gray>Helmet: Respiration " + rank + " | Chestplate: Thorns " + rank);
            lore.add("<gray>Leggings: Swift Sneak " + rank + " | Boots: Feather Falling " + (rank == 3 ? 4 : rank));
        }
    }
    void open(Player p) {
        PlayerProfile a = profile(p);
        if (a == null || rank(a,START)==0 || p.getGameMode()!=GameMode.SURVIVAL) { p.sendMessage(text("<red>Requires a survival Blacksmith with the free foundation skill.")); return; }
        Menu m = new Menu(p,a,Screen.SELECT,"Blacksmith Forge"); renderSelect(m); p.openInventory(m.inventory);
    }
    private Material ingredient(int piece) { return piece < 4 ? Material.IRON_INGOT : Material.DIAMOND; }
    private boolean canForge(Menu m) { return rank(m.profile,QUALITY)>0 && rank(m.profile,IRON)>0 && (m.piece<4 || rank(m.profile,DIAMOND)>0); }
    private List<Enchant> options(Menu m) {
        List<Enchant> list = new ArrayList<>();
        int p = rank(m.profile,PROTECTION), r = rank(m.profile,REINFORCEMENT), u = rank(m.profile,UTILITY);
        if (p>0) list.add(new Enchant(Enchantment.PROTECTION,"Protection",p));
        if (r>0) list.add(new Enchant(Enchantment.UNBREAKING,"Unbreaking",r));
        if (u>0) list.add(switch(m.piece%4) {
            case 0 -> new Enchant(Enchantment.RESPIRATION,"Respiration",u);
            case 1 -> new Enchant(Enchantment.THORNS,"Thorns",u);
            case 2 -> new Enchant(Enchantment.SWIFT_SNEAK,"Swift Sneak",u);
            default -> new Enchant(Enchantment.FEATHER_FALLING,"Feather Falling",u==3?4:u);
        });
        return list;
    }
    private static final int[] PIECE_SLOTS={13,14,15,16,22,23,24,25};
    private static final int[] ENCHANT_SLOTS={28,29,30};
    private void renderSelect(Menu m) {
        m.inventory.clear();
        m.inventory.setItem(4,icon(Material.ANVIL,"<gold><bold>Blacksmith's Forge","<gray>Choose armor and prioritize enchantments.","<gray>Three timed strikes determine craftsmanship."));
        for(int i=0;i<ARMOR.length;i++) {
            boolean unlocked=rank(m.profile,QUALITY)>0&&rank(m.profile,IRON)>0&&(i<4||rank(m.profile,DIAMOND)>0);
            m.inventory.setItem(PIECE_SLOTS[i],icon(ARMOR[i],(i==m.piece?"<gold>Selected: ":unlocked?"<white>":"<red>Locked: ")+label(ARMOR[i]),"<gray>Cost: <yellow>"+forgeCost(i)+" "+label(ingredient(i)),unlocked?"<green>Available":"<red>Requires armor forging skills","<gray>Potential durability: +"+(rank(m.profile,QUALITY)*5)+"%"));
        }
        m.inventory.setItem(11,icon(ARMOR[m.piece],"<gold>Selected: "+label(ARMOR[m.piece]),"<gray>Choose enchantments in priority order.","<gray>Materials: "+forgeCost(m.piece)+" "+label(ingredient(m.piece))));
        m.inventory.setItem(20,icon(ingredient(m.piece),"<yellow>Material cost: "+forgeCost(m.piece),"<gray>Includes the 20% forging surcharge."));
        List<Enchant> list=options(m);
        for(int i=0;i<3;i++) {
            if(i>=list.size()) { m.inventory.setItem(ENCHANT_SLOTS[i],icon(Material.GRAY_DYE,"<gray>Locked enchantment")); continue; }
            Enchant e=list.get(i); int order=m.selected.indexOf(e);
            m.inventory.setItem(ENCHANT_SLOTS[i],icon(Material.ENCHANTED_BOOK,(order>=0?"<green>#"+(order+1)+" ":"<gray>")+e.name()+" "+e.level(),"<gray>Click to toggle selection"));
        }
        m.inventory.setItem(40,icon(canForge(m)?Material.ANVIL:Material.BARRIER,canForge(m)?"<gold><bold>Begin quality forging":"<red>Quality forging locked","<gray>Three strikes; poor results weaken equipment.","<gray>Materials consumed when you start."));
        m.inventory.setItem(45,icon(Material.ARROW,"<yellow>Character overview"));
        m.inventory.setItem(49,icon(Material.BOOK,"<gold>Forging guide","<gray>Green: 2 points, yellow: 1, red: 0.","<gray>0-1 points: poor craftsmanship.","<gray>Perfect items require maxed attributes."));
        m.inventory.setItem(53,icon(Material.BARRIER,"<red>Close forge"));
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
        if(profile(p)!=m.profile || p.getGameMode()!=GameMode.SURVIVAL || active.containsKey(p.getUniqueId())) return;
        if(!canForge(m)) { p.sendMessage(text("<red>Unlock the required armor skill first.")); return; }
        if(!pay(p,ingredient(m.piece),forgeCost(m.piece))) return;
        plugin.recordStat("resources.forging."+ingredient(m.piece).name(),forgeCost(m.piece));
        Menu play=new Menu(p,m.profile,Screen.PLAY,"Forge: time your strikes"); play.piece=m.piece; play.selected.addAll(m.selected);
        Session s=new Session(play,rank(m.profile,QUALITY),ticks); active.put(p.getUniqueId(),s); renderGame(s); p.openInventory(play.inventory);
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
        inv.setItem(49,icon(Material.BARRIER,"<red>Finish as poor armor"));
    }
    void tick() {
        ticks++;
        for(Session s:List.copyOf(active.values())) {
            Player p=Bukkit.getPlayer(s.menu.owner);
            if(p==null) continue;
            if(profile(p)!=s.menu.profile || p.getGameMode()!=GameMode.SURVIVAL || p.getOpenInventory().getTopInventory()!=s.menu.inventory || ticks>=s.deadline) { finish(p,s,0); continue; }
            int step=(int)((ticks-s.roundStart)/(s.piece<4?3:2))%16;
            int position=step<=8?step:16-step;
            if(position!=s.position) { s.position=position; renderGame(s); }
        }
    }
    private void strike(Player p, Session s) {
        if(ticks<s.nextStrike || s.round>=3 || profile(p)!=s.menu.profile || p.getGameMode()!=GameMode.SURVIVAL) return;
        int distance=Math.abs(s.position-4), hit=distance==0?2:distance==1?1:0;
        s.hits[s.round++]=hit; s.score+=hit;
        p.playSound(p.getLocation(),Sound.BLOCK_ANVIL_HIT,0.7f,hit==2?1.5f:hit==1?1.1f:0.6f);
        if(s.round==3) { int quality=s.score==6?3:s.score>=4?2:s.score>=2?1:0; finish(p,s,quality); navigate(p,s.menu,()->open(p)); }
        else { s.roundStart=ticks; s.nextStrike=ticks+4; s.position=0; renderGame(s); }
    }
    private void finish(Player p, Session s, int quality) {
        if(!active.remove(p.getUniqueId(),s)) return;
        award(p,s.menu.profile,s.piece,quality,s.rank,s.enchants,quality==0 ? (s.round==3?s.score:0) : s.score);
    }
    private int maxForgeLevel(Enchant e) {
        return e.enchantment().equals(Enchantment.FEATHER_FALLING)?4:3;
    }
    private int itemQuality(int percent, List<Enchant> applied, int score) {
        if(percent==15 && score==6 && applied.size()==3 && applied.stream().allMatch(e->e.level()==maxForgeLevel(e))) return 4;
        int durabilityTier=percent==0?0:percent<=5?1:percent<=10?2:3;
        double enchantProgress=applied.stream().mapToDouble(e->(double)e.level()/maxForgeLevel(e)).sum();
        int enchantTier=(int)Math.ceil(enchantProgress-1e-9);
        return Math.min(3,Math.max(durabilityTier,enchantTier));
    }
    private void award(Player p, PlayerProfile a, int piece, int quality, int rank, List<Enchant> enchants, int score) {
        ItemStack item=new ItemStack(ARMOR[piece]); ItemMeta meta=item.getItemMeta();
        int percent=quality==0?-30:(int)Math.round(5.0*rank*quality/3);
        if(percent!=0 && meta instanceof Damageable damage) damage.setMaxDamage((int)Math.round(item.getType().getMaxDurability()*(1+percent/100.0)));
        List<Enchant> applied=new ArrayList<>();
        for(int i=0;i<Math.min(quality==0?3:quality,enchants.size());i++) {
            Enchant e=enchants.get(i);
            if(quality==0) { if(e.level()<=1) continue; e=new Enchant(e.enchantment(),e.name(),e.level()-1); }
            Enchant candidate=e;
            if(e.enchantment().canEnchantItem(item) && applied.stream().noneMatch(other->other.enchantment().conflictsWith(candidate.enchantment())) && meta.addEnchant(e.enchantment(),e.level(),false)) applied.add(e);
        }
        int tier=quality==0?-1:itemQuality(percent,applied,score);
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
        meta.getPersistentDataContainer().set(creatorKey,PersistentDataType.STRING,p.getUniqueId().toString()); item.setItemMeta(meta);
        p.getInventory().addItem(item).values().forEach(left->p.getWorld().dropItemNaturally(p.getLocation(),left));
        if(profile(p)==a && p.getGameMode()==GameMode.SURVIVAL) {
            int base=forgeCost(piece)*(piece<4?5:20); int xp=(int)Math.round(base*(1+quality*0.25)*(1+stats.getBonus(p,Stat.XP_GAIN)));
            plugin.awardProfessionXP(p,a,xp); p.sendMessage(text("<gold>"+qualityName+" armor forged!"));
            plugin.savePlayerData();
        }
    }
    private void navigate(Player p,Menu m,Runnable task) { plugin.getServer().getScheduler().runTask(plugin,()->{if(p.isOnline()&&p.getOpenInventory().getTopInventory()==m.inventory&&profile(p)==m.profile) task.run();}); }
    @EventHandler public void click(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p)||!m.owner.equals(p.getUniqueId())||profile(p)!=m.profile||e.getClick()!=ClickType.LEFT) return;
        int slot=e.getRawSlot();
        if(m.screen==Screen.TREE) {
            if(slot==45) navigate(p,m,()->back.accept(p)); else if(slot==53) navigate(p,m,()->open(p));
            else if(slot==8) navigate(p,m,()->plugin.openSkillReset(p));
            else { Skill s=TREE.get(slot); if(s!=null && m.profile.upgradeSkill(s)) { plugin.savePlayerData(); renderTree(m); } }
        } else if(m.screen==Screen.SELECT) {
            int piece=-1, enchant=-1;
            for(int i=0;i<PIECE_SLOTS.length;i++) if(slot==PIECE_SLOTS[i]) piece=i;
            for(int i=0;i<ENCHANT_SLOTS.length;i++) if(slot==ENCHANT_SLOTS[i]) enchant=i;
            if(piece>=0) { m.piece=piece; m.selected.clear(); renderSelect(m); }
            else if(enchant>=0) { List<Enchant> list=options(m); if(enchant<list.size()) { Enchant option=list.get(enchant); if(!m.selected.remove(option)) m.selected.add(option); renderSelect(m); } }
            else if(slot==40) navigate(p,m,()->start(p,m));
            else if(slot==45) navigate(p,m,()->back.accept(p));
            else if(slot==53) navigate(p,m,p::closeInventory);
        } else {
            Session s=active.get(p.getUniqueId()); if(s==null||s.menu!=m) return;
            if(slot==40) strike(p,s); else if(slot==49) { finish(p,s,0); navigate(p,m,()->open(p)); }
        }
    }
    @EventHandler public void drag(InventoryDragEvent e) { if(e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true); }
    @EventHandler public void close(InventoryCloseEvent e) {
        if(e.getPlayer() instanceof Player p && e.getInventory().getHolder() instanceof Menu m && m.screen==Screen.PLAY) { Session s=active.get(p.getUniqueId()); if(s!=null&&s.menu==m) finish(p,s,0); }
    }
    @EventHandler public void quit(PlayerQuitEvent e) { Session s=active.get(e.getPlayer().getUniqueId()); if(s!=null) finish(e.getPlayer(),s,0); }
    void shutdown() { for(Session s:List.copyOf(active.values())) { Player p=Bukkit.getPlayer(s.menu.owner); if(p!=null) finish(p,s,0); } }
}
