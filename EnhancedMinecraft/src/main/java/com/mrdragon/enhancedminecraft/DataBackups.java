package com.mrdragon.enhancedminecraft;

import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.*;

final class DataBackups {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);
    private final Path source, directory;

    DataBackups(Path source) {
        this.source = source;
        this.directory = source.resolve("backups");
    }

    Path create(String kind) throws IOException {
        Files.createDirectories(directory);
        String name = kind + "-" + STAMP.format(Instant.now()) + "-" + UUID.randomUUID().toString().substring(0,8) + ".zip";
        Path target = directory.resolve(name);
        Path temp = Files.createTempFile(directory, "snapshot-", ".tmp");
        try {
            try (var raw = new java.io.FileOutputStream(temp.toFile()); var zip = new ZipOutputStream(raw)) {
                try (var stream = Files.list(source)) {
                    for (Path file : stream.sorted().toList()) {
                        String filename = file.getFileName().toString();
                        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || !(filename.endsWith(".yml") || filename.endsWith(".yaml") || filename.endsWith(".properties") || filename.endsWith(".json"))) continue;
                        zip.putNextEntry(new ZipEntry(filename));
                        Files.copy(file, zip);
                        zip.closeEntry();
                    }
                }
                zip.finish();
                zip.flush();
                raw.getFD().sync();
            }
            try (var zip = new ZipFile(temp.toFile())) {
                var entries = zip.entries();
                while (entries.hasMoreElements()) {
                    var entry = entries.nextElement();
                    CRC32 crc = new CRC32();
                    try (var in = zip.getInputStream(entry)) {
                        byte[] buffer = new byte[8192];
                        int read;
                        while ((read = in.read(buffer)) != -1) crc.update(buffer,0,read);
                    }
                    if (crc.getValue() != entry.getCrc()) throw new IOException("Backup checksum failed: " + entry.getName());
                }
            }
            Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE);
            return target;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    void daily(Path snapshot) throws IOException {
        String prefix = "daily-" + LocalDate.now(ZoneOffset.UTC) + ".zip";
        Path target = directory.resolve(prefix);
        if (Files.exists(target)) return;
        Path temp = Files.createTempFile(directory,"daily-", ".tmp");
        try {
            Files.copy(snapshot,temp,StandardCopyOption.REPLACE_EXISTING);
            try (var channel = java.nio.channels.FileChannel.open(temp,StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(temp); }
    }

    void prune() throws IOException {
        retain("auto-",48);
        retain("daily-",14);
        retain("startup-",48);
    }

    private void retain(String prefix,int count) throws IOException {
        try (var stream = Files.list(directory)) {
            var files = stream.filter(p -> Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))
                    .filter(p -> p.getFileName().toString().startsWith(prefix) && p.getFileName().toString().endsWith(".zip"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).toList();
            for (int i=count;i<files.size();i++) Files.delete(files.get(i));
        }
    }
}
