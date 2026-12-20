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
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            UUID king = UUID.fromString(key);
            if (section == null || section.getString("name") == null || !section.isList("members") || !section.isList("claims")) throw new IllegalArgumentException("Invalid kingdom " + key);
            Kingdom kingdom = manager.createKingdom(section.getString("name"), king);
            if (kingdom == null) throw new IllegalArgumentException("Duplicate king " + key);
            kingdom.setTag(section.getString("tag"));
            for (String member : section.getStringList("members")) {
                UUID id = UUID.fromString(member);
                if (!id.equals(king) && !manager.addMember(kingdom, id)) throw new IllegalArgumentException("Duplicate member " + member);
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
        for (Kingdom kingdom : manager.getKingdoms()) {
            ConfigurationSection section = root.createSection(kingdom.getKing().toString());
            section.set("name", kingdom.getName());
            section.set("tag", kingdom.getTag());
            section.set("members", kingdom.getMembers().stream().map(UUID::toString).toList());
            var claims = new ArrayList<Map<String,Object>>();
            for (KingdomClaim claim : kingdom.getClaims()) claims.add(Map.of("world",claim.getWorld(),"x",claim.getX(),"z",claim.getZ()));
            section.set("claims",claims);
        }
        Files.createDirectories(file.toPath().getParent());
        File temp = new File(file.getParentFile(), "kingdoms.yml.tmp");
        yaml.save(temp);
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
