package com.night.launcher.auth;

import java.util.UUID;

public class Account {
    public String type;              // "msa" | "offline"
    public String name;
    public String uuid;
    public String accessToken;
    public String refreshToken;
    public long expiresAt;
    public String skinUrl;

    public static Account offline(String username) {
        Account a = new Account();
        a.type = "offline";
        a.name = username;
        a.uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes()).toString().replace("-", "");
        a.accessToken = "0";
        return a;
    }

    public String dashedUuid() {
        String u = uuid.replace("-", "");
        return u.length() == 32
                ? u.substring(0, 8) + "-" + u.substring(8, 12) + "-" + u.substring(12, 16) + "-" + u.substring(16, 20) + "-" + u.substring(20)
                : uuid;
    }

    public boolean isMsa() {
        return "msa".equals(type);
    }

    public boolean expired() {
        return isMsa() && System.currentTimeMillis() > expiresAt;
    }
}
