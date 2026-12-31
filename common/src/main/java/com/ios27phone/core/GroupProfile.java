package com.ios27phone.core;

import java.util.ArrayList;
import java.util.List;

public final class GroupProfile {
    public String id, name, owner;
    public List<String> members = new ArrayList<>(), admins = new ArrayList<>();
    public List<ContactProfile.ChatMessage> messages = new ArrayList<>();
    public boolean archived;
    public boolean admin(String phone) { return admins.contains(phone); }
}
