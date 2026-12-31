package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import java.util.*;

/** 60fps pseudo-3D Subway Surfers runner with player's Minecraft skin, Zombie chase, power-ups, input buffering, swipe gestures, and long draw distance. */
final class SubwaySurfersScreen extends DeviceScreen {
    private enum Kind { PARKED_TRAIN, ONCOMING_TRAIN, LOW_BARRIER, HIGH_BARRIER, COIN, MAGNET, JETPACK, MULTIPLIER, HOVERBOARD }

    private static final class Obj {
        final Kind kind;
        int lane; // -1, 0, 1
        float x;  // world X (for magnet pull)
        float y;  // world Y (for coin arcs / jetpack sky coins)
        float z;  // distance ahead of camera
        final int color;
        Obj(Kind kind, int lane, float y, float z, int color) {
            this.kind = kind; this.lane = lane; this.x = lane * LANE_SPACING; this.y = y; this.z = z; this.color = color;
        }
    }

    private static final int[] TRAIN_COLORS = { 0xffdc2626, 0xff2563eb, 0xff059669, 0xffeab308, 0xff7c3aed };
    private static final float NEAR_Z = 1.8f;
    private static final float FAR_Z = 140.0f; // Long draw distance so obstacles are spotted well ahead
    private static final float PLAYER_Z = 4.6f;
    private static final float LANE_SPACING = 1.65f;

    private final List<Obj> objects = new ArrayList<>();
    private final Random rng = new Random();

    // Player physics & state
    private int targetLane = 0;
    private float playerX = 0f, playerY = 0f, velY = 0f;
    private float rollTimer = 0f, runPhase = 0f, trackScroll = 0f;
    private float baseSpeed = 24f, currentSpeed = 24f;
    private float slowTimer = 0f;

    // Input buffering
    private int bufferedLane = 0; // -1 or +1
    private float bufferedLaneTimer = 0f;
    private float bufferedJumpTimer = 0f;
    private float bufferedRollTimer = 0f;
    private long lastSpaceTapMs = 0L;

    // Mouse swipe state
    private boolean swiping;
    private double swipeX0, swipeY0;

    // Zombie chase & stumble state (authentic Subway Surfers Inspector mechanic)
    private float zombieTimer = 6.0f; // >0 means zombie is chasing behind player
    private float zombieDist = 2.0f;  // distance behind player (small = right on tail)

    // Power-ups & juice
    private int hoverboards = 1;
    private float hoverboardActiveTimer = 0f;
    private float invulnTimer = 0f;
    private float magnetTimer = 0f;
    private float jetpackTimer = 0f;
    private float multiplierTimer = 0f;
    private float shakeTimer = 0f;
    private int coinStreak = 0;
    private float streakResetTimer = 0f;

    // Wave spawning & scoring
    private float spawnCooldown = 0.5f;
    private float skyCoinTimer = 0f;
    private int score, coins;
    private boolean gameOver;
    private String gameOverReason = "CAUGHT BY ZOMBIE!";
    private long lastFrameNs;

    SubwaySurfersScreen(Screen previous) { super("Subway Surfers", previous); }

    @Override protected void init() {
        clearWidgets(); layout();
        lastFrameNs = System.nanoTime();
        button("‹ Back", left(), y + 13, 46, 16, this::onClose);
        if (gameOver) {
            button("Play Again", left() + 20, y + h / 2 + 30, wide() - 40, 22, this::restart);
        } else {
            int bw = (wide() - 12) / 5, by = y + h - 29;
            button("◀", left(), by, bw, 18, () -> queueLane(-1));
            button("▲", left() + (bw + 3), by, bw, 18, this::queueJump);
            button("▼", left() + 2 * (bw + 3), by, bw, 18, this::queueRoll);
            button("▶", left() + 3 * (bw + 3), by, bw, 18, () -> queueLane(1));
            button("Board", left() + 4 * (bw + 3), by, bw, 18, this::activateHoverboard);
        }
    }

    private void restart() {
        objects.clear(); targetLane = 0; playerX = 0f; playerY = 0f; velY = 0f;
        rollTimer = 0f; runPhase = 0f; trackScroll = 0f;
        baseSpeed = 24f; currentSpeed = 24f; slowTimer = 0f;
        bufferedLane = 0; bufferedLaneTimer = 0f; bufferedJumpTimer = 0f; bufferedRollTimer = 0f;
        zombieTimer = 6.0f; zombieDist = 2.0f;
        hoverboards = 1; hoverboardActiveTimer = 0f; invulnTimer = 0f;
        magnetTimer = 0f; jetpackTimer = 0f; multiplierTimer = 0f;
        shakeTimer = 0f; coinStreak = 0; streakResetTimer = 0f;
        score = 0; coins = 0; spawnCooldown = 0.5f; skyCoinTimer = 0f;
        gameOver = false; lastFrameNs = System.nanoTime();
        playSound(SoundEvents.ZOMBIE_AMBIENT, 0.9f, 0.55f);
        init();
    }

