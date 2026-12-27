package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.event.world.ChunkUnloadEvent;

final class HorseRoads implements Listener {
    private final NamespacedKey key;
    private final EnhancedMinecraft plugin;
    private final Set<Horse> active=new HashSet<>();
    HorseRoads(EnhancedMinecraft plugin){
        this.plugin=plugin;key=new NamespacedKey(plugin,"road_speed");
        plugin.getConfig().addDefault("horse-roads.speed-bonus",0.75);
        plugin.getConfig().addDefault("horse-roads.radius",1);
        plugin.getServer().getScheduler().runTaskTimer(plugin,this::tick,1L,1L);
    }
    private boolean nearPath(Horse horse){
        Location l=horse.getLocation();World w=l.getWorld();int radius=Math.max(0,Math.min(4,plugin.getConfig().getInt("horse-roads.radius",1)));
        int x=l.getBlockX(),y=l.getBlockY(),z=l.getBlockZ();
        for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
            if(dx*dx+dz*dz>radius*radius||!w.isChunkLoaded((x+dx)>>4,(z+dz)>>4))continue;
            for(int dy=-1;dy<=0;dy++)if(y+dy>=w.getMinHeight()&&y+dy<w.getMaxHeight()&&w.getBlockAt(x+dx,y+dy,z+dz).getType()==Material.DIRT_PATH)return true;
        }return false;
    }
    private void tick(){
        Set<Horse> ridden=new HashSet<>();double bonus=plugin.getConfig().getDouble("horse-roads.speed-bonus",0.75);if(!Double.isFinite(bonus))bonus=0.75;bonus=Math.max(0,Math.min(3,bonus));
        for(Player p:Bukkit.getOnlinePlayers())if(p.getVehicle() instanceof Horse h
                && !h.getPassengers().isEmpty() && h.getPassengers().getFirst().equals(p) && nearPath(h)){
            double roadBonus = plugin.hasTrait(p, "trail_rider") ? (1 + bonus) * 1.15 - 1 : bonus;
            AttributeInstance a=h.getAttribute(Attribute.MOVEMENT_SPEED);if(a==null)continue;
            AttributeModifier old=a.getModifier(key);if(old!=null&&old.getAmount()!=roadBonus){a.removeModifier(old);old=null;}
            if(old==null&&roadBonus>0)a.addTransientModifier(new AttributeModifier(key,roadBonus,AttributeModifier.Operation.MULTIPLY_SCALAR_1));ridden.add(h);
        }
        for(Horse h:active)if(!ridden.contains(h))clear(h);active.clear();active.addAll(ridden);
    }
    private void clear(Horse horse){AttributeInstance a=horse.getAttribute(Attribute.MOVEMENT_SPEED);if(a!=null){AttributeModifier m=a.getModifier(key);if(m!=null)a.removeModifier(m);}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void exit(VehicleExitEvent e){if(e.getVehicle() instanceof Horse h&&active.remove(h))clear(h);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void unload(ChunkUnloadEvent e){for(Entity entity:e.getChunk().getEntities())if(entity instanceof Horse h&&active.remove(h))clear(h);}
    void shutdown(){for(Horse h:active)clear(h);active.clear();}
}
