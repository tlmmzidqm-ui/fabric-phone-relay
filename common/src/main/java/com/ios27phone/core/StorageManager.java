package com.ios27phone.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class StorageManager {
    public static final String DEFAULT_RELAY_URL = "wss://fabric-phone-relay.onrender.com";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path rootDir;
    private final Path profilesDir;

    public StorageManager(Path configRoot) throws IOException {
        this.rootDir = configRoot.resolve("ios27phone");
        this.profilesDir = this.rootDir.resolve("profiles");
        Files.createDirectories(this.profilesDir);
    }

    public PhoneIdentity loadOrCreateIdentity() throws IOException {
        Path file = rootDir.resolve("identity.json");
        if (!Files.exists(file)) {
            PhoneIdentity id = new PhoneIdentity();
            id.setupComplete = false;
            id.phoneNumber10 = PhoneIdentity.generatePermanentNumber("ios27phone");
            id.displayName = "iPhone User";
            id.relayUrl = DEFAULT_RELAY_URL;
            saveIdentity(id);
            return id;
        }
        String json = Files.readString(file, StandardCharsets.UTF_8);
        PhoneIdentity id = GSON.fromJson(json, PhoneIdentity.class);
        if (id == null) {
            id = new PhoneIdentity();
        }
        if (id.phoneNumber10 == null || id.phoneNumber10.length() != 10) {
            id.phoneNumber10 = PhoneIdentity.generatePermanentNumber("repair");
            saveIdentity(id);
        }
        if (id.relayUrl == null || id.relayUrl.isBlank()) {
            id.relayUrl = DEFAULT_RELAY_URL;
            saveIdentity(id);
        }
        return id;
    }

    public void saveIdentity(PhoneIdentity identity) throws IOException {
        Path file = rootDir.resolve("identity.json");
        Files.writeString(file, GSON.toJson(identity), StandardCharsets.UTF_8);
    }

    public Map<String, ContactProfile> loadAllProfiles() throws IOException {
        Map<String, ContactProfile> map = new LinkedHashMap<>();
        if (!Files.exists(profilesDir)) return map;
        try (var stream = Files.list(profilesDir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                try {
                    ContactProfile cp = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), ContactProfile.class);
                    if (cp != null && cp.phoneNumber10 != null) {
                        map.put(cp.phoneNumber10, cp);
                    }
                } catch (IOException ignored) {}
            });
        }
        return map;
    }

    public void saveProfile(ContactProfile profile) throws IOException {
        Path file = profilesDir.resolve(profile.phoneNumber10 + ".json");
        Files.writeString(file, GSON.toJson(profile), StandardCharsets.UTF_8);
    }
}
