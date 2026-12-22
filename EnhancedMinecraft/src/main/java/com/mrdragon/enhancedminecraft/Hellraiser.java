package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import java.io.File;
import java.nio.file.*;
import java.util.*;

public final class Hellraiser implements Listener {
    private final EnhancedMinecraft plugin;
    private final StatManager stats;
    private final File file;
    private final NamespacedKey weaponKey, summonKey;
    private final Set<UUID> active = new HashSet<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, ArmyUnit> units = new HashMap<>();
    private record ArmyUnit(Zombie zombie, UUID owner, long expires) {}

    public Hellraiser(EnhancedMinecraft plugin, StatManager stats) throws Exception {
        this.plugin = plugin;
        this.stats = stats;
        file = new File(plugin.getDataFolder(), "hellraisers.yml");
        weaponKey = new NamespacedKey(plugin, "soul_reaper_owner");
        summonKey = new NamespacedKey(plugin, "hellraiser_summon");
        if (file.exists()) {
            YamlConfiguration data = new YamlConfiguration();
            data.load(file);
            for (String id : data.getStringList("active")) active.add(UUID.fromString(id));
            var section = data.getConfigurationSection("cooldowns");
            if (section != null) for (String id : section.getKeys(false)) cooldowns.put(UUID.fromString(id), section.getLong(id));
        }
    }

    public boolean isActive(UUID id) { return active.contains(id); }

    private boolean save() {
        try {
            YamlConfiguration data = new YamlConfiguration();
            data.set("active", active.stream().map(UUID::toString).toList());
            for (var entry : cooldowns.entrySet()) data.set("cooldowns." + entry.getKey(), entry.getValue());
            Path target = file.toPath();
            Files.createDirectories(target.getParent());
            Path tmp = Files.createTempFile(target.getParent(), "hellraisers-", ".tmp");
            try {
                data.save(tmp.toFile());
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(tmp); }
            return true;
        } catch (Exception e) {
            plugin.getLogger().severe("Could not save Hellraiser data: " + e.getMessage());
            return false;
        }
    }

