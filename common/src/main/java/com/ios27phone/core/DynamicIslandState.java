package com.ios27phone.core;

public final class DynamicIslandState {
    public enum Mode {
        NOTCH,          // Always-on pill notch
        SMALL_POPUP,    // Compact notification / alert pill
        EXTENDED_POPUP, // Expanded card (incoming call, active call, rich alert)
        INCOMING_CALL,
        OUTGOING_CALL,
        ACTIVE_CALL
    }

    public volatile Mode mode = Mode.NOTCH;
    public volatile String title = "iOS 27";
    public volatile String subtitle = "";
    public volatile String peerPhone10 = "";
    public volatile String activeCallId = "";
    public volatile long expiresAtMs = 0L;
    public volatile long callStartedAtMs = 0L;
    public volatile boolean muted = false;

    public void showNotch() {
        this.mode = Mode.NOTCH;
        this.title = "iOS 27";
        this.subtitle = "";
        this.expiresAtMs = 0L;
    }

    public void showSmallPopup(String title, String subtitle, long durationMs) {
        this.mode = Mode.SMALL_POPUP;
        this.title = title;
        this.subtitle = subtitle;
        this.expiresAtMs = System.currentTimeMillis() + durationMs;
    }

    public void showExtendedPopup(String title, String subtitle, long durationMs) {
        this.mode = Mode.EXTENDED_POPUP;
        this.title = title;
        this.subtitle = subtitle;
        this.expiresAtMs = System.currentTimeMillis() + durationMs;
    }

    public void showNotification(String title, String subtitle, long durationMs) {
        showSmallPopup(title, subtitle, durationMs);
    }

    public void showIncomingCall(String callId, String fromPhone10) {
        this.mode = Mode.INCOMING_CALL;
        this.activeCallId = callId;
        this.peerPhone10 = fromPhone10;
        this.title = "Incoming Call";
        this.subtitle = fromPhone10;
        this.muted = false;
        this.expiresAtMs = 0L;
    }

    public void startActiveCall(String callId, String peerPhone10) {
        this.mode = Mode.ACTIVE_CALL;
        this.activeCallId = callId;
        this.peerPhone10 = peerPhone10;
        this.title = "In Call";
        this.subtitle = peerPhone10;
        this.callStartedAtMs = System.currentTimeMillis();
        this.expiresAtMs = 0L;
    }

    public void showOutgoingCall(String callId, String peer) {
        showIncomingCall(callId, peer);
        mode = Mode.OUTGOING_CALL;
        title = "Calling";
    }

    public void endCall() {
        this.activeCallId = "";
        this.peerPhone10 = "";
        this.callStartedAtMs = 0L;
        this.muted = false;
        showNotch();
    }

    public void cyclePreview() {
        switch (this.mode) {
            case NOTCH -> showSmallPopup("iMessage", "Hey! Are you on the server?", 6000L);
            case SMALL_POPUP -> showExtendedPopup("Incoming Call", "Ahmed • 555-019-2834", 8000L);
            default -> showNotch();
        }
    }

    public void tick() {
        if ((mode == Mode.SMALL_POPUP || mode == Mode.EXTENDED_POPUP) && expiresAtMs > 0L) {
            if (System.currentTimeMillis() > expiresAtMs) {
                showNotch();
            }
        }
    }
}
