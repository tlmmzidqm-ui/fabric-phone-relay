package com.ios27phone.core;

import java.util.ArrayList;
import java.util.List;

public final class ContactProfile {
    public String phoneNumber10;
    public String customName;
    public boolean online;
    public long lastSeenEpochMs;
    public final List<ChatMessage> messages = new ArrayList<>();
    public final List<CallLogEntry> callLogs = new ArrayList<>();

    public static final class ChatMessage {
        public String messageId;
        public String senderPhone;
        public String recipientPhone;
        public String text;
        public long timestampMs;
        public boolean outgoing;
        public String deliveryState;
    }

    public static final class CallLogEntry {
        public String direction;
        public long timestampMs;
        public long durationSeconds;
    }
}
