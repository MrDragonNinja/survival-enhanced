package com.mrdragon.enhancedminecraft;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Light;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.*;
import org.bukkit.persistence.PersistentDataType;

final class CaveExplorer implements Listener {
    private final EnhancedMinecraft plugin;
    private final Map<UUID, PlayerProfile> profiles;
    private final StatManager stats;
    private final Set<UUID> enabled = new HashSet<>();
    private final Map<UUID, Integer> lightTicks = new HashMap<>();
    private final Map<UUID, Block> lights = new HashMap<>();
    private final Map<UUID, Long> adrenaline = new HashMap<>();
    private final Set<UUID> speedApplied = new HashSet<>();
    private final NamespacedKey cooldown;
    private static final String PREFIX = "cavelight_";
    private static final Set<String> MOVEMENT = Set.of("JUMP_SPRINT", "JUMP", "SWIM", "WALK_UNDERWATER", "WALK_ON_WATER", "SPRINT", "CROUCH", "WALK");

    CaveExplorer(EnhancedMinecraft plugin, Map<UUID, PlayerProfile> profiles, StatManager stats) {
        this.plugin = plugin; this.profiles = profiles; this.stats = stats;
        cooldown = new NamespacedKey(plugin, "cave_adrenaline_cooldown");
    }

    private int rank(Player player, Skill skill) {
        PlayerProfile profile = profiles.get(player.getUniqueId());
        if (profile == null || profile.profession != Profession.MINER || plugin.isHellraiser(player.getUniqueId()) || player.getGameMode() != GameMode.SURVIVAL || !MinerSkills.specializationAllowed(profile, skill) || !skill.meetsPrerequisite(profile)) return 0;
        return Math.max(0, Math.min(skill.maxLevel, profile.getSkillLevel(skill.id)));
    }

    private boolean underground(Player p) {
        return p.getLocation().getY() < p.getWorld().getSeaLevel() && p.getLocation().getBlock().getLightFromSky() == 0;
    }

