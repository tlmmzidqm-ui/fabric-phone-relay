package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import java.util.*;

/** Endless 3-lane Subway Surfers runner playable right inside the phone. */
final class SubwaySurfersScreen extends DeviceScreen {
    private static final class Entity {
        int lane; float y; boolean coin;
        Entity(int lane, float y, boolean coin) { this.lane = lane; this.y = y; this.coin = coin; }
    }

    private final List<Entity> entities = new ArrayList<>();
    private final Random rng = new Random();
    private int lane = 1; // 0, 1, 2
    private float jumpTimer;
    private int score, coins;
    private float speed = 2.6f, spawnTimer;
    private boolean gameOver;

    SubwaySurfersScreen(Screen previous) { super("Subway Surfers", previous); }

    @Override protected void init() {
        clearWidgets(); layout();
        button("‹ Back", left(), y + 13, 48, 16, this::onClose);
        if (gameOver) {
            button("Play Again", left() + 20, y + h / 2 + 28, wide() - 40, 22, this::restart);
        } else {
            int bw = (wide() - 6) / 3, by = y + h - 34;
            button("◀", left(), by, bw, 20, () -> lane = Math.max(0, lane - 1));
            button("▲ Jump", left() + bw + 3, by, bw, 20, this::jump);
            button("▶", left() + 2 * (bw + 3), by, bw, 20, () -> lane = Math.min(2, lane + 1));
        }
    }

    private void restart() {
        entities.clear(); lane = 1; jumpTimer = 0; score = 0; coins = 0;
        speed = 2.6f; spawnTimer = 0; gameOver = false; init();
    }

    private void jump() { if (jumpTimer <= 0 && !gameOver) jumpTimer = 14f; }

    @Override public void tick() {
        if (gameOver) return;
        score++;
        speed = Math.min(7.5f, 2.6f + score / 450f);
        if (jumpTimer > 0) jumpTimer--;
        spawnTimer -= speed;
        if (spawnTimer <= 0) {
            spawnTimer = 28 + rng.nextInt(18);
            int trainLane = rng.nextInt(3);
            entities.add(new Entity(trainLane, -24, false));
            if (rng.nextBoolean()) {
                int coinLane = (trainLane + 1 + rng.nextInt(2)) % 3;
                entities.add(new Entity(coinLane, -24, true));
            }
        }
        int trackH = h - 78;
        int playerY = trackH - 36;
        Iterator<Entity> it = entities.iterator();
        while (it.hasNext()) {
            Entity e = it.next();
            e.y += speed * 2.1f;
            if (e.y > trackH + 20) { it.remove(); continue; }
            if (e.lane == lane && e.y + 18 >= playerY && e.y <= playerY + 22) {
                if (e.coin) { coins++; score += 25; it.remove(); }
                else if (jumpTimer <= 2) {
                    gameOver = true;
                    AppStoreState.recordSubwayScore(score);
                    init();
                    return;
                }
            }
        }
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_ESCAPE) { onClose(); return true; }
        if (gameOver && (e.key() == InputConstants.KEY_SPACE || e.key() == InputConstants.KEY_RETURN)) { restart(); return true; }
        if (e.key() == InputConstants.KEY_LEFT || e.key() == InputConstants.KEY_A) { lane = Math.max(0, lane - 1); return true; }
        if (e.key() == InputConstants.KEY_RIGHT || e.key() == InputConstants.KEY_D) { lane = Math.min(2, lane + 1); return true; }
        if (e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_W || e.key() == InputConstants.KEY_SPACE) { jump(); return true; }
        return super.keyPressed(e);
    }

    @Override protected void renderContent(GuiGraphicsExtractor g, int mx, int my, float dt) {
        PhoneStyle.panel(g, x, y, w, h);
        int tx = x + 10, ty = y + 36, tw = w - 20, th = h - 78;
        // Track background
        g.fill(tx, ty, tx + tw, ty + th, 0xff2b303c);
        int laneW = tw / 3;
        for (int i = 1; i < 3; i++) {
            int lx = tx + i * laneW;
            g.fill(lx - 1, ty, lx + 1, ty + th, 0xff525b6e);
        }
        // Entities
        for (Entity e : entities) {
            int cx = tx + e.lane * laneW + laneW / 2;
            int ey = ty + (int) e.y;
            if (ey < ty - 20 || ey > ty + th) continue;
            if (e.coin) {
                PhoneStyle.rounded(g, cx - 6, ey, 12, 12, 6, 0xfffbbf24);
            } else {
                PhoneStyle.rounded(g, cx - laneW / 2 + 6, ey, laneW - 12, 22, 4, 0xffef4444);
                g.fill(cx - laneW / 2 + 10, ey + 4, cx + laneW / 2 - 10, ey + 10, 0xfffca5a5);
            }
        }
        // Player
        int px = tx + lane * laneW + laneW / 2;
        int py = ty + th - 36 - (int) (Math.sin(Math.min(1f, jumpTimer / 14f) * Math.PI) * 18);
        PhoneStyle.rounded(g, px - 10, py, 20, 22, 6, jumpTimer > 2 ? 0xff38bdf8 : 0xff22c55e);
        // HUD
        g.text(font, "Score: " + score, tx + 4, y + 20, 0xffffffff, false);
        g.text(font, "Best: " + AppStoreState.subwayHighScore(), x + w - 64, y + 20, 0xfffbbf24, false);
        if (gameOver) {
            PhoneStyle.rounded(g, tx + 10, y + h / 2 - 28, tw - 20, 88, 12, 0xdd111827);
            g.centeredText(font, "Game Over!", x + w / 2, y + h / 2 - 14, 0xffffffff);
            g.centeredText(font, "Score: " + score + "  Coins: " + coins, x + w / 2, y + h / 2 + 4, 0xfffbbf24);
        }
        super.renderContent(g, mx, my, dt);
    }
}
