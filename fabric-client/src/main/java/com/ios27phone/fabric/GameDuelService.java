package com.ios27phone.fabric;

import com.google.gson.*;
import com.ios27phone.core.PhoneNumbers;
import net.minecraft.client.Minecraft;

/** Routes RPS and X/O duel packets over the existing encrypted chat_message channel so duels work with any relay. */
final class GameDuelService {
    static final String PREFIX = "__IOS27_GAME__:";

    private static volatile String rpsPeer = "", rpsMyMove = "", rpsPeerMove = "", rpsInviteFrom = "";
    private static volatile int rpsWins, rpsLosses;

    private static volatile String xoPeer = "", xoInviteFrom = "";
    private static volatile char xoMyMark = 'X';
    private static volatile char[] xoBoard = new char[9];
    private static volatile boolean xoMyTurn;
    private static volatile String xoStatus = "";

    private GameDuelService() {}

    static boolean receiveChat(String from, String text) {
        if (text == null || !text.startsWith(PREFIX)) return false;
        try {
            JsonObject m = JsonParser.parseString(text.substring(PREFIX.length())).getAsJsonObject();
            String game = m.has("g") ? m.get("g").getAsString() : "";
            String op = m.has("op") ? m.get("op").getAsString() : "";
            if ("rps".equals(game)) handleRps(from, op, m);
            else if ("xo".equals(game)) handleXo(from, op, m);
        } catch (Exception ignored) {}
        return true;
    }

    private static void send(String to, JsonObject payload) {
        if (!PhoneNumbers.valid(to) || Ios27PhoneMod.RELAY == null) return;
        String id = java.util.UUID.randomUUID().toString();
        Ios27PhoneMod.RELAY.message(to, PREFIX + payload, id);
    }

    // --- RPS ---
    static String rpsPeer() { return rpsPeer; }
    static String rpsInviteFrom() { return rpsInviteFrom; }
    static String rpsMyMove() { return rpsMyMove; }
    static String rpsPeerMove() { return rpsPeerMove; }
    static int rpsWins() { return rpsWins; }
    static int rpsLosses() { return rpsLosses; }

    static void inviteRps(String peer) {
        rpsPeer = peer; rpsMyMove = ""; rpsPeerMove = ""; rpsInviteFrom = "";
        JsonObject p = new JsonObject(); p.addProperty("g", "rps"); p.addProperty("op", "invite");
        send(peer, p);
    }
    static void acceptRps() {
        if (rpsInviteFrom.isEmpty()) return;
        rpsPeer = rpsInviteFrom; rpsInviteFrom = ""; rpsMyMove = ""; rpsPeerMove = "";
        JsonObject p = new JsonObject(); p.addProperty("g", "rps"); p.addProperty("op", "accept");
        send(rpsPeer, p);
    }
    static void sendRpsMove(String move) {
        rpsMyMove = move;
        if (!rpsPeer.isEmpty()) {
            JsonObject p = new JsonObject(); p.addProperty("g", "rps"); p.addProperty("op", "move"); p.addProperty("m", move);
            send(rpsPeer, p);
            checkRpsScore();
        }
    }
    static void resetRpsRound() { rpsMyMove = ""; rpsPeerMove = ""; }
    static void leaveRps() { rpsPeer = ""; rpsInviteFrom = ""; rpsMyMove = ""; rpsPeerMove = ""; }

    private static void handleRps(String from, String op, JsonObject m) {
        if ("invite".equals(op)) {
            rpsInviteFrom = from;
            Ios27PhoneMod.notifyMessage("RPS Duel", Ios27PhoneMod.name(from) + " challenged you!");
        } else if ("accept".equals(op)) {
            rpsPeer = from; rpsMyMove = ""; rpsPeerMove = "";
            Ios27PhoneMod.ISLAND.showNotification("RPS Duel", Ios27PhoneMod.name(from) + " accepted!", 4000);
        } else if ("move".equals(op) && from.equals(rpsPeer)) {
            rpsPeerMove = m.has("m") ? m.get("m").getAsString() : "";
            checkRpsScore();
        }
    }
    private static void checkRpsScore() {
        if (rpsMyMove.isEmpty() || rpsPeerMove.isEmpty()) return;
        int r = rpsOutcome(rpsMyMove, rpsPeerMove);
        if (r > 0) rpsWins++; else if (r < 0) rpsLosses++;
    }
    static int rpsOutcome(String a, String b) {
        if (a.equals(b)) return 0;
        if ((a.equals("Rock") && b.equals("Scissors")) || (a.equals("Paper") && b.equals("Rock")) || (a.equals("Scissors") && b.equals("Paper"))) return 1;
        return -1;
    }

    // --- X/O ---
    static String xoPeer() { return xoPeer; }
    static String xoInviteFrom() { return xoInviteFrom; }
    static char xoMyMark() { return xoMyMark; }
    static char[] xoBoard() { return xoBoard; }
    static boolean xoMyTurn() { return xoMyTurn; }
    static String xoStatus() { return xoStatus; }

    static void inviteXo(String peer) {
        xoPeer = peer; xoInviteFrom = ""; xoMyMark = 'X'; xoMyTurn = true;
        xoBoard = new char[9]; xoStatus = "Waiting for opponent…";
        JsonObject p = new JsonObject(); p.addProperty("g", "xo"); p.addProperty("op", "invite");
        send(peer, p);
    }
    static void acceptXo() {
        if (xoInviteFrom.isEmpty()) return;
        xoPeer = xoInviteFrom; xoInviteFrom = ""; xoMyMark = 'O'; xoMyTurn = false;
        xoBoard = new char[9]; xoStatus = "Opponent's turn (X)";
        JsonObject p = new JsonObject(); p.addProperty("g", "xo"); p.addProperty("op", "accept");
        send(xoPeer, p);
    }
    static void sendXoMove(int cell) {
        if (xoPeer.isEmpty() || !xoMyTurn || cell < 0 || cell > 8 || xoBoard[cell] != 0) return;
        xoBoard[cell] = xoMyMark;
        xoMyTurn = false;
        xoStatus = "Opponent's turn";
        JsonObject p = new JsonObject(); p.addProperty("g", "xo"); p.addProperty("op", "move"); p.addProperty("c", cell);
        send(xoPeer, p);
    }
    static void leaveXo() { xoPeer = ""; xoInviteFrom = ""; xoBoard = new char[9]; xoStatus = ""; }

    private static void handleXo(String from, String op, JsonObject m) {
        if ("invite".equals(op)) {
            xoInviteFrom = from;
            Ios27PhoneMod.notifyMessage("X/O Duel", Ios27PhoneMod.name(from) + " challenged you!");
        } else if ("accept".equals(op)) {
            xoPeer = from; xoMyMark = 'X'; xoMyTurn = true; xoBoard = new char[9]; xoStatus = "Your turn (X)";
            Ios27PhoneMod.ISLAND.showNotification("X/O Duel", Ios27PhoneMod.name(from) + " accepted!", 4000);
        } else if ("move".equals(op) && from.equals(xoPeer)) {
            int c = m.has("c") ? m.get("c").getAsInt() : -1;
            if (c >= 0 && c <= 8 && xoBoard[c] == 0) {
                xoBoard[c] = xoMyMark == 'X' ? 'O' : 'X';
                xoMyTurn = true;
                xoStatus = "Your turn (" + xoMyMark + ")";
            }
        }
    }
}
