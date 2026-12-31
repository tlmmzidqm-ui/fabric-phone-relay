package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import javax.imageio.*;
import javax.imageio.stream.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Iterator;

final class FaceTimeFrames {
    static final int MAX_BYTES=7000;
    private FaceTimeFrames() {}
    static BufferedImage thumbnail(NativeImage image) {
        int width=256, height=Math.max(1,Math.min(256,Math.round(width*image.getHeight()/(float)image.getWidth())));
        BufferedImage result=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        for (int y=0;y<height;y++) for (int x=0;x<width;x++)
            result.setRGB(x,y,image.getPixel(x*image.getWidth()/width,y*image.getHeight()/height));
        return result;
    }
    static byte[] encode(BufferedImage source) throws IOException {
        BufferedImage image=source;
        for (int step=0;step<4;step++) {
            for (float quality:new float[]{.60f,.40f,.25f}) {
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                Iterator<ImageWriter> writers=ImageIO.getImageWritersByFormatName("jpeg");
                if (!writers.hasNext()) throw new IOException("JPEG writer unavailable");
                ImageWriter writer=writers.next();
                try (ImageOutputStream out=ImageIO.createImageOutputStream(bytes)) {
                    writer.setOutput(out); ImageWriteParam p=writer.getDefaultWriteParam();
                    p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT); p.setCompressionQuality(quality);
                    writer.write(null,new IIOImage(image,null,null),p);
                } finally { writer.dispose(); }
                if (bytes.size()<=MAX_BYTES) return bytes.toByteArray();
            }
            int w=Math.max(48,image.getWidth()*3/4), h=Math.max(32,image.getHeight()*3/4);
            BufferedImage smaller=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
            Graphics2D g=smaller.createGraphics();
            try { g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(image,0,0,w,h,null); }
            finally { g.dispose(); }
            image=smaller;
        }
        throw new IOException("Frame too large");
    }
    static boolean valid(byte[] data) {
        if (data.length<100 || data.length>MAX_BYTES || (data[0]&255)!=0xff || (data[1]&255)!=0xd8) return false;
        try (ImageInputStream in=ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers=ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return false;
            ImageReader reader=readers.next();
            try { reader.setInput(in,true,true); int w=reader.getWidth(0),h=reader.getHeight(0);
                return "JPEG".equalsIgnoreCase(reader.getFormatName()) && w>0 && h>0 && w<=640 && h<=480;
            } finally { reader.dispose(); }
        } catch (IOException | RuntimeException e) { return false; }
    }
}
