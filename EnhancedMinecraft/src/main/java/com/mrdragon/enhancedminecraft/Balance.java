package com.mrdragon.enhancedminecraft;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

final class Balance {
    private static final YamlConfiguration defaults = defaults();
    private static Map<String,Double> values;
    private static int[] combat;
    private static final double[] shares = {0, .05, .17, .36, .64, 1};
    static { configure(defaults); }

    private static YamlConfiguration defaults() {
        try (var stream = Balance.class.getResourceAsStream("/config.yml")) {
            var yaml = new YamlConfiguration();
            yaml.load(new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8));
            return yaml;
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load bundled balance settings", e);
        }
    }

    static void configure(ConfigurationSection config) {
        var next = new HashMap<String,Double>();
        var schema = defaults.getConfigurationSection("balance");
        for (String key : schema.getKeys(true)) {
            String path = "balance." + key;
            if (schema.isConfigurationSection(key)) {
                if (config.contains(path) && !config.isConfigurationSection(path)) throw new IllegalArgumentException(path);
                continue;
            }
            if (key.equals("combat.thresholds")) continue;
            Object raw = config.get(path, schema.get(key));
            if (!(raw instanceof Number number)) throw new IllegalArgumentException(path);
            double value = number.doubleValue();
            boolean total = key.startsWith("total-xp.");
            boolean integral = total || key.endsWith("-seconds") || key.endsWith("-cap") ||
                    key.contains(".first-") || key.endsWith("batch-size") || key.contains(".craft.") ||
                    key.matches("blacksmith.forge-.*-xp");
            double min = total ? 1000 : key.endsWith("-seconds") || key.endsWith("batch-size") ? 1 : 0;
            double max = total ? 100000000 : key.endsWith("-percent") ? 100 :
                    key.endsWith("-seconds") ? 86400 : key.endsWith("-multiplier") ? 10 : 10000;
            if (key.endsWith("per-rank-percent")) max = 100.0 / 3;
            if (!Double.isFinite(value) || value < min || value > max || integral && value != Math.rint(value))
                throw new IllegalArgumentException("Invalid " + path + " (" + min + " to " + max + ")");
            next.put(key,value);
        }
        if (next.get("miner.excavate-min-cooldown-seconds") > next.get("miner.excavate-cooldown-seconds"))
            throw new IllegalArgumentException("Excavate minimum cooldown exceeds base cooldown");
        if (next.get("blacksmith.repeat-later-percent") > next.get("blacksmith.repeat-second-percent"))
            throw new IllegalArgumentException("Later forge repeats cannot grant more XP than the second batch");
        int[] thresholds = thresholds(config.get("balance.combat.thresholds",schema.get("combat.thresholds")));
        values = Map.copyOf(next);
        combat = thresholds;
    }

    static double get(String path) { return values.get(path); }
    static int integer(String path) { return values.get(path).intValue(); }
    static double percent(String path) { return get(path) / 100; }
    static String text(String path) { return format(get(path)); }
    static String format(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    static int excavateSeconds(int rank) {
        int base = integer("miner.excavate-cooldown-seconds");
        return base - (int)Math.round((base - integer("miner.excavate-min-cooldown-seconds")) * rank / 5.0);
    }

    static int required(Profession profession, int level) {
        if (profession == Profession.WARRIOR) return (level + 2) * 50;
        int total = integer("total-xp." + profession.name().toLowerCase(Locale.ROOT));
        int levels = PlayerProfile.maxLevel(profession);
        return cumulative(level + 1, levels, total) - cumulative(level, levels, total);
    }

    private static int cumulative(int level, int levels, int total) {
        if (level >= levels) return total;
        double point = 5.0 * level / levels;
        int segment = (int)point;
        double fraction = point - segment;
        double slope = shares[segment+1] - shares[segment];
        double share = shares[segment] + fraction * slope - .035 * fraction * (1 - fraction);
        return (int)Math.round(total * share);
    }

    static int previousRequirement(Profession profession, int level, int version) {
        if (profession == Profession.WARRIOR || version == 0) return (level + 2) * 50;
        if (profession == Profession.FARMER) return (level + 2) * 25;
        if (profession == Profession.MINER) return (level + 2) * (version == 1 ? 28 : 100);
        if (version == 1) return (level + 2) * 40;
        return (int)Math.round(15000.0 * (level+1)*(level+4)/270) - (int)Math.round(15000.0 * level*(level+3)/270);
    }

    static void restoreXp(PlayerProfile profile, int previous) {
        if (profile.level >= profile.maxLevel()) {
            profile.xp = 0;
            profile.farmerXpHundredths = 0;
            return;
        }
        if (previous <= 0 || previous > 100000000) throw new IllegalArgumentException("Invalid saved XP requirement");
        int current = profile.calculateRequiredXP();
        if (previous == current) return;
        int scale = profile.profession == Profession.FARMER ? 100 : 1;
        long units = (long)profile.xp * scale + (scale == 100 ? profile.farmerXpHundredths : 0);
        long progress = Math.min(units, (long)previous * scale - 1);
        long converted = Math.min((long)current * scale - 1, Math.round(progress * (double)current / previous));
        profile.xp = (int)(converted / scale);
        profile.farmerXpHundredths = (int)(converted % scale);
    }

    static int[] combatCurve() { return combat.clone(); }
    static int[] thresholds(Object input) {
        if (!(input instanceof List<?> list) || list.size()!=5) throw new IllegalArgumentException("Expected five combat thresholds");
        int[] result = new int[6];
        for (int i=1;i<=5;i++) {
            if (!(list.get(i-1) instanceof Number n) || n.doubleValue()!=n.intValue() ||
                    n.intValue()<=result[i-1]/10 || n.intValue()>100000000)
                throw new IllegalArgumentException("Combat thresholds must increase in whole XP");
            result[i] = n.intValue()*10;
        }
        return result;
    }

    static int combatProgress(int xp, int[] old) {
        if (xp <= 0) return 0;
        int level = 0;
        while (level < 5 && xp >= old[level+1]) level++;
        if (level == 5) return combat[5];
        double progress = (xp-old[level]) / (double)(old[level+1]-old[level]);
        return Math.min(combat[level+1]-1, combat[level] + (int)Math.round(progress*(combat[level+1]-combat[level])));
    }
}
