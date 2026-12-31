package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Coordinates iOS-style app icon open/close zoom animations between LauncherScreen and app screens. */
final class AppTransition {
    enum Phase { NONE, OPENING, CLOSING }

    private static final long OPEN_DURATION_NS = 290_000_000L;
    private static final long CLOSE_DURATION_NS = 270_000_000L;

    private static Phase phase = Phase.NONE;
    private static long startNs;
    private static int iconX, iconY, iconW, iconH;
    private static int fullX, fullY, fullW, fullH;
    private static int color;
    private static int appIndex = -1;

    private AppTransition() {}

    static void startOpen(int ix, int iy, int iw, int ih, int appColor, int index) {
        iconX = ix; iconY = iy; iconW = Math.max(8, iw); iconH = Math.max(8, ih);
        color = appColor; appIndex = index;
        phase = Phase.OPENING;
        startNs = System.nanoTime();
    }

    static void startClose(int fx, int fy, int fw, int fh, int ix, int iy, int iw, int ih, int appColor, int index) {
        fullX = fx; fullY = fy; fullW = Math.max(16, fw); fullH = Math.max(16, fh);
        iconX = ix; iconY = iy; iconW = Math.max(8, iw); iconH = Math.max(8, ih);
        color = appColor; appIndex = index;
        phase = Phase.CLOSING;
        startNs = System.nanoTime();
    }

    static boolean isOpening() {
        if (phase != Phase.OPENING) return false;
        if (System.nanoTime() - startNs >= OPEN_DURATION_NS) {
            phase = Phase.NONE;
            return false;
        }
        return true;
    }

    static boolean isClosing() {
        if (phase != Phase.CLOSING) return false;
        if (System.nanoTime() - startNs >= CLOSE_DURATION_NS) {
            phase = Phase.NONE;
            return false;
        }
        return true;
    }

    static float progress() {
        long duration = phase == Phase.OPENING ? OPEN_DURATION_NS : CLOSE_DURATION_NS;
        float raw = Math.min(1f, Math.max(0f, (System.nanoTime() - startNs) / (float) duration));
        // Snappy iOS-like ease-out curve.
        return 1f - (float) Math.pow(1.0 - raw, 3.6);
    }

    static int iconX() { return iconX; }
    static int iconY() { return iconY; }
    static int iconW() { return iconW; }
    static int iconH() { return iconH; }
    static int fullX() { return fullX; }
    static int fullY() { return fullY; }
    static int fullW() { return fullW; }
    static int fullH() { return fullH; }
    static int color() { return color; }
    static int appIndex() { return appIndex; }

    static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0x00ffffff);
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    static void drawIconGlyph(GuiGraphicsExtractor g, int cx, int cy, int size, int index, int bgColor) {
        if (index == 4) {
            for (int i = 0; i < Math.max(3, size / 4); i++)
                g.fill(cx - size / 8, cy - size / 5 + i, cx - size / 8 + i + 1, cy - size / 5 + i + 1, 0xffffffff);
            for (int i = 0; i < Math.max(3, size / 4); i++)
                g.fill(cx - size / 8, cy + size / 5 - i, cx - size / 8 + i + 1, cy + size / 5 - i + 1, 0xffffffff);
            return;
        }
        int u = Math.max(1, size / 12), white = 0xffffffff;
        switch (index) {
            case 0 -> {
                g.fill(cx - 4 * u, cy - 4 * u, cx - 2 * u, cy - 1 * u, white);
                g.fill(cx - 3 * u, cy - 2 * u, cx - 1 * u, cy + 1 * u, white);
                g.fill(cx - 1 * u, cy, cx + 2 * u, cy + 3 * u, white);
                g.fill(cx + 1 * u, cy + 2 * u, cx + 4 * u, cy + 4 * u, white);
            }
            case 1 -> {
                g.fill(cx - 4 * u, cy - 3 * u, cx + 4 * u, cy + 2 * u, white);
                g.fill(cx - 3 * u, cy + 2 * u, cx - 1 * u, cy + 4 * u, white);
            }
            case 2 -> {
                g.fill(cx - 2 * u, cy - 4 * u, cx + 2 * u, cy, white);
                g.fill(cx - 4 * u, cy + u, cx + 4 * u, cy + 4 * u, white);
            }
            case 3 -> {
                g.fill(cx - 4 * u, cy - 4 * u, cx + 4 * u, cy + 4 * u, white);
                g.fill(cx - 3 * u, cy - 3 * u, cx + 3 * u, cy + 3 * u, bgColor);
                g.fill(cx, cy - 2 * u, cx + u, cy + u, white);
                g.fill(cx, cy, cx + 2 * u, cy + u, white);
            }
            case 6 -> {
                g.fill(cx - 4 * u, cy - 3 * u, cx + u, cy + 3 * u, white);
                for (int i = 0; i < 4 * u; i++)
                    g.fill(cx + u, cy - 2 * u + i, cx + 2 * u + i, cy - 2 * u + i + 1, white);
            }
            case 7 -> {
                for (int i = -4 * u; i <= 4 * u; i++) {
                    int half = (int) Math.sqrt(16 * u * u - i * i);
                    if (half > 0) {
                        g.fill(cx - half, cy + i, cx - half + u, cy + i + 1, white);
                        g.fill(cx + half - u, cy + i, cx + half, cy + i + 1, white);
                    }
                }
                g.fill(cx - 3 * u, cy, cx + 3 * u, cy + u, white);
            }
            case 8 -> { // App Store (blue A)
                g.fill(cx - u, cy - 4 * u, cx + u, cy - 2 * u, white);
                g.fill(cx - 2 * u, cy - 2 * u, cx, cy + 4 * u, white);
                g.fill(cx, cy - 2 * u, cx + 2 * u, cy + 4 * u, white);
                g.fill(cx - 3 * u, cy + u, cx + 3 * u, cy + 2 * u, white);
            }
            case 9 -> { // Subway Surfers (rail + coin)
                g.fill(cx - 3 * u, cy - 4 * u, cx - 2 * u, cy + 4 * u, white);
                g.fill(cx + 2 * u, cy - 4 * u, cx + 3 * u, cy + 4 * u, white);
                g.fill(cx - 2 * u, cy - u, cx + 2 * u, cy + 2 * u, white);
                g.fill(cx - u, cy - 3 * u, cx + u, cy - u, 0xfffef08a);
            }
            case 10 -> { // RPS (scissors/hand)
                g.fill(cx - 3 * u, cy - 3 * u, cx + 3 * u, cy - u, white);
                g.fill(cx - 2 * u, cy - u, cx + 2 * u, cy + 3 * u, white);
                g.fill(cx - u, cy + 3 * u, cx + u, cy + 4 * u, white);
            }
            case 11 -> { // X/O grid
                g.fill(cx - 4 * u, cy - u, cx + 4 * u, cy, white);
                g.fill(cx - 4 * u, cy + u, cx + 4 * u, cy + 2 * u, white);
                g.fill(cx - u, cy - 4 * u, cx, cy + 4 * u, white);
                g.fill(cx + u, cy - 4 * u, cx + 2 * u, cy + 4 * u, white);
            }
            default -> {
                g.fill(cx - 4 * u, cy - 4 * u, cx + 4 * u, cy + 4 * u, white);
                g.fill(cx - 2 * u, cy - 2 * u, cx + 2 * u, cy + 2 * u, bgColor);
                g.fill(cx - u, cy - u, cx + u, cy + u, white);
            }
        }
    }
}
