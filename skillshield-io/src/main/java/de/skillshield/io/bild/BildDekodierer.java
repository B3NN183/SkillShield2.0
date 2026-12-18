package de.skillshield.io.bild;

import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.event.IIOReadUpdateListener;
import javax.imageio.event.IIOReadWarningListener;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageReaderSpi;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * Dekodiert die Kernbytes der Vorpruefung mit dem Leser des JDK, streng und nur im Arbeitsspeicher
 * (datei-import-screenshots D-21, N-7, A-2; AK-8, AK-11 bis AK-14, AK-36, AK-39). Die einzige Datei des Produkts
 * mit dem Bildpaket des JDK (D-19). Grenzen: G-115 (strenger Aufbau: jede Warnung des Lesers ist M-7), G-119
 * (Farbprofile werden nicht angewandt) und G-106 (die Drehung nach EXIF wird nie angewandt).
 *
 * <p>Regeln: Der Leser wird nach der Klasse seines Anbieters gewaehlt ({@link #ANBIETER_PNG}, {@link #ANBIETER_JPEG})
 * aus der Anbieterliste des JDK (statt ueber die Suche nach Formatnamen, die der Waechter {@code LeseStellenTest} als
 * Bildzugriff meldet, Abweichung A-T7-1). Der Anbieter muss ausserdem im selben Modul liegen wie {@code ImageIO}
 * (das Modul des JDK); ein Leser, den ein Paket im Klassenpfad anmeldet, wird nie benutzt, und es gibt keine Suche
 * nach Zusatzmodulen.
 *
 * <p>Die Eingabe ist nur ein Speicher-Strom ueber die Kernbytes; der Zwischenspeicher auf der Platte ist
 * ausgeschaltet. Das Dekodieren liest nur das Standardbild (Index 0) ohne Quellbereich und ohne Metadaten; die
 * EXIF-Drehung wird nie angewandt (sie erreicht den Leser gar nicht). Jede Warnung des Lesers ist M-7 (UNGUELTIG).
 * Ein Zaehler an den gemeldeten Pixeln bricht ab, wenn ein Durchgang mehr Pixel meldet als das Bild hat oder mehr
 * Durchgaenge laufen als {@link JpegPruefung#MAX_SCANS}; die Frist wird dort ebenfalls geprueft (M-21). Die Masse
 * nach dem Dekodieren muessen die der Vorpruefung sein. Jede Ausnahme des Lesers ist M-7, ein Speichermangel M-21;
 * kein Text des Lesers verlaesst diese Klasse.
 *
 * <p>Der Ablauf ist paketintern ohne Pfad, ohne Datei und ohne Netz. Die Aufrufer ueberschreiben die Kernbytes nach
 * Gebrauch (S-6, {@link Kernbild#ueberschreiben()}).
 */
final class BildDekodierer {

    /** Klasse des Anbieters des PNG-Lesers im JDK. */
    static final String ANBIETER_PNG = "com.sun.imageio.plugins.png.PNGImageReaderSpi";
    /** Klasse des Anbieters des JPEG-Lesers im JDK. */
    static final String ANBIETER_JPEG = "com.sun.imageio.plugins.jpeg.JPEGImageReaderSpi";

    /** Zahl der Aufrufe des Lesers, der Pixel liest (nur fuer Tests, AK-8). */
    private static final AtomicLong DEKODIERUNGEN = new AtomicLong();

    static {
        ImageIO.setUseCache(false);
    }

    private BildDekodierer() { }

    /** Wie oft der Leser seit dem Start Pixel zu lesen begonnen hat (nur fuer Tests, AK-8). */
    static long dekodierungen() {
        return DEKODIERUNGEN.get();
    }

    /**
     * Der Leser des JDK fuer die Art, gewaehlt nach der Klasse des Anbieters; {@code null}, wenn es keinen gibt.
     * Paketintern, damit ein Test die Auswahl pruefen kann.
     */
    static ImageReader leser(Kernbild.Art art) {
        String soll = art == Kernbild.Art.PNG ? ANBIETER_PNG : ANBIETER_JPEG;
        Iterator<ImageReaderSpi> it = IIORegistry.getDefaultInstance().getServiceProviders(ImageReaderSpi.class, true);
        while (it.hasNext()) {
            ImageReaderSpi anbieter = it.next();
            boolean imJdk = anbieter.getClass().getModule() == ImageIO.class.getModule();
            if (imJdk && anbieter.getClass().getName().equals(soll)) {
                try {
                    return anbieter.createReaderInstance();
                } catch (IOException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * Dekodiert die Kernbytes.
     *
     * @param k das Ergebnis der Vorpruefung
     * @param frist die Frist der Verarbeitung
     * @return das Bild; es lebt nur im Arbeitsspeicher des Aufrufers
     * @throws DateiAbgelehnt M-7 (Warnung, Ausnahme, falsche Masse, Zaehler), M-21 (Frist, Speicher)
     */
    static BufferedImage dekodieren(Kernbild k, Frist frist) throws DateiAbgelehnt {
        return dekodieren(k, frist, r -> { });
    }

    /**
     * Wie {@link #dekodieren(Kernbild, Frist)} mit einer Naht fuer Tests: {@code vorDemLesen} laeuft unmittelbar vor
     * dem Lesen der Pixel, im selben Fehlerweg wie das Lesen selbst (ein dort geworfener {@link OutOfMemoryError}
     * ergibt M-21; Zeit, die dort vergeht, laesst die Frist im Lesen ablaufen). Das Produkt ruft sie nur mit einer
     * leeren Handlung auf.
     */
    static BufferedImage dekodieren(Kernbild k, Frist frist, Consumer<ImageReader> vorDemLesen)
            throws DateiAbgelehnt {
        ImageReader leser = leser(k.art());
        if (leser == null) {
            throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
        }
        AtomicReference<Ablehnung> grund = new AtomicReference<>();
        Zaehler zaehler = new Zaehler(k.breite(), k.hoehe(), frist, () -> leser.abort(), grund);
        try (MemoryCacheImageInputStream in = new MemoryCacheImageInputStream(
                new ByteArrayInputStream(k.kernbytes()))) {
            frist.pruefen();
            leser.setInput(in, true, true);
            leser.addIIOReadWarningListener(warnung(grund));
            leser.addIIOReadUpdateListener(zaehler);
            if (leser.getWidth(0) != k.breite() || leser.getHeight(0) != k.hoehe()) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
            DEKODIERUNGEN.incrementAndGet();
            vorDemLesen.accept(leser);
            BufferedImage bild = leser.read(0, leser.getDefaultReadParam());
            fehlerAusZaehler(grund);
            if (bild == null || bild.getWidth() != k.breite() || bild.getHeight() != k.hoehe()) {
                throw new DateiAbgelehnt(Ablehnung.UNGUELTIG);
            }
            return bild;
        } catch (DateiAbgelehnt e) {
            throw e;
        } catch (Frist.Abgelaufen e) {
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        } catch (OutOfMemoryError e) {
            throw new DateiAbgelehnt(Ablehnung.ZU_AUFWENDIG);
        } catch (Throwable t) {
            // jede andere Ausnahme des Lesers (auch eine nach abort): hoechstens der gemerkte Grund, nie ihr Text
            Ablehnung a = grund.get();
            throw new DateiAbgelehnt(a != null ? a : Ablehnung.UNGUELTIG);
        } finally {
            leser.dispose();
        }
    }

    private static void fehlerAusZaehler(AtomicReference<Ablehnung> grund) throws DateiAbgelehnt {
        Ablehnung a = grund.get();
        if (a != null) {
            throw new DateiAbgelehnt(a);
        }
    }

    /** Eine Warnung des Lesers ist M-7 (D-21): das Bild wird nicht halb gelesen. */
    private static IIOReadWarningListener warnung(AtomicReference<Ablehnung> grund) {
        return (quelle, text) -> grund.compareAndSet(null, Ablehnung.UNGUELTIG);
    }

    /**
     * Der Zaehler an der Dekodierung: summiert die gemeldeten Pixel je Durchgang und bricht ab, wenn ein Durchgang mehr
     * als Breite mal Hoehe meldet (M-7), wenn mehr als {@link JpegPruefung#MAX_SCANS} Durchgaenge laufen (M-7) oder
     * wenn die Frist ablaeuft (M-21). Der erste Grund bleibt; danach wird der Leser abgebrochen. Gerechnet wird in
     * {@code long}.
     */
    static final class Zaehler implements IIOReadUpdateListener {

        private final long jeDurchgang;
        private final Frist frist;
        private final Runnable abbrechen;
        private final AtomicReference<Ablehnung> grund;
        private long durchgaenge;
        private long imDurchgang;
        private long gesamt;

        Zaehler(long breite, long hoehe, Frist frist, Runnable abbrechen, AtomicReference<Ablehnung> grund) {
            this.jeDurchgang = breite * hoehe;
            this.frist = frist;
            this.abbrechen = abbrechen;
            this.grund = grund;
        }

        /** Alle gemeldeten Pixel bisher (nur fuer Tests). */
        long gemeldet() {
            return gesamt;
        }

        /** Die Zahl der begonnenen Durchgaenge (nur fuer Tests). */
        long durchgaenge() {
            return durchgaenge;
        }

        private void abbruch(Ablehnung a) {
            if (grund.compareAndSet(null, a)) {
                abbrechen.run();
            }
        }

        private void fristPruefen() {
            if (frist.restNanos() <= 0L) {
                abbruch(Ablehnung.ZU_AUFWENDIG);
            }
        }

        @Override
        public void passStarted(ImageReader q, BufferedImage i, int pass, int minPass, int maxPass, int minX, int minY,
                int dx, int dy, int[] bands) {
            durchgaenge++;
            imDurchgang = 0;
            if (durchgaenge > JpegPruefung.MAX_SCANS) {
                abbruch(Ablehnung.UNGUELTIG);
            }
            fristPruefen();
        }

        @Override
        public void imageUpdate(ImageReader q, BufferedImage i, int minX, int minY, int w, int h, int px, int py,
                int[] bands) {
            long n = (long) Math.max(0, w) * Math.max(0, h);
            imDurchgang += n;
            gesamt += n;
            if (imDurchgang > jeDurchgang) {
                abbruch(Ablehnung.UNGUELTIG);
            }
            fristPruefen();
        }

        @Override
        public void passComplete(ImageReader q, BufferedImage i) {
            fristPruefen();
        }

        @Override
        public void thumbnailPassStarted(ImageReader q, BufferedImage t, int pass, int minPass, int maxPass, int minX,
                int minY, int dx, int dy, int[] bands) {
            abbruch(Ablehnung.UNGUELTIG);
        }

        @Override
        public void thumbnailUpdate(ImageReader q, BufferedImage t, int minX, int minY, int w, int h, int px, int py,
                int[] bands) {
            abbruch(Ablehnung.UNGUELTIG);
        }

        @Override
        public void thumbnailPassComplete(ImageReader q, BufferedImage t) {
            abbruch(Ablehnung.UNGUELTIG);
        }
    }
}
