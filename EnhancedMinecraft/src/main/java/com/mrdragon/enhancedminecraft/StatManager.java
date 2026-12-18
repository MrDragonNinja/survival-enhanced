package com.mrdragon.enhancedminecraft;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class StatManager {
    private final Map<UUID, PlayerProfile> profiles;
    private final NamespacedKey miningSpeedKey;


    private final Map<UUID, Map<ModifierKey, TemporaryModifier>> temporary = new HashMap<>();
    private record ModifierKey(String source, Stat stat) {}
    private record TemporaryModifier(double amount, long expiresAt) {}

    public StatManager(JavaPlugin plugin, Map<UUID, PlayerProfile> profiles) {
        this.profiles = profiles;
        miningSpeedKey = new NamespacedKey(plugin, "mining_speed_bonus");
    }

    public double getBonus(Player player, Stat stat) {
        double total = getSkillBonus(profiles.get(player.getUniqueId()), stat);
        Map<ModifierKey, TemporaryModifier> modifiers = temporary.get(player.getUniqueId());
        if (modifiers != null) {
            long now = System.currentTimeMillis();
            for (var entry : modifiers.entrySet()) {
                if (entry.getKey().stat() == stat && entry.getValue().expiresAt() > now) {
                    total += entry.getValue().amount();
                }
            }
        }
        return switch (stat) {
            case MINING_SPEED -> Math.max(-0.95, total);
            case MINING_FORTUNE -> Math.max(0.0, Math.min(1.0, total));
        };
    }

    static double getSkillBonus(PlayerProfile profile, Stat stat) {
        if (profile == null) return 0;
        List<Skill> skills = switch (profile.profession) {
            case MINER -> MinerSkills.ALL;
            default -> List.of();
        };
        double total = 0;
        for (Skill skill : skills) {
            if (skill.stat == stat && skill.meetsPrerequisite(profile)) {
                int rank = Math.max(0, Math.min(skill.maxLevel, profile.getSkillLevel(skill.id)));
                total += rank * skill.bonusPerLevel;
            }
        }
        return total;
    }

    public void setTemporaryModifier(Player player, Stat stat, String source,
                                     double amount, Duration duration) {
        if (source == null || source.isBlank() || !Double.isFinite(amount)
                || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException("Invalid temporary modifier");
        }
        long expiresAt = Math.addExact(System.currentTimeMillis(), duration.toMillis());
        temporary.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>())
                .put(new ModifierKey(source, stat), new TemporaryModifier(amount, expiresAt));
        refresh(player);
    }

    public void removeTemporaryModifier(Player player, Stat stat, String source) {
        Map<ModifierKey, TemporaryModifier> modifiers = temporary.get(player.getUniqueId());
        if (modifiers != null) {
            modifiers.remove(new ModifierKey(source, stat));
            if (modifiers.isEmpty()) temporary.remove(player.getUniqueId());
        }
        refresh(player);
    }

    public void pruneExpiredModifiers() {
        long now = System.currentTimeMillis();
        temporary.values().removeIf(modifiers -> {
            modifiers.values().removeIf(modifier -> modifier.expiresAt() <= now);
            return modifiers.isEmpty();
        });
    }

    public void refresh(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attribute == null) return;
        double bonus = getBonus(player, Stat.MINING_SPEED);
        AttributeModifier existing = attribute.getModifier(miningSpeedKey);
        if (existing != null && Double.compare(existing.getAmount(), bonus) == 0) return;
        if (existing != null) attribute.removeModifier(existing);
        if (bonus != 0) {
            attribute.addTransientModifier(new AttributeModifier(
                    miningSpeedKey, bonus, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    public void clearCharacterModifiers(Player player) {
        temporary.remove(player.getUniqueId());
        clearAppliedModifiers(player);
    }

    public void clearAppliedModifiers(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attribute == null) return;
        AttributeModifier existing = attribute.getModifier(miningSpeedKey);
        if (existing != null) attribute.removeModifier(existing);
    }
}
