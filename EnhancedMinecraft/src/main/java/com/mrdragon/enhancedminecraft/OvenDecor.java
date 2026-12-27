
package com.mrdragon.enhancedminecraft;

import java.util.*;
import java.util.function.Predicate;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;
import org.joml.Quaternionf;

final class OvenDecor implements Listener {
    private final EnhancedMinecraft plugin;
    private final Predicate<Block> oven;
    private final Predicate<Block> baking;
    private final NamespacedKey key;
    private final Map<Location, List<Entity>> models = new HashMap<>();

    OvenDecor(EnhancedMinecraft plugin, Predicate<Block> oven, Predicate<Block> baking) {
        this.plugin = plugin;
        this.oven = oven;
        this.baking = baking;
        key = new NamespacedKey(plugin, "oven_decoration");

        Bukkit.getScheduler().runTask(plugin, () -> {
            for (World w : Bukkit.getWorlds())
                for (Chunk c : w.getLoadedChunks())
                    load(c);
        });

        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Location l : List.copyOf(models.keySet()))
                if (!l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)
                        || !oven.test(l.getBlock()))
                    removeAt(l);
        }, 100L, 100L);

        Bukkit.getScheduler().runTaskTimer(plugin, this::smoke, 10L, 10L);
    }

    private String id(Block b) {
        return b.getX() + ":" + b.getY() + ":" + b.getZ();
    }

    private void tag(Entity e, Block b) {
        e.setPersistent(false);
        e.setInvulnerable(true);
        e.getPersistentDataContainer().set(key, PersistentDataType.STRING, id(b));
    }

    private Vector3f chimney(Block b) {
        BlockFace facing = ((Directional) b.getBlockData()).getFacing();

        return new Vector3f(
                .5f - facing.getModX() * .34f - facing.getModZ() * .25f,
                1f,
                .5f - facing.getModZ() * .34f + facing.getModX() * .25f
        );
    }

    private void smoke() {
        for (Location l : List.copyOf(models.keySet())) {
            if (!l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4))
                continue;

            Block b = l.getBlock();

            if (!oven.test(b) || !b.getRelative(BlockFace.UP).getType().isAir())
                continue;

            boolean hot = baking.test(b);

            if (!hot && java.util.concurrent.ThreadLocalRandom.current().nextInt(4) != 0)
                continue;

            Vector3f c = chimney(b);

            b.getWorld().spawnParticle(
                    Particle.SMOKE,
                    l.clone().add(c.x, 1.49, c.z),
                    hot ? 3 : 1,
                    .035, .035, .035, .015
            );
        }
    }

    void refresh(Block b) {
        remove(b);

        if (!oven.test(b))
            return;

        List<Entity> parts = new ArrayList<>();
        models.put(b.getLocation(), parts);

        if (b.getRelative(BlockFace.UP).getType().isAir()) {
            Vector3f c = chimney(b);

            Location chimneyLocation = b.getLocation().add(
                    c.x - .105f,
                    1.015,
                    c.z - .105f
            );

            parts.add(b.getWorld().spawn(chimneyLocation, BlockDisplay.class, d -> {
                tag(d, b);
                d.setBlock(Material.STONE_BRICKS.createBlockData());
                d.setBrightness(null);

                d.setTransformation(new Transformation(
                        new Vector3f(),
                        new Quaternionf(),
                        new Vector3f(.21f, .43f, .21f),
                        new Quaternionf()
                ));
            }));

            parts.add(b.getWorld().spawn(
                    b.getLocation().add(
                            .5 + ((Directional) b.getBlockData()).getFacing().getModX() * .15,
                            1.045,
                            .5 + ((Directional) b.getBlockData()).getFacing().getModZ() * .15
                    ),
                    ItemDisplay.class,
                    d -> {
                        tag(d, b);
                        d.setItemStack(new ItemStack(Material.PUMPKIN_PIE));

                        d.setTransformation(new Transformation(
                                new Vector3f(),
                                new Quaternionf()
                                        .rotateY((float) Math.PI)
                                        .rotateX((float) Math.PI / 2),
                                new Vector3f(.60f, .60f, .60f),
                                new Quaternionf()
                        ));
                    }
            ));
        }
    }

    private void removeAt(Location l) {
        List<Entity> parts = models.remove(l);

        if (parts != null)
            for (Entity e : parts)
                e.remove();
    }

    void remove(Block b) {
        removeAt(b.getLocation());
    }

    private void load(Chunk c) {
        if (!c.isLoaded())
            return;

        for (Entity e : c.getEntities())
            if (e.getPersistentDataContainer().has(key, PersistentDataType.STRING))
                e.remove();

        for (BlockState s : c.getTileEntities())
            if (oven.test(s.getBlock()))
                refresh(s.getBlock());
    }

    @EventHandler
    public void load(ChunkLoadEvent e) {
        Chunk c = e.getChunk();
        Bukkit.getScheduler().runTask(plugin, () -> load(c));
    }

    @EventHandler
    public void unload(ChunkUnloadEvent e) {
        Chunk c = e.getChunk();

        for (Location l : List.copyOf(models.keySet()))
            if (l.getWorld().equals(c.getWorld())
                    && (l.getBlockX() >> 4) == c.getX()
                    && (l.getBlockZ() >> 4) == c.getZ())
                removeAt(l);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void explode(EntityExplodeEvent e) {
        for (Block b : e.blockList())
            if (oven.test(b))
                remove(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void explode(BlockExplodeEvent e) {
        for (Block b : e.blockList())
            if (oven.test(b))
                remove(b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void abovePlace(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced().getRelative(BlockFace.DOWN);

        if (oven.test(b))
            Bukkit.getScheduler().runTask(plugin, () -> refresh(b));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void aboveBreak(BlockBreakEvent e) {
        Block b = e.getBlock().getRelative(BlockFace.DOWN);

        if (oven.test(b))
            Bukkit.getScheduler().runTask(plugin, () -> refresh(b));
    }

    void shutdown() {
        for (Location l : List.copyOf(models.keySet()))
            removeAt(l);
    }
}
