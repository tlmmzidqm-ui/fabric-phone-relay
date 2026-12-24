package com.example.phone.profile;

import com.example.phone.storage.PhoneNumberPolicy;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AccountProfileStore {
    private final Map<String, String> immutableNumbersByKey = new ConcurrentHashMap<>();

    public String getOrCreateImmutableNumber(String accountKey, String existingStored) {
        String key = (accountKey == null || accountKey.isBlank()) ? "offline_default" : accountKey.trim();
        String normalizedExisting = PhoneNumberPolicy.normalizeOrNull(existingStored);
        if (normalizedExisting != null) {
            immutableNumbersByKey.putIfAbsent(key, normalizedExisting);
            return immutableNumbersByKey.get(key);
        }
        return immutableNumbersByKey.computeIfAbsent(key, k -> PhoneNumberPolicy.generateImmutableTenDigit());
    }
}
