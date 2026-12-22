package de.skillshield.app.paket;

import de.skillshield.core.model.Finding;
import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.GeladeneDatei;
import de.skillshield.io.PaketVorab;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.logik.Texte;
import de.skillshield.ui.swing.AwtZwischenablage;
import java.awt.datatransfer.Clipboard;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Hauptklasse der zweiten JVM von {@code PaketLaufzeitIT} (installationspaket T-3; AK-13, AK-18 bis AK-26, AK-34): Sie
 * laeuft mit {@code laufzeit\bin\java.exe} aus dem Programmordner, ohne JUnit, ohne Bildschirm und benutzt nur den
 * Standardweg des Produkts ({@code Dateien.laden(q)}, {@code Sitzung} mit ihrer Voreinstellung der Texterkennung), nie
 * eine Attrappe. Die Probe schreibt nur den Bericht ({@code schluessel=wert}, nie einen erkannten Text oder Pfad),
 * nichts auf die Konsole und endet mit 0; ein Fehlschlag meldet nur die Klasse der Ausnahme auf der Fehlerausgabe
 * (Code 3).
 * <ul>
 *   <li>{@code dateien <Quellen> <Bericht>}: das Referenz-Ticket scannen, je eine {@code .txt}, {@code .docx},
 *       {@code .xlsx} und {@code .pdf} laden, ein PNG und ein JPEG ueber die Sitzung laden, scannen und "Fuer KI
 *       kopieren", dazu die Module des Prozesses.</li>
 *   <li>{@code bild <Datei> <Bericht>}: ein Bild ueber die Sitzung laden; Ausgang und Meldung des Programms (ohne
 *       Modulliste: Fehlt {@code jnidispatch.dll}, laesst sich JNA fuer sie nicht laden).</li>
 * </ul>
 * Nur Testcode; alle Werte sind erfunden. Die Modulliste kommt ueber {@code PaketVorab} (Zugang im Paket
 * {@code de.skillshield.io}, benannt im {@code BildBibliothekWaechterTest}).
 */
public final class PaketLaufzeitProbe {

    /** Rueckgabewert bei einer Ausnahme. */
    public static final int CODE_AUSNAHME = 3;
    /** Der Satz auf den Bildern der Probe (erfunden). */
    public static final String SATZ = "Der Server srv-test01.kvbsp.local antwortet nicht.";

    private static final String HOST = "srv-test01.kvbsp.local";

    private PaketLaufzeitProbe() { }

    /** Die Dialoge der Probe: antworten immer mit Ja und merken, welche Rueckfragen gestellt wurden. */
    private static final class MerkendeDialoge implements Dialoge {
        final List<Rueckfrage> gefragt = new ArrayList<>();
        final List<String> fehler = new ArrayList<>();
        private String oeffnen;

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            gefragt.add(frage);
            return true;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public Optional<String> dateiZumOeffnen() {
            Optional<String> ergebnis = Optional.ofNullable(oeffnen);
            oeffnen = null;
            return ergebnis;
        }

        @Override
        public Optional<String> dateiZumSpeichern(String vorschlag, Dateiformat format) {
            return Optional.empty();
        }

        @Override
        public void fehler(String text) {
            fehler.add(text);
        }
    }

