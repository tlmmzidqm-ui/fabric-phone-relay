package com.ios27phone.fabric;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Opt-in webcam capture in an isolated Chromium process. Frames stay on loopback until sent to the call. */
final class WebcamCapture implements AutoCloseable {
    private final Consumer<byte[]> frames;
    private final String token=UUID.randomUUID().toString();
    private volatile boolean closed;
    private volatile HttpServer server;
    private volatile Process process;
    private volatile Path profile;
    volatile String status="Starting camera…";
    WebcamCapture(Consumer<byte[]> frames) {
        this.frames=frames;
        Thread.ofVirtual().start(this::start);
    }
    private void start() {
        try {
            Path browser=PhoneBrowser.findBrowser();
            if (browser==null) { status="Install Chrome or Edge to use the webcam"; return; }
            HttpServer http=HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),0);
            server=http;
            http.createContext("/"+token,exchange->{
                try {
                    String path=exchange.getRequestURI().getPath();
                    if (!exchange.getRemoteAddress().getAddress().isLoopbackAddress() || closed) { exchange.sendResponseHeaders(403,-1); return; }
                    if (path.equals("/"+token) && exchange.getRequestMethod().equals("GET")) {
                        byte[] page=page(token).getBytes(StandardCharsets.UTF_8);
                        exchange.getResponseHeaders().set("Content-Type","text/html; charset=utf-8");
                        exchange.getResponseHeaders().set("Cache-Control","no-store");
                        exchange.sendResponseHeaders(200,page.length); exchange.getResponseBody().write(page);
                    } else if (path.equals("/"+token+"/frame") && exchange.getRequestMethod().equals("POST")) {
                        byte[] data=exchange.getRequestBody().readNBytes(FaceTimeFrames.MAX_BYTES+1);
                        if (FaceTimeFrames.valid(data)) { status="Camera on"; frames.accept(data); }
                        exchange.sendResponseHeaders(204,-1);
                    } else if (path.equals("/"+token+"/error") && exchange.getRequestMethod().equals("POST")) {
                        String detail=new String(exchange.getRequestBody().readNBytes(120),StandardCharsets.UTF_8).replaceAll("[\\r\\n]+"," ").trim();
                        status=detail.isEmpty()?"Camera unavailable or permission denied":"Camera error: "+detail;
                        exchange.sendResponseHeaders(204,-1);
                    } else exchange.sendResponseHeaders(404,-1);
                } finally { exchange.close(); }
            });
            http.setExecutor(task->Thread.ofVirtual().start(task)); http.start();
            if (closed) { http.stop(0); return; }
            profile=Files.createTempDirectory("ios27phone-webcam-");
            process=new ProcessBuilder(browser.toString(),"--headless=new","--user-data-dir="+profile,
                    "--no-first-run","--no-default-browser-check","--disable-background-networking",
                    "--autoplay-policy=no-user-gesture-required",
                    "--use-fake-ui-for-media-stream","http://127.0.0.1:"+http.getAddress().getPort()+"/"+token)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (closed) close();
        } catch (Exception e) { status="Could not start camera"; close(); }
    }
    static String page(String token) {
        return """
            <!doctype html><meta charset="utf-8"><video autoplay muted playsinline></video><canvas width="192" height="108"></canvas>
            <script>
            (async()=>{
              try {
                const stream=await navigator.mediaDevices.getUserMedia({video:{facingMode:'user',width:320,height:240},audio:false});
                const video=document.querySelector('video'), canvas=document.querySelector('canvas'), ctx=canvas.getContext('2d');
                video.srcObject=stream; await video.play();
                async function send(){
                  if(video.readyState>=2){
                    ctx.drawImage(video,0,0,canvas.width,canvas.height);
                    const blob=await new Promise(r=>canvas.toBlob(r,'image/jpeg',0.38));
                    if(blob && blob.size<=7000) await fetch('./'+TOKEN+'/frame',{method:'POST',body:blob});
                  }
                  setTimeout(send,350);
                }
                send();
              } catch(e){ await fetch('./'+TOKEN+'/error',{method:'POST',body:(e&&e.name?e.name:'Error')+': '+(e&&e.message?e.message:'')}); }
            })();
            </script>
            """.replace("TOKEN","'"+token+"'");
    }
    @Override public void close() {
        closed=true;
        HttpServer http=server; if (http!=null) http.stop(0);
        Process p=process;
        if (p!=null) { p.descendants().toList().forEach(ProcessHandle::destroyForcibly); p.destroyForcibly(); }
        Path dir=profile;
        if (dir!=null) Thread.ofVirtual().start(()->{
            try {
                if (p!=null) p.waitFor(3,TimeUnit.SECONDS);
                for (int i=0;i<5;i++) try (var paths=Files.walk(dir)) {
                    for (Path path:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                    return;
                } catch (java.io.IOException e) { Thread.sleep(500); }
            } catch (Exception ignored) {}
        });
    }
}
