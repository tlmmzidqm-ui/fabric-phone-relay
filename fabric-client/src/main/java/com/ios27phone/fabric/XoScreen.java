package com.ios27phone.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import java.util.*;

/** Tic-Tac-Toe (X/O) game supporting Bot play and live duels with saved contacts. */
final class XoScreen extends DeviceScreen {
    private static final int[][] WINS = {
            {0,1,2},{3,4,5},{6,7,8},{0,3,6},{1,4,7},{2,5,8},{0,4,8},{2,4,6}
    };
    private final Random rng = new Random();
    private String mode = "MENU"; // MENU, BOT, DUEL
    private char[] board = new char[9];
    private String status = "";

    XoScreen(Screen previous) { super("X/O", previous); }

    @Override protected void init() {
        clearWidgets(); layout();
        button("‹ Back", left(), y + 13, 48, 16, () -> {
            if ("MENU".equals(mode)) onClose();
            else { GameDuelService.leaveXo(); mode = "MENU"; init(); }
        });
        if ("MENU".equals(mode)) {
            if (!GameDuelService.xoInviteFrom().isEmpty()) {
                button("Accept " + Ios27PhoneMod.name(GameDuelService.xoInviteFrom()), left(), y + 66, wide(), 22, () -> {
                    GameDuelService.acceptXo(); mode = "DUEL"; init();
                });
            }
            button("Play vs Bot", left(), y + 100, wide(), 24, () -> { mode = "BOT"; board = new char[9]; status = "Your turn (X)"; init(); });
            int i = 0;
            for (var p : Ios27PhoneMod.profiles().values()) {
                if (!p.isSavedContact() || i >= 4) continue;
                String num = p.phoneNumber10;
                button("Duel " + Ios27PhoneMod.name(num), left(), y + 148 + i * 24, wide(), 20, () -> {
                    GameDuelService.inviteXo(num); mode = "DUEL"; init();
                });
                i++;
            }
        } else {
            char[] active = "BOT".equals(mode) ? board : GameDuelService.xoBoard();
            int size = Math.min(46, (wide() - 12) / 3);
            int bx = x + (w - (size * 3 + 8)) / 2, by = y + 84;
            for (int i = 0; i < 9; i++) {
                final int cell = i;
                String label = active[i] == 0 ? "" : String.valueOf(active[i]);
                button(label, bx + (i % 3) * (size + 4), by + (i / 3) * (size + 4), size, size, () -> tap(cell));
            }
            button("Restart", left(), y + h - 38, wide(), 20, () -> {
                if ("BOT".equals(mode)) { board = new char[9]; status = "Your turn (X)"; }
                else if (!GameDuelService.xoPeer().isEmpty()) GameDuelService.inviteXo(GameDuelService.xoPeer());
                init();
            });
        }
    }

    private void tap(int cell) {
        if ("BOT".equals(mode)) {
            if (winner(board) != 0 || board[cell] != 0) return;
            board[cell] = 'X';
            if (winner(board) == 'X') { status = "You Win!"; init(); return; }
            if (full(board)) { status = "Draw!"; init(); return; }
            List<Integer> open = new ArrayList<>();
            for (int i = 0; i < 9; i++) if (board[i] == 0) open.add(i);
            board[open.get(rng.nextInt(open.size()))] = 'O';
            if (winner(board) == 'O') status = "Bot Wins!";
            else if (full(board)) status = "Draw!";
            init();
        } else {
            GameDuelService.sendXoMove(cell);
            init();
        }
    }

    private static char winner(char[] b) {
        for (int[] w : WINS) if (b[w[0]] != 0 && b[w[0]] == b[w[1]] && b[w[1]] == b[w[2]]) return b[w[0]];
        return 0;
    }
    private static boolean full(char[] b) { for (char c : b) if (c == 0) return false; return true; }

    @Override protected void renderContent(GuiGraphicsExtractor g, int mx, int my, float dt) {
        PhoneStyle.panel(g, x, y, w, h);
        label(g, "X / O", y + 36, 0xffffffff);
        if ("MENU".equals(mode)) {
            label(g, "Duel a contact:", y + 132, 0xffa6b0c2);
        } else {
            String msg = "BOT".equals(mode) ? status : GameDuelService.xoStatus();
            char[] active = "BOT".equals(mode) ? board : GameDuelService.xoBoard();
            char win = winner(active);
            if (win != 0) msg = win + " wins!";
            else if (full(active)) msg = "Draw!";
            label(g, msg, y + 58, 0xfffbbf24);
        }
        super.renderContent(g, mx, my, dt);
    }
}
