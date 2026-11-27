package com.night.launcher.loader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.night.launcher.core.VersionJson;
import com.night.launcher.util.Http;
import com.night.launcher.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class FabricSupport {
    private final boolean quilt;
    private final Path versionsDir;

    public FabricSupport(boolean quilt, Path versionsDir) {
        this.quilt = quilt;
        this.versionsDir = versionsDir;
    }

    public String base() {
        return quilt ? "https://meta.quiltmc.org/v3/versions" : "https://meta.fabricmc.net/v2/versions";
    }

    public record MetaEntry(String version, boolean stable) {
    }

    public List<MetaEntry> gameVersions() throws IOException {
        List<MetaEntry> out = new ArrayList<>();
        var arr = Http.getJson(base() + "/game").getAsJsonArray();
        for (var e : arr) {
            JsonObject o = e.getAsJsonObject();
            out.add(new MetaEntry(Json.str(o, "version", "?"), Json.bool(o, "stable", false)));
        }
        return out;
    }

    public List<MetaEntry> loaderVersions() throws IOException {
        List<MetaEntry> out = new ArrayList<>();
        var arr = Http.getJson(base() + "/loader").getAsJsonArray();
        for (var e : arr) {
            JsonObject o = e.getAsJsonObject();
            out.add(new MetaEntry(Json.str(o, "version", "?"), Json.bool(o, "stable", false)));
        }
        return out;
    }

    /**
     * Scarica il profilo del loader e lo salva come versione installata.
     * Unisce al profilo asset/logging/client jar dalla versione vanilla.
     *
     * @return id della versione installata (es. fabric-loader-0.15.11-1.20.1)
     */
    public String install(String gameVersion, String loaderVersion) throws IOException {
        String versionId = (quilt ? "quilt-loader-" : "fabric-loader-") + loaderVersion + "-" + gameVersion;
        Path dir = versionsDir.resolve(versionId);
        Files.createDirectories(dir);
        Path jsonFile = dir.resolve(versionId + ".json");

        JsonObject profile = Http.getJson(base() + "/loader/" + gameVersion + "/" + loaderVersion + "/profile/json").getAsJsonObject();
        profile.addProperty("id", versionId);
        if (!profile.has("type")) profile.addProperty("type", "release");

        JsonObject vanilla = null;
        try {
            vanilla = new com.night.launcher.core.VersionManifest().fetchVersionJson(gameVersion);
        } catch (IOException ignored) {
        }

        if (vanilla != null) {
            if (!profile.has("assetIndex")) {
                if (vanilla.has("assetIndex")) profile.add("assetIndex", vanilla.get("assetIndex"));
                profile.addProperty("assets", com.night.launcher.util.Json.str(vanilla, "assets", "legacy"));
            } else if (!profile.has("assets")) {
                profile.addProperty("assets", com.night.launcher.util.Json.str(vanilla, "assets", "legacy"));
            }
            if (!profile.has("logging") && vanilla.has("logging")) profile.add("logging", vanilla.get("logging"));

            mergeLibraries(profile, vanilla);
        }

        Files.writeString(jsonFile, profile.toString());
        return versionId;
    }

    /** Aggiunge le librerie vanilla mancanti nel profilo del loader (natives compresi). */
    private void mergeLibraries(JsonObject profile, JsonObject vanilla) {
        List<String> existing = new ArrayList<>();
        JsonArray libs = profile.getAsJsonArray("libraries");
        if (libs == null) {
            libs = new JsonArray();
            profile.add("libraries", libs);
        }
        libs.forEach(e -> existing.add(libraryKey(e.getAsJsonObject())));

        JsonArray vanillaLibs = vanilla.getAsJsonArray("libraries");
        if (vanillaLibs == null) return;
        for (JsonElement e : vanillaLibs) {
            JsonObject l = e.getAsJsonObject();
            if (!existing.contains(libraryKey(l))) libs.add(l);
        }
    }

    private String libraryKey(JsonObject lib) {
        return Json.str(lib, "name", "?");
    }

    /** Recupera e normalizza una versione installata (loader o vanilla). */
    public VersionJson loadVersion(String versionId) throws IOException {
        Path file = versionsDir.resolve(versionId).resolve(versionId + ".json");
        JsonObject raw = com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        VersionJson v = VersionJson.from(raw);
        if (v.inheritsFrom != null && !v.inheritsFrom.equals(versionId)) {
            Path parentFile = versionsDir.resolve(v.inheritsFrom).resolve(v.inheritsFrom + ".json");
            if (Files.exists(parentFile)) {
                VersionJson parent = VersionJson.from(com.google.gson.JsonParser
                        .parseString(Files.readString(parentFile)).getAsJsonObject());
                inherit(v, parent);
            }
        }
        return v;
    }

    private void inherit(VersionJson child, VersionJson parent) {
        if (child.assetIndex == null) {
            child.assetIndex = parent.assetIndex;
            child.assets = parent.assets;
        }
        if (child.clientDownload == null) child.clientDownload = parent.clientDownload;
        if (child.logging == null) child.logging = parent.logging;
        for (VersionJson.Lib pl : parent.libraries) {
            boolean present = child.libraries.stream().anyMatch(cl -> cl.name.equals(pl.name));
            if (!present) child.libraries.add(pl);
        }
    }
}