    void start() {
        for (World world : Bukkit.getWorlds()) for (Chunk chunk : world.getLoadedChunks()) cleanChunk(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
    }

    void toggle(Player p) {
        UUID id = p.getUniqueId();
        if (enabled.remove(id)) { removeLight(id); p.sendMessage("Guiding Light disabled."); return; }
        if (rank(p, MinerSkills.GUIDING_LIGHT) == 0 || p.getFoodLevel() < 6) { p.sendMessage("You need Guiding Light and at least three drumsticks."); return; }
        enabled.add(id);
        p.sendMessage("Guiding Light enabled.");
    }

    private NamespacedKey marker(Block b) {
        return new NamespacedKey(plugin, PREFIX + (b.getX() & 15) + "_" + b.getY() + "_" + (b.getZ() & 15));
    }

    private void restore(Block b) {
        if (!b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) return;
        var data = b.getChunk().getPersistentDataContainer();
        NamespacedKey key = marker(b);
        String original = data.get(key, PersistentDataType.STRING);
        if (original == null) return;
        Material type = Material.matchMaterial(original);
        if (b.getType() == Material.LIGHT && type != null && type.isAir()) b.setType(type, false);
        data.remove(key);
    }

    private void removeLight(UUID id) {
        Block b = lights.remove(id);
        if (b != null) restore(b);
    }

    private void cleanChunk(Chunk chunk) {
        var data = chunk.getPersistentDataContainer();
        for (NamespacedKey key : new HashSet<>(data.getKeys())) {
            if (!key.getNamespace().equals(cooldown.getNamespace()) || !key.getKey().startsWith(PREFIX)) continue;
            String[] xyz = key.getKey().substring(PREFIX.length()).split("_");
            if (xyz.length != 3) continue;
            try {
                int x = Integer.parseInt(xyz[0]), y = Integer.parseInt(xyz[1]), z = Integer.parseInt(xyz[2]);
                if (x >= 0 && x < 16 && z >= 0 && z < 16 && y >= chunk.getWorld().getMinHeight() && y < chunk.getWorld().getMaxHeight()) restore(chunk.getBlock(x, y, z));
            } catch (NumberFormatException ignored) { }
        }
    }

    private boolean updateLight(Player p, int level) {
        UUID id = p.getUniqueId();
        Block previous = lights.get(id);
        Block eye = p.getEyeLocation().getBlock(), feet = p.getLocation().getBlock();
        if (previous != null && (previous.equals(eye) || previous.equals(feet)) && previous.getType() == Material.LIGHT && plugin.canBreakKingdomBlock(p, previous)) {
            if (previous.getBlockData() instanceof Light light && light.getLevel() != level) { light.setLevel(level); previous.setBlockData(light, false); }
            return true;
        }
        removeLight(id);
        for (Block target : List.of(eye, feet)) {
            if (!target.getType().isAir() || !plugin.canBreakKingdomBlock(p, target)) continue;
            var data = target.getChunk().getPersistentDataContainer();
            if (data.has(marker(target), PersistentDataType.STRING)) restore(target);
            data.set(marker(target), PersistentDataType.STRING, target.getType().name());
            Light light = (Light) Material.LIGHT.createBlockData();
            light.setLevel(level);
            target.setBlockData(light, false);
            lights.put(id, target);
            return true;
        }
        return false;
    }

    private boolean active(Player p) { return rank(p, MinerSkills.ADRENALINE) > 0 && adrenaline.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis(); }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            int light = rank(p, MinerSkills.GUIDING_LIGHT);
            if (enabled.contains(id)) {
                if (light == 0 || p.isDead() || p.getFoodLevel() < 6) { enabled.remove(id); removeLight(id); p.sendMessage("Guiding Light disabled."); }
                else if (updateLight(p, light * 5)) {
                    int ticks = lightTicks.getOrDefault(id, 0) + 5;
                    if (ticks >= (Balance.integer("miner.light-interval-seconds") * 20)) {
                        if (p.getSaturation() >= 1f) p.setSaturation(p.getSaturation() - 1f);
                        else { p.setSaturation(0); p.setFoodLevel(Math.max(0, p.getFoodLevel() - 1)); }
                        ticks -= (Balance.integer("miner.light-interval-seconds") * 20);
                    }
                    lightTicks.put(id, ticks);
                }
            }
            int rank = rank(p, MinerSkills.ADRENALINE);
            long now = System.currentTimeMillis();
            var health = p.getAttribute(Attribute.MAX_HEALTH);
            if (rank > 0 && !p.isDead() && health != null && p.getHealth() <= health.getValue() * 0.3 && !active(p) && p.getPersistentDataContainer().getOrDefault(cooldown, PersistentDataType.LONG, 0L) <= now) {
                adrenaline.put(id, now + Balance.integer("miner.adrenaline-duration-seconds") * 1000L);
                p.getPersistentDataContainer().set(cooldown, PersistentDataType.LONG, now + Balance.integer("miner.adrenaline-cooldown-seconds") * 1000L);
                p.sendMessage("Adrenaline activated!");
            }
            int agility = rank(p, MinerSkills.CAVE_AGILITY);
            double speed = (agility > 0 && underground(p) ? agility * MinerSkills.CAVE_AGILITY.bonusPerLevel : 0) + (active(p) ? rank * MinerSkills.ADRENALINE.bonusPerLevel : 0);
            if (speed > 0 && !p.isDead()) { speedApplied.add(id); stats.setTemporaryModifier(p, Stat.MOVEMENT_SPEED, "cave_explorer", speed, Duration.ofMillis(750)); }
            else if (speedApplied.remove(id)) stats.removeTemporaryModifier(p, Stat.MOVEMENT_SPEED, "cave_explorer");
            if (!active(p)) adrenaline.remove(id);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        double multiplier = 1.0;
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) multiplier *= 1 - MinerSkills.SOFT_LANDING.bonusPerLevel * rank(p, MinerSkills.SOFT_LANDING);
        if (active(p)) multiplier *= 1 - MinerSkills.SURVIVAL_INSTINCT.bonusPerLevel * rank(p, MinerSkills.SURVIVAL_INSTINCT);
        if (multiplier < 1) event.setDamage(event.getDamage() * multiplier);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void air(EntityAirChangeEvent event) {
        if (!(event.getEntity() instanceof Player p) || event.getAmount() >= p.getRemainingAir() || p.getRemainingAir() <= 0) return;
        int rank = rank(p, MinerSkills.DEEP_BREATH);
        if (rank > 0 && ThreadLocalRandom.current().nextDouble() < 1 - 1.0 / (1 + MinerSkills.DEEP_BREATH.bonusPerLevel * rank)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void exhaustion(EntityExhaustionEvent event) {
        if (!(event.getEntity() instanceof Player p) || !MOVEMENT.contains(event.getExhaustionReason().name())) return;
        if (active(p) && event.getExhaustionReason().name().equals("SPRINT")) event.setExhaustion(0);
        else { int rank = rank(p, MinerSkills.CAVE_ENDURANCE); if (rank > 0 && underground(p)) event.setExhaustion(event.getExhaustion() * (1 - (float)MinerSkills.CAVE_ENDURANCE.bonusPerLevel * rank)); }
    }

    void clear(Player p) {
        UUID id = p.getUniqueId();
        enabled.remove(id); removeLight(id); adrenaline.remove(id);
        if (speedApplied.remove(id)) stats.removeTemporaryModifier(p, Stat.MOVEMENT_SPEED, "cave_explorer");
    }
    @EventHandler public void quit(PlayerQuitEvent event) { clear(event.getPlayer()); lightTicks.remove(event.getPlayer().getUniqueId()); }
    @EventHandler public void death(PlayerDeathEvent event) { clear(event.getEntity()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void teleport(PlayerTeleportEvent event) { removeLight(event.getPlayer().getUniqueId()); }
    @EventHandler public void load(ChunkLoadEvent event) { cleanChunk(event.getChunk()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void unload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        for (UUID id : new ArrayList<>(lights.keySet())) {
            Block b = lights.get(id);
            if (b.getWorld().equals(chunk.getWorld()) && b.getX() >> 4 == chunk.getX() && b.getZ() >> 4 == chunk.getZ()) removeLight(id);
        }
        cleanChunk(chunk);
    }
    void shutdown() {
        for (UUID id : new ArrayList<>(lights.keySet())) removeLight(id);
        for (Player p : Bukkit.getOnlinePlayers()) clear(p);
        lightTicks.clear();
    }
}
