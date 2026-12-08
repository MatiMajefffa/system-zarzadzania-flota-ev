package com.evfleet.systemzarzadzaniaflotaev.service;

import com.evfleet.systemzarzadzaniaflotaev.model.RoutePhoto;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Tworzy przykładowe zdjęcia odbioru i zwrotu auta dla tras z symulacji floty. */
@Component
public class SimulationPhotoGenerator {

    /** Szerokość zdjęcia [px]. */
    private static final int WIDTH = 480;
    /** Wysokość zdjęcia [px]. */
    private static final int HEIGHT = 300;
    /** Jakość kompresji JPEG. */
    private static final float JPEG_QUALITY = 0.7f;
    /** Format daty na zdjęciu. */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    /**
     * Stan auta widoczny na zdjęciu.
     *
     * @param type ODBIOR albo ZWROT
     * @param registration numer rejestracyjny
     * @param model model auta
     * @param time chwila zdjęcia
     * @param mileageKm przebieg z licznika [km]
     * @param socPercent stan baterii [%]
     * @param place miejsce (baza)
     */
    public record PhotoData(String type, String registration, String model, LocalDateTime time, double mileageKm,
                            int socPercent, String place) {
    }

    /**
     * Tworzy zdjęcie JPEG z deską rozdzielczą auta.
     *
     * @param data stan auta
     * @return plik JPEG
     */
    public byte[] create(PhotoData data) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            boolean pickup = RoutePhoto.TYPE_PICKUP.equals(data.type());

            // Tło deski rozdzielczej
            g.setPaint(new GradientPaint(0, 0, new Color(28, 32, 40), 0, HEIGHT, new Color(8, 10, 14)));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // Nagłówek
            g.setColor(pickup ? new Color(37, 125, 224) : new Color(0, 160, 120));
            g.fillRect(0, 0, WIDTH, 40);
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
            g.drawString(pickup ? "ODBIÓR POJAZDU" : "ZWROT POJAZDU", 16, 27);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
            String time = data.time().format(DATE_FORMAT);
            g.drawString(time, WIDTH - 16 - g.getFontMetrics().stringWidth(time), 26);

            // Auto
            g.setColor(new Color(230, 230, 230));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            g.drawString(data.registration(), 16, 78);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
            g.setColor(new Color(170, 175, 185));
            g.drawString(data.model() + " · " + data.place(), 16, 100);

            // Licznik przebiegu
            g.setColor(new Color(170, 175, 185));
            g.drawString("Przebieg", 16, 140);
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 34));
            g.drawString(String.format(Locale.forLanguageTag("pl"), "%,d km", Math.round(data.mileageKm())), 16, 178);

            // Bateria
            int soc = Math.max(0, Math.min(100, data.socPercent()));
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
            g.setColor(new Color(170, 175, 185));
            g.drawString("Bateria", 16, 216);
            int barX = 16;
            int barY = 226;
            int barW = WIDTH - 110;
            int barH = 26;
            g.setStroke(new BasicStroke(2));
            g.setColor(new Color(120, 125, 135));
            g.drawRoundRect(barX, barY, barW, barH, 8, 8);
            g.fillRect(barX + barW + 2, barY + 8, 5, barH - 16);
            g.setColor(soc < 20 ? new Color(236, 70, 71) : soc < 50 ? new Color(242, 166, 0) : new Color(10, 172, 35));
            g.fillRoundRect(barX + 3, barY + 3, Math.max(0, (barW - 6) * soc / 100), barH - 6, 6, 6);
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            g.drawString(soc + "%", barX + barW + 16, barY + 21);

            // Oznaczenie zdjęcia z symulacji
            g.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 11));
            g.setColor(new Color(120, 125, 135));
            g.drawString("Zdjęcie przykładowe (symulacja floty)", 16, HEIGHT - 12);
        } finally {
            g.dispose();
        }
        return toJpeg(image);
    }

    /**
     * Zapisuje obraz jako JPEG.
     *
     * @param image obraz
     * @return plik JPEG
     */
    private static byte[] toJpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(stream);
            ImageWriteParam params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(JPEG_QUALITY);
            writer.write(null, new IIOImage(image, null, null), params);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return output.toByteArray();
    }
}
