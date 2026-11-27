package com.night.launcher.skins;

import com.night.launcher.auth.Account;
import com.night.launcher.util.Http;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

public class SkinManager {
    /** Carica una skin sull'account Minecraft (richiede login Microsoft). */
    public static void upload(Account account, Path skinPng, String variant) throws IOException {
        if (!account.isMsa()) throw new IOException("Serve un account Microsoft per cambiare skin");
        if (account.expired()) throw new IOException("Token scaduto: riloggati su Microsoft");
        Http.multipart("https://api.minecraftservices.com/minecraft/profile/skins",
                Map.of("Authorization", "Bearer " + account.accessToken),
                "file", skinPng,
                Map.of("variant", "slim".equals(variant) ? "slim" : "classic"),
                null);
    }

    public record SkinMeta(String url, String model) {
    }

    /** Legge la skin attiva del profilo autenticato. */
    public static SkinMeta current(Account account) throws IOException {
        String body = com.night.launcher.util.Http.getString(
                "https://api.minecraftservices.com/minecraft/profile");
        var profile = com.google.gson.JsonParser.parseString(body).getAsJsonObject();
        var skins = com.night.launcher.util.Json.arr(profile, "skins");
        if (skins == null) return null;
        for (var s : skins) {
            var so = s.getAsJsonObject();
            if ("ACTIVE".equals(com.night.launcher.util.Json.str(so, "state", ""))) {
                return new SkinMeta(com.night.launcher.util.Json.str(so, "url", null),
                        com.night.launcher.util.Json.str(so, "variant", "classic"));
            }
        }
        return null;
    }
}
