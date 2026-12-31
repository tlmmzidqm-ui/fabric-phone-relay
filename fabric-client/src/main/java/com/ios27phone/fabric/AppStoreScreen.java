package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

final class AppStoreScreen extends DeviceScreen {
    private static final String[] IDS = { AppStoreState.SUBWAY, AppStoreState.RPS, AppStoreState.XO };
    private static final String[] NAMES = { "Subway Surfers", "RPS", "X/O" };
    private static final String[] SUBS = { "Endless 3-lane runner", "Rock Paper Scissors · Duel", "Tic-Tac-Toe · Duel" };
    private static final int[] COLORS = { 0xfff59e0b, 0xff8b5cf6, 0xffec4899 };
    private static final int[] ICONS = { 9, 10, 11 };

    private String downloadingId = "";
    private long downloadStartMs;
    private static final long DOWNLOAD_MS = 1100L;

    AppStoreScreen(Screen previous) { super("App Store", previous); }

    @Override protected void init() {
        clearWidgets(); layout();
        button("‹ Back", left(), y + 14, 52, 18, this::onClose);
        int rowTop = y + 58;
        int rowH = 62;
        for (int i = 0; i < IDS.length; i++) {
            final String id = IDS[i];
            int ry = rowTop + i * rowH;
            boolean installed = AppStoreState.isInstalled(id);
            boolean downloading = id.equals(downloadingId);
            if (downloading) {
                button("…", x + w - 58, ry + 14, 46, 20, () -> {});
            } else if (installed) {
                button("Open", x + w - 58, ry + 6, 46, 18, () -> openApp(id));
                button("Delete", x + w - 58, ry + 26, 46, 16, () -> {
                    AppStoreState.uninstall(id);
                    init();
                });
            } else {
                button("Get", x + w - 58, ry + 14, 46, 20, () -> {
                    downloadingId = id;
                    downloadStartMs = System.currentTimeMillis();
                    init();
                });
            }
        }
    }

    private void openApp(String id) {
        switch (id) {
            case AppStoreState.SUBWAY -> minecraft.gui.setScreen(new SubwaySurfersScreen(this));
            case AppStoreState.RPS -> minecraft.gui.setScreen(new RpsScreen(this));
            case AppStoreState.XO -> minecraft.gui.setScreen(new XoScreen(this));
        }
    }

    @Override public void tick() {
        if (!downloadingId.isEmpty() && System.currentTimeMillis() - downloadStartMs >= DOWNLOAD_MS) {
            AppStoreState.install(downloadingId);
            downloadingId = "";
            init();
        }
    }

    @Override protected void renderContent(GuiGraphicsExtractor g, int mx, int my, float dt) {
        PhoneStyle.panel(g, x, y, w, h);
        label(g, "App Store", y + 36, 0xffffffff);
        int rowTop = y + 58;
        int rowH = 62;
        for (int i = 0; i < IDS.length; i++) {
            int ry = rowTop + i * rowH;
            PhoneStyle.rounded(g, left(), ry, wide(), 52, 10, 0xff222530);
            PhoneStyle.rounded(g, left() + 8, ry + 10, 32, 32, 8, COLORS[i]);
            AppTransition.drawIconGlyph(g, left() + 24, ry + 26, 28, ICONS[i], COLORS[i]);
            g.text(font, PhoneStyle.fit(font, NAMES[i], wide() - 108), left() + 46, ry + 13, 0xffffffff, false);
            g.pose().pushMatrix();
            g.pose().translate(left() + 46, ry + 26);
            g.pose().scale(0.75f, 0.75f);
            g.text(font, SUBS[i], 0, 0, 0xffa6b0c2, false);
            g.pose().popMatrix();
            if (IDS[i].equals(downloadingId)) {
                float p = Math.min(1f, (System.currentTimeMillis() - downloadStartMs) / (float) DOWNLOAD_MS);
                int barX = left() + 46, barY = ry + 39, barW = wide() - 108;
                g.fill(barX, barY, barX + barW, barY + 4, 0xff3b4252);
                g.fill(barX, barY, barX + (int) (barW * p), barY + 4, 0xff3b82f6);
            }
        }
        label(g, "Apps stay saved on your device.", y + h - 24, 0xff8b95a7);
        super.renderContent(g, mx, my, dt);
    }
}
