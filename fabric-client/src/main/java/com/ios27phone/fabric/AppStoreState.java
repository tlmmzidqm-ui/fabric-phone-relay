package com.ios27phone.fabric;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.*;

/** Persists which optional App Store games are installed and their high scores. None are installed by default. */
final class AppStoreState {
    static final String SUBWAY = "subway_surfers";
    static final String RPS = "rps";
    static final String XO = "xo";

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("ios27phone/installed_apps.json");
    private static final Set<String> installed = new LinkedHashSet<>();
    private static int subwayHighScore;
    private static boolean loaded;

    private AppStoreState() {}

    static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.isRegularFile(FILE)) return;
            JsonObject obj = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            if (obj.has("installed") && obj.get("installed").isJsonArray()) {
                for (JsonElement e : obj.getAsJsonArray("installed")) {
                    String id = e.getAsString();
                    if (SUBWAY.equals(id) || RPS.equals(id) || XO.equals(id)) installed.add(id);
                }
            }
            if (obj.has("subwayHighScore")) subwayHighScore = Math.max(0, obj.get("subwayHighScore").getAsInt());
        } catch (Exception ignored) {}
    }

    private static synchronized void save() {
        try {
            Files.createDirectories(FILE.getParent());
            JsonObject obj = new JsonObject();
            JsonArray arr = new JsonArray();
            for (String id : installed) arr.add(id);
            obj.add("installed", arr);
            obj.addProperty("subwayHighScore", subwayHighScore);
            Files.writeString(FILE, obj.toString());
        } catch (Exception ignored) {}
    }

    static boolean isInstalled(String id) { load(); return installed.contains(id); }
    static void install(String id) { load(); installed.add(id); save(); }
    static void uninstall(String id) { load(); installed.remove(id); save(); }
    static int subwayHighScore() { load(); return subwayHighScore; }
    static void recordSubwayScore(int score) {
        load();
        if (score > subwayHighScore) { subwayHighScore = score; save(); }
    }
}
