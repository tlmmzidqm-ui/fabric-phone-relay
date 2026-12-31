package com.ios27phone.fabric;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.jar.JarFile;

final class PhoneUpdater {
    static volatile String status="Not checked";
    private static boolean checking, scheduled;
    static String repository() {
        String configured=ActivityService.data.updateRepository;
        if (configured!=null && !configured.isBlank()) return configured;
        try (InputStream in=PhoneUpdater.class.getResourceAsStream("/ios27phone-update-repository.txt")) {
            return in==null?"":new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).trim();
        } catch (IOException e) { return ""; }
    }
    static boolean validRepo(String repo) { return repo!=null && repo.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}") && !repo.endsWith("/.") && !repo.endsWith("/.."); }
    static void start() { if (ActivityService.data.autoUpdate) check(); }
    static synchronized void check() {
        if (checking || scheduled) return;
        String repo=repository();
        if (!validRepo(repo)) { status="Set a GitHub repository first"; return; }
        checking=true; status="Checking GitHub…";
        Thread.ofVirtual().start(()->{
            try { update(repo); }
            catch (Exception e) { status="Update failed: "+e.getClass().getSimpleName(); }
            finally { synchronized(PhoneUpdater.class) { checking=false; } }
        });
    }
    private static void update(String repo) throws Exception {
        var loader=FabricLoader.getInstance();
        var mod=loader.getModContainer("ios27phone").orElseThrow();
        String current=mod.getMetadata().getVersion().getFriendlyString();
        String mc=loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        if (!mc.equals("26.2") && !mc.equals("26.3")) { status="Unsupported Minecraft version"; return; }
        List<Path> origins=mod.getOrigin().getPaths();
        if (origins.size()!=1 || !Files.isRegularFile(origins.getFirst()) || !origins.getFirst().toString().endsWith(".jar")) {
            status="Updates require an installed JAR"; return;
        }
        Path target=origins.getFirst().toAbsolutePath().normalize();
        HttpClient http=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();
        var response=http.send(HttpRequest.newBuilder(URI.create("https://api.github.com/repos/"+repo+"/releases/latest"))
                .header("Accept","application/vnd.github+json").header("User-Agent","ios27phone-updater")
                .timeout(Duration.ofSeconds(30)).build(),HttpResponse.BodyHandlers.ofString());
        if (response.statusCode()==404) { status="No published release (or private repo)"; return; }
        if (response.statusCode()!=200) { status="GitHub returned "+response.statusCode(); return; }
        JsonObject release=JsonParser.parseString(response.body()).getAsJsonObject();
        String prefix="ios27phone-fabric-"+mc+"-";
        for (JsonElement item:release.getAsJsonArray("assets")) {
            JsonObject asset=item.getAsJsonObject(); String name=asset.get("name").getAsString();
            if (!name.startsWith(prefix) || !name.endsWith(".jar")) continue;
            String version=name.substring(prefix.length(),name.length()-4);
            if (!newer(version,current)) continue;
            String digest=asset.has("digest") && !asset.get("digest").isJsonNull()?asset.get("digest").getAsString():"";
            if (!digest.matches("sha256:[a-fA-F0-9]{64}")) { status="Release lacks a SHA-256 digest"; return; }
            long size=asset.get("size").getAsLong();
            if (size<1 || size>50_000_000) throw new IOException("Invalid asset size");
            URI url=URI.create(asset.get("browser_download_url").getAsString());
            if (!"https".equals(url.getScheme()) || !"github.com".equals(url.getHost()) ||
                    !url.getPath().startsWith("/"+repo+"/releases/download/")) throw new IOException("Invalid asset URL");
            Path dir=loader.getConfigDir().resolve("ios27phone/updates"); Files.createDirectories(dir);
            Path staged=Files.createTempFile(dir,"phone-",".pending");
            try {
                var download=http.send(HttpRequest.newBuilder(url).header("User-Agent","ios27phone-updater")
                        .timeout(Duration.ofMinutes(5)).build(),HttpResponse.BodyHandlers.ofInputStream());
                if (download.statusCode()!=200) { download.body().close(); throw new IOException("Download failed"); }
                try (InputStream in=download.body(); OutputStream out=Files.newOutputStream(staged)) {
                    byte[] b=new byte[65536]; long count=0; int n;
                    while ((n=in.read(b))!=-1) { count+=n; if (count>size) throw new IOException("Asset too large"); out.write(b,0,n); }
                    if (count!=size) throw new IOException("Incomplete download");
                }
                String sha=digest.substring(7).toLowerCase(Locale.ROOT);
                if (!sha.equals(sha256(staged))) throw new IOException("Digest mismatch");
                try (JarFile jar=new JarFile(staged.toFile())) {
                    var entry=jar.getJarEntry("fabric.mod.json"); if (entry==null) throw new IOException("Missing metadata");
                    JsonObject meta=JsonParser.parseReader(new InputStreamReader(jar.getInputStream(entry))).getAsJsonObject();
                    if (!"ios27phone".equals(meta.get("id").getAsString()) || !version.equals(meta.get("version").getAsString()) ||
                            !meta.getAsJsonObject("depends").get("minecraft").getAsString().equals("~"+mc)) throw new IOException("Wrong mod version");
                }
                launchInstaller(staged,target,sha,sha256(target));
                synchronized(PhoneUpdater.class) { scheduled=true; }
                status="Update "+version+" installs after Minecraft closes";
                return;
            } catch (Exception e) { Files.deleteIfExists(staged); throw e; }
        }
        status="Already up to date";
    }
    static boolean newer(String a,String b) {
        if (!a.matches("[0-9]+(\\.[0-9]+){1,3}") || !b.matches("[0-9]+(\\.[0-9]+){1,3}")) return false;
        String[] aa=a.split("\\."), bb=b.split("\\.");
        for (int i=0;i<Math.max(aa.length,bb.length);i++) {
            var x=new java.math.BigInteger(i<aa.length?aa[i]:"0"); var y=new java.math.BigInteger(i<bb.length?bb[i]:"0");
            int cmp=x.compareTo(y); if (cmp!=0) return cmp>0;
        }
        return false;
    }
    static String sha256(Path path) throws Exception { return UpdateInstaller.sha256(path); }
    private static void launchInstaller(Path staged,Path target,String sha,String oldSha) throws Exception {
        launchHelper(Long.toString(ProcessHandle.current().pid()),staged.toString(),target.toString(),sha,oldSha);
    }
    static void launchHelper(String... args) throws Exception {
        Path helper=Files.createTempDirectory("ios27phone-updater-");
        Path cls=helper.resolve("com/ios27phone/fabric/UpdateInstaller.class"); Files.createDirectories(cls.getParent());
        try (InputStream in=PhoneUpdater.class.getResourceAsStream("UpdateInstaller.class")) {
            if (in==null) throw new IOException("Missing installer"); Files.copy(in,cls);
        }
        boolean windows=System.getProperty("os.name").startsWith("Windows");
        Path javaPath=Path.of(System.getProperty("java.home"),"bin",windows?"javaw.exe":"java");
        if (!Files.isRegularFile(javaPath) && windows) javaPath=javaPath.resolveSibling("java.exe");
        String java=javaPath.toString();
        List<String> command=new ArrayList<>(List.of(java,"-cp",helper.toString(),"com.ios27phone.fabric.UpdateInstaller"));
        command.addAll(List.of(args));
        new ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
    }
}
