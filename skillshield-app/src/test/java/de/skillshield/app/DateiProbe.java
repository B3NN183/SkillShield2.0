package de.skillshield.app;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import java.awt.datatransfer.Clipboard;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javax.swing.SwingUtilities;

/**
 * Hauptklasse der zweiten JVM des {@code SpurenfreiheitIT} für Dateien (datei-import-stufe1 T-3, AK-48, AK-56,
 * AK-69, AK-72): Sie richtet die Oberfläche ein wie {@link SkillShieldApp} und spielt ohne Bildschirm und ohne Dialog
 * alle Abläufe der Textformate durch: Laden, Scan, Speichern, Abbruch, Fehler (falsche Endung, fehlender Ordner, Ziel
 * gleich Quelle, abgelehntes Format), Ersetzen-Abbruch und Rückübersetzung mit Marken in Inhalt, Datei- und
 * Ordnernamen. Sie schreibt weder auf die Konsole noch auf die Platte außer den Zieldateien im übergebenen
 * Zielordner und beendet sich mit Code 0, wenn alles wie erwartet lief; ein Fehlschlag meldet nur den Schritt
 * (Code 3 oder 4), nie eine Marke.
 *
 * <p>Argumente: Quellordner (mit den Quelldateien {@code *.txt}, {@code *.md}, {@code *.log}, {@code *.csv} und einer
 * Datei {@code *.pdf}), Zielordner, die Marke im Inhalt. Erweitert durch datei-import-stufe1 T-7: Der Quellordner darf
 * auch {@code *.docx} und {@code *.xlsx} enthalten; eine Datei mit dem Vorsatz {@link #VORSATZ_GESPERRT} trägt die
 * Marke an nicht ersetzbarer Stelle und wird nicht gespeichert (M-14), die übrigen Office-Dateien werden gespeichert
 * und zurückübersetzt (gleiche Einheitentexte).
 */
public final class DateiProbe {

    /** Die Zieldateien je Quelle: Ausgabe und Rückfassung. */
    public static final String VORSATZ_AUSGABE = "aus-";
    /** Vorsatz der zurückübersetzten Zieldatei. */
    public static final String VORSATZ_RUECK = "rueck-";
    /** Vorsatz der Quelldateien, die wegen eines Fundes an nicht ersetzbarer Stelle nicht gespeichert werden. */
    public static final String VORSATZ_GESPERRT = "g-";

    private DateiProbe() {
    }

    /** Dialoge mit festen Antworten und Warteschlangen für die Pfade; zeigt nie etwas an. */
    private static final class ProbeDialoge implements Dialoge {
        final ArrayDeque<String> oeffnen = new ArrayDeque<>();
        final ArrayDeque<String> speichern = new ArrayDeque<>();
        final Set<Rueckfrage> nein = EnumSet.noneOf(Rueckfrage.class);
        final List<String> fehler = new ArrayList<>();

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return !nein.remove(frage);
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public Optional<String> dateiZumOeffnen() {
            return Optional.ofNullable(oeffnen.poll());
        }

        @Override
        public Optional<String> dateiZumSpeichern(String vorschlag, Dateiformat format) {
            return Optional.ofNullable(speichern.poll());
        }

        @Override
        public void fehler(String text) {
            fehler.add(text);
        }
    }

    /** Wird vom Prüfprozess gestartet. */
    public static void main(String[] args) throws Exception {
        System.setProperty("flatlaf.useNativeLibrary", "false");
        Locale.setDefault(Locale.GERMANY);
        SkillShieldApp.oberflaecheEinrichten();
        SkillShieldApp.fehlerhandlerInstallieren(() -> null);
        Path quellen = Path.of(args[0]);
        Path ziele = Path.of(args[1]);
        String marke = args[2];
        String[] schritt = {"start"};
        try {
            SwingUtilities.invokeAndWait(() -> ablauf(quellen, ziele, marke, schritt));
        } catch (Throwable e) {
            System.err.println("PROBE-FEHLER im Schritt " + schritt[0] + ": " + e.getClass().getName());
            System.exit(3);
        }
        System.exit(0);
    }

    private static void ausfuehren(Sitzung sitzung, Optional<DateiAuftrag> auftrag) throws DateiAbgelehnt {
        Optional<DateiAuftrag> aktuell = auftrag;
        while (aktuell.isPresent()) {
            DateiAuftrag a = aktuell.get();
            try {
                aktuell = sitzung.dateiAbgeschlossen(a, a.ausfuehren());
            } catch (DateiAbgelehnt e) {
                sitzung.dateiAbgelehnt(a, e);
                aktuell = Optional.empty();
            }
        }
    }

    private static void pruefe(boolean bedingung, String schritt, String[] aktuell) {
        aktuell[0] = schritt;
        if (!bedingung) {
            System.err.println("PROBE-FEHLER im Schritt " + schritt);
            System.exit(4);
        }
    }

    private static void ablauf(Path quellen, Path ziele, String marke, String[] schritt) {
        try {
            ablaufMitAusnahme(quellen, ziele, marke, schritt);
        } catch (IOException | DateiAbgelehnt e) {
            throw new IllegalStateException(e.getClass().getName());
        }
    }

