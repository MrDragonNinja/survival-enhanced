package com.mrdragon.enhancedminecraft;

import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import io.papermc.paper.datacomponent.DataComponentTypes;

final class SmithProgress implements Listener {
    private final EnhancedMinecraft plugin;
    private final NamespacedKey creator,itemId;
    private final File file;
    private final YamlConfiguration data;
    SmithProgress(EnhancedMinecraft plugin) throws Exception {this.plugin=plugin;creator=new NamespacedKey(plugin,"forge_creator");itemId=new NamespacedKey(plugin,"mastery_item");file=new File(plugin.getDataFolder(),"smith-progress.yml");data=new YamlConfiguration();if(file.exists())data.load(file);}
    boolean save(){try{SafeYaml.save(data,file);return true;}catch(Exception e){plugin.getLogger().severe("Smith progress save failed: "+e.getMessage());return false;}}
    private PlayerProfile profile(UUID id){PlayerProfile p=plugin.profiles.get(id);return p!=null&&p.profession==Profession.BLACKSMITH&&!plugin.isHellraiser(id)?p:null;}
    private void award(Player p,int xp){PlayerProfile a=profile(p.getUniqueId());if(a!=null&&p.getGameMode()==GameMode.SURVIVAL)plugin.awardProfessionXP(p,a,xp);}
    void first(Player p,Material material,String type,int xp){if(profile(p.getUniqueId())==null)return;String key="first."+p.getUniqueId()+"."+material.name()+"."+type;if(data.getBoolean(key))return;data.set(key,true);award(p,xp);}
    void identify(org.bukkit.inventory.meta.ItemMeta meta){meta.getPersistentDataContainer().set(itemId,PersistentDataType.STRING,UUID.randomUUID().toString());}
    void preserve(org.bukkit.inventory.meta.ItemMeta from,org.bukkit.inventory.meta.ItemMeta to){String id=from.getPersistentDataContainer().get(itemId,PersistentDataType.STRING);if(id!=null)to.getPersistentDataContainer().set(itemId,PersistentDataType.STRING,id);}
    static double repetition(YamlConfiguration data, UUID owner, Material item, long now, boolean completed) {
        String key = "repeat." + owner + "." + item.name();
        long start = data.getLong(key + ".start");
        long window = Balance.integer("blacksmith.repeat-window-seconds") * 1000L;
        boolean fresh = start <= 0 || now < start || now - start >= window;
        int count = fresh ? 0 : Math.max(0, data.getInt(key + ".count"));
        int batch = Balance.integer("blacksmith.repeat-batch-size");
        if (completed) {
            if (fresh) data.set(key + ".start", now);
            data.set(key + ".count", Math.min(count, 2 * batch) + 1);
        }
        if (count < batch) return 1;
        return Balance.percent(count < 2 * batch ? "blacksmith.repeat-second-percent" : "blacksmith.repeat-later-percent");
    }

