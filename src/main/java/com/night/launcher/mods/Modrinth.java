package com.night.launcher.mods;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.night.launcher.util.Http;
import com.night.launcher.util.Json;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class Modrinth {
    public enum Type {
        MOD("mod", "mods"),
        RESOURCEPACK("resourcepack", "resourcepacks"),
        SHADER("shader", "shaderpacks");

        public final String api;
        public final String folder;

        Type(String api, String folder) {
            this.api = api;
            this.folder = folder;
        }
    }

    public record SearchResult(String id, String slug, String title, String description,
                               long downloads, String iconUrl, List<String> loaders) {
    }

    public List<SearchResult> search(String query, Type type, String loader, String mcVersion) throws IOException {
        List<String> facets = new ArrayList<>();
        facets.add("[\"project_type:" + type.api + "\"]");
        if (loader != null && !loader.isBlank() && type == Type.MOD) {
            facets.add("[\"categories:" + loader + "\"]");
        }
        if (mcVersion != null && !mcVersion.isBlank()) {
            facets.add("[\"versions:" + mcVersion + "\"]");
        }
        String url = "https://api.modrinth.com/v2/search?limit=25&index=relevance"
                + "&query=" + URLEncoder.encode(query == null ? "" : query, StandardCharsets.UTF_8)
                + "&facets=" + URLEncoder.encode("[" + String.join(",", facets) + "]", StandardCharsets.UTF_8);
        JsonObject o = Http.getJson(url).getAsJsonObject();
        List<SearchResult> out = new ArrayList<>();
        JsonArray hits = o.getAsJsonArray("hits");
        if (hits != null) {
            for (var e : hits) {
                JsonObject h = e.getAsJsonObject();
                List<String> loaders = new ArrayList<>();
                JsonArray ld = h.getAsJsonArray("display_categories");
                if (ld != null) {
                    for (var c : ld) {
                        String s = c.getAsString();
                        if (s.equals("fabric") || s.equals("forge") || s.equals("quilt") || s.equals("neoforge")) loaders.add(s);
                    }
                }
                out.add(new SearchResult(
                        Json.str(h, "project_id", ""),
                        Json.str(h, "slug", ""),
                        Json.str(h, "title", "?"),
                        Json.str(h, "description", ""),
                        Json.lng(h, "downloads", 0),
                        Json.str(h, "icon_url", null),
                        loaders));
            }
        }
        return out;
    }

    /** Scarica la versione compatibile più recente nella cartella indicata. */
    public Path downloadLatest(String projectId, Type type, String loader, String mcVersion, Path folder) throws IOException {
        List<String> gv = new ArrayList<>();
        gv.add("\"" + mcVersion + "\"");
        List<String> ld = new ArrayList<>();
        ld.add("\"" + loader + "\"");
        String url = "https://api.modrinth.com/v2/project/" + projectId + "/version"
                + "?game_versions=" + URLEncoder.encode("[" + String.join(",", gv) + "]", StandardCharsets.UTF_8)
                + (type == Type.MOD && loader != null
                ? "&loaders=" + URLEncoder.encode("[" + String.join(",", ld) + "]", StandardCharsets.UTF_8) : "");
        JsonArray versions = Http.getJson(url).getAsJsonArray();
        if (versions.size() == 0) throw new IOException("Nessuna versione compatibile trovata");
        JsonObject best = null;
        for (var e : versions) {
            JsonObject v = e.getAsJsonObject();
            if (Json.bool(v, "featured", false)) {
                best = v;
                break;
            }
        }
        if (best == null) best = versions.get(0).getAsJsonObject();
        JsonArray files = best.getAsJsonArray("files");
        if (files == null || files.size() == 0) throw new IOException("Nessun file nella versione");
        JsonObject file = files.get(0).getAsJsonObject();
        String fileUrl = Json.str(file, "url", null);
        String fileName = Json.str(file, "filename", "file.jar");
        if (fileUrl == null) throw new IOException("URL file mancante");
        Files.createDirectories(folder);
        Path target = folder.resolve(fileName);
        Http.download(fileUrl, target, null);
        return target;
    }

    public static String formatDownloads(long d) {
        if (d >= 1_000_000) return String.format("%.1fM", d / 1_000_000.0);
        if (d >= 1_000) return String.format("%.1fk", d / 1_000.0);
        return String.valueOf(d);
    }
}
