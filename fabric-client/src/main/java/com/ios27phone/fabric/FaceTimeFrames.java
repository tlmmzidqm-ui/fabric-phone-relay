package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import javax.imageio.*;
import javax.imageio.stream.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Iterator;

final class FaceTimeFrames {
    static final int MAX_BYTES = 35000;
    private FaceTimeFrames() {}

    static BufferedImage thumbnail(NativeImage image) {
        int srcW = image.getWidth(), srcH = image.getHeight();
        int width = Math.min(480, srcW);
        int height = Math.max(1, Math.min(360, Math.round(width * srcH / (float) srcW)));
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int[] srcPixels = image.getPixels();
        int[] dstPixels = ((java.awt.image.DataBufferInt) result.getRaster().getDataBuffer()).getData();
        for (int y = 0; y < height; y++) {
            int sy = y * srcH / height;
            int srcRow = sy * srcW;
            int dstRow = y * width;
            for (int x = 0; x < width; x++) {
                dstPixels[dstRow + x] = srcPixels[srcRow + (x * srcW / width)] & 0x00ffffff;
            }
        }
        return result;
    }

    static byte[] encode(BufferedImage source) throws IOException {
        BufferedImage image = source;
        for (int step = 0; step < 5; step++) {
            for (float quality : new float[]{ .78f, .62f, .46f, .32f }) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
                if (!writers.hasNext()) throw new IOException("JPEG writer unavailable");
                ImageWriter writer = writers.next();
                try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
                    writer.setOutput(out);
                    ImageWriteParam p = writer.getDefaultWriteParam();
                    p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                    p.setCompressionQuality(quality);
                    writer.write(null, new IIOImage(image, null, null), p);
                } finally {
                    writer.dispose();
                }
                if (bytes.size() <= MAX_BYTES) return bytes.toByteArray();
            }
            int w = Math.max(96, image.getWidth() * 3 / 4);
            int h = Math.max(54, image.getHeight() * 3 / 4);
            BufferedImage smaller = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = smaller.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(image, 0, 0, w, h, null);
            } finally {
                g.dispose();
            }
            image = smaller;
        }
        throw new IOException("Frame too large");
    }

    static boolean valid(byte[] data) {
        if (data == null || data.length < 100 || data.length > MAX_BYTES || (data[0] & 255) != 0xff || (data[1] & 255) != 0xd8)
            return false;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return false;
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                return "JPEG".equalsIgnoreCase(reader.getFormatName()) && w > 0 && h > 0 && w <= 1280 && h <= 720;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
