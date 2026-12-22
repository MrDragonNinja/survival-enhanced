package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.scoreboard.Team;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import java.time.Duration;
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
    private final NamespacedKey weaponKey, summonKey, abilityKey;
    private final Set<UUID> active = new HashSet<>();
    private final Set<UUID> darkPresence = new HashSet<>();
    private final Set<UUID> hidden = new HashSet<>();
    private final Map<UUID, UUID> shadows = new HashMap<>();
    private final Set<UUID> emerging = new HashSet<>();
    private final Map<UUID, Long> shadowCooldowns = new HashMap<>();
    private final Map<UUID, Long> nextHeartbeat = new HashMap<>();
    private final NamespacedKey shadowSpeed;
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> stompCooldowns = new HashMap<>();
    private final Map<UUID, UUID> reveals = new HashMap<>();
    private final Map<UUID, UUID> waves = new HashMap<>();
    private final Map<Scoreboard, Map<String, String>> previousTeams = new IdentityHashMap<>();
    private static final String HIDDEN_TEAM = "em_hellraiser";
    private final Map<UUID, ArmyUnit> units = new HashMap<>();
    private record ArmyUnit(Zombie zombie, UUID owner, long expires) {}

    public Hellraiser(EnhancedMinecraft plugin, StatManager stats) throws Exception {
        this.plugin = plugin;
        this.stats = stats;
        shadowSpeed = new NamespacedKey(plugin, "shadow_walk_speed");
        plugin.getConfig().addDefault("hellraiser.title-effect", false);
        file = new File(plugin.getDataFolder(), "hellraisers.yml");
        weaponKey = new NamespacedKey(plugin, "soul_reaper_owner");
        summonKey = new NamespacedKey(plugin, "hellraiser_summon");
        abilityKey = new NamespacedKey(plugin, "hellraiser_ability");
        if (file.exists()) {
            YamlConfiguration data = new YamlConfiguration();
            data.load(file);
            for (String id : data.getStringList("active")) active.add(UUID.fromString(id));
            var section = data.getConfigurationSection("cooldowns");
            if (section != null) for (String id : section.getKeys(false)) cooldowns.put(UUID.fromString(id), section.getLong(id));
            for (String id : data.getStringList("dark-presence")) darkPresence.add(UUID.fromString(id));
            var shadow = data.getConfigurationSection("shadow-cooldowns");
            if (shadow != null) for (String id : shadow.getKeys(false)) shadowCooldowns.put(UUID.fromString(id), shadow.getLong(id));
            var stomp = data.getConfigurationSection("stomp-cooldowns");
            if (stomp != null) for (String id : stomp.getKeys(false)) stompCooldowns.put(UUID.fromString(id), stomp.getLong(id));
        }
    }

    public boolean isActive(UUID id) { return active.contains(id); }

    private boolean save() {
        try {
            YamlConfiguration data = new YamlConfiguration();
            data.set("active", active.stream().map(UUID::toString).toList());
            data.set("dark-presence", darkPresence.stream().map(UUID::toString).toList());
            for (var entry : shadowCooldowns.entrySet()) data.set("shadow-cooldowns." + entry.getKey(), entry.getValue());
            for (var entry : cooldowns.entrySet()) data.set("cooldowns." + entry.getKey(), entry.getValue());
            for (var entry : stompCooldowns.entrySet()) data.set("stomp-cooldowns." + entry.getKey(), entry.getValue());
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
        if (args.length < 2) { sender.sendMessage("/hellraiser assign|remove|info <player> or /hellraiser give <player> <soul_reaper|heart_of_the_abyss|shard_of_the_void> or /hellraiser passive <player> dark_presence on|off"); return; }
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
                syncNametags();
                if (plugin.getConfig().getBoolean("hellraiser.title-effect", false)) reveal(player);
                player.sendMessage(Component.text("You have become the Hellraiser.", NamedTextColor.DARK_RED));
                sender.sendMessage("Hellraiser assigned to " + player.getName());
            }
            case "remove" -> {
                if (args.length != 2 || !active.remove(id)) { sender.sendMessage("Not a Hellraiser or invalid arguments."); return; }
                boolean hadPresence = darkPresence.remove(id);
                if (!save()) { active.add(id); if (hadPresence) darkPresence.add(id); sender.sendMessage("Removal could not be saved."); return; }
                clearShadow(player);
                player.closeInventory();
                purge(player);
                reveals.remove(id);
                waves.remove(id);
                player.clearTitle();
                syncNametags();
                removeArmy(id);
                stats.clearCharacterModifiers(player);
                stats.refresh(player);
                player.sendMessage("Your Hellraiser status and soulbound weapons have been removed. Your previous character is restored.");
                sender.sendMessage("Hellraiser removed from " + player.getName());
            }
            case "give" -> {
                if (args.length != 3 || !isActive(id)) { sender.sendMessage("Use /hellraiser give <active player> <soul_reaper|heart_of_the_abyss|shard_of_the_void>"); return; }
                String ability = args[2].toLowerCase(Locale.ROOT);
                if (!List.of("soul_reaper", "heart_of_the_abyss", "shard_of_the_void").contains(ability)) { sender.sendMessage("Unknown Hellraiser item."); return; }
                if (Arrays.stream(player.getInventory().getContents()).anyMatch(item -> bound(item) && ability.equals(ability(item)))) { sender.sendMessage("That player already has this item."); return; }
                if (player.getInventory().firstEmpty() == -1) { sender.sendMessage("Player inventory is full."); return; }
                player.getInventory().addItem(switch (ability) { case "soul_reaper" -> sword(id); case "heart_of_the_abyss" -> heart(id); default -> shard(id); });
                sender.sendMessage((switch (ability) { case "soul_reaper" -> "Soul Reaper"; case "heart_of_the_abyss" -> "Heart of the Abyss"; default -> "Shard of the Void"; }) + " given to " + player.getName());
            }
            case "passive" -> {
                if (args.length != 4 || !isActive(id) || !args[2].equalsIgnoreCase("dark_presence") || !(args[3].equalsIgnoreCase("on") || args[3].equalsIgnoreCase("off"))) { sender.sendMessage("/hellraiser passive <active player> dark_presence on|off"); return; }
                boolean old = darkPresence.contains(id);
                boolean enabled = args[3].equalsIgnoreCase("on");
                if (enabled) darkPresence.add(id); else darkPresence.remove(id);
                if (!save()) { if (old) darkPresence.add(id); else darkPresence.remove(id); sender.sendMessage("Could not save passive."); return; }
                nextHeartbeat.clear();
                sender.sendMessage("Dark Presence " + (enabled ? "enabled" : "disabled") + " for " + player.getName());
            }
            case "info" -> sender.sendMessage(player.getName() + (isActive(id) ? " is a Hellraiser." : " is not a Hellraiser."));
            default -> sender.sendMessage("Unknown Hellraiser command.");
        }
    }

    public List<String> complete(CommandSender sender, String[] args) {
        if (!sender.isOp()) return List.of();
        List<String> choices = switch (args.length) {
            case 1 -> List.of("assign", "remove", "give", "info", "passive");
            case 2 -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            case 3 -> args[0].equalsIgnoreCase("give") ? List.of("soul_reaper", "heart_of_the_abyss", "shard_of_the_void") : args[0].equalsIgnoreCase("passive") ? List.of("dark_presence") : List.of();
            case 4 -> args[0].equalsIgnoreCase("passive") ? List.of("on", "off") : List.of();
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

    private ItemStack heart(UUID owner) {
        ItemStack item = new ItemStack(Material.HEART_OF_THE_SEA);
        var meta = item.getItemMeta();
        meta.displayName(Component.text("Heart of the Abyss", NamedTextColor.LIGHT_PURPLE));
        meta.lore(List.of(Component.text("Abyssal Stomp - RIGHT CLICK", NamedTextColor.GOLD), Component.text("Launch enemies within six blocks.", NamedTextColor.GRAY), Component.text("Abyssal Rupture - SNEAK + RIGHT CLICK", NamedTextColor.GOLD), Component.text("Launch enemies in a twelve-block cone.", NamedTextColor.GRAY), Component.text("Shared cooldown: 15 seconds", NamedTextColor.GRAY), Component.text("HELLRAISER EXCLUSIVE - SOULBOUND", NamedTextColor.RED)));
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, owner.toString());
        meta.getPersistentDataContainer().set(abilityKey, PersistentDataType.STRING, "heart_of_the_abyss");
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack shard(UUID owner) {
        ItemStack item = new ItemStack(Material.ECHO_SHARD);
        var meta = item.getItemMeta();
        meta.displayName(Component.text("Shard of the Void", NamedTextColor.LIGHT_PURPLE));
        meta.lore(List.of(Component.text("Shadow Walk - RIGHT CLICK", NamedTextColor.GOLD), Component.text("Disappear for ten seconds. Movement speed +30%.", NamedTextColor.GRAY), Component.text("Attacking or using another ability reveals you.", NamedTextColor.GRAY), Component.text("Cooldown: 45 seconds", NamedTextColor.GRAY), Component.text("HELLRAISER EXCLUSIVE - SOULBOUND", NamedTextColor.RED)));
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, owner.toString());
        meta.getPersistentDataContainer().set(abilityKey, PersistentDataType.STRING, "shard_of_the_void");
        item.setItemMeta(meta);
        return item;
    }

    private void visibility(Player player, boolean hide) {
        if (hide) hidden.add(player.getUniqueId()); else hidden.remove(player.getUniqueId());
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (viewer.equals(player)) continue;
            if (hide) viewer.hidePlayer(plugin, player); else viewer.showPlayer(plugin, player);
        }
    }

    private void speed(Player player, boolean enable) {
        var attribute = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attribute == null) return;
        var old = attribute.getModifier(shadowSpeed);
        if (old != null) attribute.removeModifier(old);
        if (enable) attribute.addTransientModifier(new org.bukkit.attribute.AttributeModifier(shadowSpeed, .30, org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private void smoke(Player player) {
        Location at = player.getLocation().add(0, 1, 0);
        player.getWorld().spawnParticle(Particle.LARGE_SMOKE, at, 28, .45, .65, .45, .055);
        player.getWorld().spawnParticle(Particle.DUST, at, 24, .45, .65, .45, 0, new Particle.DustOptions(Color.BLACK, 1.5f));
    }

    private void clearShadow(Player player) {
        UUID id = player.getUniqueId();
        if (shadows.remove(id) == null && !hidden.contains(id)) return;
        emerging.remove(id);
        visibility(player, false);
        speed(player, false);
    }

    private void shadowWalk(Player player) {
        UUID id = player.getUniqueId();
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR || shadows.containsKey(id)) return;
        long now = System.currentTimeMillis();
        long remaining = shadowCooldowns.getOrDefault(id, 0L) - now;
        if (remaining > 0) { player.sendActionBar(Component.text("Shadow Walk: " + ((remaining + 999) / 1000) + "s remaining", NamedTextColor.RED)); return; }
        Long old = shadowCooldowns.put(id, now + 45_000);
        if (!save()) { if (old == null) shadowCooldowns.remove(id); else shadowCooldowns.put(id, old); return; }
        UUID token = UUID.randomUUID();
        shadows.put(id, token);
        speed(player, true);
        for (ArmyUnit unit : units.values()) if (unit.owner().equals(id) && unit.zombie().getTarget() == null) unit.zombie().getPathfinder().stopPathfinding();
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, .8f, .65f);
        new BukkitRunnable() {
            int frame;
            @Override public void run() {
                if (!token.equals(shadows.get(id)) || emerging.contains(id)) { cancel(); return; }
                if (!player.isOnline() || player.isDead() || !isActive(id)) { clearShadow(player); cancel(); return; }
                if (frame < 10) {
                    visibility(player, frame % 2 == 0);
                    smoke(player);
                } else if (frame == 10) {
                    visibility(player, true);
                    smoke(player);
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, .8f, .55f);
                    player.sendActionBar(Component.text("Shadow Walk", NamedTextColor.LIGHT_PURPLE));
                } else if (frame >= 110) { endShadow(player, true); cancel(); return; }
                frame++;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void endShadow(Player player, boolean animate) {
        UUID id = player.getUniqueId();
        if (!shadows.containsKey(id)) return;
        if (!animate || !player.isOnline() || player.isDead()) { clearShadow(player); return; }
        if (!emerging.add(id)) return;
        UUID token = shadows.get(id);
        speed(player, false);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, .75f, .75f);
        new BukkitRunnable() {
            int frame;
            @Override public void run() {
                if (!token.equals(shadows.get(id))) { cancel(); return; }
                if (!player.isOnline() || player.isDead() || !isActive(id)) { clearShadow(player); cancel(); return; }
                if (frame >= 10) { clearShadow(player); smoke(player); cancel(); return; }
                visibility(player, frame % 2 != 0);
                smoke(player);
                frame++;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void presenceTick(long now) {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            UUID id = viewer.getUniqueId();
            if (isActive(id) || viewer.isDead() || viewer.getGameMode() == GameMode.SPECTATOR) { nextHeartbeat.remove(id); continue; }
            double nearest = 1601;
            for (UUID sourceId : darkPresence) {
                Player source = Bukkit.getPlayer(sourceId);
                if (source == null || !isActive(sourceId) || source.isDead() || !source.getWorld().equals(viewer.getWorld())) continue;
                nearest = Math.min(nearest, source.getLocation().distanceSquared(viewer.getLocation()));
            }
            if (nearest > 1600) { nextHeartbeat.remove(id); continue; }
            long due = nextHeartbeat.computeIfAbsent(id, k -> now + 2000 + (long)(Math.random() * 3000));
            if (now < due) continue;
            float volume = nearest <= 100 ? .55f : nearest <= 625 ? .30f : .14f;
            viewer.playSound(viewer.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.AMBIENT, volume, nearest <= 100 ? .65f : .85f);
            long delay = nearest <= 100 ? 3500 : nearest <= 625 ? 6500 : 12000;
            nextHeartbeat.put(id, now + delay + (long)(Math.random() * delay));
        }
    }

    private String ability(ItemStack item) {
        if (!bound(item)) return "";
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(abilityKey, PersistentDataType.STRING, "soul_reaper");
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
    public void onEntityInteractAt(PlayerInteractAtEntityEvent event) {
        if (bound(event.getPlayer().getInventory().getItem(event.getHand()))) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onFrameChange(io.papermc.paper.event.player.PlayerItemFrameChangeEvent event) {
        if (bound(event.getItemStack())) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (bound(event.getPlayerItem()) || bound(event.getArmorStandItem())) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onInventoryPickup(InventoryPickupItemEvent event) {
        if (bound(event.getItem().getItemStack())) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onMoveItem(InventoryMoveItemEvent event) { if (bound(event.getItem())) event.setCancelled(true); }
    @EventHandler
    public void onJoin(PlayerJoinEvent event) { purge(event.getPlayer()); stats.refresh(event.getPlayer()); syncNametags(); for (UUID id : hidden) { Player target = Bukkit.getPlayer(id); if (target != null && !target.equals(event.getPlayer())) event.getPlayer().hidePlayer(plugin, target); } }
    @EventHandler
    public void onQuit(PlayerQuitEvent event) { clearShadow(event.getPlayer()); nextHeartbeat.remove(event.getPlayer().getUniqueId()); removeArmy(event.getPlayer().getUniqueId()); reveals.remove(event.getPlayer().getUniqueId()); waves.remove(event.getPlayer().getUniqueId()); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        if (isActive(event.getEntity().getUniqueId())) {
            clearShadow(event.getEntity());
            event.setKeepInventory(true);
            event.getDrops().clear();
            waves.remove(event.getEntity().getUniqueId());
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
        if (attacker instanceof Player p && shadows.containsKey(p.getUniqueId())) endShadow(p, false);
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
        if (event.getAction().isRightClick() && event.getClickedBlock() != null && event.getClickedBlock().getBlockData() instanceof org.bukkit.block.data.type.Shelf) {
            PlayerInventory inventory = event.getPlayer().getInventory();
            boolean protectedHotbar = bound(inventory.getItemInOffHand());
            for (int slot = 0; slot < 9; slot++) protectedHotbar |= bound(inventory.getItem(slot));
            if (protectedHotbar) {
                event.setUseInteractedBlock(Event.Result.DENY);
                if (!bound(item)) return;
            }
        }
        if (!bound(item)) return;
        if (!allowed(event.getPlayer(),item)) { event.setCancelled(true); purge(event.getPlayer()); return; }
        if (!event.getAction().isRightClick()) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (ability(item).equals("shard_of_the_void")) { shadowWalk(player); return; }
        if (shadows.containsKey(id)) endShadow(player, false);
        if (ability(item).equals("heart_of_the_abyss")) { stomp(player); return; }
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
    private void reveal(Player player) {
        UUID id = player.getUniqueId();
        UUID token = UUID.randomUUID();
        reveals.put(id, token);
        player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 0.9f, 0.65f);
        new BukkitRunnable() {
            int index = 0;
            final String name = "HELLRAISER";
            @Override public void run() {
                if (!player.isOnline() || !isActive(id) || !token.equals(reveals.get(id))) { cancel(); return; }
                boolean done = index >= name.length();
                Component title = Component.text(name.substring(0, index), NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD)
                        .append(Component.text(name.substring(index), NamedTextColor.DARK_RED).decorate(TextDecoration.OBFUSCATED));
                player.showTitle(Title.title(title, Component.text(done ? "Death is no longer your master." : "The darkness has chosen you", NamedTextColor.GRAY), Title.Times.times(Duration.ZERO, Duration.ofMillis(done ? 3000 : 400), Duration.ofMillis(done ? 1000 : 0))));
                if (done) {
                    player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.65f, 0.65f);
                    reveals.remove(id, token);
                    cancel();
                } else {
                    if (index % 2 == 0) player.playSound(player.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.3f, 0.65f + index * 0.045f);
                    index++;
                }
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    private void syncNametags() {
        Set<Scoreboard> boards = Collections.newSetFromMap(new IdentityHashMap<>());
        boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player viewer : Bukkit.getOnlinePlayers()) boards.add(viewer.getScoreboard());
        Set<String> hidden = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) if (isActive(player.getUniqueId())) hidden.add(player.getName());
        for (Scoreboard board : boards) {
            Team team = board.getTeam(HIDDEN_TEAM);
            if (team == null && hidden.isEmpty()) continue;
            if (team == null) team = board.registerNewTeam(HIDDEN_TEAM);
            team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
            Map<String, String> prior = previousTeams.computeIfAbsent(board, k -> new HashMap<>());
            for (String entry : new HashSet<>(team.getEntries())) {
                if (hidden.contains(entry)) continue;
                team.removeEntry(entry);
                String old = prior.remove(entry);
                if (old != null && board.getTeam(old) != null) board.getTeam(old).addEntry(entry);
            }
            for (String entry : hidden) {
                Team old = board.getEntryTeam(entry);
                if (old != null && old.getName().equals(HIDDEN_TEAM)) continue;
                prior.put(entry, old == null ? null : old.getName());
                team.addEntry(entry);
            }
            if (team.getEntries().isEmpty()) team.unregister();
        }
    }

    private void restoreNametags() {
        for (var entry : previousTeams.entrySet()) {
            Scoreboard board = entry.getKey();
            Team team = board.getTeam(HIDDEN_TEAM);
            if (team == null) continue;
            team.unregister();
            for (var old : entry.getValue().entrySet()) if (old.getValue() != null && board.getTeam(old.getValue()) != null) board.getTeam(old.getValue()).addEntry(old.getKey());
        }
        previousTeams.clear();
    }

    private void stomp(Player player) {
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return;
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        long remaining = stompCooldowns.getOrDefault(id, 0L) - now;
        if (remaining > 0) { player.sendActionBar(Component.text("Abyssal shockwave: " + ((remaining + 999) / 1000) + "s remaining", NamedTextColor.RED)); return; }
        Long old = stompCooldowns.put(id, now + 15_000);
        if (!save()) { if (old == null) stompCooldowns.remove(id); else stompCooldowns.put(id, old); return; }
        boolean cone = player.isSneaking();
        Location center = player.getLocation();
        World world = center.getWorld();
        double yaw = Math.toRadians(center.getYaw());
        Vector forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        double range = cone ? 12 : 6;
        world.playSound(center, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.3f, 0.75f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 0.65f);
        player.sendActionBar(Component.text(cone ? "Abyssal Rupture" : "Abyssal Stomp", NamedTextColor.LIGHT_PURPLE));
        Set<UUID> hit = new HashSet<>();
        UUID token = UUID.randomUUID();
        waves.put(id, token);
        new BukkitRunnable() {
            double radius = 0;
            @Override public void run() {
                if (!player.isOnline() || !isActive(id) || player.isDead() || !player.getWorld().equals(world) || !token.equals(waves.get(id))) { waves.remove(id, token); cancel(); return; }
                radius = Math.min(range, radius + 1);
                int count = cone ? Math.max(8, (int)(radius * 4)) : Math.max(16, (int)(radius * 10));
                for (int i = 0; i < count; i++) {
                    double angle = cone ? yaw + Math.PI / 2 - Math.PI / 6 + (Math.PI / 3) * i / (count - 1) : 2 * Math.PI * i / count;
                    Location point = center.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
                    if (!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) continue;
                    Location ground = groundAt(point);
                    if (ground == null) continue;
                    world.spawnParticle(Particle.DUST, ground, 2, .12, .08, .12, 0, new Particle.DustOptions(Color.BLACK, 1.6f));
                    if (i % 3 == 0) world.spawnParticle(Particle.SMOKE, ground, 1, .08, .12, .08, .025);
                }
                if (radius == 1 || radius == 4 || radius == 8 || radius == 12) {
                    Location sound = cone ? center.clone().add(forward.clone().multiply(radius)) : center;
                    world.playSound(sound, Sound.ENTITY_WIND_CHARGE_WIND_BURST, .35f, .7f);
                }
                for (Entity entity : world.getNearbyEntities(center, radius, 3, radius)) {
                    if (!(entity instanceof LivingEntity living) || entity.equals(player) || living.isDead() || summoned(entity) || hit.contains(entity.getUniqueId())) continue;
                    if (entity instanceof Player target && (isActive(target.getUniqueId()) || target.getGameMode() == GameMode.CREATIVE || target.getGameMode() == GameMode.SPECTATOR || !world.getPVP())) continue;
                    Vector offset = entity.getLocation().toVector().subtract(center.toVector()).setY(0);
                    double distance = offset.length();
                    if (distance > radius || cone && distance > .01 && offset.clone().normalize().dot(forward) < Math.cos(Math.PI / 6)) continue;
                    hit.add(entity.getUniqueId());
                    Vector push = distance > .01 ? offset.normalize().multiply(.32) : forward.clone().multiply(.32);
                    living.setVelocity(push.setY(.97));
                    world.spawnParticle(Particle.SMOKE, entity.getLocation().add(0,.15,0), 12, .35,.2,.35,.04);
                }
                if (radius >= range) { world.playSound(center, Sound.ENTITY_BREEZE_WHIRL, .25f, .75f); waves.remove(id, token); cancel(); }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private Location groundAt(Location point) {
        for (int dy : new int[]{0,1,-1,2,-2,3,-3}) {
            Location loc = point.clone().add(0,dy,0);
            if (loc.getBlock().isPassable() && loc.clone().add(0,-1,0).getBlock().getType().isSolid()) { loc.setY(loc.getBlockY() + .12); return loc; }
        }
        return null;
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
        syncNametags();
        presenceTick(now);
        Iterator<ArmyUnit> it = units.values().iterator();
        while (it.hasNext()) {
            ArmyUnit unit = it.next();
            Zombie z = unit.zombie();
            Player owner = Bukkit.getPlayer(unit.owner());
            if (!z.isValid() || z.isDead() || owner == null || !isActive(unit.owner()) || now >= unit.expires() || !z.getWorld().equals(owner.getWorld())) { z.remove(); it.remove(); continue; }
            if (shadows.containsKey(unit.owner())) {
                if (z.getTarget() == null || z.getTarget().isDead()) { z.setTarget(null); z.getPathfinder().stopPathfinding(); }
                continue;
            }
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
    public void shutdown() { for (Player player : Bukkit.getOnlinePlayers()) if (shadows.containsKey(player.getUniqueId())) clearShadow(player); restoreNametags(); for (ArmyUnit unit : units.values()) unit.zombie().remove(); units.clear(); }
}
