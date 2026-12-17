package de.skillshield.app;

import de.skillshield.core.recognizer.TextScanner;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateien;
import de.skillshield.io.Dateiquelle;
import de.skillshield.io.FesteTexterkennung;
import de.skillshield.ui.logik.DateiAuftrag;
import de.skillshield.ui.logik.Dialoge;
import de.skillshield.ui.logik.Rueckfrage;
import de.skillshield.ui.logik.ScanAuftrag;
import de.skillshield.ui.logik.Sitzung;
import de.skillshield.ui.swing.AwtZwischenablage;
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
 * Datei {@code *.gif} als abgelehntem Format; Erweitert durch datei-import-screenshots T-10 (aus T-12 vorgezogen,
 * A-T10-5): vorher {@code *.png}), Zielordner, die Marke im Inhalt. Erweitert durch datei-import-stufe1
 * T-7: Der Quellordner darf auch {@code *.docx} und {@code *.xlsx} enthalten; eine Datei mit dem Vorsatz
 * {@link #VORSATZ_GESPERRT} trägt die Marke an nicht ersetzbarer Stelle und wird nicht gespeichert (M-14), die
 * übrigen Office-Dateien werden gespeichert und zurückübersetzt (gleiche Einheitentexte).
 *
 * <p>Erweitert durch datei-import-pdf T-6 (Kap. 11 Nr. 9, AK-30, AK-48): Der Quellordner darf auch gültige
 * {@code *.pdf}-Dateien enthalten (auch mit nicht eingebetteten Schriften, Kommentaren und Marken in den
 * Metadaten): Sie durchlaufen Laden, Scan, Abbruch, Fehlerziele (auch ein {@code .pdf}-Ziel), Speichern als
 * {@code .txt} ({@link #zielName}), Ersetzen-Abbruch, Rückfrage-Abbruch (bei nicht Übernommenem), die Ablehnung als
 * Quelle der Rückübersetzung (M-22) und die Rückübersetzung der {@code .txt}, die den Text der PDF-Datei byte-gleich
 * ergibt. Dateien mit dem Vorsatz {@link #VORSATZ_DEFEKT} sind defekte PDF-Dateien und werden abgelehnt (M-7), wie
 * die {@code *.gif}. Mit dem vierten Argument {@code netz} prüft die Probe zusätzlich, dass der Namenshaken
 * {@link NetzHaken} registriert ist, die Selbsttests ihn auslösen, und dass der ganze Ablauf keine Namensauflösung,
 * keine Verbindung (Proxy-Auswahl) und keinen neuen Kindprozess auslöst.
 *
 * <p>Erweitert durch datei-import-screenshots T-12a (N-125 Nr. 1, N-126): Der Quellordner darf auch gültige Bilder
 * ({@code *.png}, {@code *.jpg}) und Dateien mit dem Vorsatz {@link #VORSATZ_DEFEKT} und der Endung {@code .png}
 * (nicht dekodierbar, M-7) enthalten. Bilder laufen über eine eigene {@link Sitzung} mit einer festen Ausgabe der
 * Texterkennung ({@link #bildText}): Es ist <b>nicht</b> die echte Erkennung; geprüft werden Laden, Scan, Speichern
 * als {@code .txt}, Abbruch (auch der Rückfrage der Texterkennung), die Ablehnung als Quelle der Rückübersetzung
 * (M-22) und je eine Sitzung mit der Ablehnung M-24, M-25 (Zahl 1 bis 3), M-27, M-21 und einem unvorgesehenen Fehler
 * der Erkennung. M-21 ist hier nur die Meldung, nicht die Uhr der Frist (die prüft {@code BildDateiZeitTest} in io).
 */
public final class DateiProbe {

    /** Die Zieldateien je Quelle: Ausgabe und Rückfassung. */
    public static final String VORSATZ_AUSGABE = "aus-";
    /** Vorsatz der zurückübersetzten Zieldatei. */
    public static final String VORSATZ_RUECK = "rueck-";
    /** Vorsatz der Quelldateien, die wegen eines Fundes an nicht ersetzbarer Stelle nicht gespeichert werden. */
    public static final String VORSATZ_GESPERRT = "g-";
    /** Vorsatz der defekten PDF-Quelldateien: Sie werden mit M-7 abgelehnt. */
    public static final String VORSATZ_DEFEKT = "defekt-";

    private DateiProbe() {
    }

    /**
     * Der Name der Zieldatei zu einer Quelle: der Vorsatz und der Name der Quelle; bei einer PDF-Quelle mit der
     * Endung {@code .txt} statt {@code .pdf} (die Ausgabe einer PDF-Datei ist eine Textdatei).
     */
    public static String zielName(String vorsatz, String quellName) {
        for (String endung : TEXT_AUS_DATEI) {
            if (quellName.endsWith(endung)) {
                return vorsatz + quellName.substring(0, quellName.length() - endung.length()) + ".txt";
            }
        }
        return vorsatz + quellName;
    }

    /** Die Endungen, deren Ausgabe eine Textdatei ist (PDF und Bilder, T-12a). */
    private static final List<String> TEXT_AUS_DATEI = List.of(".pdf", ".png", ".jpg", ".jpeg");
    /** Die Endungen der Bilder. */
    private static final List<String> BILD_ENDUNGEN = List.of(".png", ".jpg", ".jpeg");

    /** {@code true} bei einem Bild (nach der Endung). */
    public static boolean istBild(String name) {
        return BILD_ENDUNGEN.stream().anyMatch(name::endsWith);
    }

    /**
     * Der feste Text, den die Texterkennung der Probe für jedes Bild liefert (erfunden): die Marke und eine
     * Adresse aus dem Dokumentationsnetz in zwei Zeilen. Der Test lädt die Bilder mit derselben Ausgabe, um den
     * Text der Datei zu kennen.
     */
    public static String bildText(String marke) {
        return "Kontakt " + marke + " erreichbar\nServer 192.0.2.7 antwortet nicht";
    }

    /** {@code true}, wenn die Quelle mit einer Ablehnung endet (abgelehntes Format oder defekte PDF-Datei). */
    static boolean abgelehnt(String name) {
        // Erweitert durch datei-import-screenshots T-10 (aus T-12 vorgezogen, A-T10-5): .png ist ein Format, das
        // abgelehnte Format ist jetzt .gif
        return name.endsWith(".gif") || name.startsWith(VORSATZ_DEFEKT);
    }

    /** Dialoge mit festen Antworten und Warteschlangen für die Pfade; zeigt nie etwas an. */
    static final class ProbeDialoge implements Dialoge {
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
        boolean netz = args.length > 3 && args[3].equals("netz");
        int[] netzStand = netz ? netzVorbereiten(schritt) : new int[3];
        try {
            SwingUtilities.invokeAndWait(() -> ablauf(quellen, ziele, marke, schritt));
        } catch (Throwable e) {
            System.err.println("PROBE-FEHLER im Schritt " + schritt[0] + ": " + e.getClass().getName());
            System.exit(3);
        }
        if (netz) {
            pruefe(NetzHaken.AUFLOESUNGEN.get() == netzStand[0], "netz-keine-aufloesung", schritt);
            pruefe(PROXY_AUSWAHLEN.get() == netzStand[1], "netz-keine-verbindung", schritt);
            pruefe(ProcessHandle.current().children().count() == netzStand[2], "keine-kindprozesse", schritt);
        }
        System.exit(0);
    }

    /** Zählt jede Proxy-Auswahl, die ein Verbindungsversuch über {@code java.net} auslösen würde. */
    static final AtomicInteger PROXY_AUSWAHLEN = new AtomicInteger();

    /**
     * Bereitet die Netzprüfung vor (V-14): Der Haken muss über die Dienstdatei registriert sein, sonst würde der
     * Selbsttest eine echte Namensanfrage stellen; ein absichtlicher Versuch muss gezählt werden. Liefert den Stand
     * der Zähler und der Kindprozesse nach dem Selbsttest.
     */
    static int[] netzVorbereiten(String[] schritt) {
        schritt[0] = "netz-haken-registriert";
        boolean haken = java.util.ServiceLoader.load(java.net.spi.InetAddressResolverProvider.class,
                ClassLoader.getSystemClassLoader()).stream().anyMatch(p -> p.type() == NetzHaken.class);
        pruefe(haken, "netz-haken-registriert", schritt);
        java.net.ProxySelector.setDefault(new java.net.ProxySelector() {
            @Override
            public List<java.net.Proxy> select(java.net.URI uri) {
                PROXY_AUSWAHLEN.incrementAndGet();
                return List.of(java.net.Proxy.NO_PROXY);
            }

            @Override
            public void connectFailed(java.net.URI uri, java.net.SocketAddress sa, IOException ioe) {
            }
        });
        schritt[0] = "netz-selbsttest";
        try {
            java.net.InetAddress.getByName("probe.example.invalid");
        } catch (java.net.UnknownHostException e) {
            // erwartet: der Haken verweigert die Auflösung
        }
        try {
            java.net.URI.create("http://probe.example.invalid/").toURL().openConnection().connect();
        } catch (IOException e) {
            // erwartet
        }
        pruefe(NetzHaken.AUFLOESUNGEN.get() >= 1, "netz-selbsttest-aufloesung", schritt);
        pruefe(PROXY_AUSWAHLEN.get() >= 1, "netz-selbsttest-verbindung", schritt);
        return new int[] {NetzHaken.AUFLOESUNGEN.get(), PROXY_AUSWAHLEN.get(),
            (int) ProcessHandle.current().children().count()};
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
        Sitzung hauptSitzung = bausatz.sitzung();
        FesteTexterkennung erkennung = FesteTexterkennung.fest(bildText(marke));
        Sitzung bildSitzung = bildSitzung(ablage, dialoge, erkennung);
        List<Path> dateien;
        try (Stream<Path> s = Files.list(quellen)) {
            dateien = s.filter(p -> !abgelehnt(p.getFileName().toString())).sorted().toList();
        }
        List<Path> abgelehnte;
        try (Stream<Path> s = Files.list(quellen)) {
            abgelehnte = s.filter(p -> abgelehnt(p.getFileName().toString())).sorted().toList();
        }
        pruefe(dateien.size() >= 4 && !abgelehnte.isEmpty(), "quellen", schritt);

        for (Path quelle : dateien) {
            String name = quelle.getFileName().toString();
            byte[] original = Files.readAllBytes(quelle);
            boolean pdf = name.endsWith(".pdf");
            boolean bild = istBild(name);
            // Erweitert durch datei-import-screenshots T-12a: Bilder laufen über die Sitzung mit fester Erkennung
            Sitzung sitzung = bild ? bildSitzung : hauptSitzung;

            schritt[0] = "laden " + name.substring(name.lastIndexOf('.'));
            dialoge.oeffnen.add(quelle.toString());
            ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
            pruefe(sitzung.geladeneDatei().isPresent(), "geladen", schritt);
            byte[] sollText = pdf || bild ? sitzung.geladeneDatei().orElseThrow().text()
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8) : original;

            schritt[0] = "scan";
            ScanAuftrag scan = sitzung.scanAnfordern("").orElseThrow();
            sitzung.scanAbgeschlossen(scan, scan.ausfuehren());
            pruefe(!sitzung.zeilen().isEmpty(), "funde", schritt);

            schritt[0] = "abbruch";
            ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            pruefe(Files.notExists(ziele.resolve(zielName(VORSATZ_AUSGABE, name))), "abbruch-ohne-datei", schritt);

            // Erweitert durch datei-import-screenshots T-12a (D-11, AK-46): Bei einem Bild fragt die Sitzung vor jeder
            // Ausgabe nach der Texterkennung; "Nein" schreibt nichts, der angebotene Pfad bleibt ungenutzt
            if (bild) {
                schritt[0] = "texterkennung-abbruch";
                dialoge.nein.add(Rueckfrage.TEXTERKENNUNG);
                dialoge.speichern.add(ziele.resolve(zielName(VORSATZ_AUSGABE, name)).toString());
                ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
                pruefe(Files.notExists(ziele.resolve(zielName(VORSATZ_AUSGABE, name))), "texterkennung-ohne-datei",
                        schritt);
                pruefe(dialoge.nein.isEmpty(), "texterkennung-gefragt", schritt);
                dialoge.speichern.clear();
            }

            // Erweitert durch datei-import-pdf T-6 (AK-28): Abbrechen bei der Rückfrage zu nicht Übernommenem schreibt
            // nichts; der Zieldialog kommt erst danach, der angebotene Pfad bleibt ungenutzt
            if (pdf && sitzung.geladeneDatei().orElseThrow().bericht().pdf().orElseThrow().rueckfrageNoetig()) {
                schritt[0] = "rueckfrage-abbruch";
                dialoge.nein.add(Rueckfrage.PDF_NICHT_UEBERNOMMEN);
                dialoge.speichern.add(ziele.resolve(zielName(VORSATZ_AUSGABE, name)).toString());
                ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
                pruefe(Files.notExists(ziele.resolve(zielName(VORSATZ_AUSGABE, name))), "rueckfrage-ohne-datei",
                        schritt);
                pruefe(dialoge.nein.isEmpty(), "rueckfrage-gestellt", schritt);
                dialoge.speichern.clear();
            }

            schritt[0] = "fehler-ziele";
            for (String ungueltig : List.of("x.exe", "fehlt-" + marke + "/y." + endung(zielName("", name)))) {
                dialoge.speichern.add(ziele.resolve(ungueltig).toString());
                ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            }
            dialoge.speichern.add(quelle.toString());
            ausfuehren(sitzung, sitzung.dateiSpeichernAnfordern());
            pruefe(Arrays.equals(original, Files.readAllBytes(quelle)), "quelle-unveraendert", schritt);

            schritt[0] = "speichern";
            Path ausgabe = ziele.resolve(zielName(VORSATZ_AUSGABE, name));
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
            Path rueck = ziele.resolve(zielName(VORSATZ_RUECK, name));
            dialoge.oeffnen.add(ausgabe.toString());
            dialoge.speichern.add(rueck.toString());
            ausfuehren(sitzung, sitzung.dateiZurueckuebersetzenAnfordern());
            if (office) {
                // Office: gleiche Einheitentexte (das Archiv wird neu gepackt, Eigenschaften werden entfernt)
                pruefe(Dateien.laden(Dateiquelle.aus(quelle.toString())).text()
                        .equals(Dateien.laden(Dateiquelle.aus(rueck.toString())).text()), "roundtrip-office",
                        schritt);
            } else {
                // bei PDF: byte-gleich zum Text der Datei (AK-42), sonst zum Original
                pruefe(Arrays.equals(sollText, Files.readAllBytes(rueck)), "roundtrip", schritt);
            }
            if (pdf || bild) {
                // Erweitert durch datei-import-pdf T-6 (AK-43) und screenshots T-12a (AK-48): eine PDF-Datei und ein
                // Bild sind keine Quelle der Rückübersetzung
                schritt[0] = "pdf-nicht-zurueck";
                int fehlerVorher = dialoge.fehler.size();
                dialoge.oeffnen.add(quelle.toString());
                pruefe(sitzung.dateiZurueckuebersetzenAnfordern().isEmpty(), "pdf-ohne-auftrag", schritt);
                pruefe(dialoge.fehler.size() == fehlerVorher + 1, "m22-gemeldet", schritt);
            }
        }

        // Abgelehnte Quellen (abgelehntes Format, defekte PDF-Datei): ein fester Fehlertext, nichts wird geladen
        for (Path abgelehnteQuelle : abgelehnte) {
            String abgelehnterName = abgelehnteQuelle.getFileName().toString();
            Sitzung sitzung = istBild(abgelehnterName) ? bildSitzung : hauptSitzung;
            schritt[0] = "abgelehnt " + endung(abgelehnterName);
            int fehlerVorher = dialoge.fehler.size();
            int aufrufeVorher = erkennung.aufrufe();
            dialoge.oeffnen.add(abgelehnteQuelle.toString());
            ausfuehren(sitzung, sitzung.dateiOeffnenAnfordern(""));
            pruefe(dialoge.fehler.size() == fehlerVorher + 1, "abgelehnt-gemeldet", schritt);
            // Ein Bild, das sich nicht dekodieren lässt, erreicht die Texterkennung nie (N-100)
            pruefe(erkennung.aufrufe() == aufrufeVorher, "abgelehnt-ohne-erkennung", schritt);
        }

        // Erweitert durch datei-import-screenshots T-12a (N-125): Ablehnungen der Texterkennung über die Sitzung
        Optional<Path> bildQuelle = dateien.stream().filter(p -> istBild(p.getFileName().toString())).findFirst();
        if (bildQuelle.isPresent()) {
            erkennungAblehnungen(bildQuelle.get(), ablage, dialoge, marke, schritt);
        }

        schritt[0] = "zuruecksetzen";
        pruefe(hauptSitzung.zuruecksetzenAnfordern(), "zuruecksetzen", schritt);
        pruefe(hauptSitzung.geladeneDatei().isEmpty(), "verworfen", schritt);
        pruefe(bildSitzung.zuruecksetzenAnfordern(), "bild-zuruecksetzen", schritt);
        pruefe(bildSitzung.geladeneDatei().isEmpty(), "bild-verworfen", schritt);

        schritt[0] = "meldungen";
        for (String text : dialoge.fehler) {
            pruefe(!text.contains(marke) && !text.contains(quellen.toString()) && !text.contains(ziele.toString()),
                    "fehlertext-ohne-marke", schritt);
        }
        pruefe(!hauptSitzung.statusleiste().meldung().contains(marke), "status-ohne-marke", schritt);
        pruefe(!bildSitzung.statusleiste().meldung().contains(marke), "bild-status-ohne-marke", schritt);

        schritt[0] = "beenden";
        bausatz.beenden().run();
        pruefe(beendet.get() == 1, "beendet", schritt);
    }

    /** Eine Sitzung mit dem Standard-Scanner und der übergebenen (festen) Texterkennung für Bilder. */
    static Sitzung bildSitzung(Clipboard ablage, ProbeDialoge dialoge, FesteTexterkennung erkennung) {
        return new Sitzung(TextScanner.standard()::scan, new AwtZwischenablage(ablage), dialoge, erkennung);
    }

    /**
     * Lädt ein gültiges Bild mit jeder Ablehnung und einem unvorgesehenen Fehler der Texterkennung: genau eine
     * Meldung, nichts geladen, die Erkennung genau einmal gerufen, die Quelle unverändert und weder Marke noch Pfad in
     * der Meldung. Die Ablehnungen kommen aus {@link FesteTexterkennung}; das ist nicht die echte Erkennung.
     */
    static void erkennungAblehnungen(Path bild, Clipboard ablage, ProbeDialoge dialoge, String marke,
            String[] schritt) throws IOException {
        byte[] vorher = Files.readAllBytes(bild);
        java.util.Map<String, FesteTexterkennung> faelle = new java.util.LinkedHashMap<>();
        faelle.put("m24", FesteTexterkennung.fehlt());
        faelle.put("m25-deu", FesteTexterkennung.modellFehlt(1));
        faelle.put("m25-eng", FesteTexterkennung.modellFehlt(2));
        faelle.put("m25-beide", FesteTexterkennung.modellFehlt(3));
        faelle.put("m27", FesteTexterkennung.defekt());
        faelle.put("m21", FesteTexterkennung.zuAufwendig());
        faelle.put("unvorgesehen", FesteTexterkennung.wirft(new IllegalStateException(marke)));
        for (java.util.Map.Entry<String, FesteTexterkennung> fall : faelle.entrySet()) {
            schritt[0] = "erkennung-" + fall.getKey();
            Sitzung sitzung = bildSitzung(ablage, dialoge, fall.getValue());
            int fehlerVorher = dialoge.fehler.size();
            dialoge.oeffnen.add(bild.toString());
            Optional<DateiAuftrag> auftrag = sitzung.dateiOeffnenAnfordern("");
            pruefe(auftrag.isPresent(), "erkennung-auftrag", schritt);
            ausfuehrenOhneAusnahmeText(sitzung, auftrag.get());
            pruefe(dialoge.fehler.size() == fehlerVorher + 1, "erkennung-eine-meldung", schritt);
            pruefe(sitzung.geladeneDatei().isEmpty(), "erkennung-nichts-geladen", schritt);
            pruefe(fall.getValue().aufrufe() == 1, "erkennung-einmal-gerufen", schritt);
            pruefe(Arrays.equals(vorher, Files.readAllBytes(bild)), "erkennung-quelle-unveraendert", schritt);
            pruefe(!dialoge.fehler.get(dialoge.fehler.size() - 1).contains(marke), "erkennung-meldung-ohne-marke",
                    schritt);
            pruefe(!sitzung.statusleiste().meldung().contains(marke), "erkennung-status-ohne-marke", schritt);
        }
    }

    /** Führt einen Ladeauftrag aus wie das Programm: eine Ablehnung oder ein anderer Fehler wird gemeldet. */
    private static void ausfuehrenOhneAusnahmeText(Sitzung sitzung, DateiAuftrag auftrag) {
        try {
            sitzung.dateiAbgeschlossen(auftrag, auftrag.ausfuehren());
        } catch (DateiAbgelehnt e) {
            sitzung.dateiAbgelehnt(auftrag, e);
        } catch (RuntimeException e) {
            sitzung.dateiFehlgeschlagen(auftrag, e);
        }
    }

    private static String endung(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }
}
