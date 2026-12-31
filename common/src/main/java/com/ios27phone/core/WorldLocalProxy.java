package com.ios27phone.core;

import java.io.IOException;
import java.net.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Local TCP endpoint for vanilla Minecraft, connected to a world invite. */
public final class WorldLocalProxy implements AutoCloseable {
    private final ServerSocket listener;
    private final Set<WorldTunnel> tunnels=ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed=new AtomicBoolean();
    private final java.net.URI endpoint;
    private final Consumer<String> report;

    public WorldLocalProxy(String relay,String code,int port,Consumer<String> report) throws IOException {
        endpoint=WorldTunnel.endpoint(relay,"code",code); this.report=report;
        listener=new ServerSocket(); listener.setReuseAddress(false);
        try { listener.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),port),8); }
        catch (IOException e) { listener.close(); throw e; }
        Thread.ofVirtual().start(this::accept);
    }
    public int port() { return listener.getLocalPort(); }
    private void accept() {
        while (!closed.get()) {
            try {
                Socket socket=listener.accept(); socket.setTcpNoDelay(true);
                tunnels.removeIf(WorldTunnel::isClosed);
                if (closed.get() || tunnels.size()>=8) { socket.close(); continue; }
                WorldTunnel tunnel=WorldTunnel.connect(endpoint,socket,report);
                tunnels.add(tunnel);
                if (closed.get()) tunnel.close();
            } catch (IOException e) { if (!closed.get()) report.accept("Local world proxy stopped"); break; }
        }
    }
    @Override public void close() {
        if (!closed.compareAndSet(false,true)) return;
        try { listener.close(); } catch (IOException ignored) {}
        for (WorldTunnel tunnel:tunnels) tunnel.close();
        tunnels.clear();
    }
}
