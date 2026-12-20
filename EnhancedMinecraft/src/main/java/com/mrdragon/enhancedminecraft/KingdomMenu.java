package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Chunk;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import java.util.*;

public final class KingdomMenu implements Listener {
    private final EnhancedMinecraft plugin;
    private final KingdomManager manager;
    private final Map<UUID, Kingdom> invites = new HashMap<>();
    private enum Page { MAIN, MEMBERS, TERRITORY, MANAGEMENT, TREASURY, ROLES }

    private static final class Holder implements InventoryHolder {
        final UUID viewer;
        final Kingdom kingdom;
        final Page page;
        final int number;
        final Inventory inventory;
        Holder(Player player, Kingdom kingdom, Page page, int number) {
            this.viewer = player.getUniqueId();
            this.kingdom = kingdom;
            this.page = page;
            this.number = number;
            inventory = Bukkit.createInventory(this, page == Page.MEMBERS ? 54 : 27, Component.text(page == Page.MAIN ? kingdom.getName() : "Kingdom " + page.name().toLowerCase(Locale.ROOT)));
        }
        public Inventory getInventory() { return inventory; }
    }

    KingdomMenu(EnhancedMinecraft plugin, KingdomManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    private boolean king(Player player, Kingdom kingdom) { return kingdom != null && kingdom.getKing().equals(player.getUniqueId()); }
    private void message(Player player, String text) { player.sendMessage(Component.text(text)); }
    private ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC,false));
        meta.lore(Arrays.stream(lore).map(line -> Component.text(line,NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false)).toList());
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
        if (kingdom == null) { message(player,"Create a kingdom with /kingdom create or accept an invitation."); return; }
        boolean king = king(player,kingdom);
        if (page == Page.MANAGEMENT && !king) { message(player,"Only the King can manage the kingdom."); return; }
        Holder holder = new Holder(player,kingdom,page,number);
        Inventory inv = holder.inventory;
        switch (page) {
            case MAIN -> {
                inv.setItem(4,head(kingdom.getKing(),kingdom.getName(),"King: " + name(kingdom.getKing()),"Tag: " + (kingdom.getTag()==null?"None":kingdom.getTag()),"Members: " + kingdom.getMembers().size(),"Claims: " + kingdom.getClaims().size(),"Your role: " + (king?"King":"Citizen")));
                inv.setItem(10,item(Material.PLAYER_HEAD,"Members","View kingdom members"));
                inv.setItem(12,item(Material.MAP,"Territory","View claimed land"));
                inv.setItem(14,item(Material.GOLD_INGOT,"Treasury","Upkeep and deposits coming later"));
                inv.setItem(16,item(Material.BOOK,"Roles","View current roles"));
                inv.setItem(22,king?item(Material.REDSTONE,"Kingdom Management","Rename or change tag"):item(Material.BARRIER,"Kingdom Management","King only"));
            }
            case MEMBERS -> {
                List<UUID> members = new ArrayList<>(kingdom.getMembers());
                members.sort(Comparator.comparing((UUID id) -> !id.equals(kingdom.getKing())).thenComparing(UUID::toString));
                for (int i=number*45;i<Math.min(members.size(),number*45+45);i++) {
                    UUID id=members.get(i);
                    inv.setItem(i%45,head(id,name(id),id.equals(kingdom.getKing())?"King":"Citizen",Bukkit.getPlayer(id)!=null?"Online":"Offline"));
                }
                if (number>0) inv.setItem(45,item(Material.ARROW,"Previous page"));
                if ((number+1)*45<members.size()) inv.setItem(53,item(Material.ARROW,"Next page"));
                inv.setItem(49,item(Material.ARROW,"Back"));
                if (king) inv.setItem(47,item(Material.PAPER,"Invite member","/kingdom invite <player>"));
            }
            case TERRITORY -> {
                inv.setItem(4,item(Material.MAP,"Territory","Claimed chunks: " + kingdom.getClaims().size(),"Area: " + 256L*kingdom.getClaims().size()+" blocks squared"));
                inv.setItem(11,item(king?Material.GRASS_BLOCK:Material.BARRIER,"Claim current chunk",king?"Must touch existing territory":"King only"));
                inv.setItem(15,item(king?Material.IRON_SHOVEL:Material.BARRIER,"Unclaim current chunk",king?"Cannot disconnect territory or remove final claim":"King only"));
                inv.setItem(22,item(Material.ARROW,"Back"));
            }
            case MANAGEMENT -> {
                inv.setItem(11,item(Material.NAME_TAG,"Rename kingdom","Click for command instructions"));
                inv.setItem(13,item(Material.PAPER,"Change tag","Click for command instructions"));
                inv.setItem(15,item(Material.BARRIER,"Remove tag"));
                inv.setItem(22,item(Material.ARROW,"Back"));
            }
            case TREASURY -> {
                inv.setItem(13,item(Material.GOLD_INGOT,"Treasury","Deposits and upkeep are not implemented yet"));
                inv.setItem(22,item(Material.ARROW,"Back"));
            }
            case ROLES -> {
                inv.setItem(11,item(Material.GOLDEN_HELMET,"King","Claim land and manage kingdom"));
                inv.setItem(15,item(Material.IRON_HELMET,"Citizen","Build and view kingdom menus"));
                inv.setItem(22,item(Material.ARROW,"Back"));
            }
        }
        player.openInventory(inv);
    }
    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }
    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClick()!=ClickType.LEFT || !holder.viewer.equals(player.getUniqueId()) || manager.getKingdom(player.getUniqueId())!=holder.kingdom) return;
        int slot=event.getRawSlot();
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
                        case 22 -> open(player,Page.MANAGEMENT,0);
                    }
                }
                case MEMBERS -> {
                    if(slot==49) open(player);
                    else if(slot==45 && holder.number>0) open(player,Page.MEMBERS,holder.number-1);
                    else if(slot==53 && (holder.number+1)*45<holder.kingdom.getMembers().size()) open(player,Page.MEMBERS,holder.number+1);
                    else if(slot==47 && king) { player.closeInventory(); message(player,"Use /kingdom invite <player>."); }
                }
                case TERRITORY -> {
                    if(slot==22) open(player);
                    else if(slot==11 || slot==15) { if(king) { claim(player,slot==15); open(player,Page.TERRITORY,0); } else message(player,"Only the King can manage claims."); }
                }
                case MANAGEMENT -> {
                    if(slot==22) open(player);
                    else if(king && slot==11) { player.closeInventory(); message(player,"Use /kingdom rename <name> (spaces allowed, max 32 characters)."); }
                    else if(king && slot==13) { player.closeInventory(); message(player,"Use /kingdom tag <tag> (1-5 letters or digits)."); }
                    else if(king && slot==15) { setTag(player,null); open(player,Page.MANAGEMENT,0); }
                }
                case TREASURY, ROLES -> { if(slot==22) open(player); }
            }
        });
    }
    private void claim(Player player, boolean remove) {
        Kingdom kingdom=manager.getKingdom(player.getUniqueId());
        if(!king(player,kingdom)) { message(player,"Only the King can manage claims."); return; }
        Chunk chunk=player.getLocation().getChunk();
        String world=chunk.getWorld().getName();
        int x=chunk.getX(), z=chunk.getZ();
        Set<KingdomClaim> before=new HashSet<>(kingdom.getClaims());
        boolean success=remove?manager.unclaimChunk(kingdom,world,x,z):manager.claimChunk(kingdom,world,x,z);
        if(!success) { message(player,remove?"Cannot unclaim: not yours, final claim, or territory would split.":"Cannot claim: already owned or not adjacent to your territory."); return; }
        if(!plugin.saveKingdoms()) { kingdom.getClaims().clear(); kingdom.getClaims().addAll(before); message(player,"Could not save the claim change."); return; }
        message(player,(remove?"Unclaimed":"Claimed")+" chunk "+x+", "+z+".");
    }
    private void setTag(Player player,String tag) {
        Kingdom kingdom=manager.getKingdom(player.getUniqueId());
        if(!king(player,kingdom)) { message(player,"Only the King can change the tag."); return; }
        String previous=kingdom.getTag();
        kingdom.setTag(tag);
        if(!plugin.saveKingdoms()) { kingdom.setTag(previous); message(player,"Could not save tag."); return; }
        plugin.refreshKingdomDisplay();
        message(player,tag==null?"Tag removed.":"Tag changed to ["+tag+"].");
    }
    public void command(Player player,String[] args) {
        if(args.length==0) { open(player); return; }
        Kingdom kingdom=manager.getKingdom(player.getUniqueId());
        String action=args[0].toLowerCase(Locale.ROOT);
        switch(action) {
            case "create" -> {
                if(args.length!=1) { message(player,"Use /kingdom create."); return; }
                if(kingdom!=null) { message(player,"You are already in a kingdom!"); return; }
                Kingdom created=manager.createKingdom(player.getName()+"'s Kingdom",player.getUniqueId());
                if(!plugin.saveKingdoms()) { manager.removeEmptyKingdom(created); message(player,"Could not save kingdom."); return; }
                message(player,"Kingdom created: "+created.getName());
                open(player);
            }
            case "claim", "unclaim" -> { if(args.length==1) claim(player,action.equals("unclaim")); }
            case "rename" -> {
                if(!king(player,kingdom)) { message(player,"Only the King can rename the kingdom."); return; }
                String name=String.join(" ",Arrays.copyOfRange(args,1,args.length)).strip();
                if(name.isEmpty() || name.length()>32 || name.chars().anyMatch(Character::isISOControl)) { message(player,"Enter a name of 1-32 characters."); return; }
                String previous=kingdom.getName();
                kingdom.setName(name);
                if(!plugin.saveKingdoms()) { kingdom.setName(previous); message(player,"Could not save name."); return; }
                message(player,"Kingdom renamed to "+name+".");
                open(player,Page.MANAGEMENT,0);
            }
            case "tag" -> {
                if(args.length!=2 || !args[1].matches("[A-Za-z0-9]{1,5}")) { message(player,"Use /kingdom tag <1-5 letters or digits> or clear."); return; }
                setTag(player,args[1].equalsIgnoreCase("clear")?null:args[1]);
            }
            case "invite" -> {
                if(!king(player,kingdom) || args.length!=2) { message(player,"King only: /kingdom invite <player>."); return; }
                Player target=Bukkit.getPlayerExact(args[1]);
                if(target==null || manager.getKingdom(target.getUniqueId())!=null) { message(player,"Player must be online and not in a kingdom."); return; }
                invites.put(target.getUniqueId(),kingdom);
                message(target,"Invitation to "+kingdom.getName()+". Use /kingdom accept.");
                message(player,"Invitation sent.");
            }
            case "accept" -> {
                Kingdom invited=invites.get(player.getUniqueId());
                if(invited==null || !manager.addMember(invited,player.getUniqueId())) { message(player,"No valid invitation, or already in a kingdom."); return; }
                if(!plugin.saveKingdoms()) { manager.removeMember(invited,player.getUniqueId()); message(player,"Could not save membership."); return; }
                invites.remove(player.getUniqueId());
                plugin.refreshKingdomDisplay();
                open(player);
            }
            default -> message(player,"Use /kingdom, create, claim, unclaim, rename, tag, invite or accept.");
        }
    }
}
