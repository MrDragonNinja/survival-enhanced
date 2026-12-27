package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.block.Furnace;
import org.bukkit.inventory.ItemStack;

final class KingdomProjects implements Listener {
    private final EnhancedMinecraft plugin;
    private final KingdomManager manager;
    private final Map<Boat,Double> originalSpeeds=new HashMap<>();
    private final Map<FurnaceBurnEvent,Integer> originalBurnTimes=new WeakHashMap<>();
    private final Set<FurnaceSmeltEvent> doubledSmelts=Collections.newSetFromMap(new WeakHashMap<>());
    KingdomProjects(EnhancedMinecraft plugin,KingdomManager manager){
        this.plugin=plugin; this.manager=manager;
        plugin.getConfig().addDefault("kingdom-upgrades.cost-step",0.5);
        plugin.getConfig().addDefault("kingdom-upgrades.foundry.speed-per-rank",20.0);
        plugin.getConfig().addDefault("kingdom-upgrades.foundry.fuel-saving-per-rank",5.0);
        plugin.getConfig().addDefault("kingdom-upgrades.foundry.double-output-per-rank",2.0);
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
    private int rank(Block block,KingdomUpgrade upgrade){Kingdom k=manager.getKingdomAtChunk(block.getWorld().getName(),block.getX()>>4,block.getZ()>>4);return k==null||(upgrade==KingdomUpgrade.FOUNDRY&&!plugin.kingdomUpkeep.protectedLand(k))?0:k.upgradeRank(upgrade);}
    static double foundryRate(EnhancedMinecraft plugin,String key,double fallback){
        double value=plugin.getConfig().getDouble("kingdom-upgrades.foundry."+key,fallback);
        return Double.isFinite(value)?Math.max(0,Math.min(100,value)):fallback;
    }
    @EventHandler(ignoreCancelled=true) public void smelt(FurnaceStartSmeltEvent e){
        int r=rank(e.getBlock(),KingdomUpgrade.FOUNDRY);
        if(r>0)e.setTotalCookTime(Math.max(1,(int)Math.ceil(e.getTotalCookTime()/(1+foundryRate(plugin,"speed-per-rank",20)*r/100))));
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void burn(FurnaceBurnEvent e){
        int r=rank(e.getBlock(),KingdomUpgrade.FOUNDRY);
        if(r==0||!e.isBurning()||!e.willConsumeFuel()||e.getBurnTime()<=0)return;
        double savings=Math.min(0.95,foundryRate(plugin,"fuel-saving-per-rank",5)*r/100);
        int original=e.getBurnTime();
        originalBurnTimes.put(e,original);
        e.setBurnTime(Math.max(original,(int)Math.min(Short.MAX_VALUE,Math.ceil(original/(1-savings)))));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void fuelStats(FurnaceBurnEvent e){
        Integer original=originalBurnTimes.remove(e);
        if(original==null||!e.isBurning()||!e.willConsumeFuel())return;
        plugin.recordStat("resources.foundry_estimated_fuel_ticks_saved."+e.getFuel().getType().name(),Math.max(0,e.getBurnTime()-original));
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void bonusMetal(FurnaceSmeltEvent e){
        int r=rank(e.getBlock(),KingdomUpgrade.FOUNDRY);
        if(r==0||Math.random()>=foundryRate(plugin,"double-output-per-rank",2)*r/100)return;
        Material expected=switch(e.getSource().getType()){
            case RAW_IRON -> Material.IRON_INGOT;
            case RAW_GOLD -> Material.GOLD_INGOT;
            case RAW_COPPER -> Material.COPPER_INGOT;
            default -> null;
        };
        ItemStack result=e.getResult();
        if(expected==null||result.getType()!=expected||result.getAmount()!=1||!(e.getBlock().getState() instanceof Furnace furnace))return;
        ItemStack existing=furnace.getInventory().getResult();
        if(existing!=null&&!existing.getType().isAir()&&(!existing.isSimilar(result)||existing.getAmount()+2>Math.min(existing.getMaxStackSize(),furnace.getInventory().getMaxStackSize())))return;
        ItemStack doubled=result.clone();doubled.setAmount(2);e.setResult(doubled);doubledSmelts.add(e);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void bonusStats(FurnaceSmeltEvent e){
        if(!doubledSmelts.remove(e)||e.getResult().getAmount()!=2)return;
        Material expected=switch(e.getSource().getType()){case RAW_IRON->Material.IRON_INGOT;case RAW_GOLD->Material.GOLD_INGOT;case RAW_COPPER->Material.COPPER_INGOT;default->null;};
        if(expected==e.getResult().getType())plugin.recordStat("resources.foundry_bonus."+expected.name(),1);
    }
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
            int r=plugin.kingdomRank(p,KingdomUpgrade.HARBOR,true);
            boolean sailor = false;
            if (boat.getStatus() == Boat.Status.IN_WATER && plugin.hasTrait(p, "sailor")) {
                Location position = boat.getLocation();
                sailor = manager.getKingdomAtChunk(boat.getWorld().getName(), position.getBlockX() >> 4, position.getBlockZ() >> 4) == null;
            }
            if (r == 0 && !sailor) continue;
            double speedBonus = sailor ? 0.15 : 0.10 * r;
            double base=originalSpeeds.computeIfAbsent(boat,Boat::getMaxSpeed);boat.setMaxSpeed(base*(1+speedBonus));active.add(boat);
            if(boat.getStatus()==Boat.Status.IN_WATER){
                var velocity=boat.getVelocity(); double horizontal=Math.hypot(velocity.getX(),velocity.getZ());
                double cap=0.40*(1+speedBonus);
                if(horizontal>0.20 && horizontal<cap){double multiplier=Math.min(cap/horizontal,1+0.25*speedBonus);boat.setVelocity(velocity.setX(velocity.getX()*multiplier).setZ(velocity.getZ()*multiplier));}
            }
        }
        originalSpeeds.entrySet().removeIf(entry->{if(active.contains(entry.getKey()))return false;if(entry.getKey().isValid())entry.getKey().setMaxSpeed(entry.getValue());return true;});
    }
    void shutdown(){originalSpeeds.forEach((boat,speed)->{if(boat.isValid())boat.setMaxSpeed(speed);});originalSpeeds.clear();}
}
