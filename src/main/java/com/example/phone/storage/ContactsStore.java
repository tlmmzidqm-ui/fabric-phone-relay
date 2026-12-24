package com.example.phone.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ContactsStore {
    public static class Contact {
        public String name;
        public String phone;
        public String uuid;
    }

    private final List<Contact> contacts = new ArrayList<>();

    public List<Contact> all() {
        return Collections.unmodifiableList(contacts);
    }

    public void addManualContact(String name, String phone, String uuid) {
        Contact c = new Contact();
        c.name = (name == null || name.isBlank()) ? "Unknown" : name.trim();
        c.phone = PhoneNumberPolicy.normalizeOrNull(phone);
        c.uuid = uuid;
        contacts.add(c);
    }

    public String nicknameFor(String phoneOrUuid) {
        if (phoneOrUuid == null || phoneOrUuid.isBlank()) {
            return "Unknown";
        }
        String target = phoneOrUuid.trim();
        for (Contact c : contacts) {
            if (c == null) {
                continue;
            }
            boolean phoneMatch = c.phone != null && c.phone.equalsIgnoreCase(target);
            boolean uuidMatch = c.uuid != null && c.uuid.equalsIgnoreCase(target);
            if (phoneMatch || uuidMatch) {
                return (c.name != null && !c.name.isBlank()) ? c.name : c.phone;
            }
        }
        return target;
    }
}
