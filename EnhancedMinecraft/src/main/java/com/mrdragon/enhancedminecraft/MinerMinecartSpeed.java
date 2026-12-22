package com.mrdragon.enhancedminecraft;

import org.bukkit.Bukkit;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class MinerMinecartSpeed {
    private final StatManager stats;
    private final Map<Minecart, Double> original = new HashMap<>();

    public MinerMinecartSpeed(StatManager stats) {
        this.stats = stats;
    }

    public void tick() {
        Set<Minecart> active = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!(player.getVehicle() instanceof Minecart cart)) continue;
            if (cart.getPassengers().isEmpty() || !cart.getPassengers().getFirst().equals(player)) continue;
            double bonus = stats.getBonus(player, Stat.MINECART_SPEED);
            if (bonus <= 0) continue;
            double base = original.computeIfAbsent(cart, Minecart::getMaxSpeed);
            cart.setMaxSpeed(base * (1 + bonus));
            active.add(cart);
        }
        original.entrySet().removeIf(entry -> {
            Minecart cart = entry.getKey();
            if (active.contains(cart)) return false;
            if (cart.isValid()) cart.setMaxSpeed(entry.getValue());
            return true;
        });
    }

    public void shutdown() {
        original.forEach((cart, speed) -> {
            if (cart.isValid()) cart.setMaxSpeed(speed);
        });
        original.clear();
    }
}