    private static void ablaufMitAusnahme(Path quellen, Path ziele, String marke, String[] schritt)
            throws IOException, DateiAbgelehnt {
        ProbeDialoge dialoge = new ProbeDialoge();
        AtomicInteger beendet = new AtomicInteger();
        Clipboard ablage = new Clipboard("probe");
        SkillShieldApp.Bausatz bausatz = SkillShieldApp.bauen(ablage, dialoge, beendet::incrementAndGet);
        Sitzung sitzung = bausatz.sitzung();
        List<Path> dateien;
        try (Stream<Path> s = Files.list(quellen)) {
            dateien = s.filter(p -> !p.getFileName().toString().endsWith(".pdf")).sorted().toList();
        }
        Path pdf;
        try (Stream<Path> s = Files.list(quellen)) {
            pdf = s.filter(p -> p.getFileName().toString().endsWith(".pdf")).findFirst().orElseThrow();
        }
        pruefe(dateien.size() >= 4, "quellen", schritt);

        for (Path quelle : dateien) {
            String name = quelle.getFileName().toString();
            byte[] original = Files.readAllBytes(quelle);

            schritt[0] = "laden " + name.substring(name.lastIndexOf('.'));
            dialoge.oeffnen.add(quelle.toString());
            ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
            pruefe(sitzung.geladeneDatei().isPresent(), "geladen", schritt);

            schritt[0] = "scan";
            ScanAuftrag scan = sitzung.scanAnfordern("").orElseThrow();
            sitzung.scanAbgeschlossen(scan, scan.ausfuehren());
            pruefe(!sitzung.zeilen().isEmpty(), "funde", schritt);

            schritt[0] = "abbruch";
            ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            pruefe(Files.notExists(ziele.resolve(VORSATZ_AUSGABE + name)), "abbruch-ohne-datei", schritt);

            schritt[0] = "fehler-ziele";
            for (String ungueltig : List.of("x.exe", "fehlt-" + marke + "/y." + endung(name))) {
                dialoge.speichern.add(ziele.resolve(ungueltig).toString());
                ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            }
            dialoge.speichern.add(quelle.toString());
            ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            pruefe(Arrays.equals(original, Files.readAllBytes(quelle)), "quelle-unveraendert", schritt);

            schritt[0] = "speichern";
            Path ausgabe = ziele.resolve(VORSATZ_AUSGABE + name);
            dialoge.speichern.add(ausgabe.toString());
            ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            // Erweitert durch datei-import-stufe1 T-7: Office-Dateien mit der Marke an nicht ersetzbarer Stelle
            // (Blattname, definierter Name, Kopfzeile der Druckansicht) werden nicht gespeichert (M-14)
            if (name.startsWith(VORSATZ_GESPERRT)) {
                pruefe(Files.notExists(ausgabe), "gesperrt-ohne-datei", schritt);
                pruefe(!sitzung.statusleiste().meldung().contains(marke), "gesperrt-meldung-ohne-marke", schritt);
                pruefe(sitzung.geladeneDatei().isPresent(), "gesperrt-bleibt-geladen", schritt);
                continue;
            }
            byte[] bytes = Files.readAllBytes(ausgabe);
            boolean office = name.endsWith(".docx") || name.endsWith(".xlsx");
            if (office) {
                pruefe(!ArchivHilfe.teileEnthalten(bytes, marke), "ausgabe-ohne-marke-in-teilen", schritt);
                pruefe(!ArchivHilfe.teileEnthalten(bytes, marke.substring(0, marke.indexOf('@'))),
                        "ausgabe-ohne-anfang", schritt);
            }
            pruefe(!new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains(marke),
                    "ausgabe-ohne-marke", schritt);

            schritt[0] = "ersetzen-abbruch";
            dialoge.nein.add(Rueckfrage.ZIEL_ERSETZEN);
            dialoge.speichern.add(ausgabe.toString());
            ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            pruefe(Arrays.equals(bytes, Files.readAllBytes(ausgabe)), "ziel-unveraendert", schritt);

            schritt[0] = "rueckuebersetzen";
            Path rueck = ziele.resolve(VORSATZ_RUECK + name);
            dialoge.oeffnen.add(ausgabe.toString());
            dialoge.speichern.add(rueck.toString());
            ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());
            if (office) {
                // Office: gleiche Einheitentexte (das Archiv wird neu gepackt, Eigenschaften werden entfernt)
                pruefe(Dateien.laden(Dateiquelle.aus(quelle.toString())).text()
                        .equals(Dateien.laden(Dateiquelle.aus(rueck.toString())).text()), "roundtrip-office",
                        schritt);
            } else {
                pruefe(Arrays.equals(original, Files.readAllBytes(rueck)), "roundtrip", schritt);
            }
        }

        schritt[0] = "abgelehntes-format";
        dialoge.oeffnen.add(pdf.toString());
        ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));

        schritt[0] = "zuruecksetzen";
        pruefe(sitzung.zuruecksetzenAnfordern(), "zuruecksetzen", schritt);
        pruefe(sitzung.geladeneDatei().isEmpty(), "verworfen", schritt);

        schritt[0] = "meldungen";
        for (String text : dialoge.fehler) {
            pruefe(!text.contains(marke) && !text.contains(quellen.toString()) && !text.contains(ziele.toString()),
                    "fehlertext-ohne-marke", schritt);
        }
        pruefe(!sitzung.statusleiste().meldung().contains(marke), "status-ohne-marke", schritt);

        schritt[0] = "beenden";
        bausatz.beenden().run();
        pruefe(beendet.get() == 1, "beendet", schritt);
    }

    private static String endung(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }
}
