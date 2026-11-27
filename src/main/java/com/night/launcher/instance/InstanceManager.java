package com.night.launcher.instance;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class InstanceManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path instancesDir;
    public final List<Instance> instances = new ArrayList<>();

    public InstanceManager(Path instancesDir) {
        this.instancesDir = instancesDir;
        try {
            Files.createDirectories(instancesDir);
        } catch (IOException ignored) {
        }
        loadAll();
    }

    private void loadAll() {
        instances.clear();
        try (var s = Files.list(instancesDir)) {
            s.filter(Files::isDirectory).forEach(d -> {
                Path meta = d.resolve("instance.json");
                if (Files.exists(meta)) {
                    try {
                        Instance i = GSON.fromJson(Files.readString(meta), Instance.class);
                        if (i != null) {
                            i.dir = d;
                            instances.add(i);
                        }
                    } catch (Exception e) {
                        System.err.println("Istanza illeggibile: " + d + " (" + e.getMessage() + ")");
                    }
                }
            });
        } catch (IOException ignored) {
        }
        instances.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
    }

    public Instance create(String name, String mcVersion, String loader, String loaderVersion) throws IOException {
        Path dir = instancesDir.resolve(name);
        if (Files.exists(dir)) throw new IOException("Esiste già un'istanza con questo nome");
        Instance i = new Instance();
        i.name = name;
        i.mcVersion = mcVersion;
        i.loader = loader;
        i.loaderVersion = loaderVersion;
        i.createdAt = System.currentTimeMillis();
        i.dir = dir;
        Files.createDirectories(i.gameDir());
        Files.createDirectories(i.modsDir());
        save(i);
        instances.add(i);
        instances.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
        return i;
    }

    public void save(Instance i) throws IOException {
        Files.writeString(i.dir.resolve("instance.json"), GSON.toJson(i));
    }

    public void delete(Instance i) throws IOException {
        deleteRecursive(i.dir);
        instances.remove(i);
    }

    private void deleteRecursive(Path p) throws IOException {
        if (Files.notExists(p)) return;
        try (var s = Files.walk(p)) {
            s.sorted(java.util.Comparator.reverseOrder()).forEach(f -> {
                try {
                    Files.delete(f);
                } catch (IOException ignored) {
                }
            });
        }
    }

    public Optional<Instance> find(String name) {
        return instances.stream().filter(i -> i.name.equals(name)).findFirst();
    }
}
