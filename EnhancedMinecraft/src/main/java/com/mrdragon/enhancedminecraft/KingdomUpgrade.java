package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import java.util.Locale;

enum KingdomUpgrade {
    FOUNDRY("Foundry",Material.BLAST_FURNACE,5,10,"faster smelting in claimed land",new Material[]{Material.IRON_INGOT,Material.COPPER_INGOT,Material.COAL},new int[]{64,128,64}),
    GRANARY("Granary",Material.HAY_BLOCK,5,5,"faster crop growth in claimed land",new Material[]{Material.WHEAT,Material.OAK_LOG,Material.IRON_INGOT},new int[]{128,64,16}),
    WORKSHOP("Workshop",Material.ANVIL,3,5,"more durability per repair material in claimed land",new Material[]{Material.IRON_INGOT,Material.GOLD_INGOT,Material.COPPER_INGOT},new int[]{96,24,64}),
    BARRACKS("Barracks",Material.SHIELD,3,5,"more natural healing in claimed land",new Material[]{Material.IRON_INGOT,Material.LEATHER,Material.GOLD_INGOT},new int[]{64,32,16}),
    INFRASTRUCTURE("Infrastructure",Material.STONE_BRICKS,4,5,"less future kingdom upkeep",new Material[]{Material.STONE_BRICKS,Material.IRON_INGOT,Material.GOLD_INGOT},new int[]{256,64,32}),
    HARBOR("Harbor",Material.OAK_BOAT,3,10,"higher boat speed in claimed waters",new Material[]{Material.OAK_LOG,Material.COPPER_INGOT,Material.IRON_INGOT},new int[]{128,64,32}),
    ACADEMY("Academy",Material.BOOKSHELF,5,3,"more profession XP for members",new Material[]{Material.BOOK,Material.LAPIS_LAZULI,Material.GOLD_INGOT},new int[]{32,64,32}),
    LUMBER_MILL("Lumber Mill",Material.IRON_AXE,5,5,"chance for one extra log in claimed land",new Material[]{Material.OAK_LOG,Material.IRON_INGOT,Material.COPPER_INGOT},new int[]{128,32,64});
    final String label, benefit;
    final Material icon;
    final int max, percent;
    final Material[] resources;
    final int[] base;
    KingdomUpgrade(String label,Material icon,int max,int percent,String benefit,Material[] resources,int[] base){this.label=label;this.icon=icon;this.max=max;this.percent=percent;this.benefit=benefit;this.resources=resources;this.base=base;}
    String key(){return name().toLowerCase(Locale.ROOT);}
    int cost(EnhancedMinecraft plugin,int rank,int resource){
        int configured=plugin.getConfig().getInt("kingdom-upgrades."+key()+".base-cost."+resources[resource].name().toLowerCase(Locale.ROOT),base[resource]);
        return (int)Math.min(1000000000L,Math.max(1L,(long)configured*(rank+1)*(rank+1)));
    }
    String description(int rank){return (percent*rank)+"% "+benefit;}
}
