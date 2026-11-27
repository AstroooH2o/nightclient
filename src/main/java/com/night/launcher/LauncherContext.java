package com.night.launcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.night.launcher.auth.AccountStore;
import com.night.launcher.auth.Account;
import com.night.launcher.auth.MicrosoftAuth;
import com.night.launcher.core.GameDownloader;
import com.night.launcher.core.GameRunner;
import com.night.launcher.core.JavaLocator;
import com.night.launcher.core.VersionJson;
import com.night.launcher.core.VersionManifest;
import com.night.launcher.instance.Instance;
import com.night.launcher.instance.InstanceManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LauncherContext {
    public static class Config {
        public String clientId = "";
        public int ramMb = 4096;
        public String javaPath = "";
        public String extraJvmArgs = "";
        public boolean performancePreset = true;
        public String lastInstanceId;
        public int width = 854;
        public int height = 480;
    }

    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public final Path root;
    public final Path instancesDir;
    public final Path versionsDir;
    public final Path cacheDir;
    public final Path configFile;
    public Config config = new Config();
    public AccountStore accounts;
    public InstanceManager instances;
    public VersionManifest manifest;
    public MicrosoftAuth auth;

    private final ExecutorService ioPool = Executors.newCachedThreadPool();

    public LauncherContext(Path root) throws IOException {
        this.root = root;
        this.instancesDir = root.resolve("instances");
        this.versionsDir = root.resolve("versions");
        this.cacheDir = root.resolve("cache");
        Files.createDirectories(instancesDir);
        Files.createDirectories(versionsDir);
        Files.createDirectories(cacheDir);
        Files.createDirectories(root.resolve("libraries"));
        Files.createDirectories(root.resolve("assets"));

        this.configFile = root.resolve("config.json");
        loadConfig();
        this.accounts = new AccountStore(root.resolve("accounts.json"));
        this.instances = new InstanceManager(instancesDir);
        this.manifest = new VersionManifest();
        this.auth = new MicrosoftAuth(config.clientId);
    }

    private void loadConfig() throws IOException {
        if (Files.exists(configFile)) {
            try {
                Config c = GSON.fromJson(Files.readString(configFile), Config.class);
                if (c != null) config = c;
            } catch (Exception ignored) {
            }
        }
    }

    public void saveConfig() {
        try {
            Files.writeString(configFile, GSON.toJson(config));
        } catch (IOException e) {
            System.err.println("Config non salvata: " + e.getMessage());
        }
    }

    public void refreshManifestAsync(Runnable onDone, java.util.function.Consumer<Exception> onError) {
        ioPool.submit(() -> {
            try {
                manifest.refresh();
                if (onDone != null) onDone.run();
            } catch (Exception e) {
                if (onError != null) onError.accept(e);
            }
        });
    }

    /** Scarica e prepara tutto il necessario per avviare l'istanza, poi ritorna il processo avviato. */
    public Process play(Instance instance, GameDownloader.Status status,
                        java.util.function.Consumer<String> output) throws Exception {
        var accountOpt = accounts.selected();
        if (accountOpt.isEmpty()) throw new IOException("Nessun account: effettua il login");
        Account account = accountOpt.get();

        if (account.expired()) {
            status.status("Rinnovo sessione...");
            var res = auth.refresh(account);
            if (res.account() != null) {
                accounts.upsert(res.account());
                account = res.account();
            } else {
                throw new IOException(res.error() != null ? res.error() : "Sessione scaduta: riloggati");
            }
        }

        VersionJson version = loadVersionJson(instance.versionId);

        int requiredJava = requiredJava(version, instance.mcVersion);
        status.status("Ricerca Java " + requiredJava + "+...");
        var java = JavaLocator.select(config.javaPath, requiredJava);
        if (java.isEmpty()) throw new IOException(
                "Serve Java " + requiredJava + "+ e non è stato trovato. Impostalo nelle Impostazioni.");

        GameDownloader dl = new GameDownloader(root, status);
        Path nativesDir = root.resolve("versions").resolve(version.id).resolve("natives-" + com.night.launcher.util.OS.classifier());
        dl.prepare(version, nativesDir);

        GameRunner runner = new GameRunner(root);
        GameRunner.LaunchConfig cfg = new GameRunner.LaunchConfig(
                version, nativesDir,
                root.resolve("versions").resolve(version.id).resolve(version.id + ".jar"),
                instance.gameDir(), java.get(), config.ramMb, config.extraJvmArgs,
                config.performancePreset, config.width, config.height);
        return runner.launch(cfg, account, output);
    }

    public VersionJson loadVersionJson(String versionId) throws IOException {
        Path file = versionsDir.resolve(versionId).resolve(versionId + ".json");
        if (Files.exists(file)) {
            VersionJson v = VersionJson.from(com.google.gson.JsonParser
                    .parseString(Files.readString(file)).getAsJsonObject());
            if (v.inheritsFrom != null) {
                Path parent = versionsDir.resolve(v.inheritsFrom).resolve(v.inheritsFrom + ".json");
                if (Files.exists(parent)) {
                    VersionJson p = VersionJson.from(com.google.gson.JsonParser
                            .parseString(Files.readString(parent)).getAsJsonObject());
                    if (v.assetIndex == null) {
                        v.assetIndex = p.assetIndex;
                        v.assets = p.assets;
                    }
                    if (v.clientDownload == null) v.clientDownload = p.clientDownload;
                    if (v.logging == null) v.logging = p.logging;
                    for (VersionJson.Lib pl : p.libraries) {
                        boolean present = v.libraries.stream().anyMatch(cl -> cl.name.equals(pl.name));
                        if (!present) v.libraries.add(pl);
                    }
                }
            }
            return v;
        }
        // versione vanilla non ancora installata: scarica il json dal manifest
        JsonObject raw = manifest.fetchVersionJson(versionId);
        VersionJson v = VersionJson.from(raw);
        Files.createDirectories(versionsDir.resolve(versionId));
        Files.writeString(file, raw.toString());
        return v;
    }

    private int requiredJava(VersionJson v, String mcVersion) {
        if (mcVersion == null) return 8;
        if (mcVersion.startsWith("1.20.5") || mcVersion.startsWith("1.20.6")
                || mcVersion.startsWith("1.21") || mcVersion.startsWith("1.22")) return 21;
        if (mcVersion.startsWith("1.18") || mcVersion.startsWith("1.19") || mcVersion.startsWith("1.20")) return 17;
        if (mcVersion.startsWith("1.17")) return 16;
        return 8;
    }
}
