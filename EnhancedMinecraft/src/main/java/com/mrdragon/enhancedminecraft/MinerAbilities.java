package com.mrdragon.enhancedminecraft;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.scheduler.BukkitRunnable;
import net.kyori.adventure.text.Component;

public final class MinerAbilities implements Listener {
    private final EnhancedMinecraft plugin;
    private final Map<UUID, PlayerProfile> profiles;
    private final StatManager stats;
    private Player excavator;
    private Block excavationTarget;

    boolean excavating(Player player, Block block) {
        return player.equals(excavator) && block.equals(excavationTarget);
    }

    private boolean breakTerrain(Player player, Block block) {
        excavator = player;
        excavationTarget = block;
        try {
            return player.breakBlock(block);
        } finally {
            excavator = null;
            excavationTarget = null;
        }
    }
    private NamespacedKey cooldownKey(String ability){return new NamespacedKey(plugin,"cooldown_"+ability);}
    private void setCooldown(Player p,String ability,long duration){p.getPersistentDataContainer().set(cooldownKey(ability),org.bukkit.persistence.PersistentDataType.LONG,System.currentTimeMillis()+duration);p.saveData();}
    private final Map<UUID, BlockDisplay> highlights = new HashMap<>();
    private static final List<Material> ORES = List.of(Material.COAL_ORE, Material.COPPER_ORE, Material.IRON_ORE, Material.GOLD_ORE, Material.LAPIS_ORE, Material.REDSTONE_ORE, Material.EMERALD_ORE, Material.DIAMOND_ORE);
    private static final Set<Material> TERRAIN = EnumSet.of(Material.STONE, Material.DEEPSLATE, Material.GRAVEL, Material.SAND, Material.RED_SAND);

    MinerAbilities(EnhancedMinecraft plugin, Map<UUID, PlayerProfile> profiles, StatManager stats) {
        this.plugin = plugin;
        this.profiles = profiles;
        this.stats = stats;
        var c=plugin.getConfig();
        c.addDefault("miner.abilities.eye-food-cost",1.0);
        c.addDefault("miner.abilities.excavate-food-costs",List.of(2.0,3.0,5.0,8.0));
        c.addDefault("miner.abilities.minimum-food",6);
        c.options().copyDefaults(true); plugin.saveConfig();
    }

    private int rank(Player player, Skill skill) {
        PlayerProfile p = profiles.get(player.getUniqueId());
        if (p == null || p.profession != Profession.MINER || plugin.isHellraiser(player.getUniqueId()) || !MinerSkills.specializationAllowed(p, skill) || !skill.meetsPrerequisite(p)) return 0;
        return Math.min(skill.maxLevel, p.getSkillLevel(skill.id));
    }

    private boolean ready(Player player, String cooldown) {
        long left = player.getPersistentDataContainer().getOrDefault(cooldownKey(cooldown),org.bukkit.persistence.PersistentDataType.LONG,0L) - System.currentTimeMillis();
        if (left <= 0) return true;
        player.sendMessage("Ability cooldown: " + ((left + 999) / 1000) + "s");
        return false;
    }

    private boolean pickaxe(Player player) {
        return player.getInventory().getItemInMainHand().getType().name().endsWith("_PICKAXE");
    }

