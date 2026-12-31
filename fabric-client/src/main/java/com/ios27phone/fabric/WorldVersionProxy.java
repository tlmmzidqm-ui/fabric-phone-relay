package com.ios27phone.fabric;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntConsumer;

/** Optional, isolated ViaProxy process for vanilla cross-version world connections. */
final class WorldVersionProxy {
    private static final String URL="https://github.com/ViaVersion/ViaProxy/releases/download/v3.5.1/ViaProxy-3.5.1.jar";
    private static final String SHA="d2e5a69bea90e3b5d9e1c8be182070f9af22b008d1ba2ddae998bd3961be660c";
    private static final AtomicLong generation=new AtomicLong();
    private static volatile Process proxy, accounts;
    static volatile String status="";
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(()->{
            Process p=proxy, a=accounts; if (p!=null) p.destroy(); if (a!=null) a.destroy();
        },"phone-world-proxy-shutdown"));
    }
    private WorldVersionProxy() {}
    static void stop() {
        generation.incrementAndGet(); Process p=proxy; proxy=null; if (p!=null) p.destroy(); status="";
    }
    static void openAccounts() {
        Thread.ofVirtual().start(()->{
            try {
                if (accounts!=null && accounts.isAlive()) { status="ViaProxy account window is already open"; return; }
                Path jar=ensureJar(); status="Opening ViaProxy account setup…";
                accounts=new ProcessBuilder(javaExecutable(true),"-jar",jar.toString()).directory(directory().toFile()).start();
                status="Add your Minecraft account in ViaProxy, then close it";
            } catch (Exception e) { status="Could not open ViaProxy account setup"; }
        });
    }
    static void start(int backend,IntConsumer ready) {
        stop(); long current=generation.get();
        if (backend<=0) { status="Local world tunnel is not ready"; return; }
        Thread.ofVirtual().start(()->{
            try {
                if (accounts!=null && accounts.isAlive()) { status="Close ViaProxy account setup first"; return; }
                Path jar=ensureJar();
                int port;
                try (ServerSocket socket=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) { port=socket.getLocalPort(); }
                if (generation.get()!=current) return;
                status="Starting version translator…";
                Process p=new ProcessBuilder(javaExecutable(false),"-Xmx512m","-jar",jar.toString(),"cli",
                        "--bind-address","127.0.0.1:"+port,"--backend-address","127.0.0.1:"+backend,
                        "--auth-method","ACCOUNT","--minecraft-account-index","0","--log-ips","false")
                        .directory(directory().toFile()).redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.appendTo(directory().resolve("proxy.log").toFile())).start();
                proxy=p;
                boolean listening=false;
                for (int i=0;i<200 && p.isAlive() && generation.get()==current;i++) {
                    try (Socket s=new Socket()) {
                        s.connect(new InetSocketAddress("127.0.0.1",port),100); listening=true; break;
                    } catch (IOException ignored) { Thread.sleep(100); }
                }
                if (!listening || generation.get()!=current) {
                    p.destroy(); if (generation.get()==current) status="Translator failed; check ViaProxy account setup"; return;
                }
                status="Translator ready";
                Minecraft.getInstance().execute(()->{ if (generation.get()==current) ready.accept(port); });
            } catch (Exception e) { if (generation.get()==current) status="Translator setup failed: "+e.getClass().getSimpleName(); }
        });
    }
    private static Path directory() throws IOException {
        Path dir=FabricLoader.getInstance().getConfigDir().resolve("ios27phone/viaproxy").toAbsolutePath();
        Files.createDirectories(dir); return dir;
    }
    private static String javaExecutable(boolean gui) {
        boolean win=System.getProperty("os.name").startsWith("Windows");
        Path p=Path.of(System.getProperty("java.home"),"bin",win?(gui?"javaw.exe":"java.exe"):"java");
        if (win && !Files.exists(p)) p=p.resolveSibling("java.exe");
        return p.toString();
    }
    private static synchronized Path ensureJar() throws Exception {
        Path dir=directory(), jar=dir.resolve("ViaProxy-3.5.1.jar");
        if (Files.isRegularFile(jar) && SHA.equals(UpdateInstaller.sha256(jar))) return jar;
        status="Downloading ViaProxy (about 53 MB)…";
        HttpClient http=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();
        var response=http.send(HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofMinutes(10)).build(),HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode()!=200) { response.body().close(); throw new IOException("Download failed"); }
        Path temp=Files.createTempFile(dir,"viaproxy-",".download");
        try {
            try (InputStream in=response.body(); OutputStream out=Files.newOutputStream(temp)) {
                byte[] b=new byte[65536]; long count=0; int n;
                while ((n=in.read(b))!=-1) { count+=n; if (count>90_000_000) throw new IOException("Download too large"); out.write(b,0,n); }
            }
            if (!SHA.equals(UpdateInstaller.sha256(temp))) throw new IOException("Digest mismatch");
            Files.move(temp,jar,StandardCopyOption.REPLACE_EXISTING); return jar;
        } finally { Files.deleteIfExists(temp); }
    }
}
