package com.ios27phone.core;

import java.util.*;

public final class PhoneActivity {
    public Set<String> blocked=new LinkedHashSet<>();
    public List<Call> calls=new ArrayList<>();
    public List<Read> pendingReads=new ArrayList<>();
    public boolean hideNotch;
    public boolean showIdleIsland;
    public boolean autoUpdate=true;
    public boolean autoOptionalMods=true;
    public String updateRepository="";
    public boolean blocksInitialized;
    public static final class Call {
        public String id, peer, direction, outcome;
        public boolean group;
        public boolean seen;
        public long time, duration;
    }
    public static final class Read {
        public String messageId, groupId;
    }
}
