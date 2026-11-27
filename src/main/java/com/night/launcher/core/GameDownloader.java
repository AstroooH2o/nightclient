package com.night.launcher.core;

import com.google.gson.JsonObject;
import com.night.launcher.util.Http;
import com.night.launcher.util.Json;
import com.night.launcher.util.OS;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class GameDownloader {
    public interface Status {
        void status(String msg);

        void progress(double p);
    }

    private final Path root;
    private final Status status;
    private final ExecutorService pool = Executors.newFixedThreadPool(8, r -> {
        Thread t = new Thread(r, "mc-downloader");
        t.setDaemon(true);
        return t;
    });
    private final AtomicInteger done = new AtomicInteger();
    private volatile int total = 1;

    public GameDownloader(Path root, Status status) {
        this.root = root;
        this.status = status;
    }

    public void prepare(VersionJson v, Path nativesDir) throws IOException {
        status.status("Verifica librerie...");
        List<LibTask> libTasks = new ArrayList<>();
        List<LibTask> nativeTasks = new ArrayList<>();

        for (VersionJson.Lib l : v.libraries) {
            if (!l.allowed()) continue;
            if (l.path != null && l.url != null) {
                libTasks.add(new LibTask(root.resolve("libraries").resolve(l.path), l.url, l.sha1, l.size));
            } else if (l.url != null) {
                String p = VersionJson.guessPath(l.name);
                libTasks.add(new LibTask(root.resolve("libraries").resolve(p),
                        l.url.endsWith("/") ? l.url + p : l.url + "/" + p, l.sha1, l.size));
            }
            if (l.nativesUrl != null) {
                nativeTasks.add(new LibTask(root.resolve("libraries").resolve(
                        l.nativesPath != null ? l.nativesPath : VersionJson.guessPath(l.name).replace(".jar", "-" + l.nativesClassifier + ".jar")),
                        l.nativesUrl, l.nativesSha1, l.nativesSize));
            }
        }

        Path clientJar = root.resolve("versions").resolve(v.id).resolve(v.id + ".jar");
        String clientUrl = v.clientDownload != null ? Json.str(v.clientDownload, "url", null) : null;
        if (clientUrl != null) {
            long size = Json.lng(v.clientDownload, "size", 0);
            String sha = Json.str(v.clientDownload, "sha1", null);
            if (Files.notExists(clientJar) || (size > 0 && Files.size(clientJar) != size)) {
                libTasks.add(new LibTask(clientJar, clientUrl, sha, size));
            }
        }

        try {
            downloadAll(libTasks);
            for (LibTask t : nativeTasks) {
                t.run();
                extractNatives(t.target(), nativesDir);
            }

            fetchAssets(v);

            String logConfUrl = loggingUrl(v);
            if (logConfUrl != null) {
                Path logConf = root.resolve("assets").resolve("log_configs").resolve(
                        logConfUrl.substring(logConfUrl.lastIndexOf('/') + 1));
                download(logConfUrl, logConf);
            }
        } finally {
            pool.shutdownNow();
        }
        status.status("Pronto");
    }

    private String loggingUrl(VersionJson v) {
        if (v.logging == null) return null;
        JsonObject client = Json.obj(v.logging, "client");
        if (client == null) return null;
        JsonObject file = Json.obj(client, "file");
        return file != null ? Json.str(file, "url", null) : null;
    }

    private record LibTask(Path target, String url, String sha1, long size) {
        void run() throws IOException {
            if (Files.exists(target)) {
                if (size > 0 && Files.size(target) == size) return;
                if (size == 0 && (sha1 == null || sha1.isBlank())) return;
            }
            Http.download(url, target, null);
            if (sha1 != null && !sha1.isBlank()) {
                String actual = GameDownloader.sha1(target);
                if (!actual.equalsIgnoreCase(sha1))
                    throw new IOException("Checksum errato per " + target.getFileName() + " (" + actual + " != " + sha1 + ")");
            }
        }
    }

    private void downloadAll(List<LibTask> tasks) throws IOException {
        total = Math.max(1, tasks.size());
        done.set(0);
        List<Future<?>> fs = new ArrayList<>();
        List<IOException> errors = java.util.Collections.synchronizedList(new ArrayList<>());
        for (LibTask t : tasks) {
            if (t.url() == null) continue;
            fs.add(pool.submit(() -> {
                try {
                    t.run();
                } catch (IOException e) {
                    errors.add(new IOException(t.target().getFileName() + ": " + e.getMessage()));
                } finally {
                    int d = done.incrementAndGet();
                    status.progress((double) d / total);
                }
            }));
        }
        for (Future<?> f : fs) {
            try {
                f.get();
            } catch (Exception e) {
                if (e.getCause() instanceof IOException io) errors.add(io);
            }
        }
        if (!errors.isEmpty()) throw new IOException("Download falliti: " + errors.get(0).getMessage()
                + (errors.size() > 1 ? " (+" + (errors.size() - 1) + " altri)" : ""));
    }

    private void download(String url, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        Http.download(url, target, null);
    }

    private void extractNatives(Path jar, Path nativesDir) throws IOException {
        Files.createDirectories(nativesDir);
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName();
                if (name.startsWith("META-INF")) continue;
                if (name.endsWith(OS.nativeSuffix()) || name.endsWith(".dll") || name.endsWith(".so")
                        || name.endsWith(".dylib") || name.endsWith(".jnilib")) {
                    Path out = nativesDir.resolve(name.substring(name.lastIndexOf('/') + 1));
                    try (InputStream in = zip.getInputStream(e)) {
                        Files.copy(in, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }

    private void fetchAssets(VersionJson v) throws IOException {
        if (v.assetIndex == null) return;
        String indexId = Json.str(v.assetIndex, "id", v.id);
        Path indexFile = root.resolve("assets").resolve("indexes").resolve(indexId + ".json");
        if (Files.notExists(indexFile)) {
            download(Json.str(v.assetIndex, "url", null), indexFile);
        }
        JsonObject index;
        try {
            index = com.google.gson.JsonParser.parseString(Files.readString(indexFile)).getAsJsonObject();
        } catch (Exception e) {
            throw new IOException("Asset index illeggibile: " + e.getMessage());
        }
        JsonObject objects = Json.obj(index, "objects");
        if (objects == null) return;

        total = Math.max(1, objects.size());
        done.set(0);
        List<Future<?>> fs = new ArrayList<>();
        List<IOException> errors = java.util.Collections.synchronizedList(new ArrayList<>());
        for (var e : objects.entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            String hash = Json.str(o, "hash", "");
            if (hash.length() < 2) continue;
            Path target = root.resolve("assets").resolve("objects").resolve(hash.substring(0, 2)).resolve(hash);
            long size = Json.lng(o, "size", 0);
            if (Files.exists(target) && (size == 0 || Files.size(target) == size)) {
                done.incrementAndGet();
                continue;
            }
            String url = "https://resources.download.minecraft.net/" + hash.substring(0, 2) + "/" + hash;
            fs.add(pool.submit(() -> {
                try {
                    download(url, target);
                } catch (IOException ex) {
                    errors.add(ex);
                } finally {
                    done.incrementAndGet();
                    status.progress((double) done.get() / total);
                }
            }));
        }
        for (Future<?> f : fs) {
            try {
                f.get();
            } catch (Exception ignored) {
            }
        }
        if (!errors.isEmpty()) throw new IOException("Download asset falliti: " + errors.size() + " file");
    }

    public static String sha1(Path f) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            try (InputStream in = Files.newInputStream(f)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
