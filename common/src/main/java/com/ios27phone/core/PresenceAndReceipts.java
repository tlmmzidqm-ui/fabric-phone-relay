package com.ios27phone.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PresenceAndReceipts {
    public enum DeliveryState { SENDING, SENT, DELIVERED, READ }

    public final Map<String, Boolean> onlineByPhone = new ConcurrentHashMap<>();
    public final Map<String, Long> typingUntilByPhone = new ConcurrentHashMap<>();

    public void setOnline(String phone10, boolean online) {
        if (phone10 != null) onlineByPhone.put(phone10, online);
    }

    public boolean isOnline(String phone10) {
        return Boolean.TRUE.equals(onlineByPhone.get(phone10));
    }

    public void markTyping(String phone10, boolean isTyping) {
        if (phone10 == null) return;
        if (isTyping) {
            typingUntilByPhone.put(phone10, System.currentTimeMillis() + 4500L);
        } else {
            typingUntilByPhone.remove(phone10);
        }
    }

    public boolean isTyping(String phone10) {
        Long until = typingUntilByPhone.get(phone10);
        if (until == null) return false;
        if (System.currentTimeMillis() > until) {
            typingUntilByPhone.remove(phone10);
            return false;
        }
        return true;
    }
}