    double repeatFactor(UUID owner, Material item, boolean completed) {
        return repetition(data, owner, item, System.currentTimeMillis(), completed);
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void smelt(FurnaceExtractEvent e) {
        String source = switch (e.getItemType()) {
            case IRON_INGOT -> "iron";
            case GOLD_INGOT -> "gold";
            case COPPER_INGOT -> "copper";
            case NETHERITE_SCRAP -> "netherite";
            default -> null;
        };
        Player player = e.getPlayer();
        PlayerProfile smith = profile(player.getUniqueId());
        if (source == null || smith == null || player.getGameMode() != GameMode.SURVIVAL) return;
        String key = "smeltFraction." + player.getUniqueId();
        long earned = Math.round(Balance.get("blacksmith.smelt-" + source) * 100) * e.getItemAmount();
        long total = data.getInt(key) + earned;
        data.set(key, (int)(total % 100));
        plugin.awardProfessionXP(player, smith, (int)Math.min(Integer.MAX_VALUE, total / 100), earned);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void repair(InventoryClickEvent e){if(!(e.getWhoClicked() instanceof Player p)||profile(p.getUniqueId())==null||p.getGameMode()!=GameMode.SURVIVAL||!(e.getInventory() instanceof AnvilInventory inv)||e.getRawSlot()!=2||e.getAction()==InventoryAction.NOTHING||e.getAction()==InventoryAction.UNKNOWN)return;ItemStack first=inv.getItem(0),second=inv.getItem(1),out=e.getCurrentItem();if(first==null||second==null||out==null||!first.isRepairableBy(second)||first.getType()==second.getType()||!(first.getItemMeta() instanceof Damageable a)||!(out.getItemMeta() instanceof Damageable b))return;int max=first.getDataOrDefault(DataComponentTypes.MAX_DAMAGE,(int)first.getType().getMaxDurability());int restored=a.getDamage()-b.getDamage();if(max<=0||restored<=0)return;int before=second.getAmount();int hundredths=(int)Math.round(100.0*Balance.get("blacksmith.repair-full-xp")*restored/max);Bukkit.getScheduler().runTask(plugin,()->{ItemStack after=inv.getItem(1);if(after!=null&&after.getAmount()>=before)return;String k="repairFraction."+p.getUniqueId();int total=data.getInt(k)+hundredths;data.set(k,total%100);int xp=total/100;String cap="repairCap."+p.getUniqueId();long now=System.currentTimeMillis();if(now-data.getLong(cap+".start")>=3600000){data.set(cap+".start",now);data.set(cap+".xp",0);}int available=Math.max(0,Balance.integer("blacksmith.repair-hourly-cap")-data.getInt(cap+".xp"));xp=Math.min(xp,available);data.set(cap+".xp",data.getInt(cap+".xp")+xp);PlayerProfile aProfile=profile(p.getUniqueId());if(aProfile!=null&&p.getGameMode()==GameMode.SURVIVAL)plugin.awardProfessionXP(p,aProfile,xp,Math.min(hundredths,available*100L));});}
    private void use(Player user, ItemStack item, double gained) {
        if (gained <= 0 || user.getGameMode()!=GameMode.SURVIVAL || item==null || !item.hasItemMeta()) return;
        var tags = item.getItemMeta().getPersistentDataContainer();
        String owner = tags.get(creator, PersistentDataType.STRING);
        String identity = tags.get(itemId, PersistentDataType.STRING);
        if (identity==null || owner==null || owner.equals(user.getUniqueId().toString())) return;
        UUID id;
        try { id = UUID.fromString(owner); }
        catch (IllegalArgumentException e) { return; }
        PlayerProfile smith = profile(id);
        if (smith==null || smith.level>=smith.maxLevel()) return;
        String key = "items." + identity;
        long now = System.currentTimeMillis();
        data.set(key+".owner", owner);
        data.set(key+".name", item.getType().name().toLowerCase(Locale.ROOT).replace('_',' '));
        data.set(key+".last", now);
        double progress = data.getDouble(key+".fraction") + gained * 300;
        int xp = (int)Math.floor((progress + 1e-8) / 300);
        data.set(key+".fraction", Math.max(0, progress - xp * 300));
        if (xp == 0) return;
        String cap = "cap." + owner;
        if (now - data.getLong(cap+".start") >= 3600000L) {
            data.set(cap+".start", now);
            data.set(cap+".xp", 0);
        }
        int used = data.getInt(cap+".xp");
        int remaining = Balance.integer("total-xp.blacksmith") - smith.previewSkillReset().totalXp();
        xp = Math.min(xp, Math.min(remaining, Balance.integer("blacksmith.mastery-hourly-cap") - used));
        if (xp <= 0) return;
        int old = smith.level;
        smith.addXP(xp);
        plugin.recordStat("professions.xp.BLACKSMITH",xp);
        for (int level=old+1; level<=smith.level; level++) plugin.recordStat("professions.levelups.BLACKSMITH_"+level,1);
        data.set(cap+".xp",used+xp);
        data.set(key+".pending",data.getInt(key+".pending")+xp);
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void blocks(BlockDropItemEvent e) {
        if (plugin.placedBlocks.wasPlaced(e) || e.getItems().isEmpty()) return;
        Player player = e.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        String name = item.getType().name();
        Material block = e.getBlockState().getType();
        if (name.endsWith("_PICKAXE") && Tag.MINEABLE_PICKAXE.isTagged(block))
            use(player, item, Balance.get("blacksmith.mastery-per-100-pickaxe-blocks") / 100);
        else if (name.endsWith("_AXE") && Tag.LOGS.isTagged(block))
            use(player, item, Balance.get("blacksmith.mastery-per-100-logs") / 100);
        else if (name.endsWith("_SHOVEL") && Tag.MINEABLE_SHOVEL.isTagged(block))
            use(player, item, Balance.get("blacksmith.mastery-per-100-shovel-blocks") / 100);
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void kills(EntityDeathEvent e) {
        Player player = e.getEntity().getKiller();
        if (player==null || !(e.getEntity() instanceof Enemy)) return;
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().name().endsWith("_SWORD"))
            use(player, item, Balance.get("blacksmith.mastery-per-10-sword-kills") / 10);
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void armor(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player player) || !(e.getDamager() instanceof Enemy) || e.getFinalDamage()<=0) return;
        double gain = Math.min(60, Math.round(e.getFinalDamage()*3)) / 300.0;
        for (ItemStack item : player.getInventory().getArmorContents())
            use(player, item, gain * Balance.get("blacksmith.armor-mastery-multiplier"));
    }
    void tick(){for(Player online:Bukkit.getOnlinePlayers())for(int i=0;i<online.getInventory().getSize();i++){ItemStack item=online.getInventory().getItem(i);if(item==null||!item.hasItemMeta())continue;var meta=item.getItemMeta();var tags=meta.getPersistentDataContainer();if(tags.has(creator,PersistentDataType.STRING)&&!tags.has(itemId,PersistentDataType.STRING)){identify(meta);item.setItemMeta(meta);online.getInventory().setItem(i,item);}}var section=data.getConfigurationSection("items");if(section==null)return;long now=System.currentTimeMillis();for(String id:section.getKeys(false)){String k="items."+id;int xp=data.getInt(k+".pending");if(xp<=0||now-data.getLong(k+".last")<300000)continue;Player p;try{p=Bukkit.getPlayer(UUID.fromString(data.getString(k+".owner","")));}catch(IllegalArgumentException e){continue;}if(p==null||!p.isOnline())continue;if(plugin.settings.enabled(p,"mastery"))p.sendMessage("[Blacksmith] Your "+data.getString(k+".name")+" earned +"+xp+" equipment mastery XP.");data.set(k+".pending",0);}}
}
