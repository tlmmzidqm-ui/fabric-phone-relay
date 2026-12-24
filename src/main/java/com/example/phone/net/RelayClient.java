package com.example.phone.net;

import com.example.phone.storage.ContactsStore;
import com.example.phone.storage.PhoneNumberPolicy;
import java.util.List;

public class RelayClient {
    public record IncomingEvent(String callerPhone, String callerUuid, String callerName, String preview) {}

    public void drainIncomingToStore(List<IncomingEvent> events, ContactsStore store) {
        if (events == null || events.isEmpty() || store == null) {
            return;
        }
        for (IncomingEvent ev : events) {
            if (ev == null) {
                continue;
            }
            String safePhone = PhoneNumberPolicy.normalizeOrNull(ev.callerPhone());
            String lookupKey = safePhone != null ? safePhone : ev.callerUuid();
            String displayName = store.nicknameFor(lookupKey);
            if ("Unknown".equals(displayName) && ev.callerName() != null && !ev.callerName().isBlank()) {
                displayName = ev.callerName().trim();
            }
            @SuppressWarnings("unused")
            String ignored = displayName;
        }
    }
}
