package com.night.launcher.auth;

import com.google.gson.JsonObject;
import com.night.launcher.util.Http;
import com.night.launcher.util.Json;

import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

public class MicrosoftAuth {
    private final String clientId;

    public MicrosoftAuth(String clientId) {
        this.clientId = clientId;
    }

    public record DeviceCode(String deviceCode, String userCode, String verificationUri, long expiresAt, long interval) {
    }

    public record AuthResult(Account account, String error) {
    }

    public DeviceCode startDeviceCode() throws IOException {
        String body = Http.postForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode",
                Map.of("client_id", clientId, "scope", "XboxLive.signin offline_access"));
        JsonObject r = com.google.gson.JsonParser.parseString(body).getAsJsonObject();
        return new DeviceCode(
                r.get("device_code").getAsString(),
                r.get("user_code").getAsString(),
                r.get("verification_uri").getAsString(),
                System.currentTimeMillis() + Json.lng(r, "expires_in", 900) * 1000,
                Json.lng(r, "interval", 5));
    }

    /** Blocca finché l'utente non autorizza (o errore/timeout). */
    public AuthResult pollUntilDone(DeviceCode dc, Consumer<String> status) {
        while (System.currentTimeMillis() < dc.expiresAt()) {
            try {
                Thread.sleep(dc.interval() * 1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new AuthResult(null, "Annullato");
            }
            if (status != null) status.accept("In attesa di autorizzazione (" + dc.userCode() + ")...");
            String token;
            try {
                token = Http.postForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/token",
                        Map.of(
                                "grant_type", "urn:ietf:params:oauth:grant-type:device_code",
                                "client_id", clientId,
                                "device_code", dc.deviceCode()));
            } catch (IOException e) {
                String msg = e.getMessage();
                if (msg != null && (msg.contains("authorization_pending") || msg.contains("slow_down"))) continue;
                return new AuthResult(null, msg);
            }
            JsonObject t = com.google.gson.JsonParser.parseString(token).getAsJsonObject();
            if (t.has("access_token")) {
                try {
                    if (status != null) status.accept("Accesso con Xbox Live...");
                    return new AuthResult(finishLogin(t.get("access_token").getAsString(),
                            Json.str(t, "refresh_token", ""),
                            System.currentTimeMillis() + Json.lng(t, "expires_in", 3600) * 1000), null);
                } catch (IOException e) {
                    return new AuthResult(null, "Errore Xbox/Minecraft: " + e.getMessage());
                }
            }
        }
        return new AuthResult(null, "Tempo scaduto");
    }

    public AuthResult refresh(Account a) {
        try {
            String token = Http.postForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/token",
                    Map.of("grant_type", "refresh_token", "client_id", clientId, "refresh_token", a.refreshToken));
            JsonObject t = com.google.gson.JsonParser.parseString(token).getAsJsonObject();
            if (!t.has("access_token")) return new AuthResult(null, "Token scaduto: riloggarsi");
            return new AuthResult(finishLogin(t.get("access_token").getAsString(),
                    Json.str(t, "refresh_token", a.refreshToken),
                    System.currentTimeMillis() + Json.lng(t, "expires_in", 3600) * 1000), null);
        } catch (IOException e) {
            return new AuthResult(null, "Refresh fallito: " + e.getMessage());
        }
    }

    private Account finishLogin(String msaToken, String refreshToken, long expiresAt) throws IOException {
        JsonObject xbl = json(getXblToken(msaToken));
        JsonObject xblClaims = xbl.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject();
        String xblToken = xblClaims.get("Token").getAsString();
        String uhs = xblClaims.get("uhs").getAsString();

        JsonObject xsts = json(getXstsToken(xblToken));
        String xstsToken = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0)
                .getAsJsonObject().get("Token").getAsString();

        JsonObject loginReq = new JsonObject();
        loginReq.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken);
        JsonObject login = json(Http.postJson("https://api.minecraftservices.com/authentication/login_with_xbox",
                loginReq.toString(), Map.of()));
        String mcToken = Json.str(login, "access_token", "");

        JsonObject profile = json(Http.getString("https://api.minecraftservices.com/minecraft/profile"));

        Account a = new Account();
        a.type = "msa";
        a.name = Json.str(profile, "name", "Player");
        a.uuid = Json.str(profile, "id", "");
        a.accessToken = mcToken;
        a.refreshToken = refreshToken;
        a.expiresAt = expiresAt;
        a.skinUrl = skinUrlOf(profile);
        return a;
    }

    private String getXblToken(String msaToken) throws IOException {
        JsonObject req = new JsonObject();
        JsonObject props = new JsonObject();
        props.addProperty("AuthMethod", "RPS");
        props.addProperty("SiteName", "user.auth.xboxlive.com");
        props.addProperty("RpsTicket", "d=" + msaToken);
        req.add("Properties", props);
        req.addProperty("RelyingParty", "http://auth.xboxlive.com/");
        req.addProperty("TokenType", "JWT");
        return Http.postJson("https://user.auth.xboxlive.com/user/authenticate", req.toString(), Map.of());
    }

    private String getXstsToken(String xblToken) throws IOException {
        JsonObject req = new JsonObject();
        JsonObject props = new JsonObject();
        props.addProperty("SandboxId", "RETAIL");
        com.google.gson.JsonArray tokens = new com.google.gson.JsonArray();
        tokens.add(xblToken);
        props.add("UserTokens", tokens);
        req.add("Properties", props);
        req.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        req.addProperty("TokenType", "JWT");
        return Http.postJson("https://xsts.auth.xboxlive.com/xsts/authorize", req.toString(), Map.of());
    }

    private static JsonObject json(String s) {
        return com.google.gson.JsonParser.parseString(s).getAsJsonObject();
    }

    static String skinUrlOf(JsonObject profile) {
        var skins = Json.arr(profile, "skins");
        if (skins == null) return null;
        for (var s : skins) {
            var so = s.getAsJsonObject();
            if ("ACTIVE".equals(Json.str(so, "state", ""))) return Json.str(so, "url", null);
        }
        return null;
    }
}
