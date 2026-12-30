package com.ios27phone.fabric;

import com.ios27phone.core.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class Ios27PhoneMod implements ClientModInitializer {
    public static final String MC_TARGET = "26.3";
    private static final Logger LOGGER = LoggerFactory.getLogger("ios27phone");
    public static PhoneIdentity IDENTITY;
    public static StorageManager STORAGE;
    public static final PresenceAndReceipts PRESENCE = new PresenceAndReceipts();
    public static final DynamicIslandState ISLAND = new DynamicIslandState();
    public static RelayClient RELAY;
    private static ScheduledExecutorService TICK_SCHEDULER;

    @Override
    public void onInitializeClient() {
        try {
            STORAGE = new StorageManager(FabricLoader.getInstance().getConfigDir());
            IDENTITY = STORAGE.loadOrCreateIdentity();
        } catch (Exception e) {
            LOGGER.error("[iOS27Phone] Failed to initialize storage, using fallback identity", e);
            IDENTITY = new PhoneIdentity();
            IDENTITY.phoneNumber10 = PhoneIdentity.generatePermanentNumber("fallback");
            IDENTITY.displayName = "iPhone User";
            IDENTITY.relayUrl = StorageManager.DEFAULT_RELAY_URL;
        }

        ISLAND.showNotch();

        try {
            RELAY = new RelayClient(IDENTITY.relayUrl, IDENTITY.phoneNumber10, PRESENCE, ISLAND, LOGGER::info);
            RELAY.start();
        } catch (Exception e) {
            LOGGER.error("[iOS27Phone] Failed to start relay client", e);
        }

        TICK_SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ios27phone-island-tick");
            t.setDaemon(true);
            return t;
        });
        TICK_SCHEDULER.scheduleAtFixedRate(ISLAND::tick, 100, 100, TimeUnit.MILLISECONDS);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (RELAY != null) RELAY.stop();
            if (TICK_SCHEDULER != null) TICK_SCHEDULER.shutdownNow();
        }, "ios27phone-shutdown"));
    }
}
