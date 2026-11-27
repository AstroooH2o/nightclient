package com.night.launcher.instance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class Instance {
    public String name;
    public String versionId;       // id versione completa installata (es. fabric-loader-0.15.11-1.20.1)
    public String mcVersion;       // versione di Minecraft (1.20.1)
    public String loader;          // vanilla | fabric | quilt | forge | neoforge
    public String loaderVersion;
    public String iconUrl;
    public long createdAt;

    public transient Path dir;

    public Path gameDir() {
        return dir.resolve(".minecraft");
    }

    public Path modsDir() throws IOException {
        Path p = gameDir().resolve("mods");
        Files.createDirectories(p);
        return p;
    }

    public Path resourcePacksDir() throws IOException {
        Path p = gameDir().resolve("resourcepacks");
        Files.createDirectories(p);
        return p;
    }

    public Path shaderPacksDir() throws IOException {
        Path p = gameDir().resolve("shaderpacks");
        Files.createDirectories(p);
        return p;
    }

    public List<Path> listJars(Path folder) {
        List<Path> out = new ArrayList<>();
        if (Files.notExists(folder)) return out;
        try (var s = Files.list(folder)) {
            s.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".jar"))
                    .sorted().forEach(out::add);
        } catch (IOException ignored) {
        }
        return out;
    }
}
