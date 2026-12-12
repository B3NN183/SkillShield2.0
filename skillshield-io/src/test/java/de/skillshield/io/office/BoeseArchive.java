package de.skillshield.io.office;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Boese Archive, byteweise gebaut (datei-import-stufe1 T-1, Plan Kap. 8; AK-20 bis AK-27). Jedes Archiv ist eine
 * Kontrolle (ein gueltiges, nur gespeichertes Archiv aus den Teilen einer kleinen {@code .docx} des Baukastens), in der
 * genau ein Merkmal geaendert ist: Bombe mit kleiner Kopfangabe, zu viele Eintraege, ZIP im ZIP, Zip-Slip-Namen,
 * Doppelnamen (auch in anderer Schreibweise), unstimmiges Verzeichnis, Daten hinter dem Ende, Verschluesselungsbit,
 * AES-Feld, ZIP64, Mehrteiligkeit, abgeschnitten, alte Binaerkennung. {@link Fall#merkmale()} nennt die Abweichungen
 * von der Kontrolle; der Selbsttest verlangt genau eine. Der erwartete Grund ist der Plan-Wert M-n (Kap. 6.2); wo
 * der Plan nur "Archivaufbau" sagt (Methode, ZIP64, Mehrteiligkeit, Verzeichniseintrag, Nicht-ASCII-Name), ist es
 * M-11. Der Baustein wird nach der Abnahme von T-1 nicht mehr geaendert. Alle Daten sind erfunden.
 */
public final class BoeseArchive {

    private static final int DOS_ZEIT = 0x6000;
    private static final int DOS_DATUM = 0x5C21;

    private BoeseArchive() {
    }

    /** Ein boeses Archiv mit Kennung, den Abweichungen von der Kontrolle und dem erwarteten Grund. */
    public record Fall(String id, Set<String> merkmale, byte[] bytes, String erwartet) {
        @Override
        public String toString() {
            return "Fall[" + id + "]";
        }
    }

    /** Ein Eintrag; Kopf, Verzeichnis und Daten koennen voneinander abweichen. */
    static final class Eintrag {
        String name;
        byte[] nameBytes;
        byte[] daten;
        byte[] gepackt;
        int methode;
        int flags;
        byte[] extra = new byte[0];
        long crc;
        long cSize;
        long uSize;
        Long kopfCrc;
        Long kopfCSize;
        Long kopfUSize;
        Long verzCrc;
        Long verzCSize;
        Long verzUSize;
        Integer verzFlags;
        Integer kopfFlags;
        String verzName;
        boolean nurKopf;
        boolean nurVerzeichnis;

        Eintrag(String name, byte[] daten) {
            this.name = name;
            this.nameBytes = name.getBytes(StandardCharsets.UTF_8);
            this.daten = daten;
            this.gepackt = daten;
            this.methode = 0;
            CRC32 c = new CRC32();
            c.update(daten);
            this.crc = c.getValue();
            this.cSize = daten.length;
            this.uSize = daten.length;
            for (byte b : nameBytes) {
                if (b < 0) {
                    flags |= 0x0800;
                    break;
                }
            }
        }
    }

    /** Das Archiv als Modell; {@link #bytes()} schreibt es byteweise. */
    static final class Zip {
        final List<Eintrag> eintraege = new ArrayList<>();
        final Set<String> merkmale = new LinkedHashSet<>();
        byte[] nachDemEnde = new byte[0];
        byte[] davor = new byte[0];
        boolean zip64;
        Integer eocdAnzahl;
        Integer eocdScheibe;
        Integer kommentarLaenge;
        byte[] kommentar = new byte[0];
        int kuerzenAuf = -1;

        void merke(String merkmal) {
            merkmale.add(merkmal);
        }

        Eintrag eintrag(String name) {
            for (Eintrag e : eintraege) {
                if (e.name.equals(name)) {
                    return e;
                }
            }
            throw new IllegalArgumentException("Eintrag fehlt: " + name);
        }

        byte[] bytes() {
            ByteArrayOutputStream aus = new ByteArrayOutputStream();
            aus.writeBytes(davor);
            int[] offsets = new int[eintraege.size()];
            for (int i = 0; i < eintraege.size(); i++) {
                Eintrag e = eintraege.get(i);
                offsets[i] = aus.size();
                if (e.nurVerzeichnis) {
                    continue;
                }
                schreibe32(aus, 0x04034B50);
                schreibe16(aus, 20);
                schreibe16(aus, e.kopfFlags != null ? e.kopfFlags : e.flags);
                schreibe16(aus, e.methode);
                schreibe16(aus, DOS_ZEIT);
                schreibe16(aus, DOS_DATUM);
                schreibe32(aus, e.kopfCrc != null ? e.kopfCrc : e.crc);
                schreibe32(aus, e.kopfCSize != null ? e.kopfCSize : e.cSize);
                schreibe32(aus, e.kopfUSize != null ? e.kopfUSize : e.uSize);
                schreibe16(aus, e.nameBytes.length);
                schreibe16(aus, e.extra.length);
                aus.writeBytes(e.nameBytes);
                aus.writeBytes(e.extra);
                aus.writeBytes(e.gepackt);
            }
            int verzeichnisAnfang = aus.size();
            int anzahl = 0;
            for (int i = 0; i < eintraege.size(); i++) {
                Eintrag e = eintraege.get(i);
                if (e.nurKopf) {
                    continue;
                }
                anzahl++;
                byte[] vName = e.verzName != null ? e.verzName.getBytes(StandardCharsets.UTF_8) : e.nameBytes;
                schreibe32(aus, 0x02014B50);
                schreibe16(aus, 20);
                schreibe16(aus, 20);
                schreibe16(aus, e.verzFlags != null ? e.verzFlags : e.flags);
                schreibe16(aus, e.methode);
                schreibe16(aus, DOS_ZEIT);
                schreibe16(aus, DOS_DATUM);
                schreibe32(aus, e.verzCrc != null ? e.verzCrc : e.crc);
                schreibe32(aus, e.verzCSize != null ? e.verzCSize : e.cSize);
                schreibe32(aus, e.verzUSize != null ? e.verzUSize : e.uSize);
                schreibe16(aus, vName.length);
                schreibe16(aus, e.extra.length);
                schreibe16(aus, 0);
                schreibe16(aus, 0);
                schreibe16(aus, 0);
                schreibe32(aus, 0);
                schreibe32(aus, offsets[i]);
                aus.writeBytes(vName);
                aus.writeBytes(e.extra);
            }
            int verzeichnisGroesse = aus.size() - verzeichnisAnfang;
            if (zip64) {
                schreibe32(aus, 0x06064B50);
                schreibe32(aus, 44);
                schreibe32(aus, 0);
                schreibe16(aus, 45);
                schreibe16(aus, 45);
                schreibe32(aus, 0);
                schreibe32(aus, 0);
                schreibe32(aus, anzahl);
                schreibe32(aus, 0);
                schreibe32(aus, anzahl);
                schreibe32(aus, 0);
                schreibe32(aus, verzeichnisGroesse);
                schreibe32(aus, 0);
                schreibe32(aus, verzeichnisAnfang);
                schreibe32(aus, 0);
                schreibe32(aus, 0x07064B50);
                schreibe32(aus, 0);
                schreibe32(aus, verzeichnisAnfang + verzeichnisGroesse);
                schreibe32(aus, 0);
                schreibe32(aus, 1);
            }
            schreibe32(aus, 0x06054B50);
            schreibe16(aus, eocdScheibe != null ? eocdScheibe : 0);
            schreibe16(aus, 0);
            schreibe16(aus, zip64 ? 0xFFFF : (eocdAnzahl != null ? eocdAnzahl : anzahl));
            schreibe16(aus, zip64 ? 0xFFFF : (eocdAnzahl != null ? eocdAnzahl : anzahl));
            schreibe32(aus, verzeichnisGroesse);
            schreibe32(aus, verzeichnisAnfang);
            schreibe16(aus, kommentarLaenge != null ? kommentarLaenge : kommentar.length);
            aus.writeBytes(kommentar);
            aus.writeBytes(nachDemEnde);
            byte[] ergebnis = aus.toByteArray();
            if (kuerzenAuf >= 0) {
                byte[] kurz = new byte[kuerzenAuf];
                System.arraycopy(ergebnis, 0, kurz, 0, kuerzenAuf);
                return kurz;
            }
            return ergebnis;
        }
    }

    private static void schreibe16(ByteArrayOutputStream aus, int wert) {
        aus.write(wert & 0xFF);
        aus.write((wert >>> 8) & 0xFF);
    }

    private static void schreibe32(ByteArrayOutputStream aus, long wert) {
        schreibe16(aus, (int) (wert & 0xFFFF));
        schreibe16(aus, (int) ((wert >>> 16) & 0xFFFF));
    }

    /** Entpackt ein gueltiges Archiv des Baukastens (Test-Code, JDK-Leser) in Name-Daten-Paare. */
    public static List<OoxmlBaukasten.Teil> entpacke(byte[] archiv) {
        List<OoxmlBaukasten.Teil> teile = new ArrayList<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(archiv))) {
            for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
                teile.add(new OoxmlBaukasten.Teil(e.getName(), z.readAllBytes()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return teile;
    }

    /** Die Vorlage: eine kleine {@code .docx} mit Absatz, Kopf- und Fusszeile. */
    static byte[] vorlageDocx() {
        return new OoxmlBaukasten.Docx().absatz("Ticket #48213 Berechtigungsfehler")
                .kopfzeile("default", "Betriebshandbuch").fusszeileMitSeitenzahl("default", "Seite ").bytes();
    }

    /** Die Kontrolle: gueltig, nur gespeichert, ohne Abweichung. */
    static Zip kontrolle() {
        Zip z = new Zip();
        for (OoxmlBaukasten.Teil t : entpacke(vorlageDocx())) {
            z.eintraege.add(new Eintrag(t.name(), t.daten()));
        }
        return z;
    }

    /** Die Bytes der Kontrolle. */
    public static byte[] kontrolleBytes() {
        return kontrolle().bytes();
    }

    /** Anzahl der Eintraege der Kontrolle. */
    public static int kontrolleEintraege() {
        return kontrolle().eintraege.size();
    }

    private static void deflate(Eintrag e, byte[] daten) {
        Deflater d = new Deflater(9, true);
        d.setInput(daten);
        d.finish();
        ByteArrayOutputStream aus = new ByteArrayOutputStream();
        byte[] puffer = new byte[65_536];
        while (!d.finished()) {
            int n = d.deflate(puffer);
            aus.write(puffer, 0, n);
        }
        d.end();
        e.daten = daten;
        e.gepackt = aus.toByteArray();
        e.methode = 8;
        CRC32 c = new CRC32();
        c.update(daten);
        e.crc = c.getValue();
        e.cSize = e.gepackt.length;
        e.uSize = daten.length;
    }

    private static Fall fall(String id, String merkmal, String erwartet, Consumer<Zip> aenderung) {
        Zip z = kontrolle();
        aenderung.accept(z);
        z.merke(merkmal);
        return new Fall(id, new LinkedHashSet<>(z.merkmale), z.bytes(), erwartet);
    }

    private static Fall fallName(String id, String name) {
        return fall(id, "name:" + id, "M-11", z -> {
            Eintrag e = new Eintrag(name, "<x/>".getBytes(StandardCharsets.UTF_8));
            z.eintraege.add(e);
        });
    }

    /** Alle boesen Archive mit erwartetem Grund (AK-20 bis AK-27, ohne die Grenzfaelle von {@code Grenzfaelle}). */
    public static List<Fall> alle() {
        List<Fall> f = new ArrayList<>();
        byte[] nullen = new byte[16 * 1024 * 1024 + 1];
        f.add(fall("bombe-ehrlich", "entpackt-ueber-grenze-eintrag", "M-10",
                z -> deflate(z.eintrag("word/styles.xml"), nullen)));
        f.add(fall("bombe-kopf-klein", "entpackt-ueber-grenze-bei-kleiner-kopfangabe", "M-10", z -> {
            Eintrag e = z.eintrag("word/styles.xml");
            deflate(e, nullen);
            e.kopfUSize = 100L;
            e.verzUSize = 100L;
        }));
        f.add(fall("zu-viele-eintraege", "301-eintraege", "M-10", z -> {
            for (int i = z.eintraege.size(); i < 301; i++) {
                z.eintraege.add(new Eintrag("word/header" + (100 + i) + ".xml", "<w:hdr/>".getBytes(
                        StandardCharsets.UTF_8)));
            }
        }));
        f.add(fall("zip-im-zip", "pk-kopf-im-entpackten-teil", "M-10", z -> {
            byte[] innen = new Zip().bytes();
            Eintrag e = z.eintrag("word/styles.xml");
            e.daten = innen;
            e.gepackt = innen;
            CRC32 c = new CRC32();
            c.update(innen);
            e.crc = c.getValue();
            e.cSize = innen.length;
            e.uSize = innen.length;
        }));
        f.add(fallName("name-punktpunkt", "../aussen.xml"));
        f.add(fallName("name-absolut", "/aussen.xml"));
        f.add(fallName("name-laufwerk", "C:/aussen.xml"));
        f.add(fallName("name-laufwerk-ohne-strich", "C:aussen.xml"));
        f.add(fallName("name-rueckwaerts", "word\\aussen.xml"));
        f.add(fallName("name-nul", "word/a\u0000b.xml"));
        f.add(fallName("name-leeres-segment", "word//aussen.xml"));
        f.add(fallName("name-punkt-segment", "word/./aussen.xml"));
        f.add(fallName("name-nicht-ascii", "word/w\u00F6rter.xml"));
        f.add(fallName("name-verzeichnis", "word/leer/"));
        f.add(fall("name-doppelt", "name:doppelt", "M-11", z -> z.eintraege.add(new Eintrag("word/styles.xml",
                "<x/>".getBytes(StandardCharsets.UTF_8)))));
        f.add(fall("name-doppelt-andere-schreibweise", "name:doppelt-gross-klein", "M-11",
                z -> z.eintraege.add(new Eintrag("WORD/Styles.xml", "<x/>".getBytes(StandardCharsets.UTF_8)))));
        f.add(fall("verzeichnis-zusaetzlicher-eintrag", "nur-im-verzeichnis", "M-11", z -> {
            Eintrag e = new Eintrag("word/versteckt.xml", "<x/>".getBytes(StandardCharsets.UTF_8));
            e.nurVerzeichnis = true;
            z.eintraege.add(e);
        }));
        f.add(fall("verzeichnis-fehlender-eintrag", "nur-im-kopf", "M-11", z -> {
            Eintrag e = new Eintrag("word/versteckt.xml", "<x/>".getBytes(StandardCharsets.UTF_8));
            e.nurKopf = true;
            z.eintraege.add(e);
        }));
        f.add(fall("verzeichnis-name-abweichend", "verzeichnisname-anders", "M-11",
                z -> z.eintrag("word/styles.xml").verzName = "word/stile.xml"));
        f.add(fall("verzeichnis-groesse-abweichend", "verzeichnisgroesse-anders", "M-11",
                z -> z.eintrag("word/styles.xml").verzUSize = 7L));
        f.add(fall("verzeichnis-crc-abweichend", "verzeichnis-crc-anders", "M-11",
                z -> z.eintrag("word/styles.xml").verzCrc = 1L));
        f.add(fall("daten-crc-falsch", "daten-crc-falsch-in-kopf-und-verzeichnis", "M-7", z -> {
            Eintrag e = z.eintrag("word/styles.xml");
            e.kopfCrc = 1L;
            e.verzCrc = 1L;
        }));
        f.add(fall("daten-hinter-dem-ende", "daten-hinter-eocd", "M-11",
                z -> z.nachDemEnde = "PK-Reste".getBytes(StandardCharsets.UTF_8)));
        f.add(fall("kommentar-zu-kurz", "kommentarlaenge-kleiner-als-rest", "M-11", z -> {
            z.kommentar = "abc".getBytes(StandardCharsets.UTF_8);
            z.kommentarLaenge = 1;
        }));
        f.add(fall("verschluesselt-bit", "verschluesselungsbit", "M-8", z -> {
            Eintrag e = z.eintrag("word/styles.xml");
            e.kopfFlags = e.flags | 1;
            e.verzFlags = e.flags | 1;
        }));
        f.add(fall("aes-feld", "aes-zusatzfeld", "M-8", z -> {
            Eintrag e = z.eintrag("word/styles.xml");
            e.methode = 99;
            e.extra = new byte[] {0x01, (byte) 0x99, 7, 0, 2, 0, 'A', 'E', 3, 8, 0};
        }));
        f.add(fall("zip64", "zip64-marke", "M-11", z -> z.zip64 = true));
        f.add(fall("mehrteilig", "scheibennummer-ungleich-null", "M-11", z -> z.eocdScheibe = 1));
        f.add(fall("methode-unbekannt", "methode-12", "M-11", z -> z.eintrag("word/styles.xml").methode = 12));
        byte[] gut = kontrolleBytes();
        f.add(new Fall("abgeschnitten", Set.of("abgeschnitten"), java.util.Arrays.copyOf(gut, gut.length * 7 / 10),
                "M-7"));
        byte[] zufall = new byte[512];
        new java.util.Random(20261211L).nextBytes(zufall);
        zufall[0] = 'N';
        zufall[1] = 'Z';
        f.add(new Fall("kein-zip", Set.of("kein-zip"), zufall, "M-7"));
        byte[] alt = new byte[1024];
        byte[] kennung = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
        System.arraycopy(kennung, 0, alt, 0, kennung.length);
        f.add(new Fall("alte-binaerkennung", Set.of("alte-binaerkennung"), alt, "M-8"));
        return f;
    }
}
