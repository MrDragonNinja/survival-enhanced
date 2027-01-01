package com.mrdragon.enhancedminecraft;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.ConfigurationSection;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.Map;
import java.util.ArrayList;

final class KingdomStorage {
    private final File file;
    KingdomStorage(File file) { this.file = file; }

    void load(KingdomManager manager) throws Exception {
        if (!file.exists()) return;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        ConfigurationSection root = yaml.getConfigurationSection("kingdoms");
        if (root == null) throw new IllegalArgumentException("Missing kingdoms section");
        ConfigurationSection locks = yaml.getConfigurationSection("creation-locks");
        if(yaml.contains("creation-locks") && locks==null) throw new IllegalArgumentException("Invalid creation locks");
        if(locks!=null) for(String id:locks.getKeys(false)) {
            if(!locks.isLong(id)&&!locks.isInt(id)) throw new IllegalArgumentException("Invalid creation lock "+id);
            manager.setLock(UUID.fromString(id),locks.getLong(id));
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            UUID king = UUID.fromString(key);
            if (section == null || section.getString("name") == null || !section.isList("members") || !section.isList("claims")) throw new IllegalArgumentException("Invalid kingdom " + key);
            Kingdom kingdom = manager.createKingdom(section.getString("name"), king);
            if (kingdom == null) throw new IllegalArgumentException("Duplicate king " + key);
            kingdom.setTag(section.getString("tag"));
            kingdom.setColor(section.getString("color", "white"));
            kingdom.restoreActivity(section.getStringList("activity"));
            for(KingdomUpgrade upgrade:KingdomUpgrade.values()) {
                String path="upgrades."+upgrade.key();
                kingdom.upgradeRanks.put(upgrade,Math.max(0,Math.min(upgrade.max,section.getInt(path+".rank"))));
                kingdom.upgradeStarted.put(upgrade,Math.max(0,section.getLong(path+".started")));
                int[] progress=kingdom.contributions(upgrade);
                for(int i=0;i<progress.length;i++) progress[i]=Math.max(0,section.getInt(path+".contributions."+i));
            }
            for(int i=0;i<3;i++) {
                kingdom.treasury.balance[i]=Math.max(0,section.getLong("treasury.balance."+i));
                kingdom.treasury.debt[i]=Math.max(0,section.getDouble("treasury.debt."+i));
                kingdom.treasury.accrued[i]=Math.max(0,section.getDouble("treasury.accrued."+i));
            }
            kingdom.treasury.elapsed=Math.max(0,section.getDouble("treasury.elapsed"));
            kingdom.treasury.overdue=Math.max(0,section.getDouble("treasury.overdue"));
            for (String member : section.getStringList("members")) {
                UUID id = UUID.fromString(member);
                if (!id.equals(king) && !manager.addMember(kingdom, id)) throw new IllegalArgumentException("Duplicate member " + member);
            }
            for (Map<?, ?> row : section.getMapList("roles")) {
                String role = (String) row.get("name");
                if (!"Citizen".equals(role) && !kingdom.createRole(role)) throw new IllegalArgumentException("Invalid role " + role);
                if (!(row.get("permissions") instanceof java.util.List<?> values)) throw new IllegalArgumentException("Invalid permissions");
                for (KingdomPermission permission : KingdomPermission.values()) kingdom.setPermission(role, permission, values.contains(permission.name()));
            }
            ConfigurationSection assignments = section.getConfigurationSection("assignments");
            if (assignments != null) for (String member : assignments.getKeys(false)) {
                if (!kingdom.assignRole(UUID.fromString(member), assignments.getString(member))) throw new IllegalArgumentException("Invalid role assignment");
            }
            for (Map<?, ?> claim : section.getMapList("claims")) {
                if (!(claim.get("world") instanceof String world) || !(claim.get("x") instanceof Integer x) || !(claim.get("z") instanceof Integer z) || manager.getKingdomAtChunk(world,x,z) != null) throw new IllegalArgumentException("Invalid claim");
                kingdom.getClaims().add(new KingdomClaim(world,x,z));
            }
        }
    }

    void save(KingdomManager manager) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        ConfigurationSection root = yaml.createSection("kingdoms");
        ConfigurationSection locks = yaml.createSection("creation-locks");
        manager.activeLocks().forEach((id,until)->locks.set(id.toString(),until));
        for (Kingdom kingdom : manager.getKingdoms()) {
            ConfigurationSection section = root.createSection(kingdom.getKing().toString());
            section.set("name", kingdom.getName());
            section.set("tag", kingdom.getTag());
            section.set("color", kingdom.getColor());
            section.set("activity", kingdom.activity());
            for(KingdomUpgrade upgrade:KingdomUpgrade.values()) {
                String path="upgrades."+upgrade.key();
                section.set(path+".rank",kingdom.upgradeRank(upgrade));
                section.set(path+".started",kingdom.upgradeStarted.getOrDefault(upgrade,0L));
                int[] progress=kingdom.contributions(upgrade);
                for(int i=0;i<progress.length;i++) section.set(path+".contributions."+i,progress[i]);
            }
            for(int i=0;i<3;i++) {
                section.set("treasury.balance."+i,kingdom.treasury.balance[i]);
                section.set("treasury.debt."+i,kingdom.treasury.debt[i]);
                section.set("treasury.accrued."+i,kingdom.treasury.accrued[i]);
            }
            section.set("treasury.elapsed",kingdom.treasury.elapsed);
            section.set("treasury.overdue",kingdom.treasury.overdue);
            section.set("members", kingdom.getMembers().stream().map(UUID::toString).toList());
            var roles = new ArrayList<Map<String,Object>>();
            for (String role : kingdom.roleNames()) roles.add(Map.of("name",role,"permissions",kingdom.permissions(role).stream().map(Enum::name).sorted().toList()));
            section.set("roles", roles);
            var assignments = section.createSection("assignments");
            kingdom.copyAssignments().forEach((id, role) -> assignments.set(id.toString(), role));
            var claims = new ArrayList<Map<String,Object>>();
            for (KingdomClaim claim : kingdom.getClaims()) claims.add(Map.of("world",claim.getWorld(),"x",claim.getX(),"z",claim.getZ()));
            section.set("claims",claims);
        }
        SafeYaml.save(yaml,file);
    }
}