    private void playSound(SoundEvent event, float pitch, float volume) {
        try { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume)); }
        catch (Exception ignored) {}
    }

    private void queueLane(int dir) {
        if (gameOver) return;
        float desiredX = targetLane * LANE_SPACING;
        if (Math.abs(playerX - desiredX) < 0.7f) {
            int next = Math.max(-1, Math.min(1, targetLane + dir));
            if (next != targetLane) {
                targetLane = next;
                playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.35f, 0.25f);
            }
        } else {
            bufferedLane = dir;
            bufferedLaneTimer = 0.18f;
        }
    }

    private void queueJump() {
        if (gameOver || jetpackTimer > 0f) return;
        if (playerY <= 0.08f) {
            velY = 9.8f;
            rollTimer = 0f;
            playSound(SoundEvents.RABBIT_JUMP, 1.1f, 0.35f);
        } else {
            bufferedJumpTimer = 0.18f;
        }
    }

    private void queueRoll() {
        if (gameOver || jetpackTimer > 0f) return;
        if (playerY > 0.12f) {
            velY = -18f; // fast-fall straight into roll
            bufferedRollTimer = 0.30f;
        }
        rollTimer = 0.65f;
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.85f, 0.22f);
    }

    private void activateHoverboard() {
        if (gameOver || hoverboardActiveTimer > 0f || hoverboards <= 0) return;
        hoverboards--;
        hoverboardActiveTimer = 14.0f;
        playSound(SoundEvents.PLAYER_LEVELUP, 1.4f, 0.45f);
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_ESCAPE) { onClose(); return true; }
        if (gameOver && (e.key() == InputConstants.KEY_SPACE || e.key() == InputConstants.KEY_RETURN)) { restart(); return true; }
        if (e.key() == InputConstants.KEY_LEFT || e.key() == InputConstants.KEY_A) { queueLane(-1); return true; }
        if (e.key() == InputConstants.KEY_RIGHT || e.key() == InputConstants.KEY_D) { queueLane(1); return true; }
        if (e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_W) { queueJump(); return true; }
        if (e.key() == InputConstants.KEY_SPACE) {
            long now = System.currentTimeMillis();
            if (now - lastSpaceTapMs < 280L) {
                activateHoverboard();
                lastSpaceTapMs = 0L;
            } else {
                lastSpaceTapMs = now;
                queueJump();
            }
            return true;
        }
        if (e.key() == InputConstants.KEY_DOWN || e.key() == InputConstants.KEY_S) { queueRoll(); return true; }
        if (e.key() == InputConstants.KEY_E) { activateHoverboard(); return true; }
        return super.keyPressed(e);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.checkHomeBarClick(e)) return true;
        if (!gameOver && e.button() == 0 && e.x() >= x + 6 && e.x() <= x + w - 6 && e.y() >= y + 32 && e.y() <= y + h - 34) {
            swiping = true; swipeX0 = e.x(); swipeY0 = e.y();
            return true;
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (swiping) {
            swiping = false;
            double dx = e.x() - swipeX0, dy = e.y() - swipeY0;
            if (Math.abs(dx) > 16 || Math.abs(dy) > 16) {
                if (Math.abs(dx) > Math.abs(dy)) queueLane(dx > 0 ? 1 : -1);
                else if (dy < 0) queueJump();
                else queueRoll();
            }
            return true;
        }
        return super.mouseReleased(e);
    }

    private void stepSimulation(float dt) {
        if (gameOver) return;

        // Escalating speed curve & stumble slow-down
        baseSpeed = Math.min(48f, baseSpeed + dt * 0.42f);
        if (slowTimer > 0f) {
            slowTimer = Math.max(0f, slowTimer - dt);
            currentSpeed = baseSpeed * 0.62f;
        } else {
            currentSpeed += (baseSpeed - currentSpeed) * Math.min(1f, dt * 4f);
        }

        // Power-up timers
        if (hoverboardActiveTimer > 0f) hoverboardActiveTimer = Math.max(0f, hoverboardActiveTimer - dt);
        if (invulnTimer > 0f) invulnTimer = Math.max(0f, invulnTimer - dt);
        if (magnetTimer > 0f) magnetTimer = Math.max(0f, magnetTimer - dt);
        if (multiplierTimer > 0f) multiplierTimer = Math.max(0f, multiplierTimer - dt);
        if (shakeTimer > 0f) shakeTimer = Math.max(0f, shakeTimer - dt);
        if (streakResetTimer > 0f) {
            streakResetTimer = Math.max(0f, streakResetTimer - dt);
            if (streakResetTimer <= 0f) coinStreak = 0;
        }

        // Zombie chase fade-out (not as fast as player unless player stumbles!)
        if (zombieTimer > 0f) {
            zombieTimer = Math.max(0f, zombieTimer - dt);
            float targetDist = slowTimer > 0f ? 1.35f : (1.5f + (1f - zombieTimer / 7.5f) * 5.5f);
            zombieDist += (targetDist - zombieDist) * Math.min(1f, dt * 3.5f);
        }

        trackScroll = (trackScroll + currentSpeed * dt) % 4.0f;
        runPhase += dt * (9.0f + currentSpeed * 0.24f);
        int mult = multiplierTimer > 0f ? 2 : 1;
        score += Math.max(1, (int) (currentSpeed * dt * 1.5f)) * mult;

        // Smooth lane glide + buffered lane switch
        float desiredX = targetLane * LANE_SPACING;
        playerX += (desiredX - playerX) * Math.min(1f, dt * 16f);
        if (bufferedLaneTimer > 0f) {
            bufferedLaneTimer = Math.max(0f, bufferedLaneTimer - dt);
            if (Math.abs(playerX - desiredX) < 0.28f) {
                int next = Math.max(-1, Math.min(1, targetLane + bufferedLane));
                bufferedLaneTimer = 0f;
                if (next != targetLane) {
                    targetLane = next;
                    playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.35f, 0.25f);
                }
            }
        }

        // Vertical physics (Jetpack vs normal jump)
        if (jetpackTimer > 0f) {
            jetpackTimer = Math.max(0f, jetpackTimer - dt);
            playerY += (4.3f - playerY) * Math.min(1f, dt * 6f);
            velY = 0f; rollTimer = 0f;
            skyCoinTimer -= dt;
            if (skyCoinTimer <= 0f) {
                skyCoinTimer = 0.16f;
                int skyLane = rng.nextInt(3) - 1;
                objects.add(new Obj(Kind.COIN, skyLane, 4.3f, FAR_Z * 0.65f, 0xfffbbf24));
            }
        } else {
            if (playerY > 0f || velY > 0f) {
                playerY += velY * dt;
                velY -= 27f * dt;
                if (playerY <= 0f) {
                    playerY = 0f; velY = 0f;
                    if (bufferedJumpTimer > 0f) {
                        bufferedJumpTimer = 0f;
                        velY = 9.8f;
                        playSound(SoundEvents.RABBIT_JUMP, 1.1f, 0.35f);
                    } else if (bufferedRollTimer > 0f) {
                        bufferedRollTimer = 0f;
                        rollTimer = 0.65f;
                    }
                }
            }
            if (rollTimer > 0f) rollTimer = Math.max(0f, rollTimer - dt);
            if (bufferedJumpTimer > 0f) bufferedJumpTimer = Math.max(0f, bufferedJumpTimer - dt);
            if (bufferedRollTimer > 0f) bufferedRollTimer = Math.max(0f, bufferedRollTimer - dt);
        }

        // Spawn guaranteed-fair waves well down the horizon (FAR_Z = 140)
        spawnCooldown -= dt;
        if (spawnCooldown <= 0f) {
            spawnCooldown = Math.max(0.55f, 1.25f - currentSpeed * 0.015f);
            spawnWave();
        }

        // Move objects, magnet pull, and collide
        Iterator<Obj> it = objects.iterator();
        while (it.hasNext()) {
            Obj o = it.next();
            float objSpeed = o.kind == Kind.ONCOMING_TRAIN ? currentSpeed * 1.48f : currentSpeed;
            o.z -= objSpeed * dt;
            if (o.z < NEAR_Z - 3.0f) { it.remove(); continue; }

            // Magnet pulls all coins across all 3 lanes!
            if (o.kind == Kind.COIN && magnetTimer > 0f && o.z < 26f && o.z > PLAYER_Z - 1f) {
                o.x += (playerX - o.x) * Math.min(1f, dt * 11f);
                o.y += (playerY + 0.9f - o.y) * Math.min(1f, dt * 11f);
            }

            boolean sameLane = Math.abs(playerX - o.x) < 0.80f;
            if (!sameLane) continue;

            if (o.kind == Kind.COIN) {
                if (Math.abs(o.z - PLAYER_Z) < 1.35f && Math.abs(playerY + 0.9f - o.y) < 1.85f) {
                    coins++;
                    coinStreak++;
                    streakResetTimer = 1.6f;
                    score += 20 * mult;
                    float pitch = Math.min(2.0f, 0.95f + coinStreak * 0.05f);
                    playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, 0.30f);
                    it.remove();
                }
            } else if (o.kind == Kind.MAGNET || o.kind == Kind.JETPACK || o.kind == Kind.MULTIPLIER || o.kind == Kind.HOVERBOARD) {
                if (Math.abs(o.z - PLAYER_Z) < 1.4f) {
                    collectPowerUp(o.kind);
                    it.remove();
                }
            } else if (jetpackTimer <= 0f && invulnTimer <= 0f) {
                if ((o.kind == Kind.PARKED_TRAIN || o.kind == Kind.ONCOMING_TRAIN)
                        && o.z < PLAYER_Z + 1.1f && o.z > PLAYER_Z - 4.4f && playerY < 1.9f) {
                    handleCrash(it);
                } else if (o.kind == Kind.LOW_BARRIER && Math.abs(o.z - PLAYER_Z) < 0.85f && playerY < 0.85f) {
                    handleCrash(it);
                } else if (o.kind == Kind.HIGH_BARRIER && Math.abs(o.z - PLAYER_Z) < 0.85f && rollTimer <= 0.05f && playerY < 1.6f) {
                    handleCrash(it);
                }
            }
        }
    }

    private void spawnWave() {
        int openLane = rng.nextInt(3) - 1; // Guarantee at least ONE completely passable lane!
        int pattern = rng.nextInt(6);
        if (pattern <= 1) {
            // Parked & oncoming trains in the other lanes, coin arc in open lane
            for (int l = -1; l <= 1; l++) {
                if (l == openLane) continue;
                if (rng.nextInt(10) < 7) {
                    Kind k = rng.nextInt(3) == 0 ? Kind.ONCOMING_TRAIN : Kind.PARKED_TRAIN;
                    objects.add(new Obj(k, l, 0f, FAR_Z, TRAIN_COLORS[rng.nextInt(TRAIN_COLORS.length)]));
                }
            }
            for (int i = 0; i < 5; i++) {
                objects.add(new Obj(Kind.COIN, openLane, 0.85f, FAR_Z - 4f + i * 2.6f, 0xfffbbf24));
            }
        } else if (pattern == 2) {
            // Low barrier with an arcing coin line over it
            objects.add(new Obj(Kind.LOW_BARRIER, openLane, 0f, FAR_Z, 0xffef4444));
            for (int i = -2; i <= 2; i++) {
                float arcY = 0.85f + (1f - (i * i) / 5.5f) * 1.4f;
                objects.add(new Obj(Kind.COIN, openLane, arcY, FAR_Z + i * 1.9f, 0xfffbbf24));
            }
        } else if (pattern == 3) {
            // High roll-under barrier with low coin line
            objects.add(new Obj(Kind.HIGH_BARRIER, openLane, 0f, FAR_Z, 0xfff97316));
            for (int i = 0; i < 4; i++) {
                objects.add(new Obj(Kind.COIN, openLane, 0.55f, FAR_Z - 2f + i * 2.2f, 0xfffbbf24));
            }
        } else {
            // Mixed oncoming train + barrier wave leaving openLane completely free
            int trainLane = openLane == -1 ? 1 : -1;
            objects.add(new Obj(Kind.ONCOMING_TRAIN, trainLane, 0f, FAR_Z, TRAIN_COLORS[rng.nextInt(TRAIN_COLORS.length)]));
            for (int i = 0; i < 5; i++) {
                objects.add(new Obj(Kind.COIN, openLane, 0.85f, FAR_Z - 3f + i * 2.5f, 0xfffbbf24));
            }
        }

        // Occasional power-up in the safe lane
        if (rng.nextInt(5) == 0) {
            Kind p = switch (rng.nextInt(4)) {
                case 0 -> Kind.MAGNET;
                case 1 -> Kind.JETPACK;
                case 2 -> Kind.MULTIPLIER;
                default -> Kind.HOVERBOARD;
            };
            objects.add(new Obj(p, openLane, 1.0f, FAR_Z - 9f, 0xff38bdf8));
        }
    }

    private void collectPowerUp(Kind k) {
        playSound(SoundEvents.PLAYER_LEVELUP, 1.25f, 0.45f);
        switch (k) {
            case MAGNET -> magnetTimer = 9.0f;
            case JETPACK -> { jetpackTimer = 6.5f; skyCoinTimer = 0.05f; }
            case MULTIPLIER -> multiplierTimer = 10.0f;
            case HOVERBOARD -> hoverboards = Math.min(9, hoverboards + 1);
            default -> {}
        }
    }

    private void handleCrash(Iterator<Obj> it) {
        shakeTimer = 0.35f;
        it.remove();
        // Hoverboard shield absorbs one crash!
        if (hoverboardActiveTimer > 0f) {
            hoverboardActiveTimer = 0f;
            invulnTimer = 1.6f;
            playSound(SoundEvents.ANVIL_LAND, 1.2f, 0.45f);
            return;
        }
        // If Zombie is already right on your tail -> CAUGHT!
        if (zombieTimer > 0f) {
            gameOver = true;
            gameOverReason = "CAUGHT BY ZOMBIE!";
            AppStoreState.recordSubwayScore(score);
            playSound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.9f, 0.55f);
            init();
            return;
        }
        // First stumble: slow down and Zombie starts chasing right behind you!
        slowTimer = 1.6f;
        zombieTimer = 7.5f;
        zombieDist = 1.35f;
        invulnTimer = 1.1f;
        playSound(SoundEvents.ZOMBIE_AMBIENT, 0.85f, 0.55f);
    }

    private float projX(float wx, float z, float vpX, float focal) {
        return vpX + (wx * focal) / Math.max(NEAR_Z, z);
    }

    private float projY(float wy, float z, float vpY, float camY, float focal) {
        return vpY + ((camY - wy) * focal) / Math.max(NEAR_Z, z);
    }

    @Override protected void renderContent(GuiGraphicsExtractor g, int mx, int my, float dt) {
        long now = System.nanoTime();
        float elapsed = Math.min(0.05f, Math.max(0.001f, (now - lastFrameNs) / 1_000_000_000f));
        lastFrameNs = now;
        stepSimulation(elapsed);

        PhoneStyle.panel(g, x, y, w, h);
        int vx = x + 6, vy = y + 32, vw = w - 12, vh = h - 66;
        g.enableScissor(vx, vy, vx + vw, vy + vh);

        // Screen shake offset on crash
        float shakeX = shakeTimer > 0f ? (float) (Math.sin(now * 0.08) * shakeTimer * 12f) : 0f;
        float shakeY = shakeTimer > 0f ? (float) (Math.cos(now * 0.11) * shakeTimer * 10f) : 0f;
        float vpX = vx + vw * 0.5f + shakeX;
        float vpY = vy + vh * 0.25f + shakeY;
        float focal = vw * 0.95f;
        float camY = jetpackTimer > 0f ? 5.6f : 2.75f;

        // Sky & atmospheric horizon fog gradient
        g.fillGradient(vx, vy, vx + vw, (int) vpY + 10, 0xff1d4ed8, 0xffbae6fd);
        PhoneStyle.rounded(g, (int) vpX - 18, (int) vpY - 34, 36, 36, 18, 0x55fef08a);

        // Scrolling city skyline buildings on both sides
        int horizonY = (int) vpY;
        int[] bHeights = { 48, 30, 56, 26, 40, 62, 34, 48 };
        for (int i = 0; i < bHeights.length; i++) {
            int bh = bHeights[i];
            int bxL = vx + i * 9 - 2;
            int bxR = vx + vw - (i + 1) * 9 + 2;
            int col = (i % 2 == 0) ? 0xff334155 : 0xff475569;
            g.fill(bxL, horizonY - bh, bxL + 8, horizonY + 2, col);
            g.fill(bxR, horizonY - bh, bxR + 8, horizonY + 2, col);
        }

        // Ground & gravel corridor
        g.fillGradient(vx, horizonY, vx + vw, vy + vh, 0xff94a3b8, 0xff292524);

        // Perspective-projected 3 railway tracks with scrolling sleepers & steel rails
        for (int sy = horizonY + 1; sy < vy + vh; sy += 2) {
            float z = (camY * focal) / Math.max(1f, sy - vpY);
            if (z < NEAR_Z || z > FAR_Z) continue;
            float leftEdge = projX(-2.55f, z, vpX, focal);
            float rightEdge = projX(2.55f, z, vpX, focal);
            boolean isTie = ((int) ((z + trackScroll) * 1.4f)) % 2 == 0;
            g.fill((int) leftEdge, sy, (int) rightEdge, sy + 2, isTie ? 0xff44403c : 0xff36322f);
            g.fill(vx, sy, (int) leftEdge, sy + 2, isTie ? 0xff3f6212 : 0xff365314);
            g.fill((int) rightEdge, sy, vx + vw, sy + 2, isTie ? 0xff3f6212 : 0xff365314);
            for (int l = -1; l <= 1; l++) {
                float lx = l * LANE_SPACING;
                int r1 = (int) projX(lx - 0.42f, z, vpX, focal);
                int r2 = (int) projX(lx + 0.42f, z, vpX, focal);
                int rw = Math.max(1, (int) (2.5f / Math.max(2f, z * 0.12f)));
                g.fill(r1, sy, r1 + rw, sy + 2, 0xffcbd5e1);
                g.fill(r2, sy, r2 + rw, sy + 2, 0xffcbd5e1);
            }
        }

        // Painter's algorithm sort (far -> near)
        List<Obj> sorted = new ArrayList<>(objects);
        sorted.sort((a, b) -> Float.compare(b.z, a.z));
        for (Obj o : sorted) {
            if (o.z <= NEAR_Z || o.z > FAR_Z) continue;
            drawObject(g, o, vpX, vpY, camY, focal);
        }

        // Player character (using REAL Minecraft skin texture when in-game!)
        drawPlayerCharacter(g, vpX, vpY, camY, focal);

        // Chasing Zombie behind the player (fades as it falls behind!)
        if (zombieTimer > 0f && !gameOver) {
            drawChasingZombie(g, vpX, vpY, camY, focal);
        }

        g.disableScissor();

        // HUD
        int mult = multiplierTimer > 0f ? 2 : 1;
        g.text(font, score + (mult > 1 ? " x2" : ""), vx + 4, y + 20, mult > 1 ? 0xfffbbf24 : 0xffffffff, false);
        g.centeredText(font, "● " + coins, x + w / 2, y + 20, 0xfffbbf24);
        g.text(font, "Best:" + AppStoreState.subwayHighScore(), x + w - 58, y + 20, 0xff93c5fd, false);

        // Active power-up badges
        int badgeY = vy + 4;
        if (hoverboardActiveTimer > 0f) { g.text(font, "BOARD " + (int) Math.ceil(hoverboardActiveTimer) + "s", vx + 4, badgeY, 0xff38bdf8, false); badgeY += 10; }
        else if (hoverboards > 0) { g.text(font, "Boards: " + hoverboards + " [E]", vx + 4, badgeY, 0xffe0f2fe, false); badgeY += 10; }
        if (magnetTimer > 0f) { g.text(font, "MAGNET " + (int) Math.ceil(magnetTimer) + "s", vx + 4, badgeY, 0xfff87171, false); badgeY += 10; }
        if (jetpackTimer > 0f) { g.text(font, "JETPACK " + (int) Math.ceil(jetpackTimer) + "s", vx + 4, badgeY, 0xfffbbf24, false); badgeY += 10; }
        if (multiplierTimer > 0f) { g.text(font, "2x SCORE " + (int) Math.ceil(multiplierTimer) + "s", vx + 4, badgeY, 0xff4ade80, false); }

        if (gameOver) {
            PhoneStyle.rounded(g, vx + 10, y + h / 2 - 30, vw - 20, 94, 12, 0xee0f172a);
            g.centeredText(font, gameOverReason, x + w / 2, y + h / 2 - 16, 0xfff87171);
            g.centeredText(font, "Score: " + score + "  Coins: " + coins, x + w / 2, y + h / 2 + 4, 0xfffbbf24);
        }
        super.renderContent(g, mx, my, dt);
    }

    private void drawObject(GuiGraphicsExtractor g, Obj o, float vpX, float vpY, float camY, float focal) {
        float z = o.z;
        if (o.kind == Kind.COIN) {
            float bob = (float) Math.sin(runPhase * 0.9f + z) * 0.14f;
            float cx = projX(o.x, z, vpX, focal);
            float cy = projY(o.y + bob, z, vpY, camY, focal);
            float rad = Math.max(1.5f, (0.34f * focal) / z);
            float spinW = Math.max(1f, rad * (0.35f + 0.65f * Math.abs((float) Math.cos(runPhase * 1.1f + z * 0.5f))));
            PhoneStyle.rounded(g, (int) (cx - spinW), (int) (cy - rad), Math.max(2, (int) (spinW * 2)), Math.max(2, (int) (rad * 2)), (int) rad, 0xfffbbf24);
            return;
        }
        if (o.kind == Kind.MAGNET || o.kind == Kind.JETPACK || o.kind == Kind.MULTIPLIER || o.kind == Kind.HOVERBOARD) {
            float cx = projX(o.x, z, vpX, focal);
            float cy = projY(1.05f + (float) Math.sin(runPhase) * 0.18f, z, vpY, camY, focal);
            int rad = Math.max(3, (int) ((0.46f * focal) / z));
            int col = switch (o.kind) {
                case MAGNET -> 0xffef4444;
                case JETPACK -> 0xfff59e0b;
                case MULTIPLIER -> 0xff22c55e;
                default -> 0xff38bdf8;
            };
            PhoneStyle.rounded(g, (int) cx - rad, (int) cy - rad, rad * 2, rad * 2, rad / 2, col);
            String glyph = switch (o.kind) { case MAGNET -> "M"; case JETPACK -> "J"; case MULTIPLIER -> "2x"; default -> "H"; };
            if (rad >= 6) g.centeredText(font, glyph, (int) cx, (int) cy - 4, 0xffffffff);
            return;
        }
        if (o.kind == Kind.PARKED_TRAIN || o.kind == Kind.ONCOMING_TRAIN) {
            float x1 = projX(o.x - 0.68f, z, vpX, focal);
            float x2 = projX(o.x + 0.68f, z, vpX, focal);
            float yTop = projY(2.38f, z, vpY, camY, focal);
            float yBot = projY(0f, z, vpY, camY, focal);
            float zBack = z + 5.8f;
            float bx1 = projX(o.x - 0.68f, zBack, vpX, focal);
            float bx2 = projX(o.x + 0.68f, zBack, vpX, focal);
            float byTop = projY(2.38f, zBack, vpY, camY, focal);
            g.fill((int) Math.min(x1, bx1), (int) byTop, (int) Math.max(x2, bx2), (int) yTop + 1, 0xffe2e8f0);
            int tw = Math.max(2, (int) (x2 - x1)), th = Math.max(2, (int) (yBot - yTop));
            PhoneStyle.rounded(g, (int) x1, (int) yTop, tw, th, 2, o.color);
            if (tw > 5 && th > 6) {
                g.fill((int) x1 + Math.max(1, tw / 6), (int) yTop + Math.max(1, th / 6),
                        (int) x2 - Math.max(1, tw / 6), (int) yTop + th / 2, 0xff0f172a);
                g.fill((int) x1, (int) yTop + (int) (th * 0.58f), (int) x2, (int) yTop + (int) (th * 0.68f), 0xfff8fafc);
                int hl = Math.max(1, tw / 5);
                boolean flash = o.kind == Kind.ONCOMING_TRAIN && ((int) (runPhase * 2) % 2 == 0);
                int lightCol = flash ? 0xffffffff : 0xfffef08a;
                g.fill((int) x1 + 1, (int) yBot - hl - 1, (int) x1 + 1 + hl, (int) yBot - 1, lightCol);
                g.fill((int) x2 - 1 - hl, (int) yBot - hl - 1, (int) x2 - 1, (int) yBot - 1, lightCol);
            }
            return;
        }
        if (o.kind == Kind.LOW_BARRIER) {
            float x1 = projX(o.x - 0.62f, z, vpX, focal);
            float x2 = projX(o.x + 0.62f, z, vpX, focal);
            float yTop = projY(0.95f, z, vpY, camY, focal);
            float yBot = projY(0f, z, vpY, camY, focal);
            int bw = Math.max(2, (int) (x2 - x1)), bh = Math.max(2, (int) (yBot - yTop));
            g.fill((int) x1, (int) yTop, (int) x2, (int) yTop + Math.max(2, bh / 2), 0xffef4444);
            g.fill((int) x1, (int) yTop + bh / 3, (int) x2, (int) yTop + bh / 2, 0xffffffff);
            g.fill((int) x1, (int) yTop, (int) x1 + Math.max(1, bw / 8), (int) yBot, 0xff9ca3af);
            g.fill((int) x2 - Math.max(1, bw / 8), (int) yTop, (int) x2, (int) yBot, 0xff9ca3af);
            return;
        }
        if (o.kind == Kind.HIGH_BARRIER) {
            float x1 = projX(o.x - 0.68f, z, vpX, focal);
            float x2 = projX(o.x + 0.68f, z, vpX, focal);
            float yTop = projY(2.1f, z, vpY, camY, focal);
            float yMid = projY(1.1f, z, vpY, camY, focal);
            float yBot = projY(0f, z, vpY, camY, focal);
            int bw = Math.max(2, (int) (x2 - x1));
            g.fill((int) x1, (int) yTop, (int) x2, (int) yMid, 0xfff97316);
            g.fill((int) x1 + 1, (int) yTop + (int) ((yMid - yTop) * 0.4f), (int) x2 - 1, (int) yMid - 1, 0xfffef08a);
            g.fill((int) x1, (int) yTop, (int) x1 + Math.max(1, bw / 9), (int) yBot, 0xff64748b);
            g.fill((int) x2 - Math.max(1, bw / 9), (int) yTop, (int) x2, (int) yBot, 0xff64748b);
        }
    }

    private void drawPlayerCharacter(GuiGraphicsExtractor g, float vpX, float vpY, float camY, float focal) {
        // Flash briefly during invulnerability frames after shield break / stumble
        if (invulnTimer > 0f && ((int) (invulnTimer * 18) % 2 == 0)) return;

        float px = projX(playerX, PLAYER_Z, vpX, focal);
        float groundY = projY(0f, PLAYER_Z, vpY, camY, focal);
        float py = projY(playerY, PLAYER_Z, vpY, camY, focal);

        // Ground shadow
        float shadowScale = Math.max(0.4f, 1f - playerY * 0.14f);
        PhoneStyle.rounded(g, (int) (px - 10 * shadowScale), (int) (groundY - 3), (int) (20 * shadowScale), 6, 3, 0x66000000);

        // Active Hoverboard glow under feet
        if (hoverboardActiveTimer > 0f) {
            PhoneStyle.rounded(g, (int) px - 13, (int) py - 3, 26, 6, 3, 0xff38bdf8);
            PhoneStyle.rounded(g, (int) px - 10, (int) py - 2, 20, 4, 2, 0xffe0f2fe);
        }

        boolean rolling = rollTimer > 0f;
        int swing = (int) (Math.sin(runPhase) * 4.5f);
        Identifier skin = minecraft.player != null ? minecraft.player.getSkin().body().texturePath() : null;

        if (skin != null && !rolling) {
            int top = (int) py - 32;
            // Legs (back UV)
            g.blit(RenderPipelines.GUI_TEXTURED, skin, (int) px - 6, (int) py - 12 + swing, 12f, 20f, 6, 12, 4, 12, 64, 64);
            g.blit(RenderPipelines.GUI_TEXTURED, skin, (int) px,     (int) py - 12 - swing, 28f, 52f, 6, 12, 4, 12, 64, 64);
            // Arms (back UV)
            g.blit(RenderPipelines.GUI_TEXTURED, skin, (int) px - 11, top + 8 - swing, 52f, 20f, 5, 12, 4, 12, 64, 64);
            g.blit(RenderPipelines.GUI_TEXTURED, skin, (int) px + 6,  top + 8 + swing, 44f, 52f, 5, 12, 4, 12, 64, 64);
            // Torso (back UV)
            g.blit(RenderPipelines.GUI_TEXTURED, skin, (int) px - 6, top + 8, 32f, 20f, 12, 12, 8, 12, 64, 64);
            // Head (back UV)
            g.blit(RenderPipelines.GUI_TEXTURED, skin, (int) px - 6, top - 4, 24f, 8f, 12, 12, 8, 8, 64, 64);
        } else {
            int bodyH = rolling ? 12 : 20;
            int top = (int) py - bodyH;
            if (!rolling) {
                g.fill((int) px - 6, (int) py - 8 + swing, (int) px - 2, (int) py, 0xff1e3a8a);
                g.fill((int) px + 2, (int) py - 8 - swing, (int) px + 6, (int) py, 0xff1e3a8a);
            }
            PhoneStyle.rounded(g, (int) px - 7, top, 14, rolling ? 11 : 13, 3, 0xff0ea5e9);
            if (!rolling) {
                PhoneStyle.rounded(g, (int) px - 5, top - 9, 10, 9, 4, 0xfffde68a);
                PhoneStyle.rounded(g, (int) px - 6, top - 11, 12, 4, 2, 0xffef4444);
            }
        }

        // Jetpack flames when flying
        if (jetpackTimer > 0f) {
            int flame = 6 + rng.nextInt(8);
            g.fill((int) px - 5, (int) py - 10, (int) px - 2, (int) py - 10 + flame, 0xfff97316);
            g.fill((int) px + 2, (int) py - 10, (int) px + 5, (int) py - 10 + flame, 0xfffef08a);
        }
    }

    private void drawChasingZombie(GuiGraphicsExtractor g, float vpX, float vpY, float camY, float focal) {
        // Slowly shrinks & drops back as zombie falls behind
        float z = Math.max(NEAR_Z + 0.1f, PLAYER_Z - zombieDist * 0.45f);
        float scale = Math.max(0.45f, 1.0f - (zombieDist - 1.35f) * 0.12f);
        float fade = Math.min(1f, zombieTimer / 2.2f);
        int alpha = (int) (fade * 255);
        if (alpha <= 10) return;

        int zx = (int) projX(playerX * 0.92f, z, vpX, focal);
        int zy = (int) projY(0f, z, vpY, camY, focal) + (int) (12 * (1f - scale));
        int swing = (int) (Math.sin(runPhase * 1.15f) * 4f * scale);

        int green = (alpha << 24) | 0x4d7c0f;
        int shirt = (alpha << 24) | 0x0f766e;
        int pants = (alpha << 24) | 0x1e3a8a;

        int bw = Math.max(4, (int) (14 * scale));
        int bh = Math.max(6, (int) (26 * scale));
        // Legs
        g.fill(zx - bw / 2, zy - bh / 3 + swing, zx - 1, zy, pants);
        g.fill(zx + 1, zy - bh / 3 - swing, zx + bw / 2, zy, pants);
        // Torso
        g.fill(zx - bw / 2, zy - bh * 2 / 3, zx + bw / 2, zy - bh / 3, shirt);
        // Outstretched arms
        g.fill(zx - bw / 2 - 4, zy - bh * 2 / 3, zx - bw / 2, zy - bh / 2, green);
        g.fill(zx + bw / 2, zy - bh * 2 / 3, zx + bw / 2 + 4, zy - bh / 2, green);
        // Zombie head
        g.fill(zx - bw / 2, zy - bh, zx + bw / 2, zy - bh * 2 / 3, green);
    }
}
