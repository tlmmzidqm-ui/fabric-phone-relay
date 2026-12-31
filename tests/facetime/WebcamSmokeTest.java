package com.ios27phone.fabric;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;

/** Local-only test using Chromium's synthetic camera. No physical camera is accessed. */
public final class WebcamSmokeTest {
    public static void main(String[] args) throws Exception {
        String token=UUID.randomUUID().toString();
        CountDownLatch received=new CountDownLatch(1);
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/"+token,exchange->{
            try {
                if (exchange.getRequestMethod().equals("GET")) {
                    byte[] html=WebcamCapture.page(token).getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200,html.length); exchange.getResponseBody().write(html);
                } else if (exchange.getRequestURI().getPath().endsWith("/frame")) {
                    byte[] data=exchange.getRequestBody().readNBytes(7001);
                    var image=ImageIO.read(new ByteArrayInputStream(data));
                    if (data.length<=7000 && image!=null && image.getWidth()==192 && image.getHeight()==108) received.countDown();
                    exchange.sendResponseHeaders(204,-1);
                } else exchange.sendResponseHeaders(204,-1);
            } finally { exchange.close(); }
        });
        server.start(); Path profile=Files.createTempDirectory("phone-fake-camera-"); Process browser=null;
        try {
            browser=new ProcessBuilder(args[0],"--headless=new","--no-first-run","--user-data-dir="+profile,
                "--use-fake-device-for-media-stream","--use-fake-ui-for-media-stream",
                "http://127.0.0.1:"+server.getAddress().getPort()+"/"+token)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!received.await(20,TimeUnit.SECONDS)) throw new AssertionError("Synthetic camera frame not received");
            System.out.println("Synthetic webcam frame received and validated");
        } finally {
            server.stop(0);
            if (browser!=null) { browser.descendants().toList().forEach(ProcessHandle::destroyForcibly); browser.destroyForcibly(); browser.waitFor(); }
            for (int i=0;i<5;i++) try (var paths=Files.walk(profile)) {
                for (Path p:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p); break;
            } catch (java.io.IOException e) { Thread.sleep(500); }
        }
    }
}
