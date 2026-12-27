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
    private final EnhancedMinecraft plugin;
    private final Map<Stat, NamespacedKey> keys = new java.util.EnumMap<>(Stat.class);


    private final Map<UUID, Map<ModifierKey, TemporaryModifier>> temporary = new HashMap<>();
    private record ModifierKey(String source, Stat stat) {}
    private record TemporaryModifier(double amount, long expiresAt) {}

    public StatManager(JavaPlugin plugin, Map<UUID, PlayerProfile> profiles) {
        this.profiles = profiles;
        this.plugin = (EnhancedMinecraft) plugin;
        for (Stat stat : Stat.values()) keys.put(stat, new NamespacedKey(plugin, stat.name().toLowerCase(java.util.Locale.ROOT) + "_bonus"));
    }

    public double getBonus(Player player, Stat stat) {
        if (plugin.isHellraiser(player.getUniqueId())) return stat == Stat.MAX_HEALTH ? 20 : 0;
        PlayerProfile profile = profiles.get(player.getUniqueId());
        double total = getSkillBonus(profile, stat);
        if (profile != null && profile.traitsConfirmed) {
            for (String id : profile.traits) {
                Trait trait = Traits.find(id);
                if (trait != null && trait.stat() == stat) total += trait.bonus();
            }
        }
        Map<ModifierKey, TemporaryModifier> modifiers = temporary.get(player.getUniqueId());
        if (modifiers != null) {
            long now = System.currentTimeMillis();
            for (var entry : modifiers.entrySet()) {
                if (entry.getKey().stat() == stat && entry.getValue().expiresAt() > now) {
                    total += entry.getValue().amount();
                }
            }
        }
        if (stat == Stat.XP_GAIN && profile != null) total += 0.03 * plugin.kingdomRank(player, KingdomUpgrade.ACADEMY, false);
        if (stat == Stat.MOVEMENT_SPEED && plugin.hasTrait(player, "heavy_armor_aversion") && wearsHeavyArmor(player)) {
            total = (1 + total) * 0.90 - 1;
        }
        return switch (stat) {
            case MINING_SPEED, ORE_MINING_SPEED, MOVEMENT_SPEED, ATTACK_DAMAGE, XP_GAIN -> Math.max(-0.95, total);
            case MINING_FORTUNE, TRIPLE_ORE_CHANCE, QUADRUPLE_ORE_CHANCE, LAVA_RESISTANCE, PICKAXE_DURABILITY -> Math.max(0.0, Math.min(1.0, total));
            case MAX_HEALTH -> Math.max(-18, total);
        };
    }

    private boolean wearsHeavyArmor(Player player) {
        int pieces = 0;
        for (var armor : player.getInventory().getArmorContents()) {
            if (armor == null) continue;
            String material = armor.getType().name();
            if (material.startsWith("IRON_") || material.startsWith("DIAMOND_") || material.startsWith("NETHERITE_")) pieces++;
        }
        return pieces >= 3;
    }

    public String displayBonus(Player player, Stat stat) {
        double bonus=getBonus(player,stat);
        if(Math.abs(bonus)<1e-9) return "";
        String label=switch(stat) {
            case MINING_SPEED -> "Mining speed bonus";
            case ORE_MINING_SPEED -> "Ore mining speed";
            case PICKAXE_DURABILITY -> "Pickaxe durability saving";
            case MINING_FORTUNE -> "Mining fortune";
            case TRIPLE_ORE_CHANCE -> "Triple ore chance";
            case QUADRUPLE_ORE_CHANCE -> "Quadruple ore chance";
            case LAVA_RESISTANCE -> "Lava resistance";
            case MOVEMENT_SPEED -> "Movement speed";
            case ATTACK_DAMAGE -> "Attack damage";
            case XP_GAIN -> "XP gain bonus";
            case MAX_HEALTH -> "Maximum health (hearts)";
        };
        String value=String.format(java.util.Locale.ROOT,stat==Stat.MAX_HEALTH?"%+.1f":"%+.1f%%",stat==Stat.MAX_HEALTH?bonus/2:bonus*100);
        return "<gray>"+label+": "+(bonus>0?"<green>":"<red>")+value;
    }

    static double getSkillBonus(PlayerProfile profile, Stat stat) {
        if (profile == null) return 0;
        List<Skill> skills = switch (profile.profession) {
            case MINER -> MinerSkills.ALL;
            default -> List.of();
        };
        double total = 0;
        for (Skill skill : skills) {
            if (skill.stat == stat && skill.meetsPrerequisite(profile) && MinerSkills.specializationAllowed(profile, skill)) {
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
        apply(player, Stat.MINING_SPEED, Attribute.BLOCK_BREAK_SPEED);
        apply(player, Stat.MOVEMENT_SPEED, Attribute.MOVEMENT_SPEED);
        apply(player, Stat.ATTACK_DAMAGE, Attribute.ATTACK_DAMAGE);
        apply(player, Stat.MAX_HEALTH, Attribute.MAX_HEALTH);
        refreshOreSpeed(player);
        clampHealth(player);
    }

    public void refreshOreSpeed(Player player) {
        double bonus = getBonus(player, Stat.ORE_MINING_SPEED);
        if (bonus > 0 && player.getInventory().getItemInMainHand().getType().name().endsWith("_PICKAXE")) {
            AttributeInstance reach = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
            int distance = (int) Math.ceil(reach == null ? 5 : reach.getValue());
            org.bukkit.block.Block target = player.getTargetBlockExact(Math.max(1, Math.min(64, distance)));
            if (target == null || !PlayerListener.isOre(target.getType())) bonus = 0;
        } else bonus = 0;
        applyBonus(player, Stat.ORE_MINING_SPEED, Attribute.BLOCK_BREAK_SPEED, bonus);
    }

    private void apply(Player player, Stat stat, Attribute type) {
        applyBonus(player, stat, type, getBonus(player, stat));
    }

    private void applyBonus(Player player, Stat stat, Attribute type, double bonus) {
        AttributeInstance attribute = player.getAttribute(type);
        if (attribute == null) return;
        NamespacedKey key = keys.get(stat);
        AttributeModifier existing = attribute.getModifier(key);
        if (existing != null && Double.compare(existing.getAmount(), bonus) == 0) return;
        if (existing != null) attribute.removeModifier(existing);
        if (bonus != 0) attribute.addTransientModifier(new AttributeModifier(key, bonus,
                stat == Stat.MAX_HEALTH ? AttributeModifier.Operation.ADD_NUMBER : (stat == Stat.MINING_SPEED || stat == Stat.ORE_MINING_SPEED ? AttributeModifier.Operation.ADD_SCALAR : AttributeModifier.Operation.MULTIPLY_SCALAR_1)));
    }

    private void clampHealth(Player player) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health != null && player.getHealth() > health.getValue()) player.setHealth(health.getValue());
    }

    public void clearCharacterModifiers(Player player) {
        temporary.remove(player.getUniqueId());
        clearAppliedModifiers(player);
    }

    public void clearAppliedModifiers(Player player) {
        clear(player, Stat.MINING_SPEED, Attribute.BLOCK_BREAK_SPEED);
        clear(player, Stat.ORE_MINING_SPEED, Attribute.BLOCK_BREAK_SPEED);
        clear(player, Stat.MOVEMENT_SPEED, Attribute.MOVEMENT_SPEED);
        clear(player, Stat.ATTACK_DAMAGE, Attribute.ATTACK_DAMAGE);
        clear(player, Stat.MAX_HEALTH, Attribute.MAX_HEALTH);
        clampHealth(player);
    }

    private void clear(Player player, Stat stat, Attribute type) {
        AttributeInstance attribute = player.getAttribute(type);
        if (attribute == null) return;
        AttributeModifier existing = attribute.getModifier(keys.get(stat));
        if (existing != null) attribute.removeModifier(existing);
    }
}
