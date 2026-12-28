// Draws the QR picture of a pet tag.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageConfig;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Service;

/**
 * Draws the QR code of a pet tag. It is pure black on white with a 4-module white border and the highest error
 * correction, so phones read it even when the printed tag is small, curved or scratched.
 */
@Service
public class QrCodeService {

    public static final int SIZE = 512;
    // MODIFY: colours are 0xFF + the hex colour, e.g. 0xFF1B4332. Keep dark squares on a light background.
    //   This only changes the PNG of the backend. For the QR on the website change QrCode.js and lib/qrCode.js.
    private static final int LABEL_HEIGHT = 104;
    private static final int BLACK = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;

    public byte[] generatePng(String content, int size) {
        return toPng(draw(content, size));
    }

    /** The printable tag: a 512 px QR with the pet's name and tag code under it. */
    public byte[] generateTagPng(String content, String petName, String tagCode) {
        BufferedImage out = new BufferedImage(SIZE, SIZE + LABEL_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(draw(content, SIZE), 0, 0, null);
        g.setColor(Color.BLACK);
        centred(g, petName == null || petName.isBlank() ? "My pet" : petName.trim(), Font.BOLD, 40, SIZE + 28);
        centred(g, tagCode, Font.PLAIN, 26, SIZE + 72);
        g.dispose();
        return toPng(out);
    }

    // ZXing turns the text (the address of the public pet page) into black and white squares.
    private static BufferedImage draw(String content, int size) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, Map.of(
                    EncodeHintType.MARGIN, 4,
                    EncodeHintType.CHARACTER_SET, "UTF-8",
                    EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H));
            return MatrixToImageWriter.toBufferedImage(matrix, new MatrixToImageConfig(BLACK, WHITE));
        } catch (WriterException e) {
            throw new IllegalStateException("Could not generate QR code", e);
        }
    }

    /** One line of text in the middle, made smaller until it fits. */
    private static void centred(Graphics2D g, String text, int style, int fontSize, int baseline) {
        int size = fontSize;
        FontMetrics metrics;
        do {
            g.setFont(new Font(Font.SANS_SERIF, style, size));
            metrics = g.getFontMetrics();
            size -= 2;
        } while (metrics.stringWidth(text) > SIZE - 40 && size > 12);
        g.drawString(text, (SIZE - metrics.stringWidth(text)) / 2, baseline);
    }

    private static byte[] toPng(BufferedImage image) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "PNG", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not generate QR code", e);
        }
    }
}
