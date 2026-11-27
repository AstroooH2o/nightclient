package com.night.launcher.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.night.launcher.util.Json;
import com.night.launcher.util.OS;

import java.util.ArrayList;
import java.util.List;

/** Modello normalizzato del JSON di versione (vanilla, Fabric, Quilt, Forge, NeoForge). */
public class VersionJson {
    public String id;
    public String mainClass;
    public String assets;
    public JsonObject assetIndex;
    public JsonObject clientDownload;
    public List<Lib> libraries = new ArrayList<>();
    public List<String> jvmArgs = new ArrayList<>();
    public List<String> gameArgs = new ArrayList<>();
    public boolean oldMinecraftArguments;
    public JsonObject logging;
    public String type;
    public String inheritsFrom;

    public static class Lib {
        public String name;
        public String url;
        public String path;
        public String sha1;
        public long size;
        public JsonObject rules;
        public String nativesClassifier;
        public String nativesUrl;
        public String nativesPath;
        public long nativesSize;
        public String nativesSha1;

        public boolean allowed() {
            return RuleEvaluator.evaluate(rules);
        }
    }

    public static class RuleEvaluator {
        public static boolean evaluate(JsonObject container) {
            if (container == null) return true;
            JsonArray arr = Json.arr(container, "rules");
            if (arr == null || arr.size() == 0) return true;
            boolean result = false;
            for (var e : arr) {
                JsonObject r = e.getAsJsonObject();
                if (!matches(r)) continue;
                result = "allow".equals(Json.str(r, "action", "disallow"));
            }
            return result;
        }

        private static boolean matches(JsonObject rule) {
            JsonObject os = Json.obj(rule, "os");
            if (os != null) {
                String name = Json.str(os, "name", null);
                if (name != null && !name.equals(OS.mcName())) return false;
                String arch = Json.str(os, "arch", null);
                if (arch != null && !System.getProperty("os.arch").contains(arch)) return false;
            }
            JsonObject features = Json.obj(rule, "features");
            if (features != null && features.size() > 0) return false;
            return true;
        }
    }

    /** Costruisce il modello dal JSON grezzo (vanilla o generato dagli installer Forge/NeoForge). */
    public static VersionJson from(JsonObject raw) {
        VersionJson v = new VersionJson();
        v.id = Json.str(raw, "id", "unknown");
        v.mainClass = Json.str(raw, "mainClass", "net.minecraft.client.main.Main");
        v.assets = Json.str(raw, "assets", null);
        v.assetIndex = Json.obj(raw, "assetIndex");
        v.clientDownload = Json.obj(Json.obj(raw, "downloads"), "client");
        v.logging = Json.obj(raw, "logging");
        v.type = Json.str(raw, "type", "custom");
        v.inheritsFrom = Json.str(raw, "inheritsFrom", null);
        parseArgs(raw, v);

        var libs = Json.arr(raw, "libraries");
        if (libs != null) {
            for (var e : libs) {
                JsonObject l = e.getAsJsonObject();
                Lib lib = new Lib();
                lib.name = Json.str(l, "name", "");
                lib.url = Json.str(l, "url", null);
                lib.rules = l;
                JsonObject downloads = Json.obj(l, "downloads");
                if (downloads != null) {
                    JsonObject artifact = Json.obj(downloads, "artifact");
                    if (artifact != null) {
                        lib.path = Json.str(artifact, "path", null);
                        lib.url = Json.str(artifact, "url", null);
                        lib.sha1 = Json.str(artifact, "sha1", null);
                        lib.size = Json.lng(artifact, "size", 0);
                    }
                    String nc = Json.str(l, "natives-" + OS.mcName(), null);
                    if (nc != null) {
                        lib.nativesClassifier = nc;
                        JsonObject classifier = Json.obj(downloads, "classifiers");
                        if (classifier != null) {
                            JsonObject cn = Json.obj(classifier, nc);
                            if (cn != null) {
                                lib.nativesUrl = Json.str(cn, "url", null);
                                lib.nativesPath = Json.str(cn, "path", null);
                                lib.nativesSha1 = Json.str(cn, "sha1", null);
                                lib.nativesSize = Json.lng(cn, "size", 0);
                            }
                        }
                    }
                }
                v.libraries.add(lib);
            }
        }
        return v;
    }

    private static void parseArgs(JsonObject raw, VersionJson v) {
        JsonObject arguments = Json.obj(raw, "arguments");
        if (arguments != null) {
            collectArgs(Json.arr(arguments, "jvm"), v.jvmArgs);
            collectArgs(Json.arr(arguments, "game"), v.gameArgs);
        } else {
            v.oldMinecraftArguments = true;
            String mc = Json.str(raw, "minecraftArguments", "");
            for (String s : mc.split("\\s+")) if (!s.isBlank()) v.gameArgs.add(s);
            v.jvmArgs.add("-Djava.library.path=${natives_directory}");
            v.jvmArgs.add("-cp");
            v.jvmArgs.add("${classpath}");
        }
    }

    private static void collectArgs(JsonArray arr, List<String> out) {
        if (arr == null) return;
        for (var e : arr) {
            if (e.isJsonPrimitive()) {
                out.add(e.getAsString());
            } else if (e.isJsonObject()) {
                JsonObject o = e.getAsJsonObject();
                if (Json.arr(o, "rules") != null && !RuleEvaluator.evaluate(o)) continue;
                var value = o.get("value");
                if (value != null && value.isJsonArray()) {
                    value.getAsJsonArray().forEach(x -> out.add(x.getAsString()));
                } else if (value != null && value.isJsonPrimitive()) {
                    out.add(value.getAsString());
                }
            }
        }
    }

    public List<String> classpathEntries() {
        List<String> out = new ArrayList<>();
        for (Lib l : libraries) {
            if (!l.allowed()) continue;
            if (l.nativesClassifier != null && l.path == null && l.url == null) continue;
            if (l.path != null || l.url != null || l.name != null) {
                out.add(l.path != null ? l.path : guessPath(l.name));
            }
        }
        return out;
    }

    public static String guessPath(String name) {
        String[] parts = name.split(":");
        if (parts.length < 3) return name.replace(':', '_');
        String group = parts[0].replace('.', '/');
        String artifact = parts[1];
        String version = parts[2];
        String classifier = parts.length > 3 ? "-" + parts[3] : "";
        return group + "/" + artifact + "/" + version + "/" + artifact + "-" + version + classifier + ".jar";
    }
}
