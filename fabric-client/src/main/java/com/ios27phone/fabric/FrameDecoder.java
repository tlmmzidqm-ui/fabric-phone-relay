package com.ios27phone.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Decodes PNG (via NativeImage) and JPEG/other formats (via ImageIO) into NativeImage. */
final class FrameDecoder {
    private FrameDecoder() {}

    static NativeImage decode(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < 8) throw new IOException("Empty image data");
        if (isPng(bytes)) return NativeImage.read(bytes);
        BufferedImage buffered = ImageIO.read(new ByteArrayInputStream(bytes));
        if (buffered == null) throw new IOException("Unsupported image format");
        int w = buffered.getWidth(), h = buffered.getHeight();
        if (w < 1 || h < 1 || w > 2048 || h > 2048) throw new IOException("Invalid image dimensions: " + w + "x" + h);
        NativeImage image = new NativeImage(w, h, false);
        int[] argb = buffered.getRGB(0, 0, w, h, null, 0, w);
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                image.setPixel(x, y, argb[row + x] | 0xff000000);
            }
        }
        return image;
    }

    private static boolean isPng(byte[] b) {
        return (b[0] & 255) == 0x89 && (b[1] & 255) == 0x50 && (b[2] & 255) == 0x4e && (b[3] & 255) == 0x47
                && (b[4] & 255) == 0x0d && (b[5] & 255) == 0x0a && (b[6] & 255) == 0x1a && (b[7] & 255) == 0x0a;
    }
}
