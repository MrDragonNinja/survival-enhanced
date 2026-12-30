package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;

final class PlayerSettings implements Listener {
    private final EnhancedMinecraft plugin;
    private static final String[] OPTIONS={"all","xp","level","combat","forge","mastery"};
    private static final String[] LABELS={"All optional sounds","XP sounds","Level-up sounds","Combat XP sounds","Forging sounds","Equipment mastery notifications"};
    PlayerSettings(EnhancedMinecraft plugin){this.plugin=plugin;}
    private NamespacedKey key(String category){return new NamespacedKey(plugin,"setting_disabled_"+category);}
    boolean enabled(Player p,String category){return !p.getPersistentDataContainer().has(key(category),PersistentDataType.BYTE)&&(category.equals("mastery")||!p.getPersistentDataContainer().has(key("all"),PersistentDataType.BYTE));}
    private final class Holder implements InventoryHolder {
        final UUID owner; final Inventory inventory;
        Holder(Player p){owner=p.getUniqueId();inventory=Bukkit.createInventory(this,27,Component.text("Plugin Settings"));}
        public Inventory getInventory(){return inventory;}
    }
    void open(Player p){Holder h=new Holder(p);render(p,h);p.openInventory(h.inventory);}
    private void render(Player p,Holder h){for(int i=0;i<OPTIONS.length;i++){boolean on=!p.getPersistentDataContainer().has(key(OPTIONS[i]),PersistentDataType.BYTE);ItemStack item=new ItemStack(on?Material.LIME_DYE:Material.GRAY_DYE);var meta=item.getItemMeta();meta.displayName(Component.text(LABELS[i]+": "+(on?"ON":"OFF")));item.setItemMeta(meta);h.inventory.setItem(10+i,item);}h.inventory.setItem(22,new ItemStack(Material.ARROW));}
    @EventHandler public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Holder h))return;e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!h.owner.equals(p.getUniqueId()))return;int slot=e.getRawSlot();if(slot==22){Bukkit.getScheduler().runTask(plugin,()->plugin.openCharacterMenu(p));return;}if(slot<10||slot>=10+OPTIONS.length)return;var data=p.getPersistentDataContainer();var key=key(OPTIONS[slot-10]);if(data.has(key,PersistentDataType.BYTE))data.remove(key);else data.set(key,PersistentDataType.BYTE,(byte)1);render(p,h);}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Holder)e.setCancelled(true);}
}
