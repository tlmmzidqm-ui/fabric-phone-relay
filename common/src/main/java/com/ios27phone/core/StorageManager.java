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
    private final Path groupsDir;

    public StorageManager(Path configRoot) throws IOException {
        this.rootDir = configRoot.resolve("ios27phone");
        this.profilesDir = this.rootDir.resolve("profiles");
        this.groupsDir = this.rootDir.resolve("groups");
        Files.createDirectories(this.profilesDir);
        Files.createDirectories(this.groupsDir);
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
        if (!PhoneNumbers.valid(profile.phoneNumber10)) throw new IOException("Invalid phone number");
        Path file = profilesDir.resolve(profile.phoneNumber10 + ".json");
        Files.writeString(file, GSON.toJson(profile), StandardCharsets.UTF_8);
    }

    public Map<String, GroupProfile> loadGroups() throws IOException {
        Map<String,GroupProfile> map = new LinkedHashMap<>();
        try (var files=Files.list(groupsDir)) {
            files.filter(p->p.getFileName().toString().endsWith(".json")).forEach(p->{
                try {
                    GroupProfile g=GSON.fromJson(Files.readString(p),GroupProfile.class);
                    if (g!=null && validGroupId(g.id)) map.put(g.id,g);
                } catch (Exception ignored) {}
            });
        }
        return map;
    }
    private boolean validGroupId(String id) {
        return id!=null && id.matches("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}");
    }
    public void saveGroup(GroupProfile group) throws IOException {
        if (!validGroupId(group.id)) throw new IOException("Invalid group ID");
        Files.writeString(groupsDir.resolve(group.id+".json"),GSON.toJson(group));
    }
    public void deleteGroup(String id) throws IOException {
        if (validGroupId(id)) Files.deleteIfExists(groupsDir.resolve(id+".json"));
    }
    public PhoneActivity loadActivity() throws IOException {
        Path file=rootDir.resolve("activity.json");
        if (!Files.exists(file)) return null;
        return GSON.fromJson(Files.readString(file),PhoneActivity.class);
    }
    public void saveActivity(PhoneActivity activity) throws IOException {
        Files.writeString(rootDir.resolve("activity.json"),GSON.toJson(activity));
    }
}
