package com.ios27phone.fabric;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.jar.JarFile;

/** Optional Modrinth downloads requested by the user. Fabric loads them on the next launch. */
final class OptionalMods {
    static volatile String status="";
    static void start() {
        if (!ActivityService.data.autoOptionalMods) return;
        Thread.ofVirtual().start(()->{
            try {
                var loader=FabricLoader.getInstance();
                String mc=loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
                if (!mc.equals("26.2") && !mc.equals("26.3")) return;
                var paths=loader.getModContainer("ios27phone").orElseThrow().getOrigin().getPaths();
                if (paths.size()!=1 || !Files.isRegularFile(paths.getFirst()) || !paths.getFirst().toString().endsWith(".jar")) {
                    status="Optional downloads require an installed JAR"; return;
                }
                Path mods=paths.getFirst().toAbsolutePath().normalize().getParent();
                for (String project:List.of("fabric-api","grapheneui")) {
                    try { fetch(project,mc,mods); }
                    catch (Exception e) { status=project+" download failed"; }
                }
            } catch (Exception e) { status="Optional mods unavailable"; }
        });
    }
    private static void fetch(String project,String mc,Path mods) throws Exception {
        HttpClient http=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();
        String query="?loaders="+URLEncoder.encode("[\"fabric\"]",StandardCharsets.UTF_8)+"&game_versions="+
                URLEncoder.encode("[\""+mc+"\"]",StandardCharsets.UTF_8)+"&include_changelog=false";
        var response=http.send(HttpRequest.newBuilder(URI.create("https://api.modrinth.com/v2/project/"+project+"/version"+query))
                .header("User-Agent","ios27phone/0.25.0").timeout(Duration.ofSeconds(30)).build(),HttpResponse.BodyHandlers.ofString());
        if (response.statusCode()!=200) throw new IOException("Modrinth response");
        List<JsonObject> versions=new ArrayList<>();
        for (JsonElement e:JsonParser.parseString(response.body()).getAsJsonArray()) {
            JsonObject v=e.getAsJsonObject();
            if ("release".equals(v.get("version_type").getAsString()) && contains(v,"game_versions",mc) && contains(v,"loaders","fabric")) versions.add(v);
        }
        versions.sort(Comparator.comparing((JsonObject v)->v.get("date_published").getAsString()).reversed());
        if (versions.isEmpty()) { status="No compatible "+project+" release"; return; }
        Path installed=null;
        var existing=FabricLoader.getInstance().getModContainer(project);
        if (existing.isPresent()) {
            String current=existing.get().getMetadata().getVersion().getFriendlyString();
            String latest=versions.getFirst().get("version_number").getAsString();
            if (net.fabricmc.loader.api.Version.parse(latest).compareTo(net.fabricmc.loader.api.Version.parse(current))<=0) {
                status=project+" is up to date"; return;
            }
            var origins=existing.get().getOrigin().getPaths();
            if (origins.size()!=1 || !Files.isRegularFile(origins.getFirst()) || !origins.getFirst().toString().endsWith(".jar")) {
                status=project+" is managed by another mod"; return;
            }
            installed=origins.getFirst().toAbsolutePath().normalize();
            if (!installed.getParent().equals(mods)) { status=project+" is outside the mods folder"; return; }
        }
        JsonObject file=null;
        for (JsonElement e:versions.getFirst().getAsJsonArray("files")) {
            JsonObject f=e.getAsJsonObject();
            if (f.get("filename").getAsString().endsWith(".jar") && (file==null || f.get("primary").getAsBoolean())) file=f;
        }
        if (file==null) throw new IOException("No JAR");
        URI url=URI.create(file.get("url").getAsString());
        String sha=file.getAsJsonObject("hashes").get("sha512").getAsString();
        String versionId=versions.getFirst().get("id").getAsString();
        if (!"https".equals(url.getScheme()) || !"cdn.modrinth.com".equals(url.getHost()) ||
                !sha.matches("[a-fA-F0-9]{128}") || !versionId.matches("[A-Za-z0-9]+")) throw new IOException("Invalid asset");
        Path target=installed!=null?installed:mods.resolve(project+"-"+versionId+".jar");
        if (installed==null && Files.exists(target)) return;
        Path dir=FabricLoader.getInstance().getConfigDir().resolve("ios27phone/optional-mods"); Files.createDirectories(dir);
        Path staged=Files.createTempFile(dir,project+"-",".pending");
        try {
            var download=http.send(HttpRequest.newBuilder(url).timeout(Duration.ofMinutes(5)).build(),HttpResponse.BodyHandlers.ofInputStream());
            if (download.statusCode()!=200) { download.body().close(); throw new IOException("Download failed"); }
            MessageDigest digest=MessageDigest.getInstance("SHA-512");
            try (InputStream in=download.body(); OutputStream out=Files.newOutputStream(staged)) {
                byte[] b=new byte[65536]; long count=0; int n;
                while ((n=in.read(b))!=-1) { count+=n; if (count>150_000_000) throw new IOException("Asset too large"); digest.update(b,0,n); out.write(b,0,n); }
            }
            if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(sha)) throw new IOException("Digest mismatch");
            try (JarFile jar=new JarFile(staged.toFile())) {
                var entry=jar.getJarEntry("fabric.mod.json"); if (entry==null) throw new IOException("Missing metadata");
                JsonObject meta=JsonParser.parseReader(new InputStreamReader(jar.getInputStream(entry))).getAsJsonObject();
                if (!project.equals(meta.get("id").getAsString())) throw new IOException("Wrong mod");
            }
            if (!ActivityService.data.autoOptionalMods) { Files.deleteIfExists(staged); return; }
            String sha256=PhoneUpdater.sha256(staged), pid=Long.toString(ProcessHandle.current().pid());
            if (installed==null) PhoneUpdater.launchHelper("--add",pid,staged.toString(),target.toString(),sha256);
            else PhoneUpdater.launchHelper(pid,staged.toString(),target.toString(),sha256,PhoneUpdater.sha256(installed));
            status=project+" installs after exit";
        } catch (Exception e) { Files.deleteIfExists(staged); throw e; }
    }
    private static boolean contains(JsonObject o,String key,String value) {
        for (JsonElement e:o.getAsJsonArray(key)) if (value.equals(e.getAsString())) return true;
        return false;
    }
}
