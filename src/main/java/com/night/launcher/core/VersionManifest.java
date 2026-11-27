package com.night.launcher.core;

import com.google.gson.JsonObject;
import com.night.launcher.util.Http;
import com.night.launcher.util.Json;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class VersionManifest {
    public record Entry(String id, String type, String url, long releaseTime) {
        public boolean isRelease() {
            return "release".equals(type);
        }
    }

    public List<Entry> versions = new ArrayList<>();

    public void refresh() throws IOException {
        JsonObject o = Http.getJson("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json").getAsJsonObject();
        versions.clear();
        var list = o.getAsJsonArray("versions");
        for (var e : list) {
            JsonObject v = e.getAsJsonObject();
            versions.add(new Entry(
                    Json.str(v, "id", "?"),
                    Json.str(v, "type", "?"),
                    Json.str(v, "url", ""),
                    Json.lng(v, "releaseTime", 0)));
        }
    }

    public List<Entry> byType(String... types) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : versions) {
            for (String t : types) {
                if (e.type().equals(t)) {
                    out.add(e);
                    break;
                }
            }
        }
        return out;
    }

    public Entry find(String id) {
        return versions.stream().filter(e -> e.id().equals(id)).findFirst().orElse(null);
    }

    public JsonObject fetchVersionJson(String id) throws IOException {
        Entry e = find(id);
        if (e == null) throw new IOException("Versione non trovata: " + id);
        return Http.getJson(e.url()).getAsJsonObject();
    }
}