    public void command(CommandSender sender, String[] args) {
        if (!sender.isOp()) { sender.sendMessage("Only operators can manage Hellraisers."); return; }
        if (args.length < 2) { sender.sendMessage("/hellraiser assign|remove|info <player> or /hellraiser give <player> soul_reaper"); return; }
        Player player = Bukkit.getPlayerExact(args[1]);
        if (player == null) { sender.sendMessage("That player must be online."); return; }
        UUID id = player.getUniqueId();
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "assign" -> {
                if (args.length != 2 || !active.add(id)) { sender.sendMessage("Already a Hellraiser or invalid arguments."); return; }
                if (!save()) { active.remove(id); sender.sendMessage("Assignment could not be saved."); return; }
                player.closeInventory();
                stats.clearCharacterModifiers(player);
                stats.refresh(player);
                var health = player.getAttribute(Attribute.MAX_HEALTH);
                if (health != null && !player.isDead()) player.setHealth(health.getValue());
                for (Entity entity : player.getNearbyEntities(64, 64, 64)) if (entity instanceof Mob mob && player.equals(mob.getTarget())) mob.setTarget(null);
                player.sendMessage(Component.text("You have become the Hellraiser.", NamedTextColor.DARK_RED));
                sender.sendMessage("Hellraiser assigned to " + player.getName());
            }
            case "remove" -> {
                if (args.length != 2 || !active.remove(id)) { sender.sendMessage("Not a Hellraiser or invalid arguments."); return; }
                if (!save()) { active.add(id); sender.sendMessage("Removal could not be saved."); return; }
                player.closeInventory();
                purge(player);
                removeArmy(id);
                stats.clearCharacterModifiers(player);
                stats.refresh(player);
                player.sendMessage("Your Hellraiser status and soulbound weapons have been removed. Your previous character is restored.");
                sender.sendMessage("Hellraiser removed from " + player.getName());
            }
            case "give" -> {
                if (args.length != 3 || !args[2].equalsIgnoreCase("soul_reaper") || !isActive(id)) { sender.sendMessage("Use /hellraiser give <active player> soul_reaper"); return; }
                if (Arrays.stream(player.getInventory().getContents()).anyMatch(this::bound)) { sender.sendMessage("That player already has a soulbound weapon."); return; }
                if (player.getInventory().firstEmpty() == -1) { sender.sendMessage("Player inventory is full."); return; }
                player.getInventory().addItem(sword(id));
                sender.sendMessage("Soul Reaper given to " + player.getName());
            }
            case "info" -> sender.sendMessage(player.getName() + (isActive(id) ? " is a Hellraiser." : " is not a Hellraiser."));
            default -> sender.sendMessage("Unknown Hellraiser command.");
        }
    }

    public List<String> complete(CommandSender sender, String[] args) {
        if (!sender.isOp()) return List.of();
        List<String> choices = switch (args.length) {
            case 1 -> List.of("assign", "remove", "give", "info");
            case 2 -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            case 3 -> args[0].equalsIgnoreCase("give") ? List.of("soul_reaper") : List.of();
            default -> List.of();
        };
        return choices.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(args[args.length-1].toLowerCase(Locale.ROOT))).toList();
    }

    private ItemStack sword(UUID owner) {
        ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
        var meta = item.getItemMeta();
        meta.displayName(Component.text("Soul Reaper", NamedTextColor.LIGHT_PURPLE));
        meta.lore(List.of(Component.text("Raise the Dead - RIGHT CLICK", NamedTextColor.GOLD), Component.text("Summon six armored zombies for 120 seconds.", NamedTextColor.GRAY), Component.text("Cooldown: 60 seconds", NamedTextColor.GRAY), Component.text("HELLRAISER EXCLUSIVE - SOULBOUND", NamedTextColor.RED)));
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, owner.toString());
        item.setItemMeta(meta);
        return item;
    }

    private String owner(ItemStack item) {
        return item == null || !item.hasItemMeta() ? null : item.getItemMeta().getPersistentDataContainer().get(weaponKey, PersistentDataType.STRING);
    }
    private boolean bound(ItemStack item) { return owner(item) != null; }
    private boolean allowed(Player player, ItemStack item) { return isActive(player.getUniqueId()) && player.getUniqueId().toString().equals(owner(item)); }
    private void purge(Player player) {
        Inventory inventory = player.getInventory();
        for (int i=0; i<inventory.getSize(); i++) {
            ItemStack item = inventory.getItem(i);
            if (bound(item) && !allowed(player, item)) inventory.clear(i);
        }
        Inventory ender = player.getEnderChest();
        for (int i=0; i<ender.getSize(); i++) if (bound(ender.getItem(i))) ender.clear(i);
        if (bound(player.getItemOnCursor()) && !allowed(player, player.getItemOnCursor())) player.setItemOnCursor(new ItemStack(Material.AIR));
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack hotbar = event.getHotbarButton() >= 0 ? player.getInventory().getItem(event.getHotbarButton()) : null;
        boolean involved = bound(event.getCurrentItem()) || bound(event.getCursor()) || bound(hotbar) || (event.getClick() == ClickType.SWAP_OFFHAND && bound(player.getInventory().getItemInOffHand()));
        if (!involved) return;
        if (event instanceof InventoryCreativeEvent || event.getClickedInventory() == null || event.getRawSlot() < event.getView().getTopInventory().getSize() || event.getView().getTopInventory().getType() != InventoryType.CRAFTING || event.isShiftClick() || event.getClick().isKeyboardClick() && event.getClick() != ClickType.NUMBER_KEY && event.getClick() != ClickType.SWAP_OFFHAND || event.getClick() == ClickType.DOUBLE_CLICK || event.getAction().name().startsWith("DROP") || event.getAction().name().contains("BUNDLE") || (bound(event.getCursor()) && event.getCurrentItem() != null && !event.getCurrentItem().getType().isAir()) || (bound(event.getCurrentItem()) && event.getCursor() != null && !event.getCursor().getType().isAir())) event.setCancelled(true);
        if (bound(event.getCurrentItem()) && !allowed(player,event.getCurrentItem()) || bound(event.getCursor()) && !allowed(player,event.getCursor()) || bound(hotbar) && !allowed(player,hotbar)) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) { if (bound(event.getOldCursor())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent event) { if (bound(event.getItemDrop().getItemStack())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onPickup(EntityPickupItemEvent event) {
        if (bound(event.getItem().getItemStack())) {
            event.setCancelled(true);
            if (!(event.getEntity() instanceof Player p) || !allowed(p,event.getItem().getItemStack())) event.getItem().remove();
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onEntityInteract(PlayerInteractEntityEvent event) {
        if (bound(event.getPlayer().getInventory().getItem(event.getHand()))) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onMoveItem(InventoryMoveItemEvent event) { if (bound(event.getItem())) event.setCancelled(true); }
    @EventHandler
    public void onJoin(PlayerJoinEvent event) { purge(event.getPlayer()); stats.refresh(event.getPlayer()); }
    @EventHandler
    public void onQuit(PlayerQuitEvent event) { removeArmy(event.getPlayer().getUniqueId()); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        if (isActive(event.getEntity().getUniqueId())) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            removeArmy(event.getEntity().getUniqueId());
        } else event.getDrops().removeIf(this::bound);
    }
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) { Bukkit.getScheduler().runTask(plugin, () -> { stats.refresh(event.getPlayer()); purge(event.getPlayer()); }); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player p && isActive(p.getUniqueId())) event.setCancelled(true);
        if (summoned(event.getEntity()) && event.getTarget() != null && (!(event.getTarget() instanceof Player p) || isActive(p.getUniqueId()) || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR)) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity attacker = event.getDamager();
        if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) attacker = shooter;
        Entity cause = event.getDamageSource().getCausingEntity();
        if (event.getEntity() instanceof Player p && isActive(p.getUniqueId()) && (attacker instanceof Mob || cause instanceof Mob)) event.setCancelled(true);
        if (attacker instanceof Player p && bound(p.getInventory().getItemInMainHand()) && !allowed(p,p.getInventory().getItemInMainHand())) event.setCancelled(true);
        if (summoned(attacker) && (!(event.getEntity() instanceof Player p) || isActive(p.getUniqueId()))) event.setCancelled(true);
    }
    private boolean summoned(Entity entity) { return entity.getPersistentDataContainer().has(summonKey, PersistentDataType.STRING); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onCombust(EntityCombustEvent event) { if (summoned(event.getEntity()) && !(event instanceof EntityCombustByEntityEvent) && !(event instanceof EntityCombustByBlockEvent)) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onMobDeath(EntityDeathEvent event) {
        if (summoned(event.getEntity())) { event.getDrops().clear(); event.setDroppedExp(0); units.remove(event.getEntity().getUniqueId()); }
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onTransform(EntityTransformEvent event) { if (summoned(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onBreakDoor(EntityBreakDoorEvent event) { if (summoned(event.getEntity())) event.setCancelled(true); }
    @EventHandler
    public void onLoad(EntitiesLoadEvent event) { for (Entity entity : event.getEntities()) if (summoned(entity) && !units.containsKey(entity.getUniqueId())) entity.remove(); }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onUse(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (!bound(item)) return;
        if (!allowed(event.getPlayer(),item)) { event.setCancelled(true); purge(event.getPlayer()); return; }
        if (!event.getAction().isRightClick()) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (player.isDead() || player.getWorld().getDifficulty() == Difficulty.PEACEFUL) { player.sendMessage("You cannot summon an army here."); return; }
        long now = System.currentTimeMillis();
        long remaining = cooldowns.getOrDefault(id,0L)-now;
        if (remaining > 0) { player.sendActionBar(Component.text("Raise the Dead: " + ((remaining+999)/1000) + "s remaining", NamedTextColor.RED)); return; }
        long count = units.values().stream().filter(u -> u.owner().equals(id) && u.zombie().isValid()).count();
        if (count + 6 > 12) { player.sendMessage("Your army is already full."); return; }
        List<Location> locations = new ArrayList<>();
        Location center = player.getLocation();
        for (int i=0; i<6; i++) {
            double angle = i*Math.PI/3;
            Location candidate = center.clone().add(Math.cos(angle)*2.5,0,Math.sin(angle)*2.5);
            Location safe = null;
            for (int dy : new int[]{0,1,-1,2,-2}) {
                Location loc = candidate.clone().add(0,dy,0);
                if (loc.getBlock().isPassable() && loc.clone().add(0,1,0).getBlock().isPassable() && loc.clone().add(0,-1,0).getBlock().getType().isSolid() && !loc.getBlock().isLiquid()) { safe=loc; break; }
            }
            if (safe != null) locations.add(safe);
        }
        if (locations.size() != 6) { player.sendMessage("You need more open ground to summon six zombies."); return; }
        Long old = cooldowns.put(id,now+60_000);
        if (!save()) { if (old == null) cooldowns.remove(id); else cooldowns.put(id,old); player.sendMessage("Unable to save ability cooldown."); return; }
        for (Location loc : locations) {
            Zombie zombie = player.getWorld().spawn(loc,Zombie.class,z -> {
                z.getPersistentDataContainer().set(summonKey,PersistentDataType.STRING,id.toString());
                z.setBaby(false);
                z.setCanBreakDoors(false);
                z.setPersistent(false);
                z.setRemoveWhenFarAway(false);
                var equipment = z.getEquipment();
                equipment.setHelmet(armor(Material.LEATHER_HELMET));
                equipment.setChestplate(armor(Material.LEATHER_CHESTPLATE));
                equipment.setLeggings(armor(Material.LEATHER_LEGGINGS));
                equipment.setBoots(armor(Material.LEATHER_BOOTS));
                equipment.setItemInMainHand(new ItemStack(Material.AIR));
                equipment.setItemInOffHand(new ItemStack(Material.AIR));
                z.setCanPickupItems(false);
            });
            units.put(zombie.getUniqueId(),new ArmyUnit(zombie,id,now+120_000));
            player.getWorld().spawnParticle(Particle.SOUL,loc.clone().add(0,1,0),12,.4,.5,.4,.02);
        }
        player.sendActionBar(Component.text("Raise the Dead - six soldiers summoned", NamedTextColor.LIGHT_PURPLE));
    }
    private ItemStack armor(Material material) {
        ItemStack item = new ItemStack(material);
        LeatherArmorMeta meta = (LeatherArmorMeta)item.getItemMeta();
        meta.setColor(Color.BLACK);
        meta.setUnbreakable(true);
        item.setItemMeta(meta);
        return item;
    }
    private void removeArmy(UUID owner) {
        units.values().removeIf(unit -> { if (!unit.owner().equals(owner)) return false; unit.zombie().remove(); return true; });
    }
    public void tick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) purge(p);
        Iterator<ArmyUnit> it = units.values().iterator();
        while (it.hasNext()) {
            ArmyUnit unit = it.next();
            Zombie z = unit.zombie();
            Player owner = Bukkit.getPlayer(unit.owner());
            if (!z.isValid() || z.isDead() || owner == null || !isActive(unit.owner()) || now >= unit.expires() || !z.getWorld().equals(owner.getWorld())) { z.remove(); it.remove(); continue; }
            Player target = null;
            double best = 24*24;
            for (Player candidate : z.getWorld().getPlayers()) {
                if (isActive(candidate.getUniqueId()) || candidate.isDead() || candidate.getGameMode() == GameMode.CREATIVE || candidate.getGameMode() == GameMode.SPECTATOR) continue;
                double distance = candidate.getLocation().distanceSquared(z.getLocation());
                if (distance < best && candidate.getLocation().distanceSquared(owner.getLocation()) < 32*32 && z.hasLineOfSight(candidate)) { best=distance; target=candidate; }
            }
            if (target != null) { if (!target.equals(z.getTarget())) z.setTarget(target); }
            else {
                if (z.getTarget() != null) z.setTarget(null);
                if (z.getLocation().distanceSquared(owner.getLocation()) > 9) z.getPathfinder().moveTo(owner,1.2);
                else z.getPathfinder().stopPathfinding();
            }
        }
    }
    public void shutdown() { for (ArmyUnit unit : units.values()) unit.zombie().remove(); units.clear(); }
}