    /** Wird von {@code PaketLaufzeitIT} gestartet. */
    public static void main(String[] args) {
        List<String> bericht = new ArrayList<>();
        try {
            switch (args[0]) {
                case "dateien" -> {
                    dateien(Path.of(args[1]), bericht);
                    // nur hier: ohne gueltige jnidispatch.dll liesse sich die Modulliste nicht lesen
                    new LinkedHashSet<>(PaketVorab.modulPfade()).forEach(m -> bericht.add("modul=" + m));
                }
                case "bild" -> bild(Path.of(args[1]), bericht);
                case "fehlt" -> fehlt(Path.of(args[1]), Path.of(args[2]), bericht);
                default -> throw new IllegalArgumentException("Modus");
            }
            Files.write(Path.of(args[args.length - 1]), (String.join("\n", bericht) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
        } catch (Throwable e) {
            System.err.println("PROBE-FEHLER: " + e.getClass().getName());
            System.exit(CODE_AUSNAHME);
        }
        System.exit(0);
    }

    private static String beschreibe(Finding f) {
        return f.type().name() + "[" + f.start() + "," + f.end() + ")" + f.confidence() + ":" + f.source();
    }

    private static Sitzung sitzung(MerkendeDialoge dialoge) {
        return new Sitzung(TextScanner.standard()::scan, new AwtZwischenablage(new Clipboard("probe-laufzeit")),
                dialoge);
    }

    /** Laedt wie das Programm (anfordern, ausfuehren, abschliessen oder ablehnen); liefert die Nummer der Meldung. */
    private static int laden(Sitzung sitzung, MerkendeDialoge dialoge, Path datei) {
        dialoge.oeffnen = datei.toString();
        Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("");
        if (auftrag.isEmpty()) {
            return -1;
        }
        DateiAuftrag a = auftrag.get();
        try {
            sitzung.dateiAbgeschlossen(a, a.ausfuehren());
            return 0;
        } catch (DateiAbgelehnt e) {
            sitzung.dateiAbgelehnt(a, e);
            return e.grund().nummer();
        }
    }

    private static void dateien(Path quellen, List<String> bericht) throws IOException {
        // (1) AK-34: die Fundliste des Referenz-Tickets ist die eingefrorene
        List<String> ist = TextScanner.standard().scan(ReferenzTicketStand.ticket()).stream()
                .map(PaketLaufzeitProbe::beschreibe).toList();
        bericht.add("ticket.gleich=" + ist.equals(ReferenzTicketStand.OHNE_PROFIL));
        bericht.add("ticket.funde=" + ist.size());
        // (2) je eine .txt, .docx, .xlsx und .pdf
        List<Path> dokumente;
        try (Stream<Path> s = Files.list(quellen.resolve("dokumente"))) {
            dokumente = s.sorted().toList();
        }
        for (Path datei : dokumente) {
            try {
                GeladeneDatei d = Dateien.laden(Dateiquelle.aus(datei.toString()));
                bericht.add("dokument=" + datei.getFileName() + ";" + d.format() + ";" + (d.text().length() > 0));
            } catch (DateiAbgelehnt e) {
                bericht.add("dokument=" + datei.getFileName() + ";M-" + e.grund().nummer() + ";false");
            }
        }
        // (3) ein PNG und ein JPEG ueber die Sitzung
        for (String name : List.of("bild.png", "bild.jpg")) {
            MerkendeDialoge dialoge = new MerkendeDialoge();
            Sitzung sitzung = sitzung(dialoge);
            int ausgang = laden(sitzung, dialoge, quellen.resolve("bilder").resolve(name));
            bericht.add(name + ".ausgang=" + ausgang);
            if (ausgang != 0) {
                continue;
            }
            String text = sitzung.geladeneDatei().orElseThrow().text().replaceAll("\\s+", " ");
            bericht.add(name + ".satz=" + text.contains(HOST));
            bericht.add(name + ".status=" + sitzung.statusleiste().meldung());
            ScanAuftrag scan = sitzung.scanAnfordern("").orElseThrow();
            sitzung.scanAbgeschlossen(scan, scan.ausfuehren());
            bericht.add(name + ".funde=" + sitzung.zeilen().size());
            sitzung.fuerKiKopieren();
            bericht.add(name + ".rueckfrage=" + dialoge.gefragt.contains(Rueckfrage.TEXTERKENNUNG));
            bericht.add(name + ".fehler=" + dialoge.fehler.size());
        }
    }

    /** Ein Bild laden; der Ausgang ({@code GELADEN} oder {@code M-n/Zahl}) kommt in den Bericht. */
    private static void ausgang(String schluessel, Path bild, List<String> bericht) {
        try {
            Dateien.laden(Dateiquelle.aus(bild.toString()));
            bericht.add(schluessel + "=GELADEN");
        } catch (DateiAbgelehnt e) {
            bericht.add(schluessel + "=M-" + e.grund().nummer() + "/" + e.zahl());
            bericht.add(schluessel + ".text=" + Texte.ablehnung(e).replace('\n', ' '));
        }
    }

    /** Benennt eine Datei um (innerhalb des Probeordners, den die Probe nach dem Lauf wieder herstellt). */
    private static void umbenennen(Path von, Path nach) throws IOException {
        Files.move(von, nach);
    }

    /**
     * AK-21: Fehlt ein Teil (hier: Datei umbenannt), lehnt das Programm das Bild ab, startet aber; nach dem
     * Zurueckbenennen wird das naechste Bild gelesen. Die Programmbibliothek und {@code jnidispatch.dll} werden vor dem
     * ersten erfolgreichen Bild umbenannt (danach waeren sie als geladene DLLs gesperrt), die Modelle auch danach.
     */
    private static void fehlt(Path bild, Path texterkennung, List<String> bericht) throws IOException {
        for (String name : List.of("jnidispatch.dll", "libtesseract-5.dll")) {
            Path datei = texterkennung.resolve(name);
            Path weg = texterkennung.resolve(name + ".weg");
            umbenennen(datei, weg);
            ausgang(name + ".fehlt", bild, bericht);
            umbenennen(weg, datei);
        }
        Path modelle = texterkennung.resolve("tessdata");
        for (String name : List.of("deu.traineddata", "eng.traineddata")) {
            Path datei = modelle.resolve(name);
            Path weg = modelle.resolve(name + ".weg");
            umbenennen(datei, weg);
            ausgang(name + ".fehlt", bild, bericht);
            umbenennen(weg, datei);
            ausgang(name + ".zurueck", bild, bericht);
        }
    }

    private static void bild(Path datei, List<String> bericht) {
        MerkendeDialoge dialoge = new MerkendeDialoge();
        Sitzung sitzung = sitzung(dialoge);
        int ausgang = laden(sitzung, dialoge, datei);
        bericht.add("ausgang=" + (ausgang == 0 ? "GELADEN" : "M-" + ausgang));
        bericht.add("status=" + sitzung.statusleiste().meldung());
        bericht.add("fehler=" + String.join(" | ", dialoge.fehler).replace('\n', ' '));
        try {
            Dateien.laden(Dateiquelle.aus(datei.toString()));
            bericht.add("zahl=0");
        } catch (DateiAbgelehnt e) {
            bericht.add("zahl=" + e.zahl());
            bericht.add("text=" + Texte.ablehnung(e).replace('\n', ' '));
        }
    }
}