    @EventHandler
    public void interact(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !p.isSneaking() || !pickaxe(p) || p.getGameMode() != GameMode.SURVIVAL) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.isCancelled()) return;
        if (rank(p, MinerSkills.EYE_FOR_ORE) > 0) {
            event.setCancelled(true);
            if (ready(p, "eye")) openEye(p);
        } else if (rank(p, MinerSkills.GUIDING_LIGHT) > 0) {
            event.setCancelled(true);
            plugin.toggleCaveLight(p);
        } else if (rank(p, MinerSkills.EXCAVATE) > 0) {
            event.setCancelled(true);
            if (ready(p, "excavate")) excavate(p);
        }
    }

    private int oreCount(Player p) {
        return switch (rank(p, MinerSkills.JEWELERS_VISION)) { case 1 -> 6; case 2 -> 7; case 3 -> 8; default -> 4; };
    }

    private static final class EyeHolder implements InventoryHolder {
        private final Inventory inventory = Bukkit.createInventory(this, 9, Component.text("Eye for Ore"));
        public Inventory getInventory() { return inventory; }
    }

    private void openEye(Player p) {
        Inventory inv = new EyeHolder().getInventory();
        for (int i = 0; i < oreCount(p); i++) inv.setItem(i, new ItemStack(ORES.get(i)));
        p.openInventory(inv);
    }

    @EventHandler
    public void click(InventoryClickEvent e) {
        Inventory inv = e.getView().getTopInventory();
        if (!(inv.getHolder() instanceof EyeHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClick() != ClickType.LEFT || e.getRawSlot() < 0 || e.getRawSlot() >= oreCount(p)) return;
        Material ore = ORES.get(e.getRawSlot());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || p.getOpenInventory().getTopInventory() != inv) return;
            p.closeInventory();
            if (rank(p, MinerSkills.EYE_FOR_ORE) > 0 && p.getGameMode() == GameMode.SURVIVAL && pickaxe(p) && ready(p, "eye")) locate(p, ore);
        });
    }

    @EventHandler
    public void drag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof EyeHolder) e.setCancelled(true);
    }

    private boolean enoughFood(Player p) {
        if(p.getFoodLevel() >= Math.max(1,Math.min(20,plugin.getConfig().getInt("miner.abilities.minimum-food",6)))) return true;
        p.sendMessage("You are too hungry to use this ability."); return false;
    }

    private void charge(Player p, double points) {
        if(!Double.isFinite(points)||points<=0)return;
        p.setExhaustion(p.getExhaustion()+(float)(points*4));
    }

    private void locate(Player p, Material ore) {
        if(!enoughFood(p))return;
        Location origin = p.getLocation();
        World world = p.getWorld();
        Material deep = Material.getMaterial("DEEPSLATE_" + ore.name());
        Block best = null;
        double distance = 16 * 16 + 0.0001;
        for (int x = origin.getBlockX() - 16; x <= origin.getBlockX() + 16; x++) {
            for (int z = origin.getBlockZ() - 16; z <= origin.getBlockZ() + 16; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = Math.max(world.getMinHeight(), origin.getBlockY() - 16); y <= Math.min(world.getMaxHeight() - 1, origin.getBlockY() + 16); y++) {
                    double d = origin.distanceSquared(new Location(world, x + .5, y + .5, z + .5));
                    if (d >= distance) continue;
                    Block b = world.getBlockAt(x, y, z);
                    if (b.getType() == ore || b.getType() == deep) { best = b; distance = d; }
                }
            }
        }
        setCooldown(p,"eye",Balance.integer("miner.eye-cooldown-seconds") * 1000L);
        if (best == null) { p.sendMessage("No matching ore within 16 blocks."); return; }
        charge(p,plugin.getConfig().getDouble("miner.abilities.eye-food-cost",1.0));
        Block target = best;
        BlockDisplay previous = highlights.remove(p.getUniqueId());
        if (previous != null) previous.remove();
        BlockDisplay display = world.spawn(target.getLocation(), BlockDisplay.class, d -> {
            d.setBlock(target.getBlockData());
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.AQUA);
        });
        highlights.put(p.getUniqueId(), display);
        p.showEntity(plugin, display);
        p.sendMessage("Ore located!");
        new BukkitRunnable() {
            int ticks;
            public void run() {
                if (++ticks >= 10 || !p.isOnline() || p.getWorld() != world || !world.isChunkLoaded(target.getX() >> 4, target.getZ() >> 4) || rank(p, MinerSkills.EYE_FOR_ORE) == 0 || target.getType() != ore && target.getType() != deep) {
                    display.remove(); highlights.remove(p.getUniqueId(), display); cancel();
                }
            }
        }.runTaskTimer(plugin, 10L, 10L);
    }

    private void excavate(Player p) {
        if(!enoughFood(p))return;
        Block center = p.getTargetBlockExact(5);
        if (center == null || !eligible(center)) { p.sendMessage("Look at a mineable terrain block first."); return; }
        if (!plugin.canBreakKingdomBlock(p, center)) { p.sendMessage("You cannot excavate protected territory."); return; }
        int radius = 1 + rank(p, MinerSkills.EXCAVATE_LARGER);
        int volume=(2*radius+1)*(2*radius+1)*(2*radius+1);
        List<Double> costs=plugin.getConfig().getDoubleList("miner.abilities.excavate-food-costs");
        double fullCost=costs.size()>=4?costs.get(Math.min(3,radius-1)):new double[]{2,3,5,8}[Math.min(3,radius-1)];
        double perBlock=fullCost/volume;
        int cooldown = Balance.excavateSeconds(rank(p, MinerSkills.EXCAVATE_FASTER));
        setCooldown(p,"excavate",cooldown*1000L);
        List<Block> blocks = new ArrayList<>();
        World w = center.getWorld();
        for (int x = -radius; x <= radius; x++) for (int y = -radius; y <= radius; y++) for (int z = -radius; z <= radius; z++) {
            int bx = center.getX() + x, by = center.getY() + y, bz = center.getZ() + z;
            if (by >= w.getMinHeight() && by < w.getMaxHeight() && w.isChunkLoaded(bx >> 4, bz >> 4)) blocks.add(w.getBlockAt(bx, by, bz));
        }
        blocks.sort(Comparator.comparingDouble(b -> b.getLocation().distanceSquared(center.getLocation())));
        int slot = p.getInventory().getHeldItemSlot();
        Material tool = p.getInventory().getItemInMainHand().getType();
        new BukkitRunnable() {
            int index;
            double pendingCost;
            public void run() {
                if (!p.isOnline() || p.getWorld() != w || p.getGameMode() != GameMode.SURVIVAL || rank(p, MinerSkills.EXCAVATE) == 0 || p.getLocation().distanceSquared(center.getLocation()) > 144 || p.getInventory().getHeldItemSlot() != slot || p.getInventory().getItemInMainHand().getType() != tool) { cancel(); return; }
                for (int count = 0; count < 24 && index < blocks.size(); count++) {
                    Block b = blocks.get(index++);
                    if (p.getInventory().getItemInMainHand().getType() != tool) { charge(p,pendingCost); cancel(); return; }
                    if (w.isChunkLoaded(b.getX() >> 4, b.getZ() >> 4) && eligible(b) && plugin.canBreakKingdomBlock(p, b) && (!PlayerListener.isOre(b.getType()) || b.isPreferredTool(p.getInventory().getItemInMainHand()))) { if(breakTerrain(p,b)) pendingCost+=perBlock; }
                }
                charge(p,pendingCost); pendingCost=0;
                if (index >= blocks.size()) cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private boolean eligible(Block b) { return TERRAIN.contains(b.getType()) || PlayerListener.isOre(b.getType()); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void lava(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && event.getCause() == EntityDamageEvent.DamageCause.LAVA) event.setDamage(event.getDamage() * (1 - stats.getBonus(p, Stat.LAVA_RESISTANCE)));
    }

    void shutdown() { highlights.values().forEach(BlockDisplay::remove); highlights.clear(); }
}
