package com.mrdragon.enhancedminecraft;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

final class TraitEffects implements Listener {
    private final EnhancedMinecraft plugin;
    private final NamespacedKey lastFood;
    private final NamespacedKey lastStandReady;

    TraitEffects(EnhancedMinecraft plugin) {
        this.plugin = plugin;
        lastFood = new NamespacedKey(plugin, "picky_eater_last_food");
        lastStandReady = new NamespacedKey(plugin, "last_stand_ready");
    }

    int foodRestored(Player player, ItemStack food, int restored) {
        if (!plugin.hasTrait(player, "picky_eater")
                || !food.getType().name().equals(player.getPersistentDataContainer().get(lastFood, PersistentDataType.STRING))) {
            return restored;
        }
        double reduced = restored * 0.8;
        int whole = (int) reduced;
        return whole + (ThreadLocalRandom.current().nextDouble() < reduced - whole ? 1 : 0);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void rememberFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && event.getItem() != null && plugin.hasTrait(player, "picky_eater")) {
            player.getPersistentDataContainer().set(lastFood, PersistentDataType.STRING, event.getItem().getType().name());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void ironStomach(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getCause() != EntityPotionEffectEvent.Cause.FOOD
                || event.getNewEffect() == null || !plugin.hasTrait(player, "iron_stomach")) return;
        PotionEffectType type = event.getNewEffect().getType();
        if (type.equals(PotionEffectType.HUNGER) || type.equals(PotionEffectType.POISON)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void clumsy(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && event.getEntity() instanceof Player player && plugin.hasTrait(player, "clumsy")) {
            event.setDamage(event.getDamage() * 1.35);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void lastStand(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.getHealth() < 6
                || !plugin.hasTrait(player, "last_stand")) return;
        double projectedHealth = player.getHealth() - event.getFinalDamage();
        if (projectedHealth <= 0 || projectedHealth >= 6 || !lastStandReady(player)) return;
        PlayerProfile profile = plugin.profiles.get(player.getUniqueId());
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead() || player.getHealth() >= 6
                    || plugin.profiles.get(player.getUniqueId()) != profile || !lastStandReady(player)
                    || !plugin.hasTrait(player, "last_stand")) return;
            var existing = player.getPotionEffect(PotionEffectType.RESISTANCE);
            if (existing != null && (existing.getAmplifier() > 0 || existing.isInfinite() || existing.getDuration() >= 80)) return;
            if (player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 80, 0))) {
                player.getPersistentDataContainer().set(lastStandReady, PersistentDataType.LONG, System.currentTimeMillis() + 120_000L);
            }
        });
    }

    private boolean lastStandReady(Player player) {
        return player.getPersistentDataContainer().getOrDefault(lastStandReady, PersistentDataType.LONG, 0L)
                <= System.currentTimeMillis();
    }

    void clearCharacterData(Player player) {
        var data = player.getPersistentDataContainer();
        data.remove(lastFood);
        data.remove(lastStandReady);
    }
}
