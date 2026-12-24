package com.mrdragon.enhancedminecraft;

import java.time.Duration;
import java.util.*;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

final class ProgressionEffects {
    private final EnhancedMinecraft plugin;
    private final MiniMessage mm=MiniMessage.miniMessage();
    private final Map<UUID, Notice> notices=new HashMap<>();
    private long tick;
    private static final class Notice {
        Profession profession;
        long total, pending, expires, nextSound;
        Notice(Profession profession) { this.profession=profession; }
    }
    ProgressionEffects(EnhancedMinecraft plugin) { this.plugin=plugin; }
    private String name(Profession p) { String s=p.name().toLowerCase(Locale.ROOT); return Character.toUpperCase(s.charAt(0))+s.substring(1); }
    void xp(Player p, Profession profession, int amount) {
        if(amount<=0) return;
        Notice n=notices.get(p.getUniqueId());
        if(n==null || n.profession!=profession || n.expires<=tick) { n=new Notice(profession); notices.put(p.getUniqueId(),n); }
        n.total+=amount; n.pending+=amount; n.expires=tick+80;
        if(tick>=n.nextSound) { sound(p,n.pending); n.pending=0; n.nextSound=tick+14; }
        display(p,n);
    }
    private void display(Player p, Notice n) { p.sendActionBar(mm.deserialize("<green>+"+n.total+" <gold>"+name(n.profession)+" XP")); }
    void tick() {
        tick++;
        Iterator<Map.Entry<UUID,Notice>> it=notices.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next(); Player p=Bukkit.getPlayer(entry.getKey()); Notice n=entry.getValue();
            if(p==null || tick>=n.expires) { if(p!=null) p.sendActionBar(net.kyori.adventure.text.Component.empty()); it.remove(); continue; }
            if(n.pending>0 && tick>=n.nextSound) { sound(p,n.pending); n.pending=0; n.nextSound=tick+14; }
            if(tick%10==0) display(p,n);
        }
    }
    private void sound(Player p, long amount) {
        Plugin plugin = JavaPlugin.getProvidingPlugin(getClass());

        if (amount < 5) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.35f, 1.0f);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.25f, 1.26f);
            }, 2L);

        } else if (amount < 15) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.45f, 1.0f);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.4f, 1.26f);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.3f, 1.5f);
            }, 2L);

        } else if (amount < 40) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.5f, 1.0f);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.45f, 1.26f);
            }, 2L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.45f, 1.5f);
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.2f);
            }, 4L);

        } else if (amount < 100) {
            float volume = amount < 80 ? 0.5f : 0.7f;

            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, volume, 1.0f);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.2f, 0.5f);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, volume, 1.26f);
            }, 2L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, volume, 1.5f);
            }, 4L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.4f, 2.0f);
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, volume, 1.5f);
            }, 7L);

        } else if (amount < 200) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.5f);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.6f, 1.0f);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.6f, 1.19f);
            }, 3L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.65f, 1.5f);
            }, 6L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.55f, 0.75f);
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.75f);
            }, 9L);

        } else {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.6f, 0.5f);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.65f, 0.5f);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.65f, 0.75f);
            }, 3L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.65f, 0.89f);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.4f, 0.595f);
            }, 6L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.125f);
            }, 9L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 0.75f);
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 0.75f);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.5f);
            }, 13L);
        }
    }
    void previewSound(Player p,String style) {
        sound(p,switch(style) { case "tap" -> 5; case "chime" -> 25; case "layered" -> 80; default -> throw new IllegalArgumentException(); });
    }
    private int strength(int level) { return level==PlayerProfile.MAX_LEVEL?3:level%5==0?2:1; }
    private boolean valid(Player p,World world) { return p.isOnline() && p.getWorld().equals(world); }
    void levelSound(Player p,Profession profession,int level) {
        int strength=strength(level);
        World w=p.getWorld(); Location origin=p.getLocation();
        float volume=0.32f+strength*0.09f;
        w.playSound(origin,Sound.BLOCK_NOTE_BLOCK_BASS,volume,0.60f);
        Sound impact=switch(profession) {
            case BLACKSMITH -> Sound.BLOCK_ANVIL_USE;
            case MINER -> Sound.BLOCK_STONE_BREAK;
            case FARMER -> Sound.BLOCK_CROP_BREAK;
            case WARRIOR -> Sound.ENTITY_PLAYER_ATTACK_SWEEP;
        };
        w.playSound(origin,impact,profession==Profession.BLACKSMITH?0.24f:0.5f,0.75f);
        plugin.getServer().getScheduler().runTaskLater(plugin,()->{
            if(valid(p,w)) w.playSound(p.getLocation(),Sound.BLOCK_AMETHYST_BLOCK_CHIME,volume,0.85f);
        },5L);
        if(strength>1) plugin.getServer().getScheduler().runTaskLater(plugin,()->{
            if(valid(p,w)) w.playSound(p.getLocation(),Sound.BLOCK_BEACON_ACTIVATE,strength==3?0.45f:0.28f,0.75f);
        },10L);
    }
    private void particle(World w,Location point,Profession profession,boolean accent) {
        switch(profession) {
            case BLACKSMITH -> w.spawnParticle(accent?Particle.SMALL_FLAME:Particle.FLAME,point,1,0,0,0,0);
            case MINER -> {
                if(accent) w.spawnParticle(Particle.ELECTRIC_SPARK,point,1,0,0,0,0);
                else w.spawnParticle(Particle.DUST,point,1,0,0,0,0,new Particle.DustOptions(Color.fromRGB(158,148,130),0.9f));
            }
            case FARMER -> {
                if(accent) w.spawnParticle(Particle.HAPPY_VILLAGER,point,1,0,0,0,0);
                else w.spawnParticle(Particle.DUST,point,1,0,0,0,0,new Particle.DustOptions(Color.fromRGB(112,178,65),0.85f));
            }
            case WARRIOR -> {
                if(accent) w.spawnParticle(Particle.CRIT,point,1,0,0,0,0);
                else w.spawnParticle(Particle.DUST,point,1,0,0,0,0,new Particle.DustOptions(Color.fromRGB(210,205,192),0.85f));
            }
        }
    }
    void animation(Player p,Profession profession,int level,String style) {
        if(!List.of("ring","spiral","burst","aura","combined").contains(style)) throw new IllegalArgumentException();
        int strength=strength(level);
        World w=p.getWorld(); Location ground=p.getLocation().clone().add(0,0.10,0);
        boolean ring=style.equals("ring")||style.equals("combined");
        boolean spiral=style.equals("spiral")||style.equals("combined");
        boolean burst=style.equals("burst")||(style.equals("combined")&&strength>1);
        boolean aura=style.equals("aura");
        int frames=ring||spiral||aura?16:5;
        for(int frame=0;frame<frames;frame++) {
            final int f=frame;
            plugin.getServer().getScheduler().runTaskLater(plugin,()->{
                if(!valid(p,w)) return;
                if(ring && f<9) {
                    double radius=0.35+(1.8+0.55*(strength-1))*f/8.0;
                    int points=20+strength*8;
                    for(int i=0;i<points;i++) {
                        double angle=i*Math.PI*2/points;
                        particle(w,ground.clone().add(Math.cos(angle)*radius,0,Math.sin(angle)*radius),profession,i%5==0);
                    }
                }
                if(spiral) {
                    Location center=p.getLocation();
                    double radius=0.82+0.08*(strength-1);
                    for(int strand=0;strand<2;strand++) for(int i=0;i<5;i++) {
                        double t=(f+i/5.0)/16.0;
                        double angle=t*Math.PI*4+strand*Math.PI;
                        particle(w,center.clone().add(Math.cos(angle)*radius,0.15+t*2.1,Math.sin(angle)*radius),profession,i==0);
                    }
                }
                int burstStart=style.equals("combined")?7:0;
                if(burst && f>=burstStart && f<burstStart+5) {
                    Location center=p.getLocation().add(0,1.0,0);
                    double radius=0.3+(f-burstStart)*0.22+0.13*strength;
                    int points=18+strength*6;
                    for(int i=0;i<points;i++) {
                        double y=1-2*(i+0.5)/points, angle=i*2.399963229728653;
                        double horizontal=Math.sqrt(1-y*y);
                        particle(w,center.clone().add(radius*horizontal*Math.cos(angle),radius*y,radius*horizontal*Math.sin(angle)),profession,i%3==0);
                    }
                }
                if(aura) {
                    Location center=p.getLocation();
                    for(int i=0;i<12;i++) {
                        double angle=i*2.399963229728653+f*0.12;
                        double y=0.2+((i*0.37+f*0.085)%1.8);
                        particle(w,center.clone().add(Math.cos(angle)*0.9,y,Math.sin(angle)*0.9),profession,i%4==0);
                    }
                }
            },f*2L);
        }
    }
    void level(Player p, Profession profession, int oldLevel, int level, int tokens, boolean preview) {
        boolean mastery=level==PlayerProfile.MAX_LEVEL;
        String prefix=preview?"<gray>[Preview] ":"";
        p.sendMessage(mm.deserialize(prefix+"<gold>["+name(profession)+"] <green>LEVEL UP! <white>Level "+oldLevel+" -> "+level+" <aqua>(+"+tokens+" Skill Token"+(tokens==1?"":"s")+")"));
        p.showTitle(Title.title(mm.deserialize(mastery?"<gold><bold>PROFESSION MASTERED":"<gold><bold>LEVEL UP!"),mm.deserialize("<white>"+name(profession)+" "+oldLevel+" -> "+level+" <aqua>+"+tokens+" Token"+(tokens==1?"":"s")),Title.Times.times(Duration.ofMillis(150),Duration.ofSeconds(2),Duration.ofMillis(400))));
        levelSound(p,profession,level);
        animation(p,profession,level,"combined");
    }
}
