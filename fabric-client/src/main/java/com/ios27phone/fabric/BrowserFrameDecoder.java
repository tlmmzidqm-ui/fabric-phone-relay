package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

/** Decode only the newest frame, away from Minecraft's render and tick threads. */
final class BrowserFrameDecoder implements AutoCloseable {
    private final PhoneBrowser browser;
    private final AtomicReference<NativeImage> ready=new AtomicReference<>();
    private final Thread worker;
    private volatile boolean closed;

    BrowserFrameDecoder(PhoneBrowser browser) {
        this.browser=browser;
        worker=Thread.ofPlatform().daemon().name("ios27phone-video-decoder").start(this::decode);
    }
    private void decode() {
        try {
            while (!closed) {
                byte[] bytes=browser.frame.getAndSet(null);
                if (bytes==null) { Thread.sleep(8); continue; }
                try {
                    NativeImage image=FrameDecoder.decode(bytes);
                    if (image.getWidth()<1 || image.getHeight()<1 || image.getWidth()>2048 || image.getHeight()>2048) {
                        image.close(); continue;
                    }
                    NativeImage previous=ready.getAndSet(image);
                    if (previous!=null) previous.close();
                } catch (IOException | RuntimeException ignored) { /* Ignore incomplete browser frames. */ }
            }
        } catch (InterruptedException ignored) {
        } finally {
            NativeImage pending=ready.getAndSet(null);
            if (pending!=null) pending.close();
        }
    }
    NativeImage take() { return ready.getAndSet(null); }
    @Override public void close() {
        closed=true;
        worker.interrupt();
        NativeImage pending=ready.getAndSet(null);
        if (pending!=null) pending.close();
    }
}
