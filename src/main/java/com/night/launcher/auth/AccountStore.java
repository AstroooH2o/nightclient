package com.night.launcher.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class AccountStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    public List<Account> accounts = new ArrayList<>();
    public String selectedUuid;

    public AccountStore(Path file) {
        this.file = file;
        load();
    }

    private void load() {
        try {
            if (Files.exists(file)) {
                AccountStore s = GSON.fromJson(Files.readString(file), AccountStore.class);
                if (s != null) {
                    accounts = s.accounts != null ? s.accounts : new ArrayList<>();
                    selectedUuid = s.selectedUuid;
                }
            }
        } catch (Exception e) {
            System.err.println("Impossibile leggere gli account: " + e.getMessage());
        }
    }

    public void save() {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this));
        } catch (IOException e) {
            System.err.println("Impossibile salvare gli account: " + e.getMessage());
        }
    }

    public Optional<Account> selected() {
        return accounts.stream().filter(a -> a.uuid.equals(selectedUuid)).findFirst()
                .or(() -> accounts.stream().findFirst());
    }

    public void upsert(Account a) {
        accounts.removeIf(x -> x.uuid.equals(a.uuid));
        accounts.add(a);
        selectedUuid = a.uuid;
        save();
    }

    public void remove(Account a) {
        accounts.removeIf(x -> x.uuid.equals(a.uuid));
        if (a.uuid.equals(selectedUuid)) selectedUuid = accounts.isEmpty() ? null : accounts.get(0).uuid;
        save();
    }
}
