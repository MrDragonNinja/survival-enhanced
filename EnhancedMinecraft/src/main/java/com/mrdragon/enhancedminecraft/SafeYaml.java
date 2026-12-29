package com.mrdragon.enhancedminecraft;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import org.bukkit.configuration.file.YamlConfiguration;

final class SafeYaml {
    static void save(YamlConfiguration yaml, File file) throws IOException {
        Path target=file.toPath();
        byte[] bytes=yaml.saveToString().getBytes(StandardCharsets.UTF_8);
        Files.createDirectories(target.getParent());
        if(Files.exists(target)&&Arrays.equals(bytes,Files.readAllBytes(target)))return;
        Path temp=Files.createTempFile(target.getParent(),file.getName()+"-",".tmp");
        try {
            try(var out=new FileOutputStream(temp.toFile())) {out.write(bytes);out.getFD().sync();}
            Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(temp);}
    }
}
