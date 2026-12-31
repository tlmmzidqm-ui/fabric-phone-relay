package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import java.util.*;

/** Rock Paper Scissors game supporting Bot play and live duels with saved contacts. */
final class RpsScreen extends DeviceScreen {
    private static final String[] MOVES = { "Rock", "Paper", "Scissors" };
    private final Random rng = new Random();
    private String mode = "MENU"; // MENU, BOT, DUEL
    private String myMove = "", botMove = "", result = "";
    private int botWins, botLosses;

    RpsScreen(Screen previous) { super("RPS", previous); }

    @Override protected void init() {
        clearWidgets(); layout();
        button("‹ Back", left(), y + 13, 48, 16, () -> {
            if ("MENU".equals(mode)) onClose();
            else { GameDuelService.leaveRps(); mode = "MENU"; init(); }
        });
        if ("MENU".equals(mode)) {
            if (!GameDuelService.rpsInviteFrom().isEmpty()) {
                button("Accept " + Ios27PhoneMod.name(GameDuelService.rpsInviteFrom()), left(), y + 66, wide(), 22, () -> {
                    GameDuelService.acceptRps(); mode = "DUEL"; init();
                });
            }
            button("Play vs Bot", left(), y + 100, wide(), 24, () -> { mode = "BOT"; myMove = ""; botMove = ""; result = ""; init(); });
            int i = 0;
            for (var p : Ios27PhoneMod.profiles().values()) {
                if (!p.isSavedContact() || i >= 4) continue;
                String num = p.phoneNumber10;
                button("Duel " + Ios27PhoneMod.name(num), left(), y + 148 + i * 24, wide(), 20, () -> {
                    GameDuelService.inviteRps(num); mode = "DUEL"; init();
                });
                i++;
            }
        } else {
            int bw = (wide() - 8) / 3, by = y + h - 68;
            for (int i = 0; i < 3; i++) {
                final String mv = MOVES[i];
                button(mv, left() + i * (bw + 4), by, bw, 24, () -> play(mv));
            }
            button("New Round", left(), y + h - 38, wide(), 20, () -> {
                myMove = ""; botMove = ""; result = ""; GameDuelService.resetRpsRound(); init();
            });
        }
    }

    private void play(String mv) {
        if ("BOT".equals(mode)) {
            myMove = mv;
            botMove = MOVES[rng.nextInt(3)];
            int r = GameDuelService.rpsOutcome(myMove, botMove);
            if (r > 0) { botWins++; result = "You Win!"; }
            else if (r < 0) { botLosses++; result = "Bot Wins!"; }
            else result = "Draw!";
        } else {
            GameDuelService.sendRpsMove(mv);
        }
    }

    @Override protected void renderContent(GuiGraphicsExtractor g, int mx, int my, float dt) {
        PhoneStyle.panel(g, x, y, w, h);
        label(g, "Rock Paper Scissors", y + 36, 0xffffffff);
        if ("MENU".equals(mode)) {
            label(g, "Duel a contact:", y + 132, 0xffa6b0c2);
        } else if ("BOT".equals(mode)) {
            label(g, "You: " + botWins + "  Bot: " + botLosses, y + 58, 0xfffbbf24);
            g.centeredText(font, myMove.isEmpty() ? "Pick your move" : "You: " + myMove + " vs " + botMove, x + w / 2, y + 110, 0xffffffff);
            g.centeredText(font, result, x + w / 2, y + 132, 0xff34d399);
        } else {
            String peer = GameDuelService.rpsPeer();
            label(g, "vs " + Ios27PhoneMod.name(peer), y + 58, 0xff93c5fd);
            label(g, "Score: " + GameDuelService.rpsWins() + " - " + GameDuelService.rpsLosses(), y + 74, 0xfffbbf24);
            String m1 = GameDuelService.rpsMyMove(), m2 = GameDuelService.rpsPeerMove();
            String msg = m1.isEmpty() ? "Pick your move" : m2.isEmpty() ? "Waiting for opponent…" : m1 + " vs " + m2;
            g.centeredText(font, msg, x + w / 2, y + 118, 0xffffffff);
            if (!m1.isEmpty() && !m2.isEmpty()) {
                int r = GameDuelService.rpsOutcome(m1, m2);
                g.centeredText(font, r > 0 ? "You Win!" : r < 0 ? "You Lose!" : "Draw!", x + w / 2, y + 138, 0xff34d399);
            }
        }
        super.renderContent(g, mx, my, dt);
    }
}
