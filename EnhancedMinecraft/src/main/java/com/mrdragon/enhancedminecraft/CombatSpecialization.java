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
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.ChatColor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

final class CombatSpecialization implements Listener, TabExecutor {
    private final EnhancedMinecraft plugin;
    private final File file;
    private final NamespacedKey horn, spawner, poison, speed, health, resist;
    private final Map<UUID, Progress> data = new HashMap<>();
    private final Map<UUID, Long> sneak = new HashMap<>();
    private final Map<UUID, Bleed> bleeds = new HashMap<>();
    private final Set<UUID> indirect = new HashSet<>();
    private long ticks;
    private final Map<UUID, Long> leaps = new HashMap<>();
    private final Set<UUID> airborne = new HashSet<>();
    private final Map<Scoreboard, Set<String>> markTeams = new IdentityHashMap<>();
    private final Set<UUID> flyingPoison = new HashSet<>();
    private final Map<UUID, Long> xpNoticeUntil=new HashMap<>();
    private final Map<UUID, Integer> xpNoticeAmount=new HashMap<>();
    boolean showingXp(Player p){return xpNoticeUntil.getOrDefault(p.getUniqueId(),0L)>ticks;}
    private final int[] XP = Balance.combatCurve();
    private static final String[] PATHS = {"Tank","Archer","Warrior"};
    private static final String[][] NAMES = {{"Knockback Resistance","Heavy Armor","War Horn","Crippling Strikes","Ground Pound"},{"Quick Draw","Launch","Light Armor","Targeted Damage","Poison Volley"},{"Monster Slayer","Safe Landing","Unarmored","Bleeding","Bloodlust"}};
    private static final String[][][] DETAILS = {
        {{"+"+Balance.text("combat.knockback-resistance-percent")+"% knockback resistance"},{"+1 heart per armor piece","Diamond: -5% speed per piece","Iron: -2.5% speed per piece"},{"Buffs you and nearby kingdom members","Speed I: "+Balance.text("combat.horn-speed-duration-seconds")+"s | Resistance I: "+Balance.text("combat.horn-resistance-duration-seconds")+"s","Radius: 30 blocks | Cooldown: "+Balance.text("combat.war-horn-seconds")+"s","Right-click War Horn"},{"Axe hits slow enemies","Mobs: Slowness II (10s)","Players: Slowness I (5s)","Hits refresh the effect"},{"Launch and knock back enemies","Mob damage: 2 hearts","Player damage: 1 heart","Radius: 8 blocks | Cooldown: "+Balance.text("combat.ground-pound-seconds")+"s","Sneak + right-click axe or mace"}},
        {{"33% shorter bow and crossbow draw"},{"Launch yourself about 8 blocks up","Slow Falling: up to 5s; ends on landing","Cooldown: "+Balance.text("combat.launch-seconds")+"s","Double-tap sneak"},{"Per equipped armor piece:","+"+Balance.text("combat.light-speed-per-piece-percent")+"% speed","-0.5 hearts"},{"+"+Balance.text("combat.targeted-damage-percent")+"% damage dealt to marked target","+"+Balance.text("combat.targeted-damage-percent")+"% damage taken from that target","Duration: 10s | Cooldown: "+Balance.text("combat.mark-seconds")+"s","Left-click bow to toggle, then shoot"},{"Fire five poison cloud arrows","Spread: 60 degrees","Cooldown: "+Balance.text("combat.volley-seconds")+"s","Sneak + left-click bow or crossbow"}},
        {{"+"+Balance.text("combat.monster-slayer-percent")+"% weapon damage against mobs"},{"24% less fall damage","Additive with Feather Falling"},{""+Balance.text("combat.unarmored-saving-percent")+"% less exhaustion without armor"},{"Sword hits cause bleeding","0.5 hearts per second","Mobs: 5s | Players: 2s","Refreshes; does not stack"},{"+33.3% life steal from melee damage","Hostile mobs and players only","Duration: 10s | Cooldown: "+Balance.text("combat.bloodlust-seconds")+"s","Sneak + right-click sword"}}
    };
    private static final Material[][] ICON = {{Material.SHIELD,Material.DIAMOND_CHESTPLATE,Material.GOAT_HORN,Material.IRON_AXE,Material.MACE},{Material.BOW,Material.FEATHER,Material.LEATHER_CHESTPLATE,Material.TARGET,Material.TIPPED_ARROW},{Material.IRON_SWORD,Material.FEATHER,Material.BREAD,Material.REDSTONE,Material.DIAMOND_SWORD}};
    private final class Progress {
        int xp, path=-1, mask;
        boolean hornOn, markArmed, volleyArmed;
        long resetAt, markEnd, bloodlustEnd;
        UUID target;
        final long[] cd=new long[15];
        int level(){int l=0;while(l<5&&xp>=XP[l+1])l++;return l;}
        boolean has(int p,int i){return path==p&&(mask&(1<<i))!=0;}
    }
    private record Bleed(UUID owner,long end,long next){}
    private static final class Menu implements InventoryHolder {
        final UUID owner; final Inventory inv; final boolean reset;
        Menu(Player p,boolean reset){owner=p.getUniqueId();this.reset=reset;inv=Bukkit.createInventory(this,54,Component.text(reset?"Reset Combat Specialization":"Combat Specialization"));}
        public Inventory getInventory(){return inv;}
    }
    CombatSpecialization(EnhancedMinecraft plugin) throws Exception {
        this.plugin=plugin;file=new File(plugin.getDataFolder(),"combat.yml");
        horn=key("combat_horn");spawner=key("combat_spawner");poison=key("combat_poison");speed=key("combat_speed");health=key("combat_health");resist=key("combat_resist");
        YamlConfiguration y=new YamlConfiguration();if(file.exists())y.load(file);
        int[] old=y.contains("thresholds")?Balance.thresholds(y.get("thresholds")):new int[]{0,1000,2500,4500,7000,10000};
        var section=y.getConfigurationSection("players");if(section!=null)for(String id:section.getKeys(false)){
            Progress p=new Progress();String k="players."+id+".";p.xp=Balance.combatProgress(y.getInt(k+"xp"),old);p.path=y.getInt(k+"path",-1);p.mask=y.getInt(k+"mask")&31;p.hornOn=y.getBoolean(k+"horn");p.resetAt=y.getLong(k+"reset");for(int i=0;i<p.cd.length;i++)p.cd[i]=Math.max(0,Math.min(System.currentTimeMillis()+86400000L,y.getLong(k+"cooldowns."+i)));if(p.path<0||p.path>2){p.path=-1;p.mask=0;}while(Integer.bitCount(p.mask)>p.level())p.mask&=~Integer.highestOneBit(p.mask);if((p.mask&1)==0)p.mask=0;if((p.mask&15)!=15)p.mask&=15;if(p.mask==0)p.path=-1;data.put(UUID.fromString(id),p);
        }
    }
    private NamespacedKey key(String s){return new NamespacedKey(plugin,s);}
    private Progress progress(Player p){return data.computeIfAbsent(p.getUniqueId(),id->new Progress());}
    private boolean eligible(Player p){return p.getGameMode()==GameMode.SURVIVAL&&!plugin.isHellraiser(p.getUniqueId())&&!p.isDead();}
    private boolean has(Player p,int branch,int skill){return eligible(p)&&progress(p).has(branch,skill);}
    boolean save(){YamlConfiguration y=new YamlConfiguration();y.createSection("players");y.set("thresholds",Arrays.stream(XP).skip(1).map(v->v/10).boxed().toList());for(var e:data.entrySet()){String k="players."+e.getKey()+".";Progress p=e.getValue();if(p.xp==0&&p.mask==0&&p.resetAt==0&&Arrays.stream(p.cd).allMatch(v->v==0))continue;y.set(k+"xp",p.xp);y.set(k+"path",p.path);y.set(k+"mask",p.mask);y.set(k+"horn",p.hornOn);y.set(k+"reset",p.resetAt);for(int i=0;i<p.cd.length;i++)if(p.cd[i]>System.currentTimeMillis())y.set(k+"cooldowns."+i,p.cd[i]);else p.cd[i]=0;}try{SafeYaml.save(y,file);return true;}catch(Exception e){plugin.getLogger().severe("Could not save combat progress: "+e.getMessage());return false;}}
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
            NamedTextColor color=text.contains("damage taken")||text.startsWith("-")?NamedTextColor.RED:text.startsWith("+")?NamedTextColor.GREEN:text.startsWith("Diamond:")||text.startsWith("Iron:")||text.startsWith("- ")?NamedTextColor.RED:text.contains(":")?NamedTextColor.WHITE:NamedTextColor.GRAY;
            lore.add(line(text,color));
        }
        lore.add(Component.empty());
        if(owned){lore.add(line("Unlocked",NamedTextColor.GREEN));if(b==0&&skill==2)lore.add(line("Click to "+(d.hornOn?"put away":"equip")+" horn",NamedTextColor.YELLOW));if(b==1&&skill==3)lore.add(line(d.markArmed?"Marking armed":"Marking disarmed",d.markArmed?NamedTextColor.RED:NamedTextColor.GRAY));}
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
        m.inv.setItem(45,item(Material.ARROW,"Back"));m.inv.setItem(53,item(Material.GRINDSTONE,"Reset combat tree","Keep 25% of combat XP","24-hour cooldown"));
        for(int b=0;b<3;b++){int x=1+3*b;Material pane=new Material[]{Material.ORANGE_STAINED_GLASS_PANE,Material.LIME_STAINED_GLASS_PANE,Material.RED_STAINED_GLASS_PANE}[b];for(int row:new int[]{1,2,4})for(int col=x-1;col<=x+1;col++)MenuStyle.empty(m.inv,row*9+col,pane);for(int skill=0;skill<5;skill++){int slot=skill==0?36+x:skill==1?27+x-1:skill==2?27+x:skill==3?27+x+1:9+x;m.inv.setItem(slot,skillIcon(d,b,skill));}}
    }
    private void resetMenu(Player p){Progress d=progress(p);Menu m=new Menu(p,true);int kept=d.xp/4,l=0;while(l<5&&kept>=XP[l+1])l++;m.inv.setItem(22,item(Material.EXPERIENCE_BOTTLE,"Reset preview","New level: "+l,"Retained XP: "+kept/10.0));m.inv.setItem(20,item(Material.ARROW,"Cancel"));m.inv.setItem(24,item(Material.RED_CONCRETE,"Confirm reset","All combat skills removed","Profession unaffected"));MenuStyle.border(m.inv,Material.GRAY_STAINED_GLASS_PANE);p.openInventory(m.inv);}
    @EventHandler public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!m.owner.equals(p.getUniqueId())||e.getClick()!=ClickType.LEFT)return;int slot=e.getRawSlot();Progress d=progress(p);if(m.reset){if(slot==20)later(p,()->open(p));if(slot==24&&System.currentTimeMillis()>=d.resetAt&&(d.xp>0||d.mask!=0)){d.xp/=4;d.path=-1;d.mask=0;d.hornOn=false;d.markArmed=false;d.volleyArmed=false;d.target=null;d.bloodlustEnd=0;endLeap(p);d.resetAt=System.currentTimeMillis()+86400000L;syncHorn(p);save();later(p,()->open(p));}else if(slot==24)p.sendMessage("Combat reset unavailable.");return;}if(slot==45){later(p,()->plugin.openCharacterMenu(p));return;}if(slot==53){later(p,()->resetMenu(p));return;}for(int b=0;b<3;b++){int x=1+b*3;int[] slots={36+x,27+x-1,27+x,27+x+1,9+x};for(int s=0;s<5;s++)if(slot==slots[s]){if(d.has(b,s)){if(b==0&&s==2){d.hornOn=!d.hornOn;syncHorn(p);save();}render(p,m);return;}if(d.level()<=Integer.bitCount(d.mask)||d.path>=0&&d.path!=b||s>0&&!d.has(b,0)||s==4&&(d.mask&15)!=15)return;d.path=b;d.mask|=1<<s;if(b==0&&s==2){d.hornOn=true;syncHorn(p);}save();render(p,m);return;}}}
    private void later(Player p,Runnable r){Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())r.run();});}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);else if(isHorn(e.getOldCursor())&&e.getRawSlots().stream().anyMatch(slot->slot<e.getView().getTopInventory().getSize()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void spawn(CreatureSpawnEvent e){if(e.getSpawnReason()==CreatureSpawnEvent.SpawnReason.SPAWNER||e.getSpawnReason().name().equals("TRIAL_SPAWNER"))e.getEntity().getPersistentDataContainer().set(spawner,PersistentDataType.BYTE,(byte)1);}
    private boolean hostile(Entity e){return e instanceof Enemy;}
    private String xpText(int tenths){return tenths%10==0?Integer.toString(tenths/10):String.format(Locale.ROOT,"%.1f",tenths/10.0);}
    private void levelFeedback(Player p,int old,int level){
        p.getWorld().spawnParticle(Particle.DUST,p.getLocation().add(0,1,0),65,.5,.7,.5,0,new Particle.DustOptions(Color.fromRGB(150,0,0),1.3f));
        if(plugin.settings.enabled(p,"level"))p.playSound(p.getLocation(),Sound.ENTITY_PLAYER_LEVELUP,.8f,.85f);
        p.sendMessage(line("Combat level "+level+"! +"+(level-old)+" skill point(s).",NamedTextColor.RED));
    }
    private void gain(Player p,int amount){
        Progress d=progress(p);int old=d.level(),before=d.xp;d.xp=(int)Math.min(XP[5],(long)d.xp+Math.max(0,amount));int earned=d.xp-before;if(earned==0)return;
        int level=d.level();if(plugin.settings.enabled(p,"combat"))p.playSound(p.getLocation(),Sound.BLOCK_NOTE_BLOCK_HARP,.45f,1.0f);
        Bukkit.getScheduler().runTaskLater(plugin,()->{if(p.isOnline()&&plugin.settings.enabled(p,"combat"))p.playSound(p.getLocation(),Sound.BLOCK_NOTE_BLOCK_CHIME,.3f,1.26f);},2L);
        UUID id=p.getUniqueId();xpNoticeAmount.put(id,(showingXp(p)?xpNoticeAmount.getOrDefault(id,0):0)+earned);xpNoticeUntil.put(id,ticks+80);displayXp(p);
        if(level>old){levelFeedback(p,old,level);save();}refreshOpen(p);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void death(EntityDeathEvent e){
        Player p=e.getEntity().getKiller();if(p==null||!eligible(p)||!hostile(e.getEntity()))return;
        double base=switch(e.getEntityType().name()){case "ENDER_DRAGON","WITHER","WARDEN"->Balance.get("combat.boss-xp");case "ELDER_GUARDIAN","RAVAGER","PIGLIN_BRUTE","EVOKER"->Balance.get("combat.elite-xp");case "BLAZE","ENDERMAN","WITCH","WITHER_SKELETON"->Balance.get("combat.uncommon-xp");default->Balance.get("combat.normal-xp");};
        if(e.getEntity().getPersistentDataContainer().has(spawner,PersistentDataType.BYTE))base*=Balance.percent("combat.spawner-percent");gain(p,(int)Math.round(base*10));
    }
    private void displayXp(Player p){Progress d=progress(p);int level=d.level();p.sendActionBar(line("+"+xpText(xpNoticeAmount.getOrDefault(p.getUniqueId(),0))+" Combat XP",NamedTextColor.RED).append(line("  |  Level "+level+"  |  "+(level==5?"MAX":xpText(d.xp)+"/"+xpText(XP[level+1])+" XP"),NamedTextColor.GRAY)));}
    private void refreshOpen(Player p){if(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu m&&!m.reset)render(p,m);}
    private void clearSkills(Player p,Progress d){
        d.path=-1;d.mask=0;d.hornOn=false;d.markArmed=false;d.volleyArmed=false;d.target=null;d.markEnd=0;d.bloodlustEnd=0;Arrays.fill(d.cd,0);
        UUID id=p.getUniqueId();xpNoticeUntil.remove(id);xpNoticeAmount.remove(id);sneak.remove(id);endLeap(p);bleeds.entrySet().removeIf(e->e.getValue().owner.equals(id));syncHorn(p);attributes(p);
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!sender.isOp()){sender.sendMessage("You do not have permission.");return true;}
        if(args.length<2||args.length>3){sender.sendMessage("/combatadmin <setlevel|addxp|reset|resetcooldowns> <player> [amount]");return true;}
        Player p=Bukkit.getPlayerExact(args[1]);if(p==null){sender.sendMessage("Player must be online.");return true;}
        Progress d=progress(p);String action=args[0].toLowerCase(Locale.ROOT);
        try{
            switch(action){
                case "setlevel" -> {if(args.length!=3)throw new IllegalArgumentException();int level=Integer.parseInt(args[2]);if(level<0||level>5)throw new IllegalArgumentException();int old=d.level();d.xp=XP[level];if(Integer.bitCount(d.mask)>level){clearSkills(p,d);sender.sendMessage("Combat skills cleared because the new level cannot support them.");}if(level>old)levelFeedback(p,old,level);}
                case "addxp" -> {if(args.length!=3)throw new IllegalArgumentException();java.math.BigDecimal xp=new java.math.BigDecimal(args[2]);if(xp.signum()<=0)throw new IllegalArgumentException();int amount=xp.min(java.math.BigDecimal.valueOf(XP[5]/10)).movePointRight(1).intValueExact();gain(p,amount);}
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
    private long remaining(Progress d,int i){return Math.max(0,(d.cd[i]-System.currentTimeMillis()+999)/1000);}
    private boolean ready(Progress d,int i){return System.currentTimeMillis()>=d.cd[i];}
    private boolean use(Player p,int i,int seconds){Progress d=progress(p);if(!ready(d,i)){p.sendMessage("Ability on cooldown: "+remaining(d,i)+"s");return false;}d.cd[i]=System.currentTimeMillis()+seconds*1000L;save();return true;}
    private boolean isHorn(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(horn,PersistentDataType.BYTE);}
    private void syncHorn(Player p){boolean want=has(p,0,2)&&progress(p).hornOn;boolean found=want&&isHorn(p.getItemOnCursor());if(!want&&isHorn(p.getItemOnCursor()))p.setItemOnCursor(new ItemStack(Material.AIR));for(int i=0;i<p.getInventory().getSize();i++){if(isHorn(p.getInventory().getItem(i))){if(want&&!found&&(i<36||i==40)){found=true;}else p.getInventory().setItem(i,null);}}if(want&&!found){int slot=p.getInventory().firstEmpty();if(slot>=0){ItemStack h=item(Material.GOAT_HORN,"War Horn","Soulbound; toggle via combat tree");var meta=h.getItemMeta();meta.getPersistentDataContainer().set(horn,PersistentDataType.BYTE,(byte)1);h.setItemMeta(meta);p.getInventory().setItem(slot,h);}}}
    @EventHandler public void drop(PlayerDropItemEvent e){if(isHorn(e.getItemDrop().getItemStack()))e.setCancelled(true);}
    @EventHandler public void hornMove(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;
        boolean involved=isHorn(e.getCursor())||isHorn(e.getCurrentItem())||(e.getHotbarButton()>=0&&isHorn(p.getInventory().getItem(e.getHotbarButton())))||(e.getClick()==ClickType.SWAP_OFFHAND&&isHorn(p.getInventory().getItemInOffHand()));
        if(!involved)return;
        if(e instanceof InventoryCreativeEvent||!(e.getClickedInventory() instanceof PlayerInventory)||e.getRawSlot()<e.getView().getTopInventory().getSize()||e.getSlotType()==InventoryType.SlotType.ARMOR||e.isShiftClick()&&e.getView().getTopInventory().getType()!=InventoryType.CRAFTING||e.getClick()==ClickType.DOUBLE_CLICK||e.getAction().name().startsWith("DROP")||e.getAction().name().contains("BUNDLE"))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void hornDisplay(PlayerInteractEntityEvent e){if((e.getRightClicked() instanceof ItemFrame||e.getRightClicked() instanceof ArmorStand)&&isHorn(e.getHand()==EquipmentSlot.HAND?e.getPlayer().getInventory().getItemInMainHand():e.getPlayer().getInventory().getItemInOffHand()))e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void hornDisplayAt(PlayerInteractAtEntityEvent e){hornDisplay(e);}
    @EventHandler(ignoreCancelled=true) public void hornStand(PlayerArmorStandManipulateEvent e){if(isHorn(e.getPlayerItem())||isHorn(e.getArmorStandItem()))e.setCancelled(true);}
    @EventHandler public void hornQuit(PlayerQuitEvent e){Player p=e.getPlayer();if(isHorn(p.getItemOnCursor()))p.setItemOnCursor(new ItemStack(Material.AIR));endLeap(p);progress(p).bloodlustEnd=0;}
    @EventHandler public void playerDeath(PlayerDeathEvent e){e.getDrops().removeIf(this::isHorn);endLeap(e.getEntity());progress(e.getEntity()).bloodlustEnd=0;}
    @EventHandler public void hornSpawn(ItemSpawnEvent e){if(isHorn(e.getEntity().getItemStack()))e.setCancelled(true);}
    private boolean bow(Material m){return m==Material.BOW||m==Material.CROSSBOW;}
    private boolean axe(Material m){return m.name().endsWith("_AXE");}
    private boolean sword(Material m){return m.name().endsWith("_SWORD");}
    private void dust(Location l,Color color,int count,double spread,float size){l.getWorld().spawnParticle(Particle.DUST,l,count,spread,spread,spread,0,new Particle.DustOptions(color,size));}
    private void sound(Location l,String sound,float volume,float pitch){l.getWorld().playSound(l,sound,volume,pitch);}
    private void ring(Location center,double radius,Particle particle){for(int i=0;i<24;i++){double a=i*Math.PI/12;center.getWorld().spawnParticle(particle,center.clone().add(Math.cos(a)*radius,.1,Math.sin(a)*radius),1,0,0,0,0);}}
    private void groundPound(Player p){
        Location l=p.getLocation();sound(l,"entity.generic.explode",.9f,.65f);sound(l,"block.anvil.land",.85f,.65f);
        var block=l.clone().subtract(0,.2,0).getBlock().getBlockData();
        l.getWorld().spawnParticle(Particle.BLOCK,l.clone().add(0,.2,0),75,1.3,.25,1.3,.15,block);
        for(int i=1;i<=8;i++){final int radius=i;Bukkit.getScheduler().runTaskLater(plugin,()->ring(l,radius,Particle.CLOUD),i*2L);}
        for(Entity entity:p.getNearbyEntities(8,8,8))if(entity instanceof LivingEntity target&&target.getLocation().distanceSquared(l)<=64){
            if(!(target instanceof Mob)&&!(target instanceof Player)||target instanceof Player&&!p.getWorld().getPVP())continue;
            indirect.add(target.getUniqueId());try{target.damage(target instanceof Player?2:4,p);}finally{indirect.remove(target.getUniqueId());}
            Vector v=target.getLocation().toVector().subtract(l.toVector()).setY(0);if(v.lengthSquared()>0)v.normalize().multiply(1.05);target.setVelocity(v.setY(.85));
            target.getWorld().spawnParticle(Particle.CLOUD,target.getLocation().add(0,.5,0),18,.35,.4,.35,.07);
        }
    }
    private void toggle(Player p,boolean volley){Progress d=progress(p);int index=volley?9:8;boolean armed=volley?d.volleyArmed:d.markArmed;if(!armed&&!ready(d,index)){p.sendMessage("Ability on cooldown: "+remaining(d,index)+"s");return;}if(volley)d.volleyArmed=!armed;else d.markArmed=!armed;Color color=volley?Color.LIME:Color.RED;dust(p.getLocation().add(0,1,0),color,armed?8:28,.4,1.2f);sound(p.getLocation(),"block.note_block.pling",.75f,armed?.65f:1.5f);p.sendMessage(line((volley?"Poison Volley":"Target marking")+(armed?" disarmed.":" armed."),armed?NamedTextColor.GRAY:volley?NamedTextColor.GREEN:NamedTextColor.RED));}
    @EventHandler(priority=EventPriority.HIGHEST) public void interact(PlayerInteractEvent e){
        if(e.getHand()!=EquipmentSlot.HAND)return;Player p=e.getPlayer();if(!eligible(p))return;
        Action action=e.getAction();boolean left=action==Action.LEFT_CLICK_AIR||action==Action.LEFT_CLICK_BLOCK;boolean right=action==Action.RIGHT_CLICK_AIR||action==Action.RIGHT_CLICK_BLOCK;
        ItemStack held=p.getInventory().getItemInMainHand();Material m=held.getType();Progress d=progress(p);
        if(left){if(p.isSneaking()&&has(p,1,4)&&bow(m)){e.setCancelled(true);toggle(p,true);}else if(!p.isSneaking()&&has(p,1,3)&&m==Material.BOW){e.setCancelled(true);toggle(p,false);}return;}
        if(!right||action==Action.RIGHT_CLICK_BLOCK&&e.isCancelled())return;
        if(isHorn(held)){e.setCancelled(true);if(has(p,0,2)&&use(p,2,Balance.integer("combat.war-horn-seconds")))warHorn(p);return;}
        if(!p.isSneaking())return;
        if(has(p,0,4)&&(axe(m)||m==Material.MACE)){e.setCancelled(true);if(use(p,4,Balance.integer("combat.ground-pound-seconds")))groundPound(p);}
        else if(has(p,2,4)&&sword(m)){e.setCancelled(true);if(use(p,14,Balance.integer("combat.bloodlust-seconds"))){d.bloodlustEnd=ticks+200;sound(p.getLocation(),"entity.warden.heartbeat",1,.9f);dust(p.getLocation().add(0,1,0),Color.fromRGB(140,0,0),45,.5,1.4f);p.sendMessage(line("Bloodlust active for 10 seconds.",NamedTextColor.RED));}}
    }
    private void warHorn(Player p){
        Location center=p.getLocation();
        sound(center,"item.goat_horn.sound.0",1,1);
        for(int i=1;i<=5;i++){final int radius=i*6;Bukkit.getScheduler().runTaskLater(plugin,()->ring(center,radius,Particle.CLOUD),i*2L);}
        applyHornBuffs(p);
        for(Player ally:center.getWorld().getPlayers()){
            if(ally.equals(p)||!eligible(ally)||ally.getLocation().distanceSquared(center)>900||!plugin.sameKingdom(p,ally))continue;
            applyHornBuffs(ally);
        }
    }
    private void applyHornBuffs(Player player){
        refreshHornEffect(player,PotionEffectType.SPEED,20*Balance.integer("combat.horn-speed-duration-seconds"));
        refreshHornEffect(player,PotionEffectType.RESISTANCE,20*Balance.integer("combat.horn-resistance-duration-seconds"));
    }
    private void refreshHornEffect(Player player,PotionEffectType type,int duration){
        PotionEffect current=player.getPotionEffect(type);
        if(current!=null&&(current.getAmplifier()>0||current.getDuration()<0||current.getDuration()>=duration))return;
        player.addPotionEffect(new PotionEffect(type,duration,0));
    }
    private void endLeap(Player p){UUID id=p.getUniqueId();Long start=leaps.remove(id);if(start!=null){PotionEffect effect=p.getPotionEffect(PotionEffectType.SLOW_FALLING);long expected=100-(ticks-start);if(effect!=null&&effect.getAmplifier()==0&&Math.abs(effect.getDuration()-expected)<=3)p.removePotionEffect(PotionEffectType.SLOW_FALLING);}airborne.remove(id);}
    @EventHandler public void sneak(PlayerToggleSneakEvent e){Player p=e.getPlayer();if(!e.isSneaking()||!has(p,1,1))return;UUID id=p.getUniqueId();Long old=sneak.put(id,ticks);if(old!=null&&ticks-old<=7){sneak.remove(id);if(p.isOnGround()&&use(p,6,Balance.integer("combat.launch-seconds"))){p.setVelocity(p.getVelocity().setY(1.25));if(!p.hasPotionEffect(PotionEffectType.SLOW_FALLING)){leaps.put(id,ticks);p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING,100,0));}Location l=p.getLocation();l.getWorld().spawnParticle(Particle.CLOUD,l,45,.55,.15,.55,.12);sound(l,"entity.wind_charge.wind_burst",1,1.1f);}}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void shot(EntityShootBowEvent e){if(!(e.getEntity() instanceof Player p)||!has(p,1,4)||!progress(p).volleyArmed||!(e.getProjectile() instanceof AbstractArrow a))return;Progress d=progress(p);if(!use(p,9,Balance.integer("combat.volley-seconds")))return;d.volleyArmed=false;sound(p.getLocation(),"entity.arrow.shoot",1,.75f);dust(p.getLocation().add(0,1,0),Color.LIME,24,.4,1.3f);flyingPoison.add(a.getUniqueId());a.getPersistentDataContainer().set(poison,PersistentDataType.BYTE,(byte)1);for(int dir:new int[]{-2,-1,1,2}){Vector v=a.getVelocity().clone().rotateAroundY(Math.toRadians(dir*15.0));Arrow extra=p.getWorld().spawn(a.getLocation(),Arrow.class);flyingPoison.add(extra.getUniqueId());extra.setShooter(p);extra.setVelocity(v);extra.setDamage(a.getDamage());extra.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);extra.getPersistentDataContainer().set(poison,PersistentDataType.BYTE,(byte)1);}}
    @EventHandler(ignoreCancelled=true) public void impact(ProjectileHitEvent e){if(!e.getEntity().getPersistentDataContainer().has(poison,PersistentDataType.BYTE))return;e.getEntity().getPersistentDataContainer().remove(poison);Location l=e.getEntity().getLocation();flyingPoison.remove(e.getEntity().getUniqueId());dust(l,Color.LIME,65,.65,1.5f);l.getWorld().spawnParticle(Particle.CLOUD,l,20,.5,.5,.5,.09);sound(l,"entity.splash_potion.break",1,.8f);l.getWorld().spawn(l,AreaEffectCloud.class,c->{c.setRadius(2);c.setDuration(100);c.setWaitTime(10);c.addCustomEffect(new PotionEffect(PotionEffectType.POISON,80,0),true);if(e.getEntity().getShooter() instanceof LivingEntity shooter)c.setSource(shooter);});}
    private Player attacker(Entity e){if(e instanceof Player p)return p;if(e instanceof Projectile projectile&&projectile.getShooter() instanceof Player p)return p;return null;}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void damage(EntityDamageByEntityEvent e){if(indirect.contains(e.getEntity().getUniqueId()))return;Player p=attacker(e.getDamager());if(p!=null&&eligible(p)&&e.getEntity() instanceof LivingEntity victim){Progress d=progress(p);Material m=p.getInventory().getItemInMainHand().getType();if(has(p,2,0)&&victim instanceof Mob)e.setDamage(e.getDamage()*(1+Balance.percent("combat.monster-slayer-percent")));if(e.getDamager()==p&&has(p,2,3)&&sword(m)&&e.getCause()==EntityDamageEvent.DamageCause.ENTITY_ATTACK){Bleed previous=bleeds.get(victim.getUniqueId());bleeds.put(victim.getUniqueId(),new Bleed(p.getUniqueId(),ticks+(victim instanceof Player?40:100),previous==null?ticks+20:previous.next));}if(has(p,1,3)&&d.markArmed&&e.getDamager() instanceof AbstractArrow&&ready(d,8)){d.markArmed=false;d.target=victim.getUniqueId();d.markEnd=ticks+200;d.cd[8]=System.currentTimeMillis()+Balance.integer("combat.mark-seconds")*1000L;save();p.sendMessage(line("Target marked for 10 seconds.",NamedTextColor.RED));dust(victim.getLocation().add(0,1,0),Color.RED,45,.45,1.5f);sound(victim.getLocation(),"block.note_block.pling",1,.7f);}if(has(p,1,3)&&ticks<d.markEnd&&victim.getUniqueId().equals(d.target))e.setDamage(e.getDamage()*(1+Balance.percent("combat.targeted-damage-percent")));}
        if(e.getEntity() instanceof Player victim&&has(victim,1,3)){Progress d=progress(victim);Entity source=e.getDamager();if(source instanceof Projectile projectile&&projectile.getShooter() instanceof Entity shooter)source=shooter;if(ticks<d.markEnd&&source.getUniqueId().equals(d.target))e.setDamage(e.getDamage()*(1+Balance.percent("combat.targeted-damage-percent")));}}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void cripplingStrikes(EntityDamageByEntityEvent e){
        if(!(e.getDamager() instanceof Player p)||!has(p,0,3)||!axe(p.getInventory().getItemInMainHand().getType()))return;
        if(e.getCause()!=EntityDamageEvent.DamageCause.ENTITY_ATTACK||e.getFinalDamage()<=0||indirect.contains(e.getEntity().getUniqueId()))return;
        if(!(e.getEntity() instanceof LivingEntity victim)||victim.isDead())return;
        int duration=victim instanceof Player?100:200, amplifier=victim instanceof Player?0:1;
        PotionEffect current=victim.getPotionEffect(PotionEffectType.SLOWNESS);
        if(current!=null&&(current.getAmplifier()>amplifier||current.getAmplifier()==amplifier&&current.getDuration()>=duration))return;
        if(victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,duration,amplifier)))
            dust(victim.getLocation().add(0,.5,0),Color.fromRGB(105,145,180),16,.35,1.1f);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void bloodlust(EntityDamageByEntityEvent e){
        if(!(e.getDamager() instanceof Player p)||!has(p,2,4)||ticks>=progress(p).bloodlustEnd||indirect.contains(e.getEntity().getUniqueId()))return;
        if(e.getCause()!=EntityDamageEvent.DamageCause.ENTITY_ATTACK&&e.getCause()!=EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)return;
        if(!(e.getEntity() instanceof LivingEntity victim)||victim.isDead()||(!(victim instanceof Player)&&!hostile(victim)))return;
        if(victim instanceof Player target&&(target.getGameMode()==GameMode.CREATIVE||target.getGameMode()==GameMode.SPECTATOR))return;
        double damage=Math.min(victim.getHealth(),Math.max(0,e.getFinalDamage()));
        AttributeInstance max=p.getAttribute(Attribute.MAX_HEALTH);
        if(max==null||damage<=0)return;
        double heal=Math.min(damage/3.0,max.getValue()-p.getHealth());
        if(heal<=0)return;
        EntityRegainHealthEvent regain=new EntityRegainHealthEvent(p,heal,EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(regain);
        if(regain.isCancelled()||regain.getAmount()<=0||p.isDead())return;
        p.setHealth(Math.min(max.getValue(),p.getHealth()+Math.min(heal,regain.getAmount())));
        Location from=victim.getLocation().add(0,victim.getHeight()/2,0),to=p.getLocation().add(0,1,0);
        Vector delta=to.toVector().subtract(from.toVector());
        for(int i=0;i<8;i++)dust(from.clone().add(delta.clone().multiply(i/7.0)),Color.fromRGB(160,0,0),2,.06,1.1f);
        sound(p.getLocation(),"entity.experience_orb.pickup",.55f,.75f);
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void fall(EntityDamageEvent e){if(e.getCause()!=EntityDamageEvent.DamageCause.FALL||!(e.getEntity() instanceof Player p)||!has(p,2,1))return;int epf=0;for(ItemStack i:p.getInventory().getArmorContents())if(i!=null)epf+=i.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PROTECTION)+3*i.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FEATHER_FALLING);double old=Math.min(20,epf)*.04,now=Math.min(20,epf+6)*.04;e.setDamage(e.getDamage()*(1-now)/(1-old));}
    private int armor(Player p){int n=0;for(ItemStack i:p.getInventory().getArmorContents())if(i!=null&&!i.getType().isAir())n++;return n;}
    @EventHandler(ignoreCancelled=true) public void hunger(EntityExhaustionEvent e){if(e.getEntity() instanceof Player p&&has(p,2,2)&&armor(p)==0)e.setExhaustion(e.getExhaustion()*(float)(1-Balance.percent("combat.unarmored-saving-percent")));}
    private void modifier(Player p,Attribute a,NamespacedKey k,double value,AttributeModifier.Operation operation){AttributeInstance instance=p.getAttribute(a);if(instance==null)return;AttributeModifier old=instance.getModifier(k);if(old!=null&&old.getAmount()==value)return;if(old!=null)instance.removeModifier(old);if(value!=0)instance.addTransientModifier(new AttributeModifier(k,value,operation));}
    private void attributes(Player p){double hp=0,move=0,kb=0;if(has(p,0,0))kb=Balance.percent("combat.knockback-resistance-percent");if(has(p,0,1)){hp=2*armor(p);for(ItemStack i:p.getInventory().getArmorContents())if(i!=null){String n=i.getType().name();if(n.startsWith("DIAMOND_"))move-=.05;else if(n.startsWith("IRON_"))move-=.025;}}if(has(p,1,2)){hp=-armor(p);move=armor(p)*Balance.percent("combat.light-speed-per-piece-percent");}modifier(p,Attribute.MAX_HEALTH,health,hp,AttributeModifier.Operation.ADD_NUMBER);modifier(p,Attribute.MOVEMENT_SPEED,speed,move,AttributeModifier.Operation.MULTIPLY_SCALAR_1);modifier(p,Attribute.KNOCKBACK_RESISTANCE,resist,kb,AttributeModifier.Operation.ADD_NUMBER);var a=p.getAttribute(Attribute.MAX_HEALTH);if(a!=null&&!p.isDead()&&p.getHealth()>a.getValue())p.setHealth(a.getValue());}
    private String entry(Entity e){return e instanceof Player p?p.getName():e.getUniqueId().toString();}
    private void clearMarkTeams(){for(var item:markTeams.entrySet()){Team team=item.getKey().getTeam("em_combat_mark");if(team!=null){for(String entry:item.getValue())team.removeEntry(entry);if(team.getEntries().isEmpty())team.unregister();}}markTeams.clear();}
    private void visualTick(){
        Set<UUID> marked=new HashSet<>();
        for(Player p:Bukkit.getOnlinePlayers()){
            UUID id=p.getUniqueId();Progress d=data.get(id);
            if(leaps.containsKey(id)){if(!p.isOnGround())airborne.add(id);if((airborne.contains(id)&&p.isOnGround())||ticks-leaps.get(id)>100||!has(p,1,1)){if(airborne.contains(id)&&p.isOnGround()){ring(p.getLocation(),.65,Particle.CLOUD);sound(p.getLocation(),"block.wool.step",.65f,.8f);}endLeap(p);}}
            if(d==null||!eligible(p))continue;
            if(ticks%5==0&&has(p,2,4)&&ticks<d.bloodlustEnd)dust(p.getLocation().add(0,.9,0),Color.fromRGB(140,0,0),6,.4,1.2f);
            if(ticks%5==0&&d.markArmed&&has(p,1,3))dust(p.getLocation().add(0,.9,0),Color.RED,5,.4,1.15f);
            if(ticks%5==0&&d.volleyArmed&&has(p,1,4))dust(p.getLocation().add(0,.6,0),Color.LIME,4,.35,1f);
            if(d.target!=null&&ticks<d.markEnd&&has(p,1,3)){Entity e=Bukkit.getEntity(d.target);if(e instanceof LivingEntity living&&!living.isDead()&&e.getWorld().equals(p.getWorld())){marked.add(d.target);if(ticks%5==0)dust(e.getLocation().add(0,living.getHeight()/2,0),Color.RED,9,.42,1.2f);}}
        }
        if(ticks%5==0){
            for(UUID id:new HashSet<>(flyingPoison)){Entity e=Bukkit.getEntity(id);if(e==null||e.isDead()||e.isOnGround()){flyingPoison.remove(id);continue;}dust(e.getLocation(),Color.LIME,3,.08,.9f);}
            Set<String> entries=new HashSet<>();
            for(UUID id:marked){Entity e=Bukkit.getEntity(id);if(!(e instanceof LivingEntity living))continue;entries.add(entry(e));PotionEffect effect=living.getPotionEffect(PotionEffectType.GLOWING);if(effect==null||effect.getDuration()<8&&effect.getAmplifier()==0)living.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,12,0,false,false,false));}
            Set<Scoreboard> boards=Collections.newSetFromMap(new IdentityHashMap<>());for(Player viewer:Bukkit.getOnlinePlayers())boards.add(viewer.getScoreboard());
            for(var item:new ArrayList<>(markTeams.entrySet())){Scoreboard board=item.getKey();Team team=board.getTeam("em_combat_mark");if(team!=null){for(String old:new HashSet<>(item.getValue()))if(!entries.contains(old)||!boards.contains(board)||!team.hasEntry(old)){team.removeEntry(old);item.getValue().remove(old);}if(team.getEntries().isEmpty())team.unregister();}if(team==null||item.getValue().isEmpty())markTeams.remove(board);}
            for(Scoreboard board:boards)for(String entry:entries){if(board.getEntryTeam(entry)!=null)continue;Team team=board.getTeam("em_combat_mark");if(team==null){team=board.registerNewTeam("em_combat_mark");team.setColor(ChatColor.RED);}team.addEntry(entry);markTeams.computeIfAbsent(board,k->new HashSet<>()).add(entry);}

        }
    }
    void tick(){ticks++;visualTick();if(ticks%10==0){xpNoticeUntil.entrySet().removeIf(e->{if(e.getValue()<=ticks){xpNoticeAmount.remove(e.getKey());return true;}return false;});}for(Player p:Bukkit.getOnlinePlayers()){if(ticks%10==0&&showingXp(p))displayXp(p);if(ticks%5==0)attributes(p);if(ticks%20==0)syncHorn(p);if(has(p,1,0)&&p.hasActiveItem()&&bow(p.getActiveItem().getType())&&ticks%2==0){int remaining=p.getActiveItemRemainingTime();if(remaining>1)p.setActiveItemRemainingTime(remaining-1);}}for(var e:List.copyOf(bleeds.entrySet())){Bleed b=e.getValue();Entity entity=Bukkit.getEntity(e.getKey());Player owner=Bukkit.getPlayer(b.owner);if(!(entity instanceof LivingEntity victim)||victim.isDead()||owner==null||!has(owner,2,3)||ticks>b.end){bleeds.remove(e.getKey());continue;}if(ticks>=b.next){indirect.add(e.getKey());try{victim.damage(1,owner);dust(victim.getLocation().add(0,.8,0),Color.fromRGB(140,0,0),12,.3,1f);sound(victim.getLocation(),"entity.player.hurt",.25f,.85f);}finally{indirect.remove(e.getKey());}bleeds.put(e.getKey(),new Bleed(b.owner,b.end,b.next+20));}}}
    void shutdown(){clearMarkTeams();for(Player p:Bukkit.getOnlinePlayers())endLeap(p);save();for(Player p:Bukkit.getOnlinePlayers()){modifier(p,Attribute.MAX_HEALTH,health,0,AttributeModifier.Operation.ADD_NUMBER);modifier(p,Attribute.MOVEMENT_SPEED,speed,0,AttributeModifier.Operation.MULTIPLY_SCALAR_1);modifier(p,Attribute.KNOCKBACK_RESISTANCE,resist,0,AttributeModifier.Operation.ADD_NUMBER);}}
}
