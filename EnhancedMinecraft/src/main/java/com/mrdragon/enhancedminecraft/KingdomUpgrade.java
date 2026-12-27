package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import java.util.Locale;

enum KingdomUpgrade {
    FOUNDRY("Foundry",Material.BLAST_FURNACE,5,20,"faster smelting in claimed land",new Material[]{Material.IRON_INGOT,Material.COPPER_INGOT,Material.COAL},new int[]{64,128,64}),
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
        double step=plugin.getConfig().getDouble("kingdom-upgrades.cost-step",0.5);
        if(!Double.isFinite(step)||step<0)step=0.5;
        return (int)Math.min(1000000000L,Math.max(1L,(long)Math.ceil(configured*(1+rank*step))));
    }
    boolean accepts(int resource,Material material){
        Material required=resources[resource];
        if(required==Material.WHEAT)return material==Material.WHEAT||material==Material.CARROT||material==Material.POTATO||material==Material.BEETROOT||material==Material.PUMPKIN||material==Material.MELON;
        if(required==Material.OAK_LOG)return org.bukkit.Tag.LOGS.isTagged(material);
        return required==material;
    }
    String resourceLabel(int resource){return resources[resource]==Material.WHEAT?"Crops":resources[resource]==Material.OAK_LOG?"Logs and stems":resources[resource].name().replace('_',' ');}
    int advanceFunded(EnhancedMinecraft plugin,Kingdom kingdom){
        int rank=kingdom.upgradeRank(this),start=rank;int[] progress=kingdom.contributions(this);
        while(rank<max){
            boolean funded=true;for(int i=0;i<progress.length;i++)if(progress[i]<cost(plugin,rank,i)){funded=false;break;}
            if(!funded)break;
            for(int i=0;i<progress.length;i++)progress[i]-=cost(plugin,rank,i);
            kingdom.upgradeRanks.put(this,++rank);kingdom.log(label+" reached rank "+rank);
        }return rank-start;
    }
    String description(EnhancedMinecraft plugin,int rank){if(this==FOUNDRY)return String.format(Locale.ROOT,"+%.0f%% speed, %.0f%% extra fuel savings, %.0f%% double metal chance",rank*KingdomProjects.foundryRate(plugin,"speed-per-rank",20),Math.min(95,rank*KingdomProjects.foundryRate(plugin,"fuel-saving-per-rank",5)),Math.min(100,rank*KingdomProjects.foundryRate(plugin,"double-output-per-rank",2)));return (percent*rank)+"% "+benefit;}
}
