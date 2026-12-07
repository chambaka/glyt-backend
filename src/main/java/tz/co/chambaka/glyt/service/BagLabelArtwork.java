package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.web.ApiException;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/**
 * Builds a single-QR sticker PNG (Lost &amp; Found HTTPS URL; ops extracts the bag code).
 */
final class BagLabelArtwork {

    private static final int WIDTH = 480;
    private static final int HEIGHT = 520;
    private static final int QR_SIZE = 280;

    static {
        System.setProperty("java.awt.headless", "true");
    }

    private BagLabelArtwork() {}

    static byte[] render(String bagCode, byte[] qrPng) {
        try {
            BufferedImage canvas = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = canvas.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, WIDTH, HEIGHT);

                g.setColor(new Color(7, 28, 55));
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
                g.drawString("GoLyt", 24, 40);

                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 36));
                g.drawString(bagCode, 24, 88);

                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
                g.setColor(new Color(100, 116, 139));
                g.drawString("Scan for Lost & Found · Ops use same code", 24, 114);

                BufferedImage qr = ImageIO.read(new ByteArrayInputStream(qrPng));
                if (qr == null) {
                    throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The label QR image could not be read.");
                }

                int qrX = (WIDTH - QR_SIZE) / 2;
                int qrY = 140;
                g.drawImage(qr, qrX, qrY, QR_SIZE, QR_SIZE, null);

                g.setColor(new Color(7, 28, 55));
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
                String caption = "Lost & Found";
                int captionWidth = g.getFontMetrics().stringWidth(caption);
                g.drawString(caption, (WIDTH - captionWidth) / 2, qrY + QR_SIZE + 32);
            } finally {
                g.dispose();
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(canvas, "PNG", out)) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The label PNG could not be created.");
            }
            return out.toByteArray();
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The label PNG could not be created.");
        }
    }
}
