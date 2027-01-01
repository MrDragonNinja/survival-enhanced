package com.mrdragon.enhancedminecraft;

import io.papermc.paper.event.inventory.ItemCraftedEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Damageable;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

final class ServerStatistics implements Listener,TabExecutor {
    private final EnhancedMinecraft plugin;
    private final KingdomManager kingdoms;
    private final Path file;
    private final NavigableMap<LocalDate,Map<String,Long>> days=new TreeMap<>();
    private final Map<UUID,long[]> travel=new HashMap<>();
    private final Map<UUID,CraftSnapshot> crafts=new HashMap<>();
    private final Map<BlockDropItemEvent,Map<Material,Integer>> initialDrops=new WeakHashMap<>();
    private boolean writable=true;
    private record CraftSnapshot(Material result,int output,Map<Material,Integer> ingredients) {}
    private static final String[] CATEGORIES={"Resources","Equipment","Professions","Kingdoms","Survival"};
    private static final Material[] ICONS={Material.DIAMOND,Material.ANVIL,Material.EXPERIENCE_BOTTLE,Material.GOLD_INGOT,Material.COOKED_BEEF};
    private static final String[] PREFIXES={"resources.","equipment.","professions.","kingdoms.","survival."};
    private static final int[] WINDOWS={1,7,30,0};
    private LocalDate today(){return LocalDate.now(ZoneOffset.UTC);}
    ServerStatistics(EnhancedMinecraft plugin,KingdomManager kingdoms) throws IOException {
        this.plugin=plugin;this.kingdoms=kingdoms;file=plugin.getDataFolder().toPath().resolve("statistics.properties");
        if(Files.exists(file))try(InputStream in=Files.newInputStream(file)){
            Properties props=new Properties();props.load(in);
            for(String key:props.stringPropertyNames()){
                int colon=key.indexOf(':');LocalDate date=LocalDate.parse(key.substring(0,colon));String metric=key.substring(colon+1);long amount=Long.parseLong(props.getProperty(key));
                if(amount<0)throw new IOException("Negative counter");days.computeIfAbsent(date,d->new TreeMap<>()).put(metric,amount);
            }
        }catch(Exception e){throw new IOException("Statistics could not be loaded; original file will not be overwritten.",e);}
        for(Player p:Bukkit.getOnlinePlayers())baseline(p);
    }
    void add(String key,long amount){if(amount<=0)return;days.computeIfAbsent(today(),d->new TreeMap<>()).merge(key,amount,(a,b)->a>Long.MAX_VALUE-b?Long.MAX_VALUE:a+b);}
    boolean save(){if(!writable)return false;try{
        Files.createDirectories(file.getParent());Properties props=new Properties();
        days.forEach((date,metrics)->metrics.forEach((key,value)->props.setProperty(date+":"+key,Long.toString(value))));
        Path tmp=Files.createTempFile(file.getParent(),"statistics-",".tmp");try{
            try(OutputStream out=Files.newOutputStream(tmp)){props.store(out,"Daily server statistics (UTC)");}
            try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}
    return true;}catch(IOException e){plugin.getLogger().warning("Could not save statistics: "+e.getMessage());return false;}}
    private Map<String,Long> totals(int window){Map<String,Long> result=new TreeMap<>();LocalDate first=window==0?LocalDate.MIN:today().minusDays(window-1);days.tailMap(first,true).values().forEach(m->m.forEach((k,v)->result.merge(k,v,Long::sum)));return result;}
    private long[] movement(Player p){return new long[]{p.getStatistic(Statistic.HORSE_ONE_CM),p.getStatistic(Statistic.BOAT_ONE_CM),p.getStatistic(Statistic.PLAY_ONE_MINUTE)};}
    private void baseline(Player p){travel.put(p.getUniqueId(),movement(p));}
    private void sample(Player p){long[] now=movement(p),old=travel.put(p.getUniqueId(),now);if(old==null)return;
        add("survival.travel.horse_cm",Math.max(0,now[0]-old[0]));add("survival.travel.boat_cm",Math.max(0,now[1]-old[1]));
        PlayerProfile profile=plugin.profiles.get(p.getUniqueId());if(profile!=null&&!plugin.isHellraiser(p.getUniqueId()))add("professions.online_ticks."+profile.profession.name(),Math.max(0,now[2]-old[2]));
    }
    boolean sample(){for(Player p:Bukkit.getOnlinePlayers())sample(p);return save();}
    @EventHandler public void join(PlayerJoinEvent e){baseline(e.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent e){sample(e.getPlayer());travel.remove(e.getPlayer().getUniqueId());crafts.remove(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void beforeDrops(BlockDropItemEvent e){
        if(e.getPlayer().getGameMode()!=GameMode.SURVIVAL||plugin.placedBlocks.wasPlaced(e)||!PlayerListener.isOre(e.getBlockState().getType()))return;
        Map<Material,Integer> amounts=new EnumMap<>(Material.class);for(Item item:e.getItems())amounts.merge(item.getItemStack().getType(),item.getItemStack().getAmount(),Integer::sum);initialDrops.put(e,amounts);
    }
    private Material fixedOreDrop(Material ore){return switch(ore){
        case DIAMOND_ORE,DEEPSLATE_DIAMOND_ORE->Material.DIAMOND;
        case EMERALD_ORE,DEEPSLATE_EMERALD_ORE->Material.EMERALD;
        case IRON_ORE,DEEPSLATE_IRON_ORE->Material.RAW_IRON;
        case GOLD_ORE,DEEPSLATE_GOLD_ORE->Material.RAW_GOLD;
        case COAL_ORE,DEEPSLATE_COAL_ORE->Material.COAL;
        case NETHER_QUARTZ_ORE->Material.QUARTZ;
        default->null;
    };}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void drops(BlockDropItemEvent e){
        if(e.getPlayer().getGameMode()!=GameMode.SURVIVAL||plugin.placedBlocks.wasPlaced(e))return;
        Material source=e.getBlockState().getType();boolean crop=source==Material.MELON||source==Material.PUMPKIN||((source==Material.WHEAT||source==Material.CARROTS||source==Material.POTATOES||source==Material.BEETROOTS)&&e.getBlockState().getBlockData() instanceof org.bukkit.block.data.Ageable age&&age.getAge()==age.getMaximumAge());
        if(!PlayerListener.isOre(source)&&!Tag.LOGS.isTagged(source)&&!crop)return;
        add("resources.blocks."+source.name(),1);
        for(Item item:e.getItems())add((crop?"resources.crop_harvest.":"resources.harvested.")+item.getItemStack().getType().name(),item.getItemStack().getAmount());
        Map<Material,Integer> before=initialDrops.remove(e);if(before!=null){Material fixed=fixedOreDrop(source);before.forEach((material,n)->{add("resources.ore_vanilla_including_fortune."+material.name(),n);if(material==fixed&&n>0){add("resources.ore_base."+material.name(),1);add("resources.ore_fortune_extra."+material.name(),n-1);}});}
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void smelt(FurnaceSmeltEvent e){add("resources.smelting_input."+e.getSource().getType().name(),1);add("resources.smelting_output."+e.getResult().getType().name(),e.getResult().getAmount());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void craftClick(CraftItemEvent e){
        if(!(e.getWhoClicked() instanceof Player p)||p.getGameMode()!=GameMode.SURVIVAL)return;
        ItemStack result=e.getCurrentItem();if(result==null||result.getType().isAir())return;
        Map<Material,Integer> ingredients=new EnumMap<>(Material.class);for(ItemStack stack:e.getInventory().getMatrix())if(stack!=null&&!stack.getType().isAir())ingredients.merge(stack.getType(),1,Integer::sum);
        CraftSnapshot snapshot=new CraftSnapshot(result.getType(),result.getAmount(),ingredients);crafts.put(p.getUniqueId(),snapshot);Bukkit.getScheduler().runTask(plugin,()->crafts.remove(p.getUniqueId(),snapshot));
    }
    @EventHandler(priority=EventPriority.MONITOR) public void crafted(ItemCraftedEvent e){
        Player p=e.getPlayer();if(p.getGameMode()!=GameMode.SURVIVAL)return;ItemStack result=e.getCraftedItem();
        add("resources.crafted_output."+result.getType().name(),result.getAmount());if(result.getType().getMaxDurability()>0)add("equipment.crafted."+result.getType().name(),result.getAmount());
        CraftSnapshot snapshot=crafts.get(p.getUniqueId());if(snapshot!=null&&snapshot.result()==result.getType()&&snapshot.output()>0){int batches=Math.max(1,result.getAmount()/snapshot.output());snapshot.ingredients().forEach((m,n)->add("resources.crafting_input."+m.name(),(long)n*batches));}
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void autoCraft(CrafterCraftEvent e){
        ItemStack result=e.getResult();add("resources.auto_crafted_output."+result.getType().name(),result.getAmount());
        if(result.getType().getMaxDurability()>0)add("equipment.auto_crafted."+result.getType().name(),result.getAmount());
        if(e.getBlock().getState() instanceof org.bukkit.block.Crafter crafter){ItemStack[] items=crafter.getInventory().getContents();for(int i=0;i<Math.min(9,items.length);i++)if(!crafter.isSlotDisabled(i)&&items[i]!=null&&!items[i].getType().isAir())add("resources.auto_crafting_input."+items[i].getType().name(),1);}
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void consumed(PlayerItemConsumeEvent e){if(e.getPlayer().getGameMode()==GameMode.SURVIVAL)add("survival.consumed."+e.getItem().getType().name(),1);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void died(PlayerDeathEvent e){add("survival.deaths.total",1);if(e.getEntity().getKiller()!=null&&e.getEntity().getKiller().getGameMode()==GameMode.SURVIVAL)add("survival.kills.pvp",1);var last=e.getEntity().getLastDamageCause();if(last!=null)add("survival.death_causes."+last.getCause().name(),1);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void killed(EntityDeathEvent e){if(e.getEntity() instanceof Player)return;Player killer=e.getEntity().getKiller();if(killer==null||killer.getGameMode()!=GameMode.SURVIVAL)return;add("survival.kills."+e.getEntityType().name(),1);}
    @EventHandler public void broken(PlayerItemBreakEvent e){if(e.getPlayer().getGameMode()==GameMode.SURVIVAL)add("equipment.broken."+e.getBrokenItem().getType().name(),1);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void repair(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p)||p.getGameMode()!=GameMode.SURVIVAL||!(e.getView() instanceof org.bukkit.inventory.view.AnvilView view)||e.getRawSlot()!=2||e.getAction()==InventoryAction.NOTHING)return;
        Inventory inv=view.getTopInventory();ItemStack input=inv.getItem(0),material=inv.getItem(1),result=inv.getItem(2);
        if(input==null||material==null||result==null||!(input.getItemMeta() instanceof Damageable a)||!(result.getItemMeta() instanceof Damageable b)||a.getDamage()<=b.getDamage()||!input.isRepairableBy(material)||input.getType()==material.getType())return;
        int before=material.getAmount(),cost=view.getRepairItemCountCost();if(cost<=0)return;Material resource=material.getType(),type=input.getType();
        Bukkit.getScheduler().runTask(plugin,()->{if(p.getOpenInventory().getTopInventory()!=inv)return;ItemStack left=inv.getItem(1);int after=left==null?0:left.getType()==resource?left.getAmount():before;if(before-after==cost&&inv.getItem(0)==null){add("equipment.repaired."+type.name(),1);add("resources.repairs."+resource.name(),cost);}});
    }
    private Map<String,Long> snapshot(){Map<String,Long> result=new TreeMap<>();
        for(PlayerProfile p:plugin.profiles.values()){String name=p.profession.name();result.merge("professions.current.players."+name,1L,Long::sum);result.merge("professions.current.level_sum."+name,(long)p.level,Long::sum);p.skills.forEach((skill,rank)->{if(rank>0)result.merge("professions.current.skill_users."+skill,1L,Long::sum);});}
        result.put("kingdoms.current.count",(long)kingdoms.getKingdoms().size());
        for(Kingdom k:kingdoms.getKingdoms()){result.merge("kingdoms.current.members",(long)k.getMembers().size(),Long::sum);result.put("kingdoms.current.by_kingdom."+k.getName()+".members",(long)k.getMembers().size());result.put("kingdoms.current.by_kingdom."+k.getName()+".chunks",(long)k.getClaims().size());result.merge("kingdoms.current.claimed_chunks",(long)k.getClaims().size(),Long::sum);if(k.treasury.unpaid())result.merge("kingdoms.current.overdue",1L,Long::sum);for(KingdomUpgrade u:KingdomUpgrade.values()){result.merge("kingdoms.current.ranks."+u.name(),(long)k.upgradeRank(u),Long::sum);result.put("kingdoms.current.by_kingdom."+k.getName()+"."+u.name(),(long)k.upgradeRank(u));}}
        return result;
    }
    private static final class Menu implements InventoryHolder{
        final Inventory inventory;final int category,window,page;Menu(int category,int window,int page){this.category=category;this.window=window;this.page=page;inventory=Bukkit.createInventory(this,54,Component.text(category<0?"Server Statistics":CATEGORIES[category]+" Statistics"));}public Inventory getInventory(){return inventory;}
    }
    private ItemStack icon(Material material,String name,String... lore){ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.displayName(Component.text(name,NamedTextColor.GOLD).decoration(TextDecoration.ITALIC,false));meta.lore(Arrays.stream(lore).map(line->Component.text(line,line.startsWith("Total:")?NamedTextColor.GREEN:NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false)).toList());item.setItemMeta(meta);return item;}
    private String pretty(String key){
        String[] words=key.replace('_',' ').replace('.',' ').strip().split(" +");StringJoiner title=new StringJoiner(" ");
        for(String word:words)if(!word.isEmpty())title.add(word.substring(0,1).toUpperCase(Locale.ROOT)+word.substring(1).toLowerCase(Locale.ROOT));return title.toString();
    }
    private String metricName(String key){
        int dot=key.indexOf('.');if(dot<0)return pretty(key);
        String type=key.substring(0,dot),item=pretty(key.substring(dot+1));
        return switch(type){
            case "smelting_output"->item+" Smelted";
            case "smelting_input"->item+" Used in Smelting";
            case "harvested"->item+" Collected";
            case "crop_harvest"->item+" Harvested";
            case "blocks"->item+" Blocks Broken";
            case "ore_base"->item+" Base Drops";
            case "ore_fortune_extra"->item+" Fortune Extra Drops";
            case "ore_vanilla_including_fortune"->item+" Vanilla Drops (with Fortune)";
            case "bonus"->item+" Bonus Drops";
            case "foundry_bonus"->item+" Foundry Bonus";
            case "foundry_estimated_fuel_ticks_saved"->item+" Estimated Fuel Time Saved";
            case "crafted_output","crafted"->item+" Crafted";
            case "auto_crafted_output","auto_crafted"->item+" Auto-Crafted";
            case "crafting_input","auto_crafting_input"->item+" Used in Crafting";
            case "projects"->item+" Contributed to Projects";
            case "upkeep"->item+" Paid for Upkeep";
            case "forging"->item+" Used in Forging";
            case "repairs"->item+" Used for Repairs";
            case "repaired"->item+" Repaired";
            case "forged"->item+" Forged";
            case "broken"->item+" Broken";
            case "consumed"->item+" Consumed";
            case "quality"->item+" Quality Items";
            case "score"->"Forge Score: "+item+" / 6";
            case "xp"->item+" XP Earned";
            case "online_ticks"->item+" Time Played";
            case "travel"->item.replace(" Cm","")+" Distance";
            case "kills"->item+" Kills";
            case "death_causes"->"Deaths: "+item;
            case "current"->"Current: "+item;
            default->pretty(key);
        };
    }
    private Material metricIcon(int category,String key){
        String tail=key.substring(key.lastIndexOf('.')+1);Material material=Material.matchMaterial(tail.toUpperCase(Locale.ROOT));
        if(material!=null&&material.isItem()&&!material.isAir())return material;
        for(Profession profession:Profession.values())if(tail.equalsIgnoreCase(profession.name()))return switch(profession){case MINER->Material.DIAMOND_PICKAXE;case BLACKSMITH->Material.ANVIL;case FARMER->Material.WHEAT;case WARRIOR->Material.IRON_SWORD;};
        for(KingdomUpgrade upgrade:KingdomUpgrade.values())if(tail.equalsIgnoreCase(upgrade.name()))return upgrade.icon;
        if(key.contains("horse"))return Material.SADDLE;if(key.contains("boat"))return Material.OAK_BOAT;
        if(key.startsWith("deaths")||key.startsWith("death_causes"))return Material.BONE;
        if(key.startsWith("kills"))return Material.IRON_SWORD;
        if(key.startsWith("quality")||key.startsWith("score"))return Material.ANVIL;
        if(key.startsWith("enchantments"))return Material.ENCHANTED_BOOK;
        if(key.startsWith("current.skill_users"))return Material.BOOK;
        return ICONS[category];
    }
    private String metricValue(String key,long value){
        if(key.startsWith("online_ticks."))return String.format(Locale.ROOT,"Total: %,.2f hours",value/72000.0);
        if(key.startsWith("travel."))return String.format(Locale.ROOT,"Total: %,.2f km",value/100000.0);
        if(key.startsWith("foundry_estimated_fuel_ticks_saved."))return String.format(Locale.ROOT,"Estimated extra burn time: %,.1f seconds",value/20.0);
        return String.format(Locale.ROOT,"Total: %,d",value);
    }
    private long count(Map<String,Long> map,String prefix){return map.entrySet().stream().filter(e->e.getKey().startsWith(prefix)).mapToLong(Map.Entry::getValue).sum();}
    private String ratio(double numerator,double denominator){return denominator>0?String.format(Locale.ROOT,"%.1f",numerator/denominator):"No data";}
    private void summary(Inventory inv,int category,Map<String,Long> all){
        if(category==0){
            inv.setItem(1,icon(Material.DIAMOND,"Diamond mining","Total drops: "+all.getOrDefault("resources.harvested.DIAMOND",0L),"Base: "+all.getOrDefault("resources.ore_base.DIAMOND",0L),"Fortune extra: "+all.getOrDefault("resources.ore_fortune_extra.DIAMOND",0L),"Miner bonus: "+all.getOrDefault("resources.bonus.DIAMOND",0L)));
            inv.setItem(3,icon(Material.IRON_INGOT,"Tracked spending","Projects: "+count(all,"resources.projects."),"Upkeep: "+count(all,"resources.upkeep."),"Forging: "+count(all,"resources.forging."),"Repairs: "+count(all,"resources.repairs.")));
            inv.setItem(5,icon(Material.FURNACE,"Material processing","Smelting inputs: "+count(all,"resources.smelting_input."),"Smelting outputs: "+count(all,"resources.smelting_output."),"Gross flows, not total world stock"));
        }else if(category==1){
            long forged=count(all,"equipment.forged."),scored=count(all,"equipment.score."),weighted=0;for(int score=0;score<=6;score++)weighted+=score*all.getOrDefault("equipment.score."+score,0L);
            inv.setItem(1,icon(Material.ANVIL,"Forging overview","Forged: "+forged,"Average score: "+ratio(weighted,scored)+" / 6","Perfect rate: "+ratio(100.0*all.getOrDefault("equipment.quality.Perfect",0L),forged)+"%"));
            inv.setItem(3,icon(Material.DIAMOND_CHESTPLATE,"Craftsmanship","Poor: "+all.getOrDefault("equipment.quality.Poor",0L),"Standard: "+all.getOrDefault("equipment.quality.Standard",0L),"Good: "+all.getOrDefault("equipment.quality.Good",0L),"Fine: "+all.getOrDefault("equipment.quality.Fine",0L),"Exceptional: "+all.getOrDefault("equipment.quality.Exceptional",0L),"Perfect: "+all.getOrDefault("equipment.quality.Perfect",0L)));
            inv.setItem(5,icon(Material.IRON_PICKAXE,"Maintenance","Crafted equipment: "+count(all,"equipment.crafted."),"Recorded repairs: "+count(all,"equipment.repaired."),"Broken items: "+count(all,"equipment.broken.")));
        }else if(category==2){
            Material[] icons={Material.DIAMOND_PICKAXE,Material.WHEAT,Material.IRON_SWORD,Material.ANVIL};int i=0;for(Profession profession:Profession.values()){
                String name=profession.name();long players=all.getOrDefault("professions.current.players."+name,0L),ticks=all.getOrDefault("professions.online_ticks."+name,0L),xp=all.getOrDefault("professions.xp."+name,0L);
                inv.setItem(1+2*i,icon(icons[i],pretty(name),"Current characters: "+players,"Average level: "+ratio(all.getOrDefault("professions.current.level_sum."+name,0L),players),"XP: "+xp,"XP per online hour: "+ratio(xp,ticks/72000.0)));i++;
            }
        }else if(category==3){
            inv.setItem(1,icon(Material.GOLD_INGOT,"Kingdom overview","Kingdoms: "+all.getOrDefault("kingdoms.current.count",0L),"Members: "+all.getOrDefault("kingdoms.current.members",0L),"Claimed chunks: "+all.getOrDefault("kingdoms.current.claimed_chunks",0L),"Overdue: "+all.getOrDefault("kingdoms.current.overdue",0L)));
            inv.setItem(3,icon(Material.BOOK,"Project overview","Levels completed: "+count(all,"kingdoms.completed."),"Average completion hours: "+ratio(count(all,"kingdoms.completion_seconds.")/3600.0,count(all,"kingdoms.timed_projects.")),"Legacy repriced ranks excluded"));
            inv.setItem(5,icon(Material.CHEST,"Resources spent","Projects: "+count(all,"resources.projects."),"Upkeep: "+count(all,"resources.upkeep.")));
        }else{
            inv.setItem(1,icon(Material.COOKED_BEEF,"Consumption","Items consumed: "+count(all,"survival.consumed.")));
            inv.setItem(3,icon(Material.IRON_SWORD,"Combat","Deaths: "+all.getOrDefault("survival.deaths.total",0L),"PvP kills: "+all.getOrDefault("survival.kills.pvp",0L),"Mob kills: "+(count(all,"survival.kills.")-all.getOrDefault("survival.kills.pvp",0L))));
            inv.setItem(5,icon(Material.SADDLE,"Travel","Horse: "+ratio(all.getOrDefault("survival.travel.horse_cm",0L),100000)+" km","Boat: "+ratio(all.getOrDefault("survival.travel.boat_cm",0L),100000)+" km"));
        }
    }
    private void open(Player player,int category,int window,int page){if(!player.isOp())return;Menu menu=new Menu(category,window,page);Inventory inv=menu.inventory;
        if(category<0){for(int i=0;i<CATEGORIES.length;i++)inv.setItem(11+i,icon(ICONS[i],CATEGORIES[i],"Click to view statistics"));inv.setItem(49,icon(Material.PAPER,"Export CSV","Click to export all daily counters"));}
        else{Map<String,Long> all=totals(WINDOWS[window]);all.putAll(snapshot());List<Map.Entry<String,Long>> metrics=all.entrySet().stream().filter(e->e.getKey().startsWith(PREFIXES[category])).toList();int max=Math.max(0,(metrics.size()-1)/36);page=Math.min(max,page);menu=new Menu(category,window,page);inv=menu.inventory;summary(inv,category,all);
            for(int i=0;i<36&&page*36+i<metrics.size();i++){var entry=metrics.get(page*36+i);String key=entry.getKey().substring(PREFIXES[category].length());inv.setItem(9+i,icon(metricIcon(category,key),metricName(key),metricValue(key,entry.getValue()),key.startsWith("current.")?"Current snapshot":"Recorded during selected period"));}
            if(page>0)inv.setItem(45,icon(Material.ARROW,"Previous page"));inv.setItem(46,icon(Material.COMPASS,"Back"));inv.setItem(49,icon(Material.CLOCK,new String[]{"Today (UTC)","Last 7 days","Last 30 days","All time"}[window],"Click to change time range","Page "+(page+1)+" / "+(max+1)));if(page<max)inv.setItem(53,icon(Material.ARROW,"Next page"));}
        player.openInventory(inv);
    }
    @EventHandler public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Menu menu))return;e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!p.isOp()||e.getRawSlot()<0||e.getRawSlot()>=54)return;int slot=e.getRawSlot();Bukkit.getScheduler().runTask(plugin,()->{if(!p.isOnline()||!p.isOp()||p.getOpenInventory().getTopInventory()!=menu.inventory)return;if(menu.category<0){if(slot>=11&&slot<16)open(p,slot-11,menu.window,0);else if(slot==49)export(p);}else if(slot==46)open(p,-1,menu.window,0);else if(slot==49)open(p,menu.category,(menu.window+1)%WINDOWS.length,0);else if(slot==45&&menu.page>0)open(p,menu.category,menu.window,menu.page-1);else if(slot==53&&menu.inventory.getItem(53)!=null)open(p,menu.category,menu.window,menu.page+1);});}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    private String csv(String value){return "\""+value.replace("\"","\"\"")+"\"";}
    private void export(CommandSender sender){sample();try{Path dir=plugin.getDataFolder().toPath().resolve("exports");Files.createDirectories(dir);Path out=Files.createTempFile(dir,"statistics-"+today()+"-",".csv");try(BufferedWriter writer=Files.newBufferedWriter(out)){writer.write("date_utc,metric,value\n");for(var day:days.entrySet())for(var metric:day.getValue().entrySet())writer.write(day.getKey()+","+csv(metric.getKey())+","+metric.getValue()+"\n");for(var metric:snapshot().entrySet())writer.write("current,"+csv(metric.getKey())+","+metric.getValue()+"\n");}sender.sendMessage("Statistics exported: "+out.toAbsolutePath());}catch(IOException e){sender.sendMessage("Export failed: "+e.getMessage());}}
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){if(!sender.isOp()){sender.sendMessage("Operator access required.");return true;}if(args.length==1&&args[0].equalsIgnoreCase("export")){export(sender);return true;}if(args.length==0&&sender instanceof Player p){open(p,-1,0,0);return true;}sender.sendMessage("Use /serverstats or /serverstats export");return true;}
    public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){return sender.isOp()&&args.length==1&&"export".startsWith(args[0].toLowerCase(Locale.ROOT))?List.of("export"):List.of();}
}
