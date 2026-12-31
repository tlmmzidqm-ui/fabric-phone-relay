package com.ios27phone.fabric;

import java.nio.file.Path;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;

/** Local-only smoke test. Supply the path to Chrome or Edge. */
public final class BrowserSmokeTest {
    public static void main(String[] args) throws Exception {
        String html="<body style='background:#ff0000;height:100vh' onclick='document.body.style.background=\"#0000ff\"'>Phone browser test";
        String page="data:text/html;base64,"+java.util.Base64.getEncoder().encodeToString(html.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try (PhoneBrowser browser=new PhoneBrowser(Path.of(args[0]),page)) {
            long until=System.currentTimeMillis()+10000;
            boolean clicked=false, resized=false;
            String lastFrame="none";
            while (System.currentTimeMillis()<until) {
                byte[] frame=browser.frame.getAndSet(null);
                if (frame!=null) {
                    var image=ImageIO.read(new ByteArrayInputStream(frame));
                    if (image!=null) {
                        int color=image.getRGB(image.getWidth()/2,image.getHeight()/2)&0xffffff;
                        int red=(color>>16)&255, green=(color>>8)&255, blue=color&255;
                        lastFrame=image.getWidth()+"x"+image.getHeight()+" rgb="+red+","+green+","+blue+" clicked="+clicked+" resized="+resized;
                        // Chromium may use JPEG for the frame transport.
                        if (!clicked && red>220 && green<35 && blue<35) {
                            browser.mouse("mousePressed",195,380,0,0); browser.mouse("mouseReleased",195,380,0,0); clicked=true;
                        } else if (clicked && blue>220 && red<35 && green<35 && !resized) {
                            browser.setExpanded(true); resized=true;
                        } else if (resized && blue>220 && red<35 && green<35 && image.getWidth()==PhoneBrowser.WIDE_WIDTH && image.getHeight()==PhoneBrowser.WIDE_HEIGHT) {
                            System.out.println("Browser rendered and interacted with a local page: "+image.getWidth()+"x"+image.getHeight());
                            return;
                        }
                    }
                }
                Thread.sleep(100);
            }
            throw new AssertionError("No rendered test frame: "+lastFrame+" clicked="+clicked+" resized="+resized+" / "+browser.status+" / "+browser.debug());
        }
    }
}
