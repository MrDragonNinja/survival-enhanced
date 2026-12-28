package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.event.world.ChunkUnloadEvent;

final class HorseRoads implements Listener {
    private final NamespacedKey key, playerKey;
    private final EnhancedMinecraft plugin;
    private final Set<Horse> active=new HashSet<>();
    private final Map<UUID,Integer> roadGrace=new HashMap<>();
    HorseRoads(EnhancedMinecraft plugin){
        this.plugin=plugin;key=new NamespacedKey(plugin,"road_speed");playerKey=new NamespacedKey(plugin,"player_road_speed");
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
    private boolean nearPlayerPath(Player p) {
        Location l=p.getLocation(); World w=l.getWorld();
        for(int x=(int)Math.floor(l.getX()-.6);x<=(int)Math.floor(l.getX()+.6);x++)
            for(int z=(int)Math.floor(l.getZ()-.6);z<=(int)Math.floor(l.getZ()+.6);z++) {
                if(!w.isChunkLoaded(x>>4,z>>4)) continue;
                for(int y=l.getBlockY();y>=l.getBlockY()-2;y--) {
                    if(y<w.getMinHeight()||y>=w.getMaxHeight()) continue;
                    if(w.getBlockAt(x,y,z).getType()==Material.DIRT_PATH && l.getY()>=y+.85 && l.getY()-y-.9375<=1.4) return true;
                    if(w.getBlockAt(x,y,z).getType().isSolid()) break;
                }
            }
        return false;
    }
    private void tick(){
        for (Player p : Bukkit.getOnlinePlayers()) {
            AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
            if (a == null) continue;
            boolean eligible=!p.isDead() && !p.isInsideVehicle() && !p.isFlying() && !p.isGliding() && !p.isSwimming();
            UUID id=p.getUniqueId();
            boolean path=eligible && nearPlayerPath(p);
            if(path) roadGrace.put(id,5);
            else if(eligible && !p.isOnGround() && roadGrace.getOrDefault(id,0)>0) { path=true; roadGrace.computeIfPresent(id,(k,v)->v-1); }
            else roadGrace.remove(id);
            AttributeModifier m = a.getModifier(playerKey);
            if (path && m == null) a.addTransientModifier(new AttributeModifier(playerKey, .10, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            else if (!path && m != null) a.removeModifier(m);
        }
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
    @EventHandler public void quit(org.bukkit.event.player.PlayerQuitEvent e){roadGrace.remove(e.getPlayer().getUniqueId());clearPlayer(e.getPlayer());}
    private void clearPlayer(Player p){AttributeInstance a=p.getAttribute(Attribute.MOVEMENT_SPEED);if(a!=null){AttributeModifier m=a.getModifier(playerKey);if(m!=null)a.removeModifier(m);}}
    void shutdown(){roadGrace.clear();for(Player p:Bukkit.getOnlinePlayers())clearPlayer(p);for(Horse h:active)clear(h);active.clear();}
}
