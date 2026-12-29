package com.mrdragon.enhancedminecraft;

import java.util.*;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

final class ProfessionSelection implements Listener {
    private final EnhancedMinecraft plugin;
    private final MiniMessage mm=MiniMessage.miniMessage();
    private static final Map<Integer,Profession> OPTIONS=Map.of(11,Profession.MINER,13,Profession.BLACKSMITH,15,Profession.FARMER);
    private static final class Menu implements InventoryHolder {
        final UUID player;
        final Profession choice;
        final Inventory inventory;
        Menu(Player p,Profession choice) {
            player=p.getUniqueId(); this.choice=choice;
            inventory=Bukkit.createInventory(this,27,net.kyori.adventure.text.Component.text(choice==null?"Choose Your Profession":"Confirm Profession"));
        }
        public Inventory getInventory(){return inventory;}
    }
    ProfessionSelection(EnhancedMinecraft plugin){this.plugin=plugin;}
    static boolean available(Profession p){return p==Profession.MINER || p==Profession.BLACKSMITH || p==Profession.FARMER;}
    private boolean eligible(Player p){return !plugin.isHellraiser(p.getUniqueId()) && plugin.profiles.get(p.getUniqueId())==null;}
    private ItemStack item(Material material,String name,String... lore){
        ItemStack item=new ItemStack(material); var meta=item.getItemMeta();
        meta.displayName(mm.deserialize("<!italic>"+name));
        meta.lore(Arrays.stream(lore).map(s->mm.deserialize("<!italic>"+s)).toList());
        meta.addItemFlags(ItemFlag.values()); item.setItemMeta(meta); return item;
    }
    private ItemStack icon(Profession p){return switch(p){
        case MINER -> item(Material.DIAMOND_PICKAXE,"<aqua>Miner","<gray>Resource extraction specialist","<green>Faster mining and extra ore drops","<green>Advanced mining abilities","<gray>25 obtainable skill points","<yellow>Click to select");
        case BLACKSMITH -> item(Material.ANVIL,"<gold>Blacksmith","<gray>Equipment manufacturing specialist","<green>Exclusive equipment recipes","<green>Quality forging and enchantments","<gray>15 obtainable skill points","<yellow>Click to select");
        case FARMER -> item(Material.WHEAT,"<green>Farmer","<gray>Agriculture and food production","<gray>Improved crops and specialized meals","<gray>20 obtainable skill points","<yellow>Click to select");
        case WARRIOR -> item(Material.IRON_SWORD,"<red>Warrior","<gray>Combat and defense specialist","<gray>Weapon specialization and combat abilities","<red>In development");
    };}
    void open(Player p){if(!eligible(p))return; Menu m=new Menu(p,null); OPTIONS.forEach((slot,profession)->m.inventory.setItem(slot,icon(profession))); m.inventory.setItem(22,item(Material.IRON_SWORD,"<red>Combat Specialization","<gray>Independent of profession")); MenuStyle.border(m.inventory,Material.GRAY_STAINED_GLASS_PANE); p.openInventory(m.inventory);}
    private void confirm(Player p,Profession choice){if(!eligible(p)||!available(choice))return; Menu m=new Menu(p,choice); m.inventory.setItem(4,icon(choice)); m.inventory.setItem(11,item(Material.LIME_DYE,"<green>Confirm","<gray>Continue to trait selection")); m.inventory.setItem(15,item(Material.ARROW,"<yellow>Back")); MenuStyle.border(m.inventory,Material.GRAY_STAINED_GLASS_PANE); p.openInventory(m.inventory);}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p)||!p.getUniqueId().equals(m.player)||!eligible(p)||e.getClick()!=ClickType.LEFT)return;
        int slot=e.getRawSlot();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!p.isOnline()||!eligible(p)||p.getOpenInventory().getTopInventory()!=m.inventory)return;
            if(m.choice==null){if(slot==22){plugin.combat.open(p);return;}Profession choice=OPTIONS.get(slot); if(choice!=null){if(available(choice))confirm(p,choice);else p.sendMessage(mm.deserialize("<red>This profession is still in development."));}}
            else if(slot==11)plugin.beginProfession(p,m.choice);else if(slot==15)open(p);
        });
    }
}
