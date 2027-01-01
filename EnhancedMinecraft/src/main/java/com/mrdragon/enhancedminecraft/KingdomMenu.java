package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Chunk;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import java.util.*;

public final class KingdomMenu implements Listener {
    private final EnhancedMinecraft plugin;
    private final KingdomManager manager;
    private final Map<UUID, Kingdom> invites = new HashMap<>();
    private final Set<UUID> mapEnabled = new HashSet<>();
    private record UnclaimConfirmation(Kingdom kingdom, long expiry) {}
    private final Map<UUID, UnclaimConfirmation> unclaimAllConfirmations = new HashMap<>();
    private enum Page { INVITE, MAIN, MEMBERS, TERRITORY, TERRITORY_MAP, MANAGEMENT, TREASURY, ROLES, MEMBER, ASSIGN, EDIT_ROLE, CONFIRM, COLORS, ACTIVITY, UPGRADES, PROJECT }

    private record ChatInput(Kingdom kingdom, Page back, String action, String role, long expires) {}
    private final Map<UUID,ChatInput> inputs = new java.util.concurrent.ConcurrentHashMap<>();

    private void prompt(Player p, Kingdom k, Page back, String action, String role, String instruction) {
        ChatInput input=new ChatInput(k,back,action,role,System.currentTimeMillis()+60000);
        inputs.put(p.getUniqueId(),input); p.closeInventory();
        message(p,instruction+" Type cancel to return. (60 seconds)");
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(inputs.remove(p.getUniqueId(),input)&&p.isOnline())message(p,"Input expired. Open the kingdom menu to try again.");
        },1200L);
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void chat(io.papermc.paper.event.player.AsyncChatEvent event) {
        Player p=event.getPlayer(); ChatInput input=inputs.remove(p.getUniqueId());
        if(input==null)return;
        event.setCancelled(true);
        String value=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(event.message()).strip();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!p.isOnline()||manager.getKingdom(p.getUniqueId())!=input.kingdom())return;
            if(value.equalsIgnoreCase("cancel")||System.currentTimeMillis()>input.expires()) { returnFromInput(p,input); return; }
            switch(input.action()) {
                case "rename" -> { command(p,new String[]{"rename",value}); open(p,Page.MANAGEMENT,0); }
                case "tag" -> { command(p,new String[]{"tag",value}); open(p,Page.MANAGEMENT,0); }
                case "create role" -> { roleCommand(p,input.kingdom(),new String[]{"role","create",value}); open(p,Page.ROLES,0); }
                case "rename role" -> { roleCommand(p,input.kingdom(),new String[]{"role","rename",input.role()+" | "+value}); open(p,Page.ROLES,0); }
            }
        });
    }
    private void returnFromInput(Player p,ChatInput input) {
        if(input.back()==Page.EDIT_ROLE && input.kingdom().roleNames().contains(input.role()))editRole(p,input.kingdom(),input.role(),0);
        else open(p,input.back()==Page.EDIT_ROLE?Page.ROLES:input.back(),0);
    }

    private static final class WelcomeHolder implements InventoryHolder {
        final UUID viewer;
        final Inventory inventory;
        WelcomeHolder(Player p) { viewer=p.getUniqueId(); inventory=Bukkit.createInventory(this,27,Component.text("Kingdoms")); }
        public Inventory getInventory(){return inventory;}
    }
    private void welcome(Player p) {
        WelcomeHolder h=new WelcomeHolder(p);
        h.inventory.setItem(11,item(Material.GOLDEN_HELMET,"Create kingdom"));
        Kingdom invite=invites.get(p.getUniqueId());
        if(invite!=null&&manager.getKingdoms().contains(invite))h.inventory.setItem(15,item(Material.EMERALD,"Accept invitation",invite.getName()));
        else h.inventory.setItem(15,item(Material.PAPER,"No pending invitations"));
        MenuStyle.border(h.inventory,Material.GRAY_STAINED_GLASS_PANE);
        p.openInventory(h.inventory);
    }
    private static final class Holder implements InventoryHolder {
        final UUID viewer;
        final Kingdom kingdom;
        final Page page;
        final int number;
        final int projectRank;
        final Inventory inventory;
        final Map<Integer, UUID> memberSlots = new HashMap<>();
        final Map<Integer, String> roleSlots = new HashMap<>();
        UUID target;
        String role;
        String operation;
        int confirmedPenalty;
        Holder(Player player, Kingdom kingdom, Page page, int number) {
            this.viewer = player.getUniqueId();
            this.kingdom = kingdom;
            this.page = page;
            this.number = number;
            this.projectRank = page == Page.PROJECT ? kingdom.upgradeRank(KingdomUpgrade.values()[number]) : -1;
            int size = page == Page.INVITE || page == Page.MEMBERS || page == Page.TERRITORY_MAP || page == Page.ROLES || page == Page.ASSIGN || page == Page.EDIT_ROLE || page == Page.ACTIVITY || page == Page.COLORS ? 54 : page == Page.TREASURY ? 36 : 27;
            inventory = Bukkit.createInventory(this, size, Component.text(page == Page.MAIN ? kingdom.getName() : "Kingdom " + page.name().toLowerCase(Locale.ROOT).replace('_', ' '), kingdom.textColor()));
        }
        public Inventory getInventory() { return inventory; }
    }

    KingdomMenu(EnhancedMinecraft plugin, KingdomManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        for (String value : plugin.getConfig().getStringList("kingdom-map-enabled")) {
            try {
                mapEnabled.add(UUID.fromString(value));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private boolean king(Player player, Kingdom kingdom) { return kingdom != null && kingdom.getKing().equals(player.getUniqueId()); }
    private boolean can(Player p, Kingdom k, KingdomPermission permission) { return k != null && k.hasPermission(p.getUniqueId(), permission); }
    private boolean manage(Player p, Kingdom k) { return king(p,k) || can(p,k,KingdomPermission.CHANGE_NAME) || can(p,k,KingdomPermission.CHANGE_TAG) || can(p,k,KingdomPermission.CHANGE_COLOR); }
    private boolean saveLogged(Kingdom k, String action) {
        var before = k.activity();
        k.log(action);
        if (plugin.saveKingdoms()) return true;
        k.restoreActivity(before);
        return false;
    }
    private static final String[] COLORS = {"black","dark_blue","dark_green","dark_aqua","dark_red","dark_purple","gold","gray","dark_gray","blue","green","aqua","red","light_purple","yellow","white"};
    private static final Material[] SWATCHES = {Material.BLACK_WOOL,Material.BLUE_WOOL,Material.GREEN_WOOL,Material.CYAN_WOOL,Material.RED_WOOL,Material.PURPLE_WOOL,Material.ORANGE_WOOL,Material.LIGHT_GRAY_WOOL,Material.GRAY_WOOL,Material.LIGHT_BLUE_WOOL,Material.LIME_WOOL,Material.CYAN_WOOL,Material.RED_WOOL,Material.MAGENTA_WOOL,Material.YELLOW_WOOL,Material.WHITE_WOOL};
    private boolean saveRoles(Player p, Kingdom k, Map<String,EnumSet<KingdomPermission>> roles, Map<UUID,String> assignments, String action) {
        if (saveLogged(k,p.getName()+" " + action)) return true;
        k.restoreRoles(roles, assignments); message(p,"Could not save role changes."); return false;
    }
    private String format(double value) { return String.format(Locale.ROOT,"%.2f",value); }
    private void message(Player player, String text) { player.sendMessage(Component.text(text)); }
    private ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC,false));
        meta.lore(Arrays.stream(lore).map(MenuStyle::detail).toList());
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }
    private ItemStack head(UUID id, String title, String... lore) {
        ItemStack item = item(Material.PLAYER_HEAD,title,lore);
        SkullMeta meta = (SkullMeta)item.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
        item.setItemMeta(meta);
        return item;
    }
    private String name(UUID id) {
        String name = Bukkit.getOfflinePlayer(id).getName();
        return name == null ? id.toString() : name;
    }
    public void open(Player player) { open(player,Page.MAIN,0); }
    private void open(Player player, Page page, int number) {
        Kingdom kingdom = manager.getKingdom(player.getUniqueId());
        if (kingdom == null) { welcome(player); return; }
        boolean king = king(player,kingdom);
        if (page == Page.MANAGEMENT && !manage(player,kingdom)) { message(player,"You do not have management permissions."); return; }
        if (page == Page.COLORS && !can(player,kingdom,KingdomPermission.CHANGE_COLOR)) return;
        if (page == Page.ACTIVITY && !can(player,kingdom,KingdomPermission.VIEW_ACTIVITY_LOG)) return;
        Holder holder = new Holder(player,kingdom,page,number);
        Inventory inv = holder.inventory;
        switch (page) {
            case MAIN -> {
                inv.setItem(4,head(kingdom.getKing(),kingdom.getName(),"King: " + name(kingdom.getKing()),"Tag: " + (kingdom.getTag()==null?"None":kingdom.getTag()),"Members: " + kingdom.getMembers().size(),"Claims: " + kingdom.getClaims().size(),"Your role: " + kingdom.roleOf(player.getUniqueId())));
                inv.setItem(10,item(Material.PLAYER_HEAD,"Members","View kingdom members"));
                inv.setItem(12,item(Material.MAP,"Territory","View claimed land"));
                inv.setItem(14,item(Material.GOLD_INGOT,"Treasury","View reserves, deposit and withdraw resources"));
                inv.setItem(16,item(Material.BOOK,"Roles","View current roles"));
                inv.setItem(20,item(Material.NETHER_STAR,"Kingdom Upgrades","Contribute resources to permanent shared projects"));
                inv.setItem(24,item(can(player,kingdom,KingdomPermission.VIEW_ACTIVITY_LOG)?Material.WRITABLE_BOOK:Material.BARRIER,"Activity Log","Recent kingdom actions"));
                inv.setItem(22,manage(player,kingdom)?item(Material.REDSTONE,"Kingdom Management","Rename, change tag or color"):item(Material.BARRIER,"Kingdom Management","Permission required"));
            }
            case UPGRADES -> {
                KingdomUpgrade[] upgrades=KingdomUpgrade.values();
                for(int i=0;i<upgrades.length;i++) {
                    KingdomUpgrade u=upgrades[i]; int rank=kingdom.upgradeRank(u);
                    inv.setItem(new int[]{1,3,5,7,10,12,14,16}[i],item(u.icon,u.label,"Rank: "+rank+"/"+u.max,"Current: "+u.description(plugin,rank),rank==u.max?"Maxed":"Next: "+u.description(plugin,rank+1),"Click to view contributions"));
                }
                inv.setItem(22,item(Material.ARROW,"Back"));
            }
            case PROJECT -> {
                KingdomUpgrade u=KingdomUpgrade.values()[number]; int rank=kingdom.upgradeRank(u);
                inv.setItem(4,item(u.icon,u.label,"Rank: "+rank+"/"+u.max,"Current: "+u.description(plugin,rank),rank==u.max?"Maxed":"Next: "+u.description(plugin,rank+1)));
                if(rank<u.max) for(int i=0;i<u.resources.length;i++) {
                    int cost=u.cost(plugin,rank,i), progress=kingdom.contributions(u)[i];
                    inv.setItem(11+2*i,item(u.resources[i],u.resourceLabel(i),"Contributed: "+progress+" / "+cost,"Click to contribute up to 64","Shift-click to contribute all needed"));
                }
                inv.setItem(22,item(Material.ARROW,"Back to upgrades"));
            }
            case INVITE -> {
                if(!can(player,kingdom,KingdomPermission.INVITE_MEMBERS))return;
                List<Player> candidates=Bukkit.getOnlinePlayers().stream().filter(x->manager.getKingdom(x.getUniqueId())==null).sorted(Comparator.comparing(Player::getName)).map(x->(Player)x).toList();
                for(int i=number*45;i<Math.min(candidates.size(),number*45+45);i++){
                    Player target=candidates.get(i);holder.memberSlots.put(i%45,target.getUniqueId());inv.setItem(i%45,head(target.getUniqueId(),target.getName(),"Click to invite"));
                }
                if(candidates.isEmpty())inv.setItem(22,item(Material.PAPER,"No eligible online players"));
                if(number>0)inv.setItem(45,item(Material.ARROW,"Previous page"));
                if((number+1)*45<candidates.size())inv.setItem(53,item(Material.ARROW,"Next page"));
                inv.setItem(49,item(Material.ARROW,"Back"));
            }
            case MEMBERS -> {
                List<UUID> members = new ArrayList<>(kingdom.getMembers());
                members.sort(Comparator.comparing((UUID id) -> !id.equals(kingdom.getKing())).thenComparing(UUID::toString));
                for (int i=number*45;i<Math.min(members.size(),number*45+45);i++) {
                    UUID id=members.get(i);
                    holder.memberSlots.put(i%45,id);
                    inv.setItem(i%45,head(id,name(id),kingdom.roleOf(id),Bukkit.getPlayer(id)!=null?"Online":"Offline"));
                }
                if (number>0) inv.setItem(45,item(Material.ARROW,"Previous page"));
                if ((number+1)*45<members.size()) inv.setItem(53,item(Material.ARROW,"Next page"));
                inv.setItem(49,item(Material.ARROW,"Back"));
                if (can(player,kingdom,KingdomPermission.INVITE_MEMBERS)) inv.setItem(47,item(Material.PAPER,"Invite member","Choose an online player"));
            }
            case TERRITORY -> {
                inv.setItem(4,item(Material.MAP,"Territory","Claimed chunks: " + kingdom.getClaims().size(),"Area: " + 256L*kingdom.getClaims().size()+" blocks squared"));
                inv.setItem(11,item(can(player,kingdom,KingdomPermission.CLAIM_TERRITORY)?Material.GRASS_BLOCK:Material.BARRIER,"Claim current chunk",can(player,kingdom,KingdomPermission.CLAIM_TERRITORY)?"Cost: "+manager.claimPrice+" iron; must touch existing territory":"Permission required"));
                inv.setItem(15,item(can(player,kingdom,KingdomPermission.UNCLAIM_TERRITORY)?Material.IRON_SHOVEL:Material.BARRIER,"Unclaim current chunk",can(player,kingdom,KingdomPermission.UNCLAIM_TERRITORY)?"Cannot disconnect territory or remove final claim":"Permission required"));
                inv.setItem(20,item(Material.FILLED_MAP,"Nearby territory map","Open a visual chunk map"));
                inv.setItem(24,item(Material.COMPASS,"Chat map",mapEnabled.contains(player.getUniqueId())?"Enabled - updates as you cross chunks":"Disabled - click to toggle"));
                if (king) inv.setItem(26,item(Material.TNT,"Abandon all territory","Removes every kingdom claim","Requires confirmation"));
                inv.setItem(21,item(Material.BLAZE_ROD,"Show borders","15 seconds"));
                inv.setItem(22,item(Material.ARROW,"Back"));
            }
            case TERRITORY_MAP -> {
                fillTerritoryMap(inv, player, kingdom);
                inv.setItem(45,item(Material.LIGHT_GRAY_CONCRETE,"Wilderness"));
                inv.setItem(46,item(Material.LIME_CONCRETE,"Your kingdom"));
                inv.setItem(47,item(Material.RED_CONCRETE,"Other kingdom"));
                inv.setItem(48,item(Material.YELLOW_CONCRETE,"Your position"));
                inv.setItem(49,item(Material.ARROW,"Back"));
                inv.setItem(53,item(Material.COMPASS,"Chat map",mapEnabled.contains(player.getUniqueId())?"Enabled":"Disabled","Click to toggle"));
            }
            case COLORS -> {
                for (int i=0;i<COLORS.length;i++) {
                    ItemStack swatch=item(SWATCHES[i],COLORS[i].replace('_',' '),COLORS[i].equals(kingdom.getColor())?"Selected":"Click to select");
                    ItemMeta meta=swatch.getItemMeta();
                    meta.displayName(Component.text(COLORS[i].replace('_',' '),NamedTextColor.NAMES.value(COLORS[i])).decoration(TextDecoration.ITALIC,false));
                    swatch.setItemMeta(meta);
                    inv.setItem(i,swatch);
                }
                inv.setItem(49,item(Material.ARROW,"Back"));
            }
            case ACTIVITY -> {
                List<String> entries=new ArrayList<>(kingdom.activity());
                Collections.reverse(entries);
                for(int i=number*45;i<Math.min(entries.size(),number*45+45);i++) {
                    String entry=entries.get(i);
                    int separator=entry.indexOf(" | ");
                    inv.setItem(i%45,item(Material.PAPER,separator<0?entry:entry.substring(separator+3),separator<0?"":entry.substring(0,separator)));
                }
                if(entries.isEmpty()) inv.setItem(22,item(Material.PAPER,"No activity recorded yet"));
                if(number>0) inv.setItem(45,item(Material.ARROW,"Previous page"));
                if((number+1)*45<entries.size()) inv.setItem(53,item(Material.ARROW,"Next page"));
                inv.setItem(49,item(Material.ARROW,"Back"));
            }
            case MANAGEMENT -> {
                inv.setItem(20,item(can(player,kingdom,KingdomPermission.CHANGE_COLOR)?Material.WHITE_WOOL:Material.BARRIER,"Kingdom color","Current: "+kingdom.getColor()));
                inv.setItem(11,item(Material.NAME_TAG,"Rename kingdom","Click to enter in chat"));
                inv.setItem(13,item(Material.PAPER,"Change tag","Click to enter in chat"));
                inv.setItem(15,item(Material.BARRIER,"Remove tag"));
                if (king) inv.setItem(26,item(Material.TNT,"Disband kingdom","Requires confirmation"));
                inv.setItem(22,item(Material.ARROW,"Back"));
            }
            case TREASURY -> {
                double[] rates=plugin.kingdomUpkeep.cost(kingdom);
                for(int i=0;i<3;i++) {
                    int col=2+i*2;
                    inv.setItem(col,item(KingdomUpkeep.ITEMS[i],KingdomUpkeep.NAMES[i],"Reserve: "+kingdom.treasury.balance[i],"Per interval: "+format(rates[i]),"Accrued: "+format(kingdom.treasury.accrued[i]),"Outstanding: "+format(kingdom.treasury.debt[i])));
                    inv.setItem(9+col,item(can(player,kingdom,KingdomPermission.DEPOSIT_RESOURCES)?Material.LIME_CONCRETE:Material.BARRIER,"Deposit "+KingdomUpkeep.NAMES[i],"Left: 1 | Right: 64 | Shift-left: all","Blocks count as 9; use all for blocks"));
                    inv.setItem(18+col,item(can(player,kingdom,KingdomPermission.WITHDRAW_RESOURCES)?Material.RED_CONCRETE:Material.BARRIER,"Withdraw "+KingdomUpkeep.NAMES[i],"Left: 1 | Right: 64 | Shift-left: all that fits"));
                }
                inv.setItem(0,item(Material.CLOCK,"Upkeep",plugin.kingdomUpkeep.status(kingdom),"Next payment: "+plugin.kingdomUpkeep.next(kingdom),plugin.kingdomUpkeep.coverage(kingdom)));
                inv.setItem(31,item(Material.ARROW,"Back"));
            }
            case ROLES -> {
                List<String> roles = new ArrayList<>(kingdom.roleNames());
                roles.add(0,"King");
                for(int i=number*45;i<Math.min(roles.size(),number*45+45);i++) {
                    String role=roles.get(i); holder.roleSlots.put(i%45,role);
                    inv.setItem(i%45,item(role.equals("King")?Material.GOLDEN_HELMET:Material.IRON_HELMET,role,role.equals("King")?"All permissions - permanent":king?"Click to edit permissions":"Click to view permissions"));
                }
                if(number>0) inv.setItem(45,item(Material.ARROW,"Previous page"));
                if((number+1)*45<roles.size()) inv.setItem(53,item(Material.ARROW,"Next page"));
                inv.setItem(49,item(Material.ARROW,"Back"));
                if(king) inv.setItem(47,item(Material.EMERALD,"Create role","Click to enter a name"));
            }
            default -> { return; }
        }
        if(holder.page==Page.MAIN||holder.page==Page.PROJECT||holder.page==Page.UPGRADES||holder.page==Page.MANAGEMENT||holder.page==Page.TREASURY) MenuStyle.border(inv,Material.GRAY_STAINED_GLASS_PANE);
        player.openInventory(inv);
    }
    private String contribute(Player p,Kingdom k,KingdomUpgrade u,int resource,int limit) {
        if(manager.getKingdom(p.getUniqueId())!=k || p.getGameMode()!=org.bukkit.GameMode.SURVIVAL) return "Only survival kingdom members may contribute.";
        int rank=k.upgradeRank(u); if(rank>=u.max)return "This upgrade is already maxed.";
        if(!plugin.kingdomUpkeep.tick())return "Could not save upkeep.";
        int[] progress=k.contributions(u); int[] oldProgress=progress.clone();long oldStarted=k.upgradeStarted.getOrDefault(u,0L);
        int needed=Math.max(0,u.cost(plugin,rank,resource)-progress[resource]);
        ItemStack[] contents=p.getInventory().getStorageContents();
        ItemStack[] old=Arrays.stream(contents).map(i->i==null?null:i.clone()).toArray(ItemStack[]::new);
        int moved=0;
        Map<Material,Integer> contributed=new HashMap<>();
        for(int i=0;i<contents.length && moved<Math.min(needed,limit);i++) {
            ItemStack stack=contents[i];
            if(stack==null || !u.accepts(resource,stack.getType()) || !SurvivalRules.plainFoodMatch(plugin,stack,stack.getType()))continue;
            int take=Math.min(stack.getAmount(),Math.min(needed,limit)-moved);
            moved+=take; contributed.merge(stack.getType(),take,Integer::sum);
            if(take==stack.getAmount())contents[i]=null; else {stack=stack.clone();stack.setAmount(stack.getAmount()-take);contents[i]=stack;}
        }
        if(moved==0)return needed==0?"This resource is already fully funded.":"You do not have the required resources.";
        var log=k.activity();
        p.getInventory().setStorageContents(contents); progress[resource]+=moved;
        if(oldStarted==0&&Arrays.stream(oldProgress).allMatch(n->n==0))k.upgradeStarted.put(u,System.currentTimeMillis());
        k.log(p.getName()+" contributed "+moved+" "+u.resourceLabel(resource)+" to "+u.label);
        long started=k.upgradeStarted.getOrDefault(u,0L);
        int completed=u.advanceFunded(plugin,k);boolean complete=completed>0;
        if(complete)k.upgradeStarted.put(u,k.upgradeRank(u)<u.max&&Arrays.stream(progress).anyMatch(n->n>0)?System.currentTimeMillis():0L);
        if(!plugin.saveKingdoms()){p.getInventory().setStorageContents(old);k.upgradeRanks.put(u,rank);k.upgradeContributions.put(u,oldProgress);k.upgradeStarted.put(u,oldStarted);k.restoreActivity(log);return "Could not save contribution.";}
        contributed.forEach((material,count)->plugin.recordStat("resources.projects."+material.name(),count));
        if(complete){plugin.recordStat("kingdoms.completed."+u.name(),completed);if(started>0){plugin.recordStat("kingdoms.timed_projects."+u.name(),1);plugin.recordStat("kingdoms.completion_seconds."+u.name(),Math.max(0,(System.currentTimeMillis()-started)/1000));}}
        if(complete)for(UUID id:k.getMembers()){Player member=Bukkit.getPlayer(id);if(member!=null)message(member,k.getName()+" upgraded "+u.label+" to rank "+k.upgradeRank(u)+"!");}
        return "Contributed "+moved+" "+u.resourceLabel(resource)+".";
    }
    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder || event.getView().getTopInventory().getHolder() instanceof WelcomeHolder) event.setCancelled(true);
    }
    @EventHandler public void onClick(InventoryClickEvent event) {
        if(event.getView().getTopInventory().getHolder() instanceof WelcomeHolder welcome) {
            event.setCancelled(true);
            if(event.getWhoClicked() instanceof Player p && welcome.viewer.equals(p.getUniqueId()) && event.getClick()==ClickType.LEFT && (event.getRawSlot()==11||event.getRawSlot()==15)){
                int slot=event.getRawSlot();
                Bukkit.getScheduler().runTask(plugin,()->{
                    if(p.isOnline()&&p.getOpenInventory().getTopInventory().getHolder()==welcome&&manager.getKingdom(p.getUniqueId())==null)command(p,new String[]{slot==11?"create":"accept"});
                });
            }
            return;
        }
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || (event.getClick()!=ClickType.LEFT && !((holder.page==Page.TREASURY && (event.getClick()==ClickType.RIGHT || event.getClick()==ClickType.SHIFT_LEFT) || holder.page==Page.PROJECT && event.getClick()==ClickType.SHIFT_LEFT))) || !holder.viewer.equals(player.getUniqueId()) || manager.getKingdom(player.getUniqueId())!=holder.kingdom) return;
        int slot=event.getRawSlot();
        if (slot<0 || slot>=holder.inventory.getSize()) return;
        ClickType click=event.getClick();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder()!=holder || manager.getKingdom(player.getUniqueId())!=holder.kingdom) return;
            boolean king=king(player,holder.kingdom);
            switch (holder.page) {
                case MAIN -> {
                    switch(slot) {
                        case 10 -> open(player,Page.MEMBERS,0);
                        case 12 -> open(player,Page.TERRITORY,0);
                        case 14 -> open(player,Page.TREASURY,0);
                        case 16 -> open(player,Page.ROLES,0);
                        case 20 -> open(player,Page.UPGRADES,0);
                        case 22 -> open(player,Page.MANAGEMENT,0);
                        case 24 -> open(player,Page.ACTIVITY,0);
                    }
                }
                case UPGRADES -> {
                    if(slot==22)open(player);
                    else {int[] slots={1,3,5,7,10,12,14,16};for(int i=0;i<slots.length;i++)if(slot==slots[i])open(player,Page.PROJECT,i);}
                }
                case PROJECT -> {
                    if(slot==22)open(player,Page.UPGRADES,0);
                    else if(slot==11||slot==13||slot==15) {
                        KingdomUpgrade upgrade=KingdomUpgrade.values()[holder.number];
                        if(holder.projectRank==holder.kingdom.upgradeRank(upgrade))message(player,contribute(player,holder.kingdom,upgrade,(slot-11)/2,click==ClickType.SHIFT_LEFT?Integer.MAX_VALUE:64));
                        else message(player,"This project was upgraded. Review the new costs before contributing.");
                        open(player,Page.PROJECT,holder.number);
                    }
                }
                case INVITE -> {
                    if(slot==49)open(player,Page.MEMBERS,0);
                    else if(slot==45&&holder.number>0)open(player,Page.INVITE,holder.number-1);
                    else if(slot==53&&holder.inventory.getItem(53)!=null)open(player,Page.INVITE,holder.number+1);
                    else if(holder.memberSlots.containsKey(slot)){
                        Player target=Bukkit.getPlayer(holder.memberSlots.get(slot));
                        if(target!=null)command(player,new String[]{"invite",target.getName()});
                        else message(player,"Player is no longer online.");
                        open(player,Page.MEMBERS,0);
                    }
                }
                case MEMBERS -> {
                    if(slot==49) open(player);
                    else if(slot==45 && holder.number>0) open(player,Page.MEMBERS,holder.number-1);
                    else if(slot==53 && (holder.number+1)*45<holder.kingdom.getMembers().size()) open(player,Page.MEMBERS,holder.number+1);
                    else if(slot==47 && can(player,holder.kingdom,KingdomPermission.INVITE_MEMBERS)) { open(player,Page.INVITE,0); }
                    else if(holder.memberSlots.containsKey(slot)) openMember(player,holder.kingdom,holder.memberSlots.get(slot));
                }
                case TERRITORY -> {
                    if(slot==22) open(player);
                    else if(slot==11 || slot==15) { claim(player,slot==15); open(player,Page.TERRITORY,0); }
                    else if(slot==20) open(player,Page.TERRITORY_MAP,0);
                    else if(slot==21) { player.closeInventory(); showBorders(player); }
                    else if(slot==24) { toggleMap(player); open(player,Page.TERRITORY,0); }
                    else if(slot==26 && king) { confirmMenu(player,holder.kingdom,"abandon all territory",null,null); }
                }
                case TERRITORY_MAP -> {
                    if(slot==49) open(player,Page.TERRITORY,0);
                    else if(slot==53) { toggleMap(player); open(player,Page.TERRITORY_MAP,0); }
                }
                case COLORS -> {
                    if(slot==49) open(player,Page.MANAGEMENT,0);
                    else if(slot>=0 && slot<COLORS.length && can(player,holder.kingdom,KingdomPermission.CHANGE_COLOR)) {
                        Kingdom k=holder.kingdom;
                        String old=k.getColor();
                        k.setColor(COLORS[slot]);
                        if(!saveLogged(k,player.getName()+" changed color to "+COLORS[slot])) { k.setColor(old); message(player,"Could not save color."); }
                        else plugin.refreshKingdomDisplay();
                        open(player,Page.COLORS,0);
                    }
                }
                case ACTIVITY -> {
                    if(!can(player,holder.kingdom,KingdomPermission.VIEW_ACTIVITY_LOG)) { player.closeInventory(); return; }
                    if(slot==49) open(player);
                    else if(slot==45 && holder.number>0) open(player,Page.ACTIVITY,holder.number-1);
                    else if(slot==53 && (holder.number+1)*45<holder.kingdom.activity().size()) open(player,Page.ACTIVITY,holder.number+1);
                }
                case MANAGEMENT -> {
                    if(slot==20) open(player,Page.COLORS,0);
                    else if(slot==22) open(player);
                    else if(can(player,holder.kingdom,KingdomPermission.CHANGE_NAME) && slot==11) { prompt(player,holder.kingdom,Page.MANAGEMENT,"rename",null,"Enter the new kingdom name (1-32 characters)."); }
                    else if(can(player,holder.kingdom,KingdomPermission.CHANGE_TAG) && slot==13) { prompt(player,holder.kingdom,Page.MANAGEMENT,"tag",null,"Enter the new tag (1-5 letters or digits)."); }
                    else if(can(player,holder.kingdom,KingdomPermission.CHANGE_TAG) && slot==15) { setTag(player,null); open(player,Page.MANAGEMENT,0); }
                    else if(king && slot==26) confirmMenu(player,holder.kingdom,"disband",null,null);
                }
                case TREASURY -> {
                    if(slot==31) open(player);
                    else if(slot==0) open(player,Page.TREASURY,0);
                    else if(slot==11||slot==13||slot==15||slot==20||slot==22||slot==24) {
                        boolean deposit=slot<18;
                        int resource=(slot%9-2)/2;
                        int amount=click==ClickType.SHIFT_LEFT?(deposit?Integer.MAX_VALUE:2304):click==ClickType.RIGHT?64:1;
                        message(player,plugin.kingdomUpkeep.transfer(player,holder.kingdom,resource,deposit,amount));
                        open(player,Page.TREASURY,0);
                    }
                }
                case ROLES -> {
                    if(slot==49) open(player);
                    else if(slot==45 && holder.number>0) open(player,Page.ROLES,holder.number-1);
                    else if(slot==53 && (holder.number+1)*45<holder.kingdom.roleNames().size()+1) open(player,Page.ROLES,holder.number+1);
                    else if(slot==47 && king) { prompt(player,holder.kingdom,Page.ROLES,"create role",null,"Enter the new role name."); }
                    else if(holder.roleSlots.containsKey(slot)) editRole(player,holder.kingdom,holder.roleSlots.get(slot),0);
                }
                case MEMBER, ASSIGN, EDIT_ROLE, CONFIRM -> handleDetail(player,holder,slot);
            }
        });
    }
    private void fillTerritoryMap(Inventory inv, Player player, Kingdom kingdom) {
        Chunk center = player.getLocation().getChunk();
        String world = center.getWorld().getName();
        int startX = center.getX() - 4;
        int startZ = center.getZ() - 2;
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 9; col++) {
                int x = startX + col;
                int z = startZ + row;
                Kingdom owner = manager.getKingdomAtChunk(world, x, z);
                boolean current = x == center.getX() && z == center.getZ();
                Material material = current ? Material.YELLOW_CONCRETE : owner == null ? Material.LIGHT_GRAY_CONCRETE : owner == kingdom ? Material.LIME_CONCRETE : Material.RED_CONCRETE;
                String title = current ? "You are here" : owner == null ? "Wilderness" : owner == kingdom ? kingdom.getName() : owner.getName();
                inv.setItem(row * 9 + col, item(material, title, "Chunk " + x + ", " + z));
            }
        }
    }

    private void toggleMap(Player player) {
        UUID id = player.getUniqueId();
        if (mapEnabled.remove(id)) {
            message(player,"Kingdom map disabled.");
        } else {
            mapEnabled.add(id);
            message(player,"Kingdom map enabled. It will update when you enter another chunk.");
            sendChatMap(player);
        }
        plugin.getConfig().set("kingdom-map-enabled", mapEnabled.stream().map(UUID::toString).sorted().toList());
        plugin.saveConfig();
    }

    private void sendChatMap(Player player) {
        sendChatMap(player, player.getLocation().getChunk());
    }

    private void sendChatMap(Player player, Chunk center) {
        String world = center.getWorld().getName();
        Kingdom own = manager.getKingdom(player.getUniqueId());
        player.sendMessage(Component.text("Kingdom Map | N ^  E >  S v  W <", NamedTextColor.GOLD));
        for (int dz = -4; dz <= 4; dz++) {
            Component line = Component.empty();
            for (int dx = -4; dx <= 4; dx++) {
                int x = center.getX() + dx;
                int z = center.getZ() + dz;
                if (dx == 0 && dz == 0) {
                    line = line.append(Component.text("● ", NamedTextColor.GOLD));
                    continue;
                }
                Kingdom owner = manager.getKingdomAtChunk(world, x, z);
                NamedTextColor color = owner == null ? NamedTextColor.GRAY : owner == own ? NamedTextColor.GREEN : NamedTextColor.RED;
                line = line.append(Component.text("■ ", color));
            }
            player.sendMessage(line);
        }
        Kingdom current = manager.getKingdomAtChunk(world, center.getX(), center.getZ());
        String territory = current == null ? "Wilderness" : current.getName();
        player.sendMessage(Component.text("Chunk: " + center.getX() + ", " + center.getZ() + " | " + territory, NamedTextColor.GRAY));
        player.sendMessage(Component.text("Gray: unclaimed  Green: yours  Red: other  Gold: you", NamedTextColor.DARK_GRAY));
    }

    private void beginUnclaimAll(Player player) {
        Kingdom kingdom = manager.getKingdom(player.getUniqueId());
        if (!king(player, kingdom)) { message(player,"Only the King can abandon territory."); return; }
        if (kingdom.getClaims().isEmpty()) { message(player,"Your kingdom has no claimed chunks."); return; }
        unclaimAllConfirmations.put(player.getUniqueId(), new UnclaimConfirmation(kingdom, System.currentTimeMillis() + 60000L));
        message(player,"This will abandon all " + kingdom.getClaims().size() + " claimed chunks.");
        message(player,"Run /kingdom unclaimall confirm within 60 seconds to continue.");
    }

    private void confirmUnclaimAll(Player player) {
        Kingdom kingdom = manager.getKingdom(player.getUniqueId());
        if (!king(player, kingdom)) { message(player,"Only the King can abandon territory."); return; }
        UnclaimConfirmation confirmation = unclaimAllConfirmations.remove(player.getUniqueId());
        if (confirmation == null || confirmation.kingdom() != kingdom || confirmation.expiry() < System.currentTimeMillis()) {
            message(player,"No active confirmation. Run /kingdom unclaimall first.");
            return;
        }
        if (!plugin.kingdomUpkeep.tick()) { message(player,"Could not save upkeep."); return; }
        Set<KingdomClaim> before = new HashSet<>(kingdom.getClaims());
        int removed = manager.unclaimAll(kingdom);
        if (!saveLogged(kingdom,player.getName()+" abandoned all "+removed+" claims")) {
            kingdom.getClaims().addAll(before);
            message(player,"Could not save the territory change.");
            return;
        }
        message(player,"Abandoned all " + removed + " claimed chunks.");
        if (mapEnabled.contains(player.getUniqueId())) sendChatMap(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        Location origin=event.getFrom(), destination=event.getTo();
        if(origin.getWorld().equals(destination.getWorld()) && (origin.getBlockX()>>4)==(destination.getBlockX()>>4) && (origin.getBlockZ()>>4)==(destination.getBlockZ()>>4)) return;
        Chunk from = origin.getChunk();
        Chunk to = destination.getChunk();
        Player player = event.getPlayer();
        Kingdom previous = manager.getKingdomAtChunk(from.getWorld().getName(),from.getX(),from.getZ());
        Kingdom next = manager.getKingdomAtChunk(to.getWorld().getName(),to.getX(),to.getZ());
        if(previous != next) player.sendActionBar(Component.text(next==null?"Wilderness":"Entering " + next.getName(),next==null?NamedTextColor.GRAY:next.textColor()));
        if(mapEnabled.contains(player.getUniqueId())) sendChatMap(player, to);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        unclaimAllConfirmations.remove(event.getPlayer().getUniqueId());
        inputs.remove(event.getPlayer().getUniqueId());
    }

    private void claim(Player player, boolean remove) {
        Kingdom kingdom=manager.getKingdom(player.getUniqueId());
        if(!can(player,kingdom,remove?KingdomPermission.UNCLAIM_TERRITORY:KingdomPermission.CLAIM_TERRITORY)) { message(player,"You do not have permission to manage this claim."); return; }
        Chunk chunk=player.getLocation().getChunk();
        String world=chunk.getWorld().getName();
        int x=chunk.getX(), z=chunk.getZ();
        if (!plugin.kingdomUpkeep.tick()) { message(player,"Could not save upkeep."); return; }
        if (!remove && !plugin.kingdomUpkeep.canClaim(kingdom)) { message(player,"Pay outstanding upkeep before claiming more land."); return; }
        if(!remove && manager.nearOther(kingdom,world,x,z)) { message(player,"Leave at least "+manager.buffer+" unclaimed chunks between kingdoms."); return; }
        var inv=player.getInventory();
        ItemStack[] snapshot=Arrays.stream(inv.getStorageContents()).map(s->s==null?null:s.clone()).toArray(ItemStack[]::new);
        ItemStack[] payment=Arrays.stream(snapshot).map(s->s==null?null:s.clone()).toArray(ItemStack[]::new);
        int remaining=remove?0:manager.claimPrice;
        for(int i=0;i<payment.length&&remaining>0;i++) {
            ItemStack stack=payment[i];
            if(stack==null||!stack.isSimilar(new ItemStack(Material.IRON_INGOT))) continue;
            int take=Math.min(remaining,stack.getAmount()); remaining-=take;
            if(take==stack.getAmount()) payment[i]=null; else stack.setAmount(stack.getAmount()-take);
        }
        if(remaining>0) { message(player,"You need "+manager.claimPrice+" iron ingots to claim a chunk."); return; }
        Set<KingdomClaim> before=new HashSet<>(kingdom.getClaims());
        boolean success=remove?manager.unclaimChunk(kingdom,world,x,z):manager.claimChunk(kingdom,world,x,z);
        if(!success) { message(player,remove?"Cannot unclaim: not yours, final claim, or territory would split.":"Cannot claim: already owned or not adjacent to your territory."); return; }
        if(!remove) inv.setStorageContents(payment);
        if(!saveLogged(kingdom,player.getName()+(remove?" unclaimed ":" claimed ")+world+" ("+x+", "+z+")")) { kingdom.getClaims().clear(); kingdom.getClaims().addAll(before); if(!remove) inv.setStorageContents(snapshot); message(player,"Could not save the claim change."); return; }
        message(player,(remove?"Unclaimed":"Claimed")+" chunk "+x+", "+z+"."+(remove?"":" Paid "+manager.claimPrice+" iron."));
        if (mapEnabled.contains(player.getUniqueId())) sendChatMap(player);
    }
    private void setTag(Player player,String tag) {
        Kingdom kingdom=manager.getKingdom(player.getUniqueId());
        if(!can(player,kingdom,KingdomPermission.CHANGE_TAG)) { message(player,"You do not have permission to change the tag."); return; }
        String previous=kingdom.getTag();
        kingdom.setTag(tag);
        if(!saveLogged(kingdom,player.getName()+" changed tag to "+(tag==null?"none":tag))) { kingdom.setTag(previous); message(player,"Could not save tag."); return; }
        plugin.refreshKingdomDisplay();
        message(player,tag==null?"Tag removed.":"Tag changed to ["+tag+"].");
    }
    public void command(Player player,String[] args) {
        inputs.remove(player.getUniqueId());
        if(args.length==0) { open(player); return; }
        Kingdom kingdom=manager.getKingdom(player.getUniqueId());
        String action=args[0].toLowerCase(Locale.ROOT);
        switch(action) {
            case "create" -> {
                if(args.length!=1) { message(player,"Use /kingdom create."); return; }
                if(kingdom!=null) { message(player,"You are already in a kingdom!"); return; }
                long remaining=manager.lockUntil(player.getUniqueId())-System.currentTimeMillis();
                if(remaining>0) { message(player,"You cannot found a kingdom for another "+((remaining+59999)/60000)+" minutes due to unpaid upkeep."); return; }
                Chunk founding=player.getLocation().getChunk();
                if(manager.nearOther(null,founding.getWorld().getName(),founding.getX(),founding.getZ())) { message(player,"Move at least "+manager.buffer+" unclaimed chunks away from other kingdoms."); return; }
                Kingdom created=manager.createKingdom(player.getName()+"'s Kingdom",player.getUniqueId());
                if(!saveLogged(created,player.getName()+" founded the kingdom")) { manager.removeEmptyKingdom(created); message(player,"Could not save kingdom."); return; }
                message(player,"Kingdom created: "+created.getName());
                open(player);
            }
            case "claim", "unclaim" -> { if(args.length==1) claim(player,action.equals("unclaim")); }
            case "map" -> {
                if (args.length == 2 && args[1].equalsIgnoreCase("once")) { sendChatMap(player); return; }
                if (args.length != 1) { message(player,"Use /kingdom map [once]."); return; }
                toggleMap(player);
            }
            case "borders" -> showBorders(player);
            case "leave" -> {
                if(kingdom==null || king(player,kingdom)) { message(player,"The King must transfer kingship or disband first."); return; }
                confirmMenu(player,kingdom,"leave",player.getUniqueId(),null);
            }
            case "disband" -> { if(king(player,kingdom)) confirmMenu(player,kingdom,"disband",null,null); }
            case "role" -> roleCommand(player,kingdom,args);
            case "unclaimall" -> {
                if (args.length == 1) beginUnclaimAll(player);
                else if (args.length == 2 && args[1].equalsIgnoreCase("confirm")) confirmUnclaimAll(player);
                else message(player,"Use /kingdom unclaimall or /kingdom unclaimall confirm.");
            }
            case "rename" -> {
                if(!can(player,kingdom,KingdomPermission.CHANGE_NAME)) { message(player,"You do not have permission to rename the kingdom."); return; }
                String name=String.join(" ",Arrays.copyOfRange(args,1,args.length)).strip();
                if(name.isEmpty() || name.length()>32 || name.chars().anyMatch(Character::isISOControl)) { message(player,"Enter a name of 1-32 characters."); return; }
                String previous=kingdom.getName();
                kingdom.setName(name);
                if(!saveLogged(kingdom,player.getName()+" renamed kingdom to "+name)) { kingdom.setName(previous); message(player,"Could not save name."); return; }
                message(player,"Kingdom renamed to "+name+".");
                open(player,Page.MANAGEMENT,0);
            }
            case "tag" -> {
                if(args.length!=2 || !args[1].matches("[A-Za-z0-9]{1,5}")) { message(player,"Use /kingdom tag <1-5 letters or digits> or clear."); return; }
                setTag(player,args[1].equalsIgnoreCase("clear")?null:args[1]);
            }
            case "invite" -> {
                if(!can(player,kingdom,KingdomPermission.INVITE_MEMBERS) || args.length!=2) { message(player,"Permission required: /kingdom invite <player>."); return; }
                Player target=Bukkit.getPlayerExact(args[1]);
                if(target==null || manager.getKingdom(target.getUniqueId())!=null) { message(player,"Player must be online and not in a kingdom."); return; }
                invites.put(target.getUniqueId(),kingdom);
                message(target,"Invitation to "+kingdom.getName()+". Open /kingdom to accept.");
                message(player,"Invitation sent.");
            }
            case "accept" -> {
                Kingdom invited=invites.get(player.getUniqueId());
                if(invited==null || !manager.getKingdoms().contains(invited) || !manager.addMember(invited,player.getUniqueId())) { message(player,"No valid invitation, or already in a kingdom."); return; }
                if(!saveLogged(invited,player.getName()+" joined the kingdom")) { manager.removeMember(invited,player.getUniqueId()); message(player,"Could not save membership."); return; }
                invites.remove(player.getUniqueId());
                plugin.refreshKingdomDisplay();
                open(player);
            }
            default -> message(player,"Use /kingdom, create, claim, unclaim, map, unclaimall, rename, tag, invite, accept, role, leave, disband or borders.");
        }
    }

    private void openMember(Player p, Kingdom k, UUID target) {
        if(!k.getMembers().contains(target)) { open(p,Page.MEMBERS,0); return; }
        Holder h=new Holder(p,k,Page.MEMBER,0); h.target=target;
        h.inventory.setItem(4,head(target,name(target),"Role: " + k.roleOf(target),Bukkit.getPlayer(target)!=null?"Online":"Offline"));
        if(!target.equals(k.getKing())) {
            if(can(p,k,KingdomPermission.ASSIGN_ROLES)) h.inventory.setItem(11,item(Material.NAME_TAG,"Change role"));
            if(can(p,k,KingdomPermission.KICK_MEMBERS) && !target.equals(p.getUniqueId())) h.inventory.setItem(15,item(Material.BARRIER,"Kick member"));
            if(king(p,k)) h.inventory.setItem(13,item(Material.GOLDEN_HELMET,"Transfer kingship"));
        }
        h.inventory.setItem(22,item(Material.ARROW,"Back")); p.openInventory(h.inventory);
    }
    private void assignMenu(Player p, Kingdom k, UUID target, int page) {
        if(!can(p,k,KingdomPermission.ASSIGN_ROLES) || target.equals(k.getKing()) || !k.getMembers().contains(target)) return;
        Holder h=new Holder(p,k,Page.ASSIGN,page); h.target=target;
        List<String> roles=new ArrayList<>(k.roleNames());
        for(int i=page*45;i<Math.min(roles.size(),page*45+45);i++) {
            String role=roles.get(i); h.roleSlots.put(i%45,role);
            h.inventory.setItem(i%45,item(Material.NAME_TAG,role,role.equals(k.roleOf(target))?"Current role":"Click to assign"));
        }
        if(page>0) h.inventory.setItem(45,item(Material.ARROW,"Previous page"));
        if((page+1)*45<roles.size()) h.inventory.setItem(53,item(Material.ARROW,"Next page"));
        h.inventory.setItem(49,item(Material.ARROW,"Back")); p.openInventory(h.inventory);
    }
    private void editRole(Player p, Kingdom k, String role, int page) {
        if(!role.equals("King") && !k.roleNames().contains(role)) { open(p,Page.ROLES,0); return; }
        Holder h=new Holder(p,k,Page.EDIT_ROLE,page); h.role=role;
        KingdomPermission[] permissions=KingdomPermission.values();
        for(int row=0;row<5 && page*5+row<permissions.length;row++) {
            KingdomPermission permission=permissions[page*5+row];
            boolean allowed=role.equals("King") || k.permissions(role).contains(permission);
            h.inventory.setItem(row*9+2,item(allowed?Material.LIME_CONCRETE:Material.GREEN_TERRACOTTA,"Allow",permission.label(),allowed?"Selected":"Click to allow"));
            h.inventory.setItem(row*9+4,item(Material.PAPER,permission.label(),allowed?"Allowed":"Denied",""));
            h.inventory.setItem(row*9+6,item(allowed?Material.RED_TERRACOTTA:Material.RED_CONCRETE,"Deny",permission.label(),allowed?"Click to deny":"Selected"));
        }
        if(page>0) h.inventory.setItem(45,item(Material.ARROW,"Previous page"));
        if((page+1)*5<permissions.length) h.inventory.setItem(53,item(Material.ARROW,"Next page"));
        h.inventory.setItem(49,item(Material.ARROW,"Back to roles",role));
        if(king(p,k) && !role.equals("King") && !role.equals("Citizen")) {
            h.inventory.setItem(47,item(Material.NAME_TAG,"Rename role","Click to enter a new name"));
            h.inventory.setItem(51,item(Material.BARRIER,"Delete role","Members return to Citizen"));
        }
        p.openInventory(h.inventory);
    }
    private void confirmMenu(Player p, Kingdom k, String action, UUID target, String role) {
        Holder h=new Holder(p,k,Page.CONFIRM,0); h.operation=action; h.target=target; h.role=role;
        if(action.equals("disband")) {
            if(!plugin.kingdomUpkeep.tick()) { message(p,"Could not save upkeep."); return; }
            h.confirmedPenalty=manager.penalty(k);
            h.inventory.setItem(13,item(Material.PAPER,"Confirm disband",k.getName(),"Creation cooldown: "+h.confirmedPenalty+" hours","All claims and treasury will be lost."));
        } else h.inventory.setItem(13,item(Material.PAPER,"Confirm " + action, target==null?(role==null?k.getName():role):name(target)));
        h.inventory.setItem(11,item(Material.LIME_CONCRETE,"Confirm")); h.inventory.setItem(15,item(Material.RED_CONCRETE,"Cancel")); p.openInventory(h.inventory);
    }
    private boolean mayAssign(Player p, Kingdom k, UUID target, String role) {
        if(!can(p,k,KingdomPermission.ASSIGN_ROLES) || !k.roleNames().contains(role) || !k.getMembers().contains(target) || target.equals(k.getKing())) return false;
        if(king(p,k)) return true;
        if(target.equals(p.getUniqueId())) return false;
        return k.permissions(role).stream().allMatch(permission -> can(p,k,permission)) && k.permissions(k.roleOf(target)).stream().allMatch(permission -> can(p,k,permission));
    }
    private void handleDetail(Player p, Holder h, int slot) {
        Kingdom k=h.kingdom;
        boolean king=king(p,k);
        switch(h.page) {
            case MEMBER -> {
                if(slot==22) open(p,Page.MEMBERS,0);
                else if(!k.getMembers().contains(h.target) || h.target.equals(k.getKing())) return;
                else if(slot==11) assignMenu(p,k,h.target,0);
                else if(slot==13 && king) confirmMenu(p,k,"transfer",h.target,null);
                else if(slot==15 && can(p,k,KingdomPermission.KICK_MEMBERS) && !h.target.equals(p.getUniqueId())) confirmMenu(p,k,"kick",h.target,null);
            }
            case ASSIGN -> {
                if(slot==49) openMember(p,k,h.target);
                else if(slot==45 && h.number>0) assignMenu(p,k,h.target,h.number-1);
                else if(slot==53 && (h.number+1)*45<k.roleNames().size()) assignMenu(p,k,h.target,h.number+1);
                else if(h.roleSlots.containsKey(slot)) {
                    String role=h.roleSlots.get(slot);
                    if(!mayAssign(p,k,h.target,role)) { message(p,"You cannot assign that role."); return; }
                    var roles=k.copyRoles(); var assignments=k.copyAssignments();
                    if(k.assignRole(h.target,role)) saveRoles(p,k,roles,assignments," assigned "+role+" to "+name(h.target));
                    openMember(p,k,h.target);
                }
            }
            case EDIT_ROLE -> {
                if(slot==49) open(p,Page.ROLES,0);
                else if(slot==45 && h.number>0) editRole(p,k,h.role,h.number-1);
                else if(slot==53 && (h.number+1)*5<KingdomPermission.values().length) editRole(p,k,h.role,h.number+1);
                else if(king && k.roleNames().contains(h.role)) {
                    if(slot==47 && !h.role.equals("Citizen")) { prompt(p,k,Page.EDIT_ROLE,"rename role",h.role,"Enter the new name for "+h.role+"."); }
                    else if(slot==51 && !h.role.equals("Citizen")) confirmMenu(p,k,"delete role",null,h.role);
                    else if(slot>=0 && slot<45 && (slot%9==2 || slot%9==6) && h.number*5+slot/9<KingdomPermission.values().length) {
                        var roles=k.copyRoles(); var assignments=k.copyAssignments();
                        k.setPermission(h.role,KingdomPermission.values()[h.number*5+slot/9],slot%9==2);
                        saveRoles(p,k,roles,assignments," set "+KingdomPermission.values()[h.number*5+slot/9].label()+" for "+h.role+" to "+(slot%9==2?"allowed":"denied")); editRole(p,k,h.role,h.number);
                    }
                }
            }
            case CONFIRM -> {
                if(slot==15) { open(p,h.operation.equals("abandon all territory")?Page.TERRITORY:Page.MAIN,0); return; }
                if(slot!=11) return;
                var roles=k.copyRoles(); var assignments=k.copyAssignments();
                switch(h.operation) {
                    case "abandon all territory" -> {
                        if(!king)return;
                        unclaimAllConfirmations.put(p.getUniqueId(),new UnclaimConfirmation(k,System.currentTimeMillis()+60000L));
                        confirmUnclaimAll(p);open(p,Page.TERRITORY,0);
                    }
                    case "delete role" -> { if(king && k.deleteRole(h.role)) saveRoles(p,k,roles,assignments," deleted role "+h.role); open(p,Page.ROLES,0); }
                    case "kick", "leave" -> {
                        boolean leave=h.operation.equals("leave");
                        if(leave ? !p.getUniqueId().equals(h.target) : !can(p,k,KingdomPermission.KICK_MEMBERS) || p.getUniqueId().equals(h.target)) return;
                        if(!leave && !king && (!k.getMembers().contains(h.target) || h.target.equals(k.getKing()) || !k.permissions(k.roleOf(h.target)).stream().allMatch(permission -> can(p,k,permission)))) return;
                        if(!manager.removeMember(k,h.target)) return;
                        if(!saveLogged(k,leave?p.getName()+" left the kingdom":p.getName()+" kicked "+name(h.target))) { k.getMembers().add(h.target); k.restoreRoles(roles,assignments); message(p,"Could not save membership."); return; }
                        plugin.refreshKingdomDisplay(); Player target=Bukkit.getPlayer(h.target);
                        if(target!=null) { target.closeInventory(); message(target,leave?"You left the kingdom.":"You were removed from the kingdom."); }
                        if(!leave) open(p,Page.MEMBERS,0);
                    }
                    case "transfer" -> {
                        if(!king || !plugin.kingdomUpkeep.tick()) return;
                        if(k.treasury.unpaid()) { message(p,"Pay outstanding upkeep before transferring kingship."); return; }
                        if(manager.lockUntil(h.target)>System.currentTimeMillis()) { message(p,"That player has a kingdom creation cooldown."); return; }
                        if(!k.transferKing(h.target)) return;
                        if(!saveLogged(k,p.getName()+" transferred kingship to "+name(h.target))) { k.transferKing(p.getUniqueId()); k.restoreRoles(roles,assignments); message(p,"Could not save transfer."); return; }
                        unclaimAllConfirmations.remove(p.getUniqueId()); message(p,"Kingship transferred."); open(p);
                    }
                    case "disband" -> {
                        if(!king || !plugin.kingdomUpkeep.tick()) return;
                        int penalty=manager.penalty(k);
                        if(penalty!=h.confirmedPenalty) { confirmMenu(p,k,"disband",null,null); return; }
                        UUID leader=p.getUniqueId(); long previous=manager.lockUntil(leader);
                        if(!manager.disband(k)) return;
                        if(penalty>0) manager.setLock(leader,Math.max(previous,System.currentTimeMillis()+penalty*3600000L));
                        if(!plugin.saveKingdoms()) { manager.restore(k); manager.setLock(leader,previous); message(p,"Could not save disbanding."); return; }
                        if(penalty>0) message(p,"Unpaid upkeep: kingdom creation locked for "+penalty+" hours.");
                        invites.values().removeIf(value -> value==k); unclaimAllConfirmations.remove(p.getUniqueId());
                        plugin.refreshKingdomDisplay(); p.closeInventory(); message(p,"Kingdom disbanded.");
                    }
                }
            }
            default -> { }
        }
    }
    private void roleCommand(Player p, Kingdom k, String[] args) {
        if(!king(p,k)) { message(p,"Only the King can edit roles."); return; }
        if(args.length<3) { message(p,"Use /kingdom role create <name> or /kingdom role rename <old> | <new>."); return; }
        String input=String.join(" ",Arrays.copyOfRange(args,2,args.length)).strip();
        var roles=k.copyRoles(); var assignments=k.copyAssignments();
        boolean changed=false;
        if(args[1].equalsIgnoreCase("create")) changed=k.createRole(input);
        else if(args[1].equalsIgnoreCase("rename")) {
            String[] parts=input.split("\\|",2);
            if(parts.length==2) changed=k.renameRole(parts[0].strip(),parts[1].strip());
        }
        if(!changed) { message(p,"Invalid or duplicate role name. Use 1-24 letters, numbers, spaces, underscores or hyphens."); return; }
        saveRoles(p,k,roles,assignments," "+args[1].toLowerCase(Locale.ROOT)+" role: "+input); open(p,Page.ROLES,0);
    }
    private final Set<UUID> borderViewers=new HashSet<>();
    private void showBorders(Player p) {
        if(!borderViewers.add(p.getUniqueId())) { message(p,"Borders are already visible."); return; }
        message(p,"Showing nearby kingdom borders for 15 seconds.");
        new BukkitRunnable() {
            int remaining=30;
            public void run() {
                if(!p.isOnline() || remaining--<=0) { borderViewers.remove(p.getUniqueId()); cancel(); return; }
                Location loc=p.getLocation(); World w=p.getWorld();
                int cx=loc.getBlockX()>>4, cz=loc.getBlockZ()>>4;
                String world=w.getName();
                for(int x=cx-2;x<=cx+2;x++) for(int z=cz-2;z<=cz+2;z++) {
                    Kingdom owner=manager.getKingdomAtChunk(world,x,z);
                    if(owner==null) continue;
                    for(int side=0;side<4;side++) {
                        int dx=side==0?-1:side==1?1:0, dz=side==2?-1:side==3?1:0;
                        if(manager.getKingdomAtChunk(world,x+dx,z+dz)==owner) continue;
                        for(int i=0;i<=16;i+=2) {
                            double px=x*16+(dx<0?0:dx>0?16:i), pz=z*16+(dz<0?0:dz>0?16:i);
                            if(Math.abs(px-loc.getX())>40 || Math.abs(pz-loc.getZ())>40) continue;
                            p.spawnParticle(Particle.END_ROD,px,loc.getY()+0.5,pz,1,0,0,0,0);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin,0L,10L);
    }
}
