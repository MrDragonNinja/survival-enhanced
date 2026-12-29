package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import org.bukkit.inventory.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

final class MenuStyle {
    static ItemStack pane(Material m) {
        ItemStack item=new ItemStack(m);
        var meta=item.getItemMeta();meta.displayName(Component.text(" ").decoration(TextDecoration.ITALIC,false));meta.addItemFlags(ItemFlag.values());item.setItemMeta(meta);return item;
    }
    static void empty(Inventory inv,int slot,Material m) {
        if(slot>=0&&slot<inv.getSize()&&(inv.getItem(slot)==null||inv.getItem(slot).getType().isAir()))inv.setItem(slot,pane(m));
    }
    static void border(Inventory inv,Material m) {
        for(int i=0;i<inv.getSize();i++)if(i%9==0||i%9==8||i/9==0||i/9==inv.getSize()/9-1)empty(inv,i,m);
    }
    static Component detail(String line) {
        NamedTextColor color=line.startsWith("Click")||line.startsWith("Shift-click")||line.startsWith("Left:")||line.startsWith("Right:")?NamedTextColor.YELLOW:line.startsWith("Current:")||line.startsWith("Reserve:")||line.startsWith("Contributed:")||line.startsWith("Rank:")||line.startsWith("Level:")||line.startsWith("Cost:")?NamedTextColor.WHITE:line.startsWith("Next:")||line.startsWith("Available")||line.startsWith("Maxed")||line.equals("Online")?NamedTextColor.GREEN:line.startsWith("Locked")||line.startsWith("Permission required")||line.startsWith("Requires")||line.startsWith("Offline")?NamedTextColor.RED:NamedTextColor.GRAY;
        return Component.text(line,color).decoration(TextDecoration.ITALIC,false);
    }
}
