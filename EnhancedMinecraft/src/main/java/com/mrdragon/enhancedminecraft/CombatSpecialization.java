package com.mrdragon.enhancedminecraft;

import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.command.*;
import org.bukkit.inventory.meta.ItemMeta;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;
import org.bukkit.util.Vector;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

final class CombatSpecialization implements Listener, TabExecutor {
    private final EnhancedMinecraft plugin;
    private final File file;
    private final NamespacedKey horn, spawner, poison, speed, health, resist;
    private final Map<UUID, Progress> data = new HashMap<>();
    private final Map<UUID, Long> sneak = new HashMap<>();
    private final Map<UUID, Bleed> bleeds = new HashMap<>();
    private final Map<UUID, Taunt> taunts = new HashMap<>();
    private final Set<UUID> indirect = new HashSet<>();
    private long ticks;
    private final Map<UUID, Long> xpNoticeUntil=new HashMap<>();
    private final Map<UUID, Integer> xpNoticeAmount=new HashMap<>();
    boolean showingXp(Player p){return xpNoticeUntil.getOrDefault(p.getUniqueId(),0L)>ticks;}
    private static final int[] XP = {0,1000,2500,4500,7000,10000};
    private static final String[] PATHS = {"Tank","Archer","Warrior"};
    private static final String[][] NAMES = {{"Knockback Resistance","Heavy Armor","War Horn","Crippling Strikes","Ground Pound"},{"Quick Draw","Launch","Light Armor","Targeted Damage","Poison Volley"},{"Monster Slayer","Safe Landing","Unarmored","Bleeding","Sweeping Fury"}};
    private static final String[][][] DETAILS = {
        {{"+30% knockback resistance"},{"+0.5 hearts per armor piece","Diamond: -5% speed per piece","Iron: -2.5% speed per piece"},{"Taunts hostile mobs","Radius: 15 blocks","Duration: 10s","Cooldown: 30s"},{"Axe hits inflict Slowness I","Mobs: 10s | Players: 5s","Hits refresh the effect"},{"Launch and knock back enemies","Mob damage: 2 hearts","Player damage: 1 heart","Radius: 4 blocks | Cooldown: 45s","Sneak + right-click axe or mace"}},
        {{"33% shorter bow and crossbow draw"},{"Launch yourself about 6 blocks up","Slow Falling: 5s | Cooldown: 30s","Double-tap sneak"},{"Per equipped armor piece:","+5% speed | -0.5 hearts"},{"+50% damage dealt to marked target","+50% damage taken from that target","Duration: 10s | Cooldown: 30s","Arm the skill, then shoot a target"},{"Fire three poison cloud arrows","Cooldown: 45s","Sneak + right-click bow or crossbow"}},
        {{"+50% weapon damage against mobs"},{"24% less fall damage","Additive with Feather Falling"},{"33% less exhaustion without armor"},{"Sword hits cause bleeding","0.5 hearts per second","Mobs: 5s | Players: 2s","Refreshes; does not stack"},{"Double secondary sweeping damage","Duration: 10s | Cooldown: 30s","Sneak + right-click sword"}}
    };
    private static final Material[][] ICON = {{Material.SHIELD,Material.DIAMOND_CHESTPLATE,Material.GOAT_HORN,Material.IRON_AXE,Material.MACE},{Material.BOW,Material.FEATHER,Material.LEATHER_CHESTPLATE,Material.TARGET,Material.TIPPED_ARROW},{Material.IRON_SWORD,Material.FEATHER,Material.BREAD,Material.REDSTONE,Material.DIAMOND_SWORD}};
    private static final class Progress {
        int xp, path=-1, mask;
        boolean hornOn, markArmed, volleyArmed;
        long resetAt, markEnd, furyEnd;
        UUID target;
        final long[] cd=new long[15];
        int level(){int l=0;while(l<5&&xp>=XP[l+1])l++;return l;}
        boolean has(int p,int i){return path==p&&(mask&(1<<i))!=0;}
    }
    private record Bleed(UUID owner,long end,long next){}
    private record Taunt(UUID owner,long end){}
    private static final class Menu implements InventoryHolder {
        final UUID owner; final Inventory inv; final boolean reset;
        Menu(Player p,boolean reset){owner=p.getUniqueId();this.reset=reset;inv=Bukkit.createInventory(this,54,Component.text(reset?"Reset Combat Specialization":"Combat Specialization"));}
        public Inventory getInventory(){return inv;}
    }
    CombatSpecialization(EnhancedMinecraft plugin) throws Exception {
        this.plugin=plugin;file=new File(plugin.getDataFolder(),"combat.yml");
        horn=key("combat_horn");spawner=key("combat_spawner");poison=key("combat_poison");speed=key("combat_speed");health=key("combat_health");resist=key("combat_resist");
        YamlConfiguration y=new YamlConfiguration();if(file.exists())y.load(file);
        var section=y.getConfigurationSection("players");if(section!=null)for(String id:section.getKeys(false)){
            Progress p=new Progress();String k="players."+id+".";p.xp=Math.max(0,Math.min(10000,y.getInt(k+"xp")));p.path=y.getInt(k+"path",-1);p.mask=y.getInt(k+"mask")&31;p.hornOn=y.getBoolean(k+"horn");p.resetAt=y.getLong(k+"reset");if(p.path<0||p.path>2){p.path=-1;p.mask=0;}data.put(UUID.fromString(id),p);
        }
    }
    private NamespacedKey key(String s){return new NamespacedKey(plugin,s);}
    private Progress progress(Player p){return data.computeIfAbsent(p.getUniqueId(),id->new Progress());}
    private boolean eligible(Player p){return p.getGameMode()==GameMode.SURVIVAL&&!plugin.isHellraiser(p.getUniqueId())&&!p.isDead();}
    private boolean has(Player p,int branch,int skill){return eligible(p)&&progress(p).has(branch,skill);}
    void save(){YamlConfiguration y=new YamlConfiguration();for(var e:data.entrySet()){String k="players."+e.getKey()+".";Progress p=e.getValue();y.set(k+"xp",p.xp);y.set(k+"path",p.path);y.set(k+"mask",p.mask);y.set(k+"horn",p.hornOn);y.set(k+"reset",p.resetAt);}try{java.nio.file.Files.createDirectories(file.toPath().getParent());File tmp=new File(file.getParentFile(),"combat.yml.tmp");y.save(tmp);java.nio.file.Files.move(tmp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}catch(Exception e){plugin.getLogger().severe("Could not save combat progress: "+e.getMessage());}}
    private ItemStack item(Material m,String name,String... lines){ItemStack i=new ItemStack(m);var meta=i.getItemMeta();meta.displayName(Component.text(name,NamedTextColor.GOLD).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false));meta.lore(Arrays.stream(lines).map(s->Component.text(s,NamedTextColor.GRAY).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false)).toList());i.setItemMeta(meta);return i;}
    void open(Player p){if(plugin.isHellraiser(p.getUniqueId()))return;Menu m=new Menu(p,false);render(p,m);p.openInventory(m.inv);}
    private Component line(String text, NamedTextColor color){return Component.text(text,color).decoration(TextDecoration.ITALIC,false);}
    private ItemStack skillIcon(Progress d,int b,int skill){
        boolean owned=d.has(b,skill), locked=d.path>=0&&d.path!=b;
        ItemStack i=new ItemStack(ICON[b][skill]); ItemMeta meta=i.getItemMeta();
        NamedTextColor branch=new NamedTextColor[]{NamedTextColor.GOLD,NamedTextColor.GREEN,NamedTextColor.RED}[b];
        meta.displayName(line(NAMES[b][skill],owned?NamedTextColor.GREEN:locked?NamedTextColor.GRAY:branch));
        List<Component> lore=new ArrayList<>();
        lore.add(line(PATHS[b]+(skill==4?" | Final ability":""),branch)); lore.add(Component.empty());
        for(String text:DETAILS[b][skill]){
            NamedTextColor color=text.startsWith("+")?NamedTextColor.GREEN:text.startsWith("Diamond:")||text.startsWith("Iron:")||text.startsWith("- ")?NamedTextColor.RED:text.contains(":")?NamedTextColor.WHITE:NamedTextColor.GRAY;
            lore.add(line(text,color));
        }
        lore.add(Component.empty());
        if(owned){lore.add(line("Unlocked",NamedTextColor.GREEN));if(b==0&&skill==2)lore.add(line("Click to "+(d.hornOn?"put away":"equip")+" horn",NamedTextColor.YELLOW));if(b==1&&skill==3)lore.add(line("Click to "+(d.markArmed?"disarm":"arm")+" marking",NamedTextColor.YELLOW));}
        else {
            lore.add(line("Cost: 1 skill point",NamedTextColor.YELLOW));
            if(locked)lore.add(line("Locked: "+PATHS[d.path]+" selected",NamedTextColor.RED));
            else if(skill>0&&!d.has(b,0))lore.add(line("Requires "+NAMES[b][0],NamedTextColor.RED));
            else if(skill==4&&(d.mask&15)!=15)lore.add(line("Requires all four other skills",NamedTextColor.RED));
            else if(d.level()<=Integer.bitCount(d.mask))lore.add(line("Not enough skill points",NamedTextColor.RED));
            else lore.add(line("Click to unlock",NamedTextColor.GREEN));
            if(skill==0){lore.add(Component.empty());lore.add(line("Locks "+PATHS[(b+1)%3]+" and "+PATHS[(b+2)%3],NamedTextColor.RED));lore.add(line("Until you reset combat skills",NamedTextColor.GRAY));}
        }
        meta.lore(lore);meta.addItemFlags(ItemFlag.values());meta.setEnchantmentGlintOverride(owned);i.setItemMeta(meta);return i;
    }
    private void render(Player p,Menu m){
        Progress d=progress(p);m.inv.clear();
        ItemStack overview=item(Material.EXPERIENCE_BOTTLE,"Combat Level "+d.level()+"/5");var meta=overview.getItemMeta();
        meta.lore(List.of(line("XP: "+(d.level()==5?"MAX":xpText(d.xp)+" / "+xpText(XP[d.level()+1])),NamedTextColor.RED),line("Available points: "+Math.max(0,d.level()-Integer.bitCount(d.mask)),NamedTextColor.YELLOW),line("Path: "+(d.path<0?"None":PATHS[d.path]),NamedTextColor.GRAY)));overview.setItemMeta(meta);m.inv.setItem(4,overview);
        m.inv.setItem(49,item(Material.ARROW,"Back"));m.inv.setItem(53,item(Material.GRINDSTONE,"Reset combat tree","Keep 25% of combat XP","24-hour cooldown"));
        for(int b=0;b<3;b++){int x=1+3*b;for(int skill=0;skill<5;skill++){int slot=skill==0?36+x:skill==1?27+x-1:skill==2?27+x:skill==3?27+x+1:9+x;m.inv.setItem(slot,skillIcon(d,b,skill));}}
    }
    private void resetMenu(Player p){Progress d=progress(p);Menu m=new Menu(p,true);int kept=d.xp/4,l=0;while(l<5&&kept>=XP[l+1])l++;m.inv.setItem(22,item(Material.EXPERIENCE_BOTTLE,"Reset preview","New level: "+l,"Retained XP: "+kept/10.0));m.inv.setItem(20,item(Material.ARROW,"Cancel"));m.inv.setItem(24,item(Material.RED_CONCRETE,"Confirm reset","All combat skills removed","Profession unaffected"));p.openInventory(m.inv);}
    @EventHandler public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!m.owner.equals(p.getUniqueId())||e.getClick()!=ClickType.LEFT)return;int slot=e.getRawSlot();Progress d=progress(p);if(m.reset){if(slot==20)later(p,()->open(p));if(slot==24&&System.currentTimeMillis()>=d.resetAt&&(d.xp>0||d.mask!=0)){d.xp/=4;d.path=-1;d.mask=0;d.hornOn=false;d.markArmed=false;d.volleyArmed=false;d.target=null;d.furyEnd=0;d.resetAt=System.currentTimeMillis()+86400000L;syncHorn(p);save();later(p,()->open(p));}else if(slot==24)p.sendMessage("Combat reset unavailable.");return;}if(slot==49){later(p,()->plugin.openCharacterMenu(p));return;}if(slot==53){later(p,()->resetMenu(p));return;}for(int b=0;b<3;b++){int x=1+b*3;int[] slots={36+x,27+x-1,27+x,27+x+1,9+x};for(int s=0;s<5;s++)if(slot==slots[s]){if(d.has(b,s)){if(b==0&&s==2){d.hornOn=!d.hornOn;syncHorn(p);save();}if(b==1&&s==3&&ready(d,8)){d.markArmed=!d.markArmed;p.sendMessage(d.markArmed?"Target marking armed.":"Target marking disarmed.");}render(p,m);return;}if(d.level()<=Integer.bitCount(d.mask)||d.path>=0&&d.path!=b||s>0&&!d.has(b,0)||s==4&&(d.mask&15)!=15)return;d.path=b;d.mask|=1<<s;if(b==0&&s==2){d.hornOn=true;syncHorn(p);}save();render(p,m);return;}}}
    private void later(Player p,Runnable r){Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())r.run();});}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);else if(isHorn(e.getOldCursor()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void spawn(CreatureSpawnEvent e){if(e.getSpawnReason()==CreatureSpawnEvent.SpawnReason.SPAWNER||e.getSpawnReason().name().equals("TRIAL_SPAWNER"))e.getEntity().getPersistentDataContainer().set(spawner,PersistentDataType.BYTE,(byte)1);}
    private boolean hostile(Entity e){return e instanceof Enemy;}
    private String xpText(int tenths){return tenths%10==0?Integer.toString(tenths/10):String.format(Locale.ROOT,"%.1f",tenths/10.0);}
    private void levelFeedback(Player p,int old,int level){
        p.getWorld().spawnParticle(Particle.DUST,p.getLocation().add(0,1,0),65,.5,.7,.5,0,new Particle.DustOptions(Color.fromRGB(150,0,0),1.3f));
        p.playSound(p.getLocation(),Sound.ENTITY_PLAYER_LEVELUP,.8f,.85f);
        p.sendMessage(line("Combat level "+level+"! +"+(level-old)+" skill point(s).",NamedTextColor.RED));
    }
    private void gain(Player p,int amount){
        Progress d=progress(p);int old=d.level(),before=d.xp;d.xp=(int)Math.min(XP[5],(long)d.xp+Math.max(0,amount));int earned=d.xp-before;if(earned==0)return;
        int level=d.level();p.playSound(p.getLocation(),Sound.BLOCK_NOTE_BLOCK_HARP,.45f,1.0f);
        Bukkit.getScheduler().runTaskLater(plugin,()->{if(p.isOnline())p.playSound(p.getLocation(),Sound.BLOCK_NOTE_BLOCK_CHIME,.3f,1.26f);},2L);
        UUID id=p.getUniqueId();xpNoticeAmount.put(id,(showingXp(p)?xpNoticeAmount.getOrDefault(id,0):0)+earned);xpNoticeUntil.put(id,ticks+80);displayXp(p);
        if(level>old)levelFeedback(p,old,level);save();refreshOpen(p);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void death(EntityDeathEvent e){
        Player p=e.getEntity().getKiller();if(p==null||!eligible(p)||!hostile(e.getEntity()))return;
        int base=switch(e.getEntityType().name()){case "ENDER_DRAGON","WITHER","WARDEN"->500;case "ELDER_GUARDIAN","RAVAGER","PIGLIN_BRUTE","EVOKER"->150;case "BLAZE","ENDERMAN","WITCH","WITHER_SKELETON"->80;default->50;};
        if(e.getEntity().getPersistentDataContainer().has(spawner,PersistentDataType.BYTE))base=base*3/10;gain(p,base);
    }
    private void displayXp(Player p){Progress d=progress(p);int level=d.level();p.sendActionBar(line("+"+xpText(xpNoticeAmount.getOrDefault(p.getUniqueId(),0))+" Combat XP",NamedTextColor.RED).append(line("  |  Level "+level+"  |  "+(level==5?"MAX":xpText(d.xp)+"/"+xpText(XP[level+1])+" XP"),NamedTextColor.GRAY)));}
    private void refreshOpen(Player p){if(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu m&&!m.reset)render(p,m);}
    private void clearSkills(Player p,Progress d){
        d.path=-1;d.mask=0;d.hornOn=false;d.markArmed=false;d.volleyArmed=false;d.target=null;d.markEnd=0;d.furyEnd=0;Arrays.fill(d.cd,0);
        UUID id=p.getUniqueId();xpNoticeUntil.remove(id);xpNoticeAmount.remove(id);sneak.remove(id);bleeds.entrySet().removeIf(e->e.getValue().owner.equals(id));taunts.entrySet().removeIf(e->e.getValue().owner.equals(id));syncHorn(p);attributes(p);
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!sender.isOp()){sender.sendMessage("You do not have permission.");return true;}
        if(args.length<2||args.length>3){sender.sendMessage("/combatadmin <setlevel|addxp|reset|resetcooldowns> <player> [amount]");return true;}
        Player p=Bukkit.getPlayerExact(args[1]);if(p==null){sender.sendMessage("Player must be online.");return true;}
        Progress d=progress(p);String action=args[0].toLowerCase(Locale.ROOT);
        try{
            switch(action){
                case "setlevel" -> {if(args.length!=3)throw new IllegalArgumentException();int level=Integer.parseInt(args[2]);if(level<0||level>5)throw new IllegalArgumentException();int old=d.level();d.xp=XP[level];if(Integer.bitCount(d.mask)>level){clearSkills(p,d);sender.sendMessage("Combat skills cleared because the new level cannot support them.");}if(level>old)levelFeedback(p,old,level);}
                case "addxp" -> {if(args.length!=3)throw new IllegalArgumentException();java.math.BigDecimal xp=new java.math.BigDecimal(args[2]);if(xp.signum()<=0)throw new IllegalArgumentException();int amount=xp.min(java.math.BigDecimal.valueOf(1000)).movePointRight(1).intValueExact();gain(p,amount);}
                case "reset" -> {if(args.length!=2)throw new IllegalArgumentException();d.xp=0;d.resetAt=0;clearSkills(p,d);}
                case "resetcooldowns" -> {if(args.length!=2)throw new IllegalArgumentException();Arrays.fill(d.cd,0);}
                default -> throw new IllegalArgumentException();
            }
        }catch(IllegalArgumentException|ArithmeticException ex){sender.sendMessage("Usage: /combatadmin setlevel <player> <0-5> | addxp <player> <positive XP> | reset <player> | resetcooldowns <player>");return true;}
        save();refreshOpen(p);sender.sendMessage(p.getName()+": combat level "+d.level()+", XP "+xpText(d.xp)+", points "+(d.level()-Integer.bitCount(d.mask)));return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
        if(!sender.isOp()||args.length==0)return List.of();List<String> choices=switch(args.length){case 1->List.of("setlevel","addxp","reset","resetcooldowns");case 2->Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();case 3->args[0].equalsIgnoreCase("setlevel")?List.of("0","1","2","3","4","5"):args[0].equalsIgnoreCase("addxp")?List.of("5","100","250","1000"):List.of();default->List.of();};return choices.stream().filter(v->v.toLowerCase(Locale.ROOT).startsWith(args[args.length-1].toLowerCase(Locale.ROOT))).toList();
    }
    private boolean ready(Progress d,int i){return ticks>=d.cd[i];}
    private boolean use(Player p,int i,int seconds){Progress d=progress(p);if(!ready(d,i)){p.sendMessage("Ability on cooldown: "+((d.cd[i]-ticks+19)/20)+"s");return false;}d.cd[i]=ticks+seconds*20L;return true;}
    private boolean isHorn(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(horn,PersistentDataType.BYTE);}
    private void syncHorn(Player p){boolean want=has(p,0,2)&&progress(p).hornOn;boolean found=false;for(int i=0;i<p.getInventory().getSize();i++){if(isHorn(p.getInventory().getItem(i))){if(want&&!found&&i<36){found=true;}else p.getInventory().setItem(i,null);}}if(want&&!found){int slot=p.getInventory().firstEmpty();if(slot>=0){ItemStack h=item(Material.GOAT_HORN,"War Horn","Soulbound; toggle via combat tree");var meta=h.getItemMeta();meta.getPersistentDataContainer().set(horn,PersistentDataType.BYTE,(byte)1);h.setItemMeta(meta);p.getInventory().setItem(slot,h);}}}
    @EventHandler public void drop(PlayerDropItemEvent e){if(isHorn(e.getItemDrop().getItemStack()))e.setCancelled(true);}
    @EventHandler public void hornMove(InventoryClickEvent e){if(isHorn(e.getCursor())||isHorn(e.getCurrentItem())||e.getWhoClicked() instanceof Player p&&e.getHotbarButton()>=0&&isHorn(p.getInventory().getItem(e.getHotbarButton())))e.setCancelled(true);}
    @EventHandler public void swap(PlayerSwapHandItemsEvent e){if(isHorn(e.getMainHandItem())||isHorn(e.getOffHandItem()))e.setCancelled(true);}
    @EventHandler public void playerDeath(PlayerDeathEvent e){e.getDrops().removeIf(this::isHorn);}
    private boolean bow(Material m){return m==Material.BOW||m==Material.CROSSBOW;}
    private boolean axe(Material m){return m.name().endsWith("_AXE");}
    private boolean sword(Material m){return m.name().endsWith("_SWORD");}
    @EventHandler(priority=EventPriority.HIGHEST) public void interact(PlayerInteractEvent e){if(e.getHand()!=EquipmentSlot.HAND||e.getAction()!=Action.RIGHT_CLICK_AIR&&e.getAction()!=Action.RIGHT_CLICK_BLOCK)return;Player p=e.getPlayer();if(!eligible(p)||e.getAction()==Action.RIGHT_CLICK_BLOCK&&e.isCancelled())return;ItemStack held=p.getInventory().getItemInMainHand();Material m=held.getType();Progress d=progress(p);if(isHorn(held)){e.setCancelled(true);if(has(p,0,2)&&use(p,2,30)){p.getWorld().playSound(p.getLocation(),"item.goat_horn.sound.0",1,1);for(Entity entity:p.getNearbyEntities(15,15,15))if(entity instanceof Mob mob&&hostile(mob)&&mob.getLocation().distanceSquared(p.getLocation())<=225){mob.setTarget(p);taunts.put(mob.getUniqueId(),new Taunt(p.getUniqueId(),ticks+200));}}return;}if(!p.isSneaking())return;if(has(p,0,4)&&(axe(m)||m==Material.MACE)){e.setCancelled(true);if(use(p,4,45)){p.getWorld().spawnParticle(Particle.CLOUD,p.getLocation(),30,1,.1,1,.04);for(Entity entity:p.getNearbyEntities(4,4,4))if(entity instanceof LivingEntity target&&target.getLocation().distanceSquared(p.getLocation())<=16){if(!(target instanceof Mob)&&!(target instanceof Player)||target instanceof Player&&!p.getWorld().getPVP())continue;indirect.add(target.getUniqueId());try{target.damage(target instanceof Player?2:4,p);}finally{indirect.remove(target.getUniqueId());}Vector v=target.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);if(v.lengthSquared()>0)v.normalize().multiply(.8);target.setVelocity(v.setY(.85));}}}else if(has(p,1,4)&&bow(m)){e.setCancelled(true);if(ready(d,9)){d.volleyArmed=!d.volleyArmed;p.sendMessage(d.volleyArmed?"Poison volley armed.":"Poison volley disarmed.");}}else if(has(p,2,4)&&sword(m)){e.setCancelled(true);if(use(p,14,30)){d.furyEnd=ticks+200;p.sendMessage("Sweeping Fury active for 10 seconds.");}}}
    @EventHandler public void sneak(PlayerToggleSneakEvent e){Player p=e.getPlayer();if(!e.isSneaking()||!has(p,1,1))return;Long old=sneak.put(p.getUniqueId(),ticks);if(old!=null&&ticks-old<=7){sneak.remove(p.getUniqueId());if(p.isOnGround()&&use(p,6,30)){p.setVelocity(p.getVelocity().setY(1.15));p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING,100,0));}}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void shot(EntityShootBowEvent e){if(!(e.getEntity() instanceof Player p)||!has(p,1,4)||!progress(p).volleyArmed||!(e.getProjectile() instanceof AbstractArrow a))return;Progress d=progress(p);if(!use(p,9,45))return;d.volleyArmed=false;a.getPersistentDataContainer().set(poison,PersistentDataType.BYTE,(byte)1);for(int dir:new int[]{-1,1}){Vector v=a.getVelocity().clone().rotateAroundY(dir*.13);Arrow extra=p.getWorld().spawn(a.getLocation(),Arrow.class);extra.setShooter(p);extra.setVelocity(v);extra.setDamage(a.getDamage());extra.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);extra.getPersistentDataContainer().set(poison,PersistentDataType.BYTE,(byte)1);}}
    @EventHandler(ignoreCancelled=true) public void impact(ProjectileHitEvent e){if(!e.getEntity().getPersistentDataContainer().has(poison,PersistentDataType.BYTE))return;e.getEntity().getPersistentDataContainer().remove(poison);Location l=e.getEntity().getLocation();l.getWorld().spawn(l,AreaEffectCloud.class,c->{c.setRadius(2);c.setDuration(100);c.setWaitTime(10);c.addCustomEffect(new PotionEffect(PotionEffectType.POISON,80,0),true);if(e.getEntity().getShooter() instanceof LivingEntity shooter)c.setSource(shooter);});}
    private Player attacker(Entity e){if(e instanceof Player p)return p;if(e instanceof Projectile projectile&&projectile.getShooter() instanceof Player p)return p;return null;}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void damage(EntityDamageByEntityEvent e){if(indirect.contains(e.getEntity().getUniqueId()))return;Player p=attacker(e.getDamager());if(p!=null&&eligible(p)&&e.getEntity() instanceof LivingEntity victim){Progress d=progress(p);Material m=p.getInventory().getItemInMainHand().getType();if(has(p,2,0)&&victim instanceof Mob)e.setDamage(e.getDamage()*1.5);if(e.getDamager()==p&&has(p,0,3)&&axe(m))victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,victim instanceof Player?100:200,0));if(e.getDamager()==p&&has(p,2,3)&&sword(m)&&e.getCause()==EntityDamageEvent.DamageCause.ENTITY_ATTACK){Bleed previous=bleeds.get(victim.getUniqueId());bleeds.put(victim.getUniqueId(),new Bleed(p.getUniqueId(),ticks+(victim instanceof Player?40:100),previous==null?ticks+20:previous.next));}if(has(p,2,4)&&ticks<d.furyEnd&&e.getCause()==EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)e.setDamage(e.getDamage()*2);if(has(p,1,3)&&d.markArmed&&e.getDamager() instanceof AbstractArrow&&ready(d,8)){d.markArmed=false;d.target=victim.getUniqueId();d.markEnd=ticks+200;d.cd[8]=ticks+600;p.sendMessage("Target marked for 10 seconds.");}if(has(p,1,3)&&ticks<d.markEnd&&victim.getUniqueId().equals(d.target))e.setDamage(e.getDamage()*1.5);}
        if(e.getEntity() instanceof Player victim&&has(victim,1,3)){Progress d=progress(victim);Entity source=e.getDamager();if(source instanceof Projectile projectile&&projectile.getShooter() instanceof Entity shooter)source=shooter;if(ticks<d.markEnd&&source.getUniqueId().equals(d.target))e.setDamage(e.getDamage()*1.5);}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void fall(EntityDamageEvent e){if(e.getCause()!=EntityDamageEvent.DamageCause.FALL||!(e.getEntity() instanceof Player p)||!has(p,2,1))return;int epf=0;for(ItemStack i:p.getInventory().getArmorContents())if(i!=null)epf+=i.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PROTECTION)+3*i.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FEATHER_FALLING);double old=Math.min(20,epf)*.04,now=Math.min(20,epf+6)*.04;e.setDamage(e.getDamage()*(1-now)/(1-old));}
    private int armor(Player p){int n=0;for(ItemStack i:p.getInventory().getArmorContents())if(i!=null&&!i.getType().isAir())n++;return n;}
    @EventHandler(ignoreCancelled=true) public void hunger(EntityExhaustionEvent e){if(e.getEntity() instanceof Player p&&has(p,2,2)&&armor(p)==0)e.setExhaustion(e.getExhaustion()*.67f);}
    private void modifier(Player p,Attribute a,NamespacedKey k,double value,AttributeModifier.Operation operation){AttributeInstance instance=p.getAttribute(a);if(instance==null)return;AttributeModifier old=instance.getModifier(k);if(old!=null&&old.getAmount()==value)return;if(old!=null)instance.removeModifier(old);if(value!=0)instance.addTransientModifier(new AttributeModifier(k,value,operation));}
    private void attributes(Player p){double hp=0,move=0,kb=0;if(has(p,0,0))kb=.3;if(has(p,0,1)){hp=armor(p);for(ItemStack i:p.getInventory().getArmorContents())if(i!=null){String n=i.getType().name();if(n.startsWith("DIAMOND_"))move-=.05;else if(n.startsWith("IRON_"))move-=.025;}}if(has(p,1,2)){hp=-armor(p);move=armor(p)*.05;}modifier(p,Attribute.MAX_HEALTH,health,hp,AttributeModifier.Operation.ADD_NUMBER);modifier(p,Attribute.MOVEMENT_SPEED,speed,move,AttributeModifier.Operation.MULTIPLY_SCALAR_1);modifier(p,Attribute.KNOCKBACK_RESISTANCE,resist,kb,AttributeModifier.Operation.ADD_NUMBER);var a=p.getAttribute(Attribute.MAX_HEALTH);if(a!=null&&!p.isDead()&&p.getHealth()>a.getValue())p.setHealth(a.getValue());}
    void tick(){ticks++;if(ticks%10==0){xpNoticeUntil.entrySet().removeIf(e->{if(e.getValue()<=ticks){xpNoticeAmount.remove(e.getKey());return true;}return false;});}for(Player p:Bukkit.getOnlinePlayers()){if(ticks%10==0&&showingXp(p))displayXp(p);if(ticks%5==0)attributes(p);if(ticks%20==0)syncHorn(p);if(has(p,1,0)&&p.hasActiveItem()&&bow(p.getActiveItem().getType())&&ticks%2==0){int remaining=p.getActiveItemRemainingTime();if(remaining>1)p.setActiveItemRemainingTime(remaining-1);}}for(var e:List.copyOf(taunts.entrySet())){Entity entity=Bukkit.getEntity(e.getKey());Player owner=Bukkit.getPlayer(e.getValue().owner);if(ticks>=e.getValue().end||!(entity instanceof Mob mob)||owner==null||!has(owner,0,2)||!owner.getWorld().equals(entity.getWorld())){taunts.remove(e.getKey());}else if(mob.getTarget()!=owner)mob.setTarget(owner);}for(var e:List.copyOf(bleeds.entrySet())){Bleed b=e.getValue();Entity entity=Bukkit.getEntity(e.getKey());Player owner=Bukkit.getPlayer(b.owner);if(!(entity instanceof LivingEntity victim)||victim.isDead()||owner==null||!has(owner,2,3)||ticks>b.end){bleeds.remove(e.getKey());continue;}if(ticks>=b.next){indirect.add(e.getKey());try{victim.damage(1,owner);}finally{indirect.remove(e.getKey());}bleeds.put(e.getKey(),new Bleed(b.owner,b.end,b.next+20));}}}
    void shutdown(){save();for(Player p:Bukkit.getOnlinePlayers()){modifier(p,Attribute.MAX_HEALTH,health,0,AttributeModifier.Operation.ADD_NUMBER);modifier(p,Attribute.MOVEMENT_SPEED,speed,0,AttributeModifier.Operation.MULTIPLY_SCALAR_1);modifier(p,Attribute.KNOCKBACK_RESISTANCE,resist,0,AttributeModifier.Operation.ADD_NUMBER);}}
}
