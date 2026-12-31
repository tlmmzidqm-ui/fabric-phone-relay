package com.ios27phone.core;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Bidirectional byte stream between a loopback TCP socket and a world relay. */
public final class WorldTunnel implements AutoCloseable, WebSocket.Listener {
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final Socket tcp;
    private final Consumer<String> report;
    private final AtomicBoolean closed=new AtomicBoolean();
    private volatile WebSocket ws;

    private WorldTunnel(Socket tcp,Consumer<String> report) { this.tcp=tcp; this.report=report; }
    public static URI endpoint(String relay,String key,String value) {
        if (!(key.equals("code") || key.equals("token")) || value==null || !value.matches("[a-f0-9]{32}"))
            throw new IllegalArgumentException("Invalid world invitation");
        if (relay.startsWith("https://")) relay="wss://"+relay.substring(8);
        if (relay.startsWith("http://")) relay="ws://"+relay.substring(7);
        URI uri=URI.create(relay);
        if (uri.getHost()==null || !("wss".equals(uri.getScheme()) || "ws".equals(uri.getScheme())))
            throw new IllegalArgumentException("Invalid relay address");
        try { return new URI(uri.getScheme(),null,uri.getHost(),uri.getPort(),"/world-tunnel",key+"="+value,null); }
        catch (URISyntaxException e) { throw new IllegalArgumentException(e); }
    }
    public static WorldTunnel connect(URI endpoint,Socket tcp,Consumer<String> report) {
        WorldTunnel tunnel=new WorldTunnel(tcp,report);
        String[] auth=endpoint.getRawQuery().split("=",2);
        String header=auth[0].equals("code")?"X-Phone-World-Code":"X-Phone-World-Token";
        URI address;
        try { address=new URI(endpoint.getScheme(),null,endpoint.getHost(),endpoint.getPort(),endpoint.getPath(),null,null); }
        catch (URISyntaxException e) { tunnel.close(); throw new IllegalArgumentException(e); }
        HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(15)).header(header,auth[1]).buildAsync(address,tunnel)
                .whenComplete((socket,error)->{ if (error!=null) { report.accept("World relay connection failed"); tunnel.close(); } });
        return tunnel;
    }
    @Override public synchronized void onOpen(WebSocket socket) {
        if (closed.get()) { socket.abort(); return; }
        ws=socket; socket.request(1);
        Thread.ofVirtual().start(()->{
            try (InputStream in=tcp.getInputStream()) {
                byte[] b=new byte[8192]; int n;
                while (!closed.get() && (n=in.read(b))!=-1) {
                    socket.sendBinary(ByteBuffer.wrap(b,0,n),true).join();
                }
            } catch (Exception ignored) {} finally { close(); }
        });
    }
    @Override public CompletionStage<?> onBinary(WebSocket socket,ByteBuffer bytes,boolean last) {
        try {
            byte[] b=new byte[bytes.remaining()]; bytes.get(b);
            tcp.getOutputStream().write(b); tcp.getOutputStream().flush(); socket.request(1);
        } catch (IOException e) { close(); }
        return null;
    }
    @Override public CompletionStage<?> onText(WebSocket socket,CharSequence text,boolean last) { close(); return null; }
    @Override public CompletionStage<?> onClose(WebSocket socket,int code,String reason) {
        if (!closed.get() && code==1008) report.accept("World unavailable or invite expired");
        close(); return null;
    }
    @Override public void onError(WebSocket socket,Throwable error) {
        if (!closed.get()) report.accept("World connection interrupted");
        close();
    }
    public boolean isClosed() { return closed.get(); }
    @Override public synchronized void close() {
        if (!closed.compareAndSet(false,true)) return;
        try { tcp.close(); } catch (IOException ignored) {}
        WebSocket socket=ws; if (socket!=null) socket.abort();
    }
}
