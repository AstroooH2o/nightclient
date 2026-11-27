package com.night.launcher.loader;

import com.google.gson.JsonObject;
import com.night.launcher.util.Http;
import com.night.launcher.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public class ForgeSupport {
    public enum Loader {
        FORGE("Forge", "https://maven.minecraftforge.net",
                "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json"),
        NEOFORGE("NeoForge", "https://maven.neoforged.net/releases", null);

        public final String label;
        public final String maven;
        public final String promos;

        Loader(String label, String maven, String promos) {
            this.label = label;
            this.maven = maven;
            this.promos = promos;
        }
    }

    public record Build(String version, String recommended) {
    }

    private final Loader loader;
    private final Path root;

    public ForgeSupport(Loader loader, Path root) {
        this.loader = loader;
        this.root = root;
    }

    public List<Build> buildsFor(String mcVersion) throws IOException {
        List<Build> out = new ArrayList<>();
        if (loader == Loader.FORGE) {
            JsonObject promos = Http.getJson(loader.promos).getAsJsonObject();
            JsonObject branch = Json.obj(promos, "promos");
            String rec = branch != null ? Json.str(branch, mcVersion + "-recommended", null) : null;
            String latest = branch != null ? Json.str(branch, mcVersion + "-latest", null) : null;
            if (rec != null) out.add(new Build(mcVersion + "-" + rec, rec));
            if (latest != null && !latest.equals(rec)) out.add(new Build(mcVersion + "-" + latest, null));
            return out;
        }
        // NeoForge: elenco versioni dal maven
        JsonObject maven = Http.getJson(loader.maven + "/api/maven/versions/releases/net/neoforged/neoforge").getAsJsonObject();
        var versions = maven.getAsJsonArray("versions");
        if (versions != null) {
            String prefix = mcMajorPrefix(mcVersion);
            for (var e : versions) {
                String v = e.getAsString();
                if (v.startsWith(mcVersion + "-") || v.startsWith(prefix)) out.add(new Build(v, null));
            }
        }
        return out;
    }

    private String mcMajorPrefix(String mcVersion) {
        // 1.21.1 -> "21." (NeoForge moderno usa la major di Minecraft nel numero di versione)
        String[] p = mcVersion.split("\\.");
        return p.length >= 2 ? p[1] + "." : "";
    }

    /** Scarica l'installer e lo esegue con --installClient; ritorna l'id della versione installata. */
    public String install(String build, Path javaExe) throws IOException, InterruptedException {
        String installerUrl = loader == Loader.FORGE
                ? loader.maven + "/net/minecraftforge/forge/" + build + "/forge-" + build + "-installer.jar"
                : loader.maven + "/net/neoforged/neoforge/" + build + "/neoforge-" + build + "-installer.jar";

        Path installer = root.resolve("cache").resolve(loader.name().toLowerCase() + "-" + build + "-installer.jar");
        Http.download(installerUrl, installer, null);

        Path versionsBefore = root.resolve("versions");
        List<String> before = listVersions(versionsBefore);

        Process p = new ProcessBuilder(javaExe.toString(), "-jar", installer.toAbsolutePath().toString(),
                "--installClient", root.toAbsolutePath().toString())
                .redirectErrorStream(true)
                .start();
        String log = new String(p.getInputStream().readAllBytes());
        int code = p.waitFor();
        if (code != 0) throw new IOException("Installer " + loader.label + " fallito (exit " + code + "):\n" + log);

        List<String> after = listVersions(versionsBefore);
        after.removeAll(before);
        if (after.isEmpty()) {
            // fallback: cerca una versione contenente il build
            for (String v : listVersions(versionsBefore)) {
                if (v.contains(build)) after.add(v);
            }
        }
        if (after.isEmpty()) throw new IOException("Versione " + loader.label + " non trovata dopo l'installazione");
        after.sort(Comparator.naturalOrder());
        return after.get(after.size() - 1);
    }

    private List<String> listVersions(Path versionsDir) throws IOException {
        if (Files.notExists(versionsDir)) return new ArrayList<>();
        try (Stream<Path> s = Files.list(versionsDir)) {
            return s.filter(Files::isDirectory).map(d -> d.getFileName().toString()).collect(java.util.stream.Collectors.toList());
        }
    }
}
