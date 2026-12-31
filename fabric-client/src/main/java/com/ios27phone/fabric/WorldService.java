package com.ios27phone.fabric;

import com.google.gson.JsonObject;
import com.ios27phone.core.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import java.net.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Host a singleplayer world through the phone relay, or open a local guest proxy. */
public final class WorldService {
    private static IntegratedServer host;
    private static boolean publishedHere, requesting, guestEntered;
    private static volatile int hostPort;
    private static String code="";
    private static String requestId="";
    private static volatile String status="";
    private static final Set<WorldTunnel> hostTunnels=ConcurrentHashMap.newKeySet();
    private static WorldLocalProxy guest;
    private WorldService() {}

    public static String code() { return code; }
    public static String status() { return status; }
    public static int guestPort() { return guest==null?0:guest.port(); }
    public static boolean hosting() { return host!=null; }
    private static String relay() {
        String url=Ios27PhoneMod.IDENTITY==null?null:Ios27PhoneMod.IDENTITY.relayUrl;
        return url==null || url.isBlank()?StorageManager.DEFAULT_RELAY_URL:url;
    }
    private static boolean send(String type,String invite) {
        if (Ios27PhoneMod.RELAY==null) return false;
        JsonObject o=RelayClient.packet(type); if (invite!=null) o.addProperty("code",invite);
        return Ios27PhoneMod.RELAY.send(o);
    }
    public static void startHost() {
        if (host!=null || requesting) return;
        Minecraft mc=Minecraft.getInstance(); IntegratedServer server=mc.getSingleplayerServer();
        if (server==null || mc.level==null) { status="Open a singleplayer world first"; return; }
        if (Ios27PhoneMod.RELAY==null || !Ios27PhoneMod.RELAY.isConnected()) { status="Connect to the phone relay first"; return; }
        try {
            boolean own=!server.isPublished();
            if (own) {
                int port;
                try (ServerSocket free=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) { port=free.getLocalPort(); }
                if (!publishWithoutCommands(server,port)) {
                    status="Could not open the world to LAN"; return;
                }
            }
            host=server; publishedHere=own; hostPort=server.getPort(); requesting=true;
            requestId=java.util.UUID.randomUUID().toString();
            JsonObject open=RelayClient.packet("world_open"); open.addProperty("requestId",requestId);
            if (!Ios27PhoneMod.RELAY.send(open)) { stopHost(); status="Relay unavailable"; return; }
            status="Creating invite…";
        } catch (Exception e) { status="Could not host world"; }
    }
    private static boolean publishWithoutCommands(IntegratedServer server,int port) throws Exception {
        var scope=MinecraftServer.MultiplayerScope.LAN;
        try {
            return (boolean)server.getClass().getMethod("publishServer",MinecraftServer.MultiplayerScope.class,boolean.class,int.class)
                    .invoke(server,scope,false,port);
        } catch (NoSuchMethodException e) {
            return (boolean)server.getClass().getMethod("publishServer",MinecraftServer.MultiplayerScope.class,
                    net.minecraft.world.level.GameType.class,boolean.class,int.class).invoke(server,scope,null,false,port);
        }
    }
    public static void stopHost() {
        if (!code.isEmpty()) send("world_close",code);
        hostPort=0; code=""; requestId=""; requesting=false;
        for (WorldTunnel tunnel:hostTunnels) tunnel.close(); hostTunnels.clear();
        IntegratedServer old=host; host=null;
        if (publishedHere && old!=null && old==Minecraft.getInstance().getSingleplayerServer() && old.isPublished()) old.unpublishServer();
        publishedHere=false; status="Hosting stopped";
    }
    public static void join(String invite) {
        invite=invite.trim().toLowerCase(java.util.Locale.ROOT);
        if (!invite.matches("[a-f0-9]{32}")) { status="Enter the 32-character invite"; return; }
        leaveGuest();
        try { guest=new WorldLocalProxy(relay(),invite,0,s->status=s); status="Ready to connect"; }
        catch (Exception e) { status="Could not start local connection"; }
    }
    public static void leaveGuest() {
        WorldVersionProxy.stop();
        if (guest!=null) { guest.close(); guest=null; }
        guestEntered=false;
    }
    private static void connectHost(String token) {
        int port=hostPort;
        if (port<=0 || !token.matches("[a-f0-9]{32}")) return;
        Thread.ofVirtual().start(()->{
            Socket local=new Socket();
            try {
                local.connect(new InetSocketAddress("127.0.0.1",port),5000); local.setTcpNoDelay(true);
                if (hostPort!=port) { local.close(); return; }
                hostTunnels.removeIf(WorldTunnel::isClosed);
                WorldTunnel tunnel=WorldTunnel.connect(WorldTunnel.endpoint(relay(),"token",token),local,s->status=s);
                hostTunnels.add(tunnel);
                if (hostPort!=port) tunnel.close();
            } catch (Exception e) { try { local.close(); } catch (Exception ignored) {} status="Could not connect to hosted world"; }
        });
    }
    public static boolean handle(JsonObject msg) {
        if (!msg.has("type")) return false;
        String type=msg.get("type").getAsString();
        if (type.equals("disconnected")) {
            Minecraft.getInstance().execute(()->{ if (host!=null) stopHost(); }); return false;
        }
        if (!type.startsWith("world_")) return false;
        Minecraft.getInstance().execute(()->{
            if (type.equals("world_ready") && msg.has("code")) {
                String received=msg.get("code").getAsString();
                String responseId=msg.has("requestId")?msg.get("requestId").getAsString():"";
                if (host==null || !requesting || !requestId.equals(responseId)) { send("world_close",received); return; }
                code=received; requesting=false; status="World is online";
            } else if (type.equals("world_connect") && msg.has("token")) connectHost(msg.get("token").getAsString());
            else if (type.equals("world_error")) {
                if (!msg.has("requestId") || !requestId.equals(msg.get("requestId").getAsString())) return;
                String reason=msg.has("message")?msg.get("message").getAsString():"World relay error";
                if (host!=null) stopHost(); status=reason;
            }
        });
        return true;
    }
    public static void tick() {
        Minecraft mc=Minecraft.getInstance();
        if (host!=null && (host!=mc.getSingleplayerServer() || Ios27PhoneMod.RELAY==null || !Ios27PhoneMod.RELAY.isConnected())) stopHost();
        if (guest!=null) {
            if (mc.level!=null && mc.getSingleplayerServer()==null) guestEntered=true;
            else if (guestEntered && mc.level==null) leaveGuest();
        }
    }
}
