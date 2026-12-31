package com.ios27phone.fabric;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.zip.*;

/** Downloads Chrome for Testing from Google's official release feed on explicit request. */
final class BrowserInstaller {
    static volatile String status="";
    static volatile boolean running;
    static boolean supported() { return System.getProperty("os.name","").startsWith("Windows") && System.getProperty("os.arch","").contains("64"); }
    static synchronized void install() {
        if (running || !supported()) return;
        running=true; status="Checking Google release…";
        Thread.ofVirtual().start(()->{
            try { download(); status="Browser installed. Open YouTube again."; }
            catch (Exception e) { status="Browser download failed: "+e.getClass().getSimpleName(); }
            finally { running=false; }
        });
    }
    private static void download() throws Exception {
        HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
        String manifest=client.send(HttpRequest.newBuilder(URI.create("https://googlechromelabs.github.io/chrome-for-testing/last-known-good-versions-with-downloads.json"))
                .timeout(Duration.ofSeconds(30)).build(),HttpResponse.BodyHandlers.ofString()).body();
        JsonArray releases=JsonParser.parseString(manifest).getAsJsonObject().getAsJsonObject("channels")
                .getAsJsonObject("Stable").getAsJsonObject("downloads").getAsJsonArray("chrome");
        URI url=null;
        for (JsonElement e:releases) if (e.getAsJsonObject().get("platform").getAsString().equals("win64"))
            url=URI.create(e.getAsJsonObject().get("url").getAsString());
        if (url==null || !"https".equals(url.getScheme()) || !"storage.googleapis.com".equals(url.getHost()))
            throw new IOException("Unexpected download address");
        Path root=FabricLoader.getInstance().getConfigDir().resolve("ios27phone/browser");
        Files.createDirectories(root);
        Path zip=Files.createTempFile(root,"chrome-",".zip"), stage=Files.createTempDirectory(root,"install-");
        try {
            status="Downloading Chrome for Testing…";
            var response=client.send(HttpRequest.newBuilder(url).timeout(Duration.ofMinutes(20)).build(),HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode()!=200) { response.body().close(); throw new IOException("Download failed"); }
            try (InputStream in=response.body(); OutputStream out=Files.newOutputStream(zip)) { copyBounded(in,out,800_000_000L); }
            status="Installing browser…";
            long remaining=3_000_000_000L;
            try (ZipInputStream in=new ZipInputStream(Files.newInputStream(zip))) {
                ZipEntry entry;
                while ((entry=in.getNextEntry())!=null) {
                    Path target=stage.resolve(entry.getName()).normalize();
                    if (!target.startsWith(stage)) throw new IOException("Invalid archive path");
                    if (entry.isDirectory()) Files.createDirectories(target);
                    else {
                        Files.createDirectories(target.getParent());
                        try (OutputStream out=Files.newOutputStream(target)) { remaining-=copyBounded(in,out,remaining); }
                    }
                }
            }
            Path chrome=stage.resolve("chrome-win64");
            if (!Files.isRegularFile(chrome.resolve("chrome.exe"))) throw new IOException("Invalid browser archive");
            Files.move(chrome,root.resolve("chrome-win64"));
        } finally {
            Files.deleteIfExists(zip);
            try (var paths=Files.walk(stage)) {
                for (Path p:paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
    private static long copyBounded(InputStream in,OutputStream out,long limit) throws IOException {
        byte[] buf=new byte[65536]; long total=0; int n;
        while ((n=in.read(buf))!=-1) { total+=n; if (total>limit) throw new IOException("Size limit exceeded"); out.write(buf,0,n); }
        return total;
    }
}
