package com.mrdragon.enhancedminecraft;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.enchantment.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.inventory.meta.Damageable;

final class SurvivalRules implements Listener {
    private final EnhancedMinecraft plugin;
    private final TraitEffects traitEffects;
    SurvivalRules(EnhancedMinecraft plugin, TraitEffects traitEffects){
        this.plugin=plugin;
        this.traitEffects=traitEffects;
        var config=plugin.getConfig();
        if(!config.getBoolean("survival.food.half-food-migrated",false)){
            for(String key: java.util.List.of("survival.food.hunger-multiplier","survival.food.saturation-multiplier"))
                if(!config.isSet(key)||Math.abs(config.getDouble(key)-0.6)<0.000001)config.set(key,0.5);
            config.set("survival.food.half-food-migrated",true);
        }
        if(!config.getBoolean("survival.food.second-nerf",false)){
            config.set("survival.food.hunger-multiplier",0.35);
            config.set("survival.food.saturation-multiplier",0.25);
            config.set("survival.food.exempt-at-or-below",0);
            config.set("survival.food.second-nerf",true);
        }
        config.addDefault("survival.food.hunger-multiplier",0.35);
        config.addDefault("survival.food.saturation-multiplier",0.25);
        config.addDefault("survival.food.exempt-at-or-below",0);
        config.addDefault("survival.disable-mending",true);
        config.addDefault("survival.disable-enchanting-table",true);
        config.addDefault("survival.disable-npc-trading",true);
        config.addDefault("survival.slow-natural-regeneration",true);
        config.addDefault("survival.material-repairs.enabled",true);
        config.addDefault("survival.material-repairs.normal-fraction",0.10);
        config.addDefault("survival.material-repairs.blacksmith-fraction",0.25);
        config.options().copyDefaults(true);plugin.saveConfig();
    }
    private boolean disableMending(){return plugin.getConfig().getBoolean("survival.disable-mending",true);}
    private boolean disableTable(){return plugin.getConfig().getBoolean("survival.disable-enchanting-table",true);}
    private boolean disableTrading(){return plugin.getConfig().getBoolean("survival.disable-npc-trading",true);}
    private boolean blockedRecipe(Recipe recipe){return disableTable() && recipe!=null && recipe.getResult().getType()==Material.ENCHANTING_TABLE;}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void interactTrader(PlayerInteractEntityEvent e){
        if(disableTrading() && e.getRightClicked() instanceof AbstractVillager){
            e.setCancelled(true);
            if(e.getHand()==EquipmentSlot.HAND)e.getPlayer().sendMessage("NPC trading is disabled. Trade with other players instead.");
        }
    }
    @EventHandler public void hideTableRecipe(PlayerRecipeDiscoverEvent e){if(disableTable()&&e.getRecipe().equals(NamespacedKey.minecraft("enchanting_table")))e.setCancelled(true);}
    @EventHandler public void removeTableDiscovery(PlayerJoinEvent e){if(disableTable())e.getPlayer().undiscoverRecipe(NamespacedKey.minecraft("enchanting_table"));}
    private double factor(String path,double fallback){double n=plugin.getConfig().getDouble(path,fallback);return Double.isFinite(n)?Math.max(0,Math.min(1,n)):fallback;}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void food(FoodLevelChangeEvent e){
        if(!(e.getEntity() instanceof Player p)||e.getItem()==null)return;
        var food=e.getItem().getData(DataComponentTypes.FOOD);if(food==null)return;
        int before=p.getFoodLevel(); float saturation=p.getSaturation();
        boolean specialty = e.getItem().hasItemMeta() && e.getItem().getItemMeta().getPersistentDataContainer().has(new NamespacedKey(plugin,"specialty_food"),org.bukkit.persistence.PersistentDataType.BYTE);
        boolean exempt = specialty || food.nutrition() <= plugin.getConfig().getInt("survival.food.exempt-at-or-below",0);
        int normalRestoration = exempt ? food.nutrition()
                : Math.max(1, (int) Math.round(food.nutrition() * factor("survival.food.hunger-multiplier", 0.35)));
        int restored = traitEffects.foodRestored(p, e.getItem(), normalRestoration);
        if (exempt && restored == normalRestoration) return;
        e.setFoodLevel(Math.min(e.getFoodLevel(),before+restored));
        if (exempt) return;
        float vanillaSaturation=Math.min(Math.min(20,e.getFoodLevel()),saturation+food.saturation());
        float adjusted=Math.min(Math.min(20,e.getFoodLevel()),saturation+food.saturation()*(float)factor("survival.food.saturation-multiplier",0.25));
        float difference=Math.max(0,vanillaSaturation-adjusted);
        if(difference>0)Bukkit.getScheduler().runTask(plugin,()->{if(!p.isOnline()||p.isDead())return;p.setSaturation(Math.max(0,p.getSaturation()-difference));p.sendHealthUpdate();});
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void mend(PlayerItemMendEvent e){if(disableMending())e.setCancelled(true);}
    private boolean strip(ItemStack item){
        if(item==null||item.getType().isAir()||!item.hasItemMeta())return false;
        ItemMeta meta=item.getItemMeta();boolean changed=meta.removeEnchant(Enchantment.MENDING);
        if(meta instanceof EnchantmentStorageMeta book)changed=book.removeStoredEnchant(Enchantment.MENDING)||changed;
        if(changed)item.setItemMeta(meta);return changed;
    }
    @EventHandler public void loot(LootGenerateEvent e){if(disableMending())e.getLoot().forEach(this::strip);}
    @EventHandler public void mobLoot(EntityDeathEvent e){if(disableMending())e.getDrops().forEach(this::strip);}
    @EventHandler public void spawn(ItemSpawnEvent e){if(disableMending()){ItemStack stack=e.getEntity().getItemStack();if(strip(stack))e.getEntity().setItemStack(stack);}}
    @EventHandler public void fish(PlayerFishEvent e){if(disableMending()&&e.getCaught() instanceof Item item){ItemStack stack=item.getItemStack();if(strip(stack))item.setItemStack(stack);}}
    @EventHandler public void trade(VillagerAcquireTradeEvent e){if(disableMending()){ItemStack result=e.getRecipe().getResult();if(strip(result))e.setCancelled(true);}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void open(InventoryOpenEvent e){
        if(disableTrading()&&e.getInventory().getType()==InventoryType.MERCHANT){e.setCancelled(true);e.getPlayer().sendMessage("NPC trading is disabled. Trade with other players instead.");return;}
        if(disableTable()&&e.getInventory().getType()==InventoryType.ENCHANTING){e.setCancelled(true);e.getPlayer().sendMessage("Enchanting tables are disabled. Visit a Blacksmith.");return;}
        if(e.getView() instanceof org.bukkit.inventory.view.AnvilView anvil && plugin.getConfig().getBoolean("survival.material-repairs.enabled",true))anvil.setMaximumRepairCost(Integer.MAX_VALUE);
        if(disableMending() && (e.getInventory().getHolder() instanceof org.bukkit.block.BlockState || e.getInventory().getHolder() instanceof org.bukkit.entity.Minecart || e.getInventory().getType()==InventoryType.ENDER_CHEST))sanitize(e.getInventory());
    }
    private void sanitize(Inventory inventory){
        for(int i=0;i<inventory.getSize();i++){ItemStack item=inventory.getItem(i);if(strip(item))inventory.setItem(i,item);}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void prepareEnchant(PrepareItemEnchantEvent e){if(disableTable())e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void enchant(EnchantItemEvent e){if(disableTable())e.setCancelled(true);else if(disableMending())e.getEnchantsToAdd().remove(Enchantment.MENDING);}
    @EventHandler(priority=EventPriority.HIGHEST) public void anvil(PrepareAnvilEvent e){
        ItemStack result=e.getResult();
        ItemStack first=e.getInventory().getItem(0),second=e.getInventory().getItem(1);
        if(disableMending() && second!=null && second.getItemMeta() instanceof EnchantmentStorageMeta book && book.hasStoredEnchant(Enchantment.MENDING)){e.setResult(null);return;}
        if(disableMending()&&strip(result))e.setResult(result);
        if(!(e.getView().getPlayer() instanceof Player p)||first==null||second==null||first.getType().isAir()||second.getType().isAir())return;
        if(!(first.getItemMeta() instanceof Damageable original))return;
        int rank=plugin.kingdomRank(p,KingdomUpgrade.WORKSHOP,true);
        boolean custom=plugin.getConfig().getBoolean("survival.material-repairs.enabled",true);
        if(custom && first.getType()==second.getType() && original.getDamage()>0){e.setResult(null);return;}
        if(!first.isRepairableBy(second)||first.getType()==second.getType()||original.getDamage()<=0)return;
        if(!custom){
            if(rank==0||result==null||!(result.getItemMeta() instanceof Damageable repaired))return;
            int restored=original.getDamage()-repaired.getDamage();if(restored<=0||e.getView().getRepairItemCountCost()<=0)return;
            repaired.setDamage(Math.max(0,original.getDamage()-(int)Math.ceil(restored*(1+0.05*rank))));result.setItemMeta(repaired);e.setResult(result);return;
        }
        PlayerProfile profile=plugin.profiles.get(p.getUniqueId());
        boolean smith=profile!=null&&profile.profession==Profession.BLACKSMITH&&!plugin.isHellraiser(p.getUniqueId());
        double fraction=factor(smith?"survival.material-repairs.blacksmith-fraction":"survival.material-repairs.normal-fraction",smith?0.25:0.10);
        int max=first.getDataOrDefault(DataComponentTypes.MAX_DAMAGE,(int)first.getType().getMaxDurability());
        if(max<=0)return;
        int per=Math.max(1,(int)Math.floor(max*fraction*(1+0.05*rank)));
        int use=Math.min(second.getAmount(),(int)Math.ceil(original.getDamage()/(double)per));
        if(use<=0)return;
        ItemStack out=first.clone(); Damageable meta=(Damageable)out.getItemMeta();
        meta.setDamage(Math.max(0,original.getDamage()-use*per));
        if(meta instanceof Repairable prior)prior.setRepairCost(0);
        out.setItemMeta(meta);
        if(disableMending())strip(out);
        e.setResult(out);e.getView().setRepairItemCountCost(use);e.getView().setRepairCost(0);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void grindstone(PrepareGrindstoneEvent e){
        if(!plugin.getConfig().getBoolean("survival.material-repairs.enabled",true))return;
        ItemStack a=e.getInventory().getItem(0),b=e.getInventory().getItem(1);
        if(a!=null&&b!=null&&!a.getType().isAir()&&!b.getType().isAir()&&a.getType()==b.getType()&&a.getType().getMaxDurability()>0)e.setResult(null);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void craft(PrepareItemCraftEvent e){if(blockedRecipe(e.getRecipe())){e.getInventory().setResult(null);return;}if(plugin.getConfig().getBoolean("survival.material-repairs.enabled",true)&&e.isRepair())e.getInventory().setResult(null);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e){if(blockedRecipe(e.getRecipe())){e.setCancelled(true);return;}if(plugin.getConfig().getBoolean("survival.material-repairs.enabled",true)&&e.getRecipe() instanceof Keyed keyed&&keyed.getKey().equals(NamespacedKey.minecraft("repair_item")))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CrafterCraftEvent e){if(blockedRecipe(e.getRecipe())){e.setCancelled(true);return;}if(plugin.getConfig().getBoolean("survival.material-repairs.enabled",true)&&e.getRecipe() instanceof Keyed keyed&&keyed.getKey().equals(NamespacedKey.minecraft("repair_item")))e.setCancelled(true);}
    private static NamespacedKey fastFoodKey(EnhancedMinecraft plugin){return new NamespacedKey(plugin,"fast_food");}
    static boolean normalizeFood(EnhancedMinecraft plugin,ItemStack item){
        if(item==null||item.getType().isAir()||item.getData(DataComponentTypes.FOOD)==null)return false;
        var meta=item.getItemMeta();var tags=meta.getPersistentDataContainer();
        if(tags.has(fastFoodKey(plugin),org.bukkit.persistence.PersistentDataType.BYTE)||tags.has(new NamespacedKey(plugin,"specialty_food"),org.bukkit.persistence.PersistentDataType.BYTE))return false;
        var consumable=item.getData(DataComponentTypes.CONSUMABLE);if(consumable==null)return false;
        tags.set(fastFoodKey(plugin),org.bukkit.persistence.PersistentDataType.BYTE,(byte)1);item.setItemMeta(meta);
        item.setData(DataComponentTypes.CONSUMABLE,consumable.toBuilder().consumeSeconds(consumable.consumeSeconds()*0.5f).build());return true;
    }
    static boolean plainFoodMatch(EnhancedMinecraft plugin,ItemStack stack,Material type){
        if(stack==null||stack.getType()!=type)return false;
        ItemStack plain=new ItemStack(type);if(stack.isSimilar(plain))return true;
        normalizeFood(plugin,plain);return stack.isSimilar(plain);
    }
    private void speedFood(Player p){
        var inv=p.getInventory();ItemStack[] stacks=inv.getStorageContents();boolean changed=false;
        for(int i=0;i<stacks.length;i++){
            ItemStack stack=stacks[i];if(!normalizeFood(plugin,stack))continue;changed=true;
            for(int j=0;j<stacks.length&&stack.getAmount()>0;j++){
                if(i==j||stacks[j]==null||!stacks[j].isSimilar(stack))continue;
                int move=Math.min(stack.getAmount(),Math.max(0,stacks[j].getMaxStackSize()-stacks[j].getAmount()));
                if(move>0){stacks[j].setAmount(stacks[j].getAmount()+move);stack.setAmount(stack.getAmount()-move);}
            }
            if(stack.getAmount()==0)stacks[i]=null;
        }
        if(changed)inv.setStorageContents(stacks);
        ItemStack off=inv.getItemInOffHand();if(normalizeFood(plugin,off))inv.setItemInOffHand(off);
        ItemStack cursor=p.getItemOnCursor();if(normalizeFood(plugin,cursor))p.setItemOnCursor(cursor);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void foodSpawn(ItemSpawnEvent e){ItemStack stack=e.getEntity().getItemStack();if(normalizeFood(plugin,stack))e.getEntity().setItemStack(stack);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void foodCraft(PrepareItemCraftEvent e){ItemStack result=e.getInventory().getResult();if(normalizeFood(plugin,result))e.getInventory().setResult(result);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void foodCrafter(CrafterCraftEvent e){ItemStack result=e.getResult();if(normalizeFood(plugin,result))e.setResult(result);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void foodClick(InventoryClickEvent e){if(e.getWhoClicked() instanceof Player p)Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())speedFood(p);});}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void foodDrag(InventoryDragEvent e){if(e.getWhoClicked() instanceof Player p)Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())speedFood(p);});}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void foodPickup(EntityPickupItemEvent e){if(e.getEntity() instanceof Player p)Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())speedFood(p);});}
    void tick(){for(Player p:Bukkit.getOnlinePlayers()){
        speedFood(p);
        if(disableMending())sanitize(p.getInventory());
        if(plugin.getConfig().getBoolean("survival.slow-natural-regeneration",true)&&!plugin.isHellraiser(p.getUniqueId())){p.setSaturatedRegenRate(p.isSleeping()?10:20);p.setUnsaturatedRegenRate(p.isSleeping()?60:120);}
    }}
}
