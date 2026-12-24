package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.inventory.ItemStack;

final class KingdomProjects implements Listener {
    private final EnhancedMinecraft plugin;
    private final KingdomManager manager;
    private final Map<Boat,Double> originalSpeeds=new HashMap<>();
    KingdomProjects(EnhancedMinecraft plugin,KingdomManager manager){
        this.plugin=plugin; this.manager=manager;
        plugin.getConfig().addDefault("kingdom-upgrades.cost-step",0.5);
        for(KingdomUpgrade u:KingdomUpgrade.values())for(int i=0;i<u.resources.length;i++)plugin.getConfig().addDefault("kingdom-upgrades."+u.key()+".base-cost."+u.resources[i].name().toLowerCase(Locale.ROOT),u.base[i]);
        plugin.getConfig().options().copyDefaults(true);plugin.saveConfig();
        migrateCosts();
    }
    private void migrateCosts(){
        for(Kingdom kingdom:manager.getKingdoms())for(KingdomUpgrade upgrade:KingdomUpgrade.values()){
            int oldRank=kingdom.upgradeRank(upgrade);int[] oldProgress=kingdom.contributions(upgrade).clone();long oldStarted=kingdom.upgradeStarted.getOrDefault(upgrade,0L);var oldLog=kingdom.activity();
            int advanced=upgrade.advanceFunded(plugin,kingdom);if(advanced==0)continue;
            kingdom.upgradeStarted.put(upgrade,0L);
            if(!plugin.saveKingdoms()){kingdom.upgradeRanks.put(upgrade,oldRank);kingdom.upgradeContributions.put(upgrade,oldProgress);kingdom.upgradeStarted.put(upgrade,oldStarted);kingdom.restoreActivity(oldLog);}
            else plugin.recordStat("kingdoms.migrated_ranks."+upgrade.name(),advanced);
        }
    }
    private int rank(Block block,KingdomUpgrade upgrade){Kingdom k=manager.getKingdomAtChunk(block.getWorld().getName(),block.getX()>>4,block.getZ()>>4);return k==null?0:k.upgradeRank(upgrade);}
    @EventHandler(ignoreCancelled=true) public void smelt(FurnaceStartSmeltEvent e){int r=rank(e.getBlock(),KingdomUpgrade.FOUNDRY);if(r>0)e.setTotalCookTime(Math.max(1,(int)Math.ceil(e.getTotalCookTime()/(1+0.10*r))));}
    @EventHandler(ignoreCancelled=true) public void heal(EntityRegainHealthEvent e){if(e.getEntity() instanceof Player p && e.getRegainReason()==EntityRegainHealthEvent.RegainReason.SATIATED)e.setAmount(e.getAmount()*(1+0.05*plugin.kingdomRank(p,KingdomUpgrade.BARRACKS,true)));}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void wood(BlockDropItemEvent e){
        Player p=e.getPlayer(); if(p.getGameMode()!=GameMode.SURVIVAL)return;
        Kingdom owner=manager.getKingdomAtChunk(e.getBlockState().getWorld().getName(),e.getBlockState().getX()>>4,e.getBlockState().getZ()>>4);
        int r=owner!=null&&owner==manager.getKingdom(p.getUniqueId())?plugin.kingdomRank(p,KingdomUpgrade.LUMBER_MILL,false):0;
        if(r==0||plugin.placedBlocks.wasPlacedLog(e)||!Tag.LOGS.isTagged(e.getBlockState().getType())||Math.random()>=0.05*r)return;
        for(Item entity:e.getItems()) {ItemStack stack=entity.getItemStack();if(stack.getType()==e.getBlockState().getType()){stack.setAmount(stack.getAmount()+1);entity.setItemStack(stack);plugin.recordStat("resources.bonus."+stack.getType().name(),1);break;}}
    }
    void tick(){
        Set<Boat> active=new HashSet<>();
        for(Player p:Bukkit.getOnlinePlayers())if(p.getVehicle() instanceof Boat boat && !boat.getPassengers().isEmpty() && boat.getPassengers().get(0).equals(p)){
            int r=plugin.kingdomRank(p,KingdomUpgrade.HARBOR,true);if(r==0)continue;
            double base=originalSpeeds.computeIfAbsent(boat,Boat::getMaxSpeed);boat.setMaxSpeed(base*(1+0.10*r));active.add(boat);
            if(boat.getStatus()==Boat.Status.IN_WATER){
                var velocity=boat.getVelocity(); double horizontal=Math.hypot(velocity.getX(),velocity.getZ());
                double cap=0.40*(1+0.10*r);
                if(horizontal>0.20 && horizontal<cap){double multiplier=Math.min(cap/horizontal,1+0.025*r);boat.setVelocity(velocity.setX(velocity.getX()*multiplier).setZ(velocity.getZ()*multiplier));}
            }
        }
        originalSpeeds.entrySet().removeIf(entry->{if(active.contains(entry.getKey()))return false;if(entry.getKey().isValid())entry.getKey().setMaxSpeed(entry.getValue());return true;});
    }
    void shutdown(){originalSpeeds.forEach((boat,speed)->{if(boat.isValid())boat.setMaxSpeed(speed);});originalSpeeds.clear();}
}
