package com.ios27phone.fabric;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

/** An isolated Chromium process controlled over its loopback DevTools connection. */
final class PhoneBrowser implements AutoCloseable, WebSocket.Listener {
    static final int WIDTH=390, HEIGHT=760;
    static final int WIDE_WIDTH=1280, WIDE_HEIGHT=720;
    final AtomicReference<byte[]> frame=new AtomicReference<>();
    volatile String status="Starting browser…";
    volatile String diagnostic="";
    private volatile boolean closed;
    private volatile Process process;
    private volatile Path profile;
    private volatile WebSocket socket;
    private final AtomicInteger sequence=new AtomicInteger();
    private volatile int responseId;
    private volatile String sendError="";
    private volatile int screenshotId=-1;
    private volatile long screenshotStarted;
    private volatile boolean castReceived;
    private volatile long lastCastFrame;
    private volatile int captureGeneration;
    private volatile int viewportWidth=WIDTH, viewportHeight=HEIGHT;
    String debug() { return "sent="+sequence.get()+" response="+responseId+" sendingDone="+sends.isDone()+" partial="+incoming.length()+" sendError="+sendError+" last="+diagnostic; }
    private CompletableFuture<?> sends=CompletableFuture.completedFuture(null);
    private final StringBuilder incoming=new StringBuilder();
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Path executable;
    private static final String MOBILE_UA="Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1";
    private static final String DESKTOP_UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";
    private volatile boolean expanded;
    private final String initialUrl;
    PhoneBrowser(Path executable) {
        this(executable,"https://m.youtube.com/");
    }
    PhoneBrowser(Path executable,String initialUrl) {
        this.executable=executable; this.initialUrl=initialUrl;
        Thread.ofVirtual().start(this::start);
    }
    static Path findBrowser() {
        String configured=System.getProperty("ios27phone.browser","");
        List<String> paths=new ArrayList<>();
        if (!configured.isBlank()) paths.add(configured);
        for (String env:List.of("PROGRAMFILES","PROGRAMFILES(X86)","LOCALAPPDATA")) {
            String base=System.getenv(env);
            if (base!=null) for (String suffix:List.of("Google/Chrome/Application/chrome.exe","Microsoft/Edge/Application/msedge.exe","Chromium/Application/chrome.exe"))
                paths.add(Path.of(base,suffix).toString());
        }
        paths.add(FabricLoader.getInstance().getConfigDir().resolve("ios27phone/browser/chrome-win64/chrome.exe").toString());
        paths.addAll(List.of("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome","/usr/bin/google-chrome","/usr/bin/chromium","/usr/bin/chromium-browser"));
        for (String p:paths) try { if (Files.isRegularFile(Path.of(p))) return Path.of(p); } catch (InvalidPathException ignored) {}
        return null;
    }
    private void start() {
        try {
            profile=Files.createTempDirectory("ios27phone-browser-");
            if (closed) return;
            process=new ProcessBuilder(executable.toString(),"--headless=new","--remote-debugging-port=0",
                    "--remote-debugging-address=127.0.0.1","--user-data-dir="+profile,
                    "--no-first-run","--no-default-browser-check","--disable-backgrounding-occluded-windows",
                    "--disable-renderer-backgrounding","--autoplay-policy=no-user-gesture-required",
                    "--window-size="+WIDTH+","+HEIGHT,"about:blank")
                    .redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (closed) { process.destroy(); return; }
            Path portFile=profile.resolve("DevToolsActivePort");
            for (int i=0;i<150 && !closed && !Files.exists(portFile) && process.isAlive();i++) Thread.sleep(100);
            if (closed) return;
            int port=Integer.parseInt(Files.readAllLines(portFile).getFirst().trim());
            String list=http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/json/list"))
                    .timeout(Duration.ofSeconds(5)).build(),HttpResponse.BodyHandlers.ofString()).body();
            String endpoint=null;
            for (JsonElement e:JsonParser.parseString(list).getAsJsonArray()) {
                JsonObject item=e.getAsJsonObject();
                if (item.has("type") && item.get("type").getAsString().equals("page")) {
                    endpoint=item.get("webSocketDebuggerUrl").getAsString(); break;
                }
            }
            if (endpoint==null || !endpoint.startsWith("ws://127.0.0.1:"+port+"/")) throw new IllegalStateException("Invalid browser endpoint");
            http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5)).buildAsync(URI.create(endpoint),this).join();
        } catch (Exception e) {
            if (!closed) { status="Browser failed to start. Check the Minecraft log."; LoggerFactory.getLogger("ios27phone").warn("Browser startup failed",e); }
            close();
        }
    }
    @Override public void onOpen(WebSocket ws) {
        if (closed) { ws.abort(); return; }
        socket=ws;
        send("Page.enable",new JsonObject());
        send("Page.bringToFront",new JsonObject());
        applyViewport();
        navigate(initialUrl); status="Loading YouTube…";
        ws.request(1);
        Thread.ofVirtual().start(()->{
            try { Thread.sleep(1500); startCapture(ws); } catch (InterruptedException ignored) {}
        });
    }
    private synchronized void startCapture(WebSocket ws) {
        if (closed || screenshotStarted!=0) return;
        screenshotStarted=System.currentTimeMillis();
        startStream(ws);
    }
    private synchronized void startStream(WebSocket ws) {
        int generation=++captureGeneration;
        castReceived=false; lastCastFrame=System.currentTimeMillis(); screenshotId=-1;
        JsonObject cast=new JsonObject(); cast.addProperty("format","jpeg"); cast.addProperty("quality",84);
        cast.addProperty("maxWidth",viewportWidth); cast.addProperty("maxHeight",viewportHeight);
        cast.addProperty("everyNthFrame",2); send("Page.startScreencast",cast);
        Thread.ofVirtual().start(()->{
            // Some Chromium builds stop sending screencast frames after navigation
            // or resize. Keep one JPEG screenshot in flight as a watchdog fallback.
            try { Thread.sleep(1200); } catch (InterruptedException e) { return; }
            while (!closed && generation==captureGeneration && !ws.isInputClosed()) {
                long now=System.currentTimeMillis();
                if ((!castReceived || now-lastCastFrame>1000) &&
                        (screenshotId==-1 || now-screenshotStarted>5000)) {
                    screenshotStarted=System.currentTimeMillis();
                    JsonObject p=new JsonObject(); p.addProperty("format","jpeg"); p.addProperty("quality",78); p.addProperty("fromSurface",true);
                    send("Page.captureScreenshot",p);
                }
                try { Thread.sleep(125); } catch (InterruptedException e) { return; }
            }
        });
    }
    @Override public CompletionStage<?> onText(WebSocket ws,CharSequence data,boolean last) {
        incoming.append(data);
        if (last) {
            try {
                diagnostic=incoming.substring(0,Math.min(160,incoming.length()));
                JsonObject msg=JsonParser.parseString(incoming.toString()).getAsJsonObject();
                if (msg.has("id")) responseId=msg.get("id").getAsInt();
                if (msg.has("id") && responseId==screenshotId) {
                    screenshotId=-1;
                    if (msg.has("result") && msg.getAsJsonObject("result").has("data")) {
                        frame.set(Base64.getDecoder().decode(msg.getAsJsonObject("result").get("data").getAsString())); status="";
                    }
                }
                if (msg.has("method") && "Page.loadEventFired".equals(msg.get("method").getAsString())) startCapture(ws);
                if (msg.has("error")) status="Browser protocol error: "+msg.getAsJsonObject("error").get("message").getAsString();
                if (msg.has("method") && "Page.screencastFrame".equals(msg.get("method").getAsString())) {
                    castReceived=true; lastCastFrame=System.currentTimeMillis();
                    JsonObject p=msg.getAsJsonObject("params"), ack=new JsonObject();
                    ack.add("sessionId",p.get("sessionId")); send("Page.screencastFrameAck",ack);
                    frame.set(Base64.getDecoder().decode(p.get("data").getAsString())); status="";
                }
            } catch (RuntimeException e) { status="Browser frame error: "+e.getClass().getSimpleName(); } finally { incoming.setLength(0); }
        }
        ws.request(1); return null;
    }
    synchronized void setExpanded(boolean expanded) {
        int w=expanded?WIDE_WIDTH:WIDTH, h=expanded?WIDE_HEIGHT:HEIGHT;
        if (w==viewportWidth && h==viewportHeight && this.expanded==expanded) return;
        this.expanded=expanded;
        viewportWidth=w; viewportHeight=h;
        if (screenshotStarted!=0) send("Page.stopScreencast",new JsonObject());
        applyViewport();
        if (screenshotStarted!=0 && socket!=null) startStream(socket);
    }
    int viewportWidth() { return viewportWidth; }
    int viewportHeight() { return viewportHeight; }
    private void applyViewport() {
        JsonObject ua=new JsonObject();
        ua.addProperty("userAgent",expanded?DESKTOP_UA:MOBILE_UA);
        send("Emulation.setUserAgentOverride",ua);
        JsonObject metrics=new JsonObject(); metrics.addProperty("width",viewportWidth); metrics.addProperty("height",viewportHeight);
        metrics.addProperty("deviceScaleFactor",1); metrics.addProperty("mobile",!expanded);
        send("Emulation.setDeviceMetricsOverride",metrics);
        JsonObject touch=new JsonObject();
        touch.addProperty("enabled",!expanded);
        touch.addProperty("maxTouchPoints",expanded?0:5);
        send("Emulation.setTouchEmulationEnabled",touch);
    }
    @Override public void onError(WebSocket ws,Throwable error) { if (!closed) status="Browser disconnected. Reopen YouTube to retry."; }
    @Override public CompletionStage<?> onClose(WebSocket ws,int code,String reason) {
        if (!closed) status="Browser disconnected. Reopen YouTube to retry."; return null;
    }
    private synchronized void send(String method,JsonObject params) {
        WebSocket ws=socket;
        if (closed || ws==null) return;
        int id=sequence.incrementAndGet();
        if (method.equals("Page.captureScreenshot")) screenshotId=id;
        JsonObject message=new JsonObject(); message.addProperty("id",id); message.addProperty("method",method); message.add("params",params);
        String json=message.toString();
        sends=sends.handle((v,e)->null).thenCompose(v->ws.sendText(json,true)).whenComplete((v,e)->{
            if (e!=null) sendError=e.toString();
        });
    }
    void navigate(String url) { JsonObject p=new JsonObject(); p.addProperty("url",url); send("Page.navigate",p); }
    void mouse(String type,double x,double y,int button,double delta) {
        if (!expanded && !type.equals("mouseWheel") && button==0) {
            if (type.equals("mousePressed")) {
                sendTouch("touchStart",x,y);
                dispatchMouse(type,x,y,button,delta);
                return;
            } else if (type.equals("mouseReleased")) {
                sendTouch("touchEnd",x,y);
                dispatchMouse(type,x,y,button,delta);
                return;
            } else if (type.equals("mouseMoved")) {
                sendTouch("touchMove",x,y);
                return;
            }
        }
        dispatchMouse(type,x,y,button,delta);
    }
    private void dispatchMouse(String type,double x,double y,int button,double delta) {
        JsonObject p=new JsonObject(); p.addProperty("type",type); p.addProperty("x",x); p.addProperty("y",y);
        if (type.equals("mouseWheel")) { p.addProperty("deltaX",0); p.addProperty("deltaY",delta); }
        else if (!type.equals("mouseMoved")) { p.addProperty("button",button==1?"middle":button==2?"right":"left"); p.addProperty("clickCount",1); }
        send("Input.dispatchMouseEvent",p);
    }
    private void sendTouch(String type,double x,double y) {
        JsonObject p=new JsonObject();
        p.addProperty("type",type);
        JsonArray pts=new JsonArray();
        if (!type.equals("touchEnd")) {
            JsonObject pt=new JsonObject();
            pt.addProperty("x",x); pt.addProperty("y",y);
            pt.addProperty("radiusX",4); pt.addProperty("radiusY",4);
            pt.addProperty("force",1.0); pt.addProperty("id",1);
            pts.add(pt);
        }
        p.add("touchPoints",pts);
        send("Input.dispatchTouchEvent",p);
    }
    void key(String type,int key,int modifiers) {
        JsonObject p=new JsonObject(); p.addProperty("type",type); p.addProperty("windowsVirtualKeyCode",key); p.addProperty("modifiers",modifiers);
        send("Input.dispatchKeyEvent",p);
    }
    void text(String text) { JsonObject p=new JsonObject(); p.addProperty("text",text); send("Input.insertText",p); }
    @Override public void close() {
        closed=true; WebSocket ws=socket; if (ws!=null) ws.abort();
        Process p=process;
        if (p!=null) { p.descendants().forEach(ProcessHandle::destroy); p.destroy(); }
        Path dir=profile;
        if (dir!=null) Thread.ofVirtual().start(()->{
            try {
                if (p!=null) p.waitFor(3,TimeUnit.SECONDS);
                for (int i=0;i<5;i++) {
                    try (var paths=Files.walk(dir)) {
                        for (Path path:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                        return;
                    } catch (java.io.IOException e) { Thread.sleep(500); }
                }
            } catch (Exception ignored) {}
        });
    }
}
