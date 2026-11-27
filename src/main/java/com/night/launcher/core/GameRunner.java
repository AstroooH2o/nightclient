package com.night.launcher.core;

import com.night.launcher.auth.Account;
import com.night.launcher.perf.JvmPresets;
import com.google.gson.JsonObject;
import com.night.launcher.util.Json;
import com.night.launcher.util.OS;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class GameRunner {
    private final Path root;

    public GameRunner(Path root) {
        this.root = root;
    }

    public record LaunchConfig(VersionJson version, Path nativesDir, Path clientJar, Path gameDir,
                               Path javaPath, int ramMb, String extraJvmArgs, boolean performancePreset,
                               int width, int height) {
    }

    public Process launch(LaunchConfig cfg, Account account, Consumer<String> output) throws IOException {
        Path logFile = cfg.gameDir().resolve("launcher-log.txt");
        List<String> cmd = buildCommand(cfg, account);
        Files.createDirectories(cfg.gameDir());
        output.accept("$ " + String.join(" ", cmd));

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(cfg.gameDir().toFile());
        pb.environment().putIfAbsent("JAVA_HOME", cfg.javaPath().getParent().toString());
        Process p = pb.start();

        Thread t = new Thread(() -> {
            try (var reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
                 var writer = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.accept(line);
                    writer.write(line);
                    writer.newLine();
                    writer.flush();
                }
            } catch (IOException ignored) {
            }
        }, "game-output");
        t.setDaemon(true);
        t.start();
        return p;
    }

    public List<String> buildCommand(LaunchConfig cfg, Account account) {
        VersionJson v = cfg.version();
        Map<String, String> vars = substitutions(cfg, account);

        List<String> cmd = new ArrayList<>();
        cmd.add(cfg.javaPath().toString());
        cmd.add("-Xmx" + cfg.ramMb() + "M");
        if (cfg.performancePreset()) cmd.addAll(JvmPresets.flags());
        if (cfg.extraJvmArgs() != null && !cfg.extraJvmArgs().isBlank()) {
            for (String a : cfg.extraJvmArgs().split("\\s+")) if (!a.isBlank()) cmd.add(a);
        }

        List<String> jvmArgs = new ArrayList<>(v.jvmArgs);
        boolean hasNatives = false;
        boolean hasClasspath = false;
        for (String a : jvmArgs) {
            if (a.contains("java.library.path")) hasNatives = true;
            if (a.contains("${classpath}")) hasClasspath = true;
        }
        if (!hasNatives) cmd.add("-Djava.library.path=" + cfg.nativesDir().toAbsolutePath());
        for (String a : jvmArgs) cmd.add(replace(a, vars));

        if (!hasClasspath) {
            cmd.add("-cp");
            cmd.add(classpath(v));
        }

        String logConf = logConfigPath(v);
        if (logConf != null) cmd.add("-Dlog4j.configurationFile=" + logConf);

        cmd.add(v.mainClass);

        for (String a : v.gameArgs) cmd.add(replace(a, vars));

        if (cfg.width() > 0) {
            cmd.add("--width");
            cmd.add(String.valueOf(cfg.width()));
            cmd.add("--height");
            cmd.add(String.valueOf(cfg.height()));
        }
        return cmd;
    }

    private String classpath(VersionJson v) {
        StringBuilder sb = new StringBuilder();
        String sep = OS.pathSeparator();
        for (String rel : v.classpathEntries()) {
            Path p = root.resolve("libraries").resolve(rel);
            if (Files.exists(p)) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p.toAbsolutePath());
            }
        }
        Path clientJar = root.resolve("versions").resolve(v.id).resolve(v.id + ".jar");
        if (Files.exists(clientJar)) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(clientJar.toAbsolutePath());
        }
        return sb.toString();
    }

    private String logConfigPath(VersionJson v) {
        if (v.logging == null) return null;
        JsonObject client = Json.obj(v.logging, "client");
        JsonObject file = client != null ? Json.obj(client, "file") : null;
        String url = file != null ? Json.str(file, "url", null) : null;
        if (url == null) return null;
        Path p = root.resolve("assets").resolve("log_configs").resolve(url.substring(url.lastIndexOf('/') + 1));
        return Files.exists(p) ? p.toAbsolutePath().toString() : null;
    }

    private Map<String, String> substitutions(LaunchConfig cfg, Account account) {
        VersionJson v = cfg.version();
        Map<String, String> m = new LinkedHashMap<>();
        m.put("auth_player_name", account.name);
        m.put("auth_uuid", account.dashedUuid());
        m.put("auth_access_token", account.accessToken);
        m.put("auth_xuid", "0");
        m.put("clientid", "night-launcher");
        m.put("user_type", account.isMsa() ? "msa" : "legacy");
        m.put("version_name", v.id);
        m.put("version_type", v.type != null ? v.type : "release");
        m.put("game_directory", cfg.gameDir().toAbsolutePath().toString());
        m.put("assets_root", root.resolve("assets").toAbsolutePath().toString());
        m.put("assets_index_name", v.assets != null ? v.assets : (v.assetIndex != null
                ? Json.str(v.assetIndex, "id", "legacy") : "legacy"));
        m.put("natives_directory", cfg.nativesDir().toAbsolutePath().toString());
        m.put("launcher_name", "NightLauncher");
        m.put("launcher_version", "1.0.0");
        m.put("classpath", classpath(v));
        m.put("classpath_separator", OS.pathSeparator());
        m.put("library_directory", root.resolve("libraries").toAbsolutePath().toString());
        m.put("user_properties", "{}");
        m.put("resolution_width", String.valueOf(cfg.width()));
        m.put("resolution_height", String.valueOf(cfg.height()));
        return m;
    }

    private String replace(String arg, Map<String, String> vars) {
        if (arg == null) return "";
        StringBuilder sb = new StringBuilder(arg);
        int idx;
        while ((idx = sb.indexOf("${")) >= 0) {
            int end = sb.indexOf("}", idx);
            if (end < 0) break;
            String key = sb.substring(idx + 2, end);
            String val = vars.getOrDefault(key, "");
            sb.replace(idx, end + 1, val);
        }
        return sb.toString();
    }
}
