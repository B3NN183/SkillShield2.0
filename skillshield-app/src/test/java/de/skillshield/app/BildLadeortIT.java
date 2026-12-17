package de.skillshield.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * [T] Fallen mit echtem Laden (datei-import-screenshots T-12b, N-136 Nr. 5 und 6; AK-34, AK-62 Teil; N-21 Nr. 1): Eine
 * zweite JVM mit {@code skillshield.jar} erkennt den Probetext über den Standardweg, während Umgebungsvariablen
 * ({@code TESSDATA_PREFIX}, {@code TESSDATA}, {@code PATH}, {@code JNA_LIBRARY_PATH}, {@code OPENSSL_CONF},
 * {@code OPENSSL_MODULES}, {@code OPENSSL_ENGINES}), Systemeigenschaften ({@code jna.library.path},
 * {@code java.library.path}, {@code jna.boot.library.path}, {@code jna.tmpdir}, {@code jna.prefix}) und der
 * Arbeitsordner auf Fallenordner zeigen. Die Fallen sind zur Laufzeit angelegte Kopien echter, ladbarer DLLs (nur vom
 * festen Ort gelesen, in den Test-Ordner geschrieben; Modelle: Text und ein englisches Modell unter dem Namen
 * {@code deu.traineddata}). Würde eine geladen, stünde sie mit Fallenpfad in der Modulliste. Soll: Erkennung
 * erfolgreich, kein Modul aus einem Fallenordner, die Fallenordner unverändert, keine Zeile auf den Strömen. Die zweite
 * Prüfung legt eine {@code openssl.cnf} an, die ein Provider- und ein Engine-Modul (echte DLL-Kopien) aus dem
 * Fallenordner laden will. <b>Teil</b>: Ob {@code libcrypto} die Konfiguration liest, sieht kein Test (N-139 Nr. 2);
 * ein Laden und sofortiges Entladen eines Fallenmoduls bliebe in der Modulliste am Ende unsichtbar. Bericht:
 * {@code target/datei-messung/bild-t12b-ladeort.txt}.
 */
class BildLadeortIT {

    private static final String OPENSSL_CNF = "openssl.cnf";
    private static final String UMLAUTZEILE = "Größe prüfen für Übergabe";

    @TempDir
    Path wurzel;

    private static String schraegstriche(Path p) {
        return p.toString().replace('\\', '/');
    }

    private static List<String> beideStaende(List<Path> ordner) throws IOException {
        List<String> alle = new ArrayList<>();
        for (Path o : ordner) {
            alle.addAll(BildItHilfe.stand(o));
        }
        return alle;
    }

    private void pruefeErfolgOhneFallenmodule(BildEchtHilfe.Lauf l, ZweiteJvm jvm, List<Path> fallenOrdner)
            throws IOException {
        assertEquals(0, l.ergebnis().code(), l.ergebnis().fehlerausgabe());
        assertEquals("", l.ergebnis().standardausgabe(), "AK-55: die Standardausgabe bleibt leer");
        assertEquals("", l.ergebnis().fehlerausgabe(), "AK-55: der Fehlerstrom bleibt leer");
        Map<String, List<String>> w = l.bericht();
        assertEquals("GELADEN", BildEchtHilfe.wert(w, "bild1.ergebnis"));
        assertTrue(BildEchtHilfe.wert(w, "bild1.text").contains("Zertifikat"), "der Probetext wurde erkannt");
        List<String> module = w.get("module2");
        BildStandardwegIT.assertModuleNurAmFestenOrt(module);
        assertEquals(List.of(), BildEchtHilfe.moduleUnter(module, fallenOrdner), "kein Modul aus einer Falle");
        assertEquals("0", BildEchtHilfe.wert(w, "temp.nach2"), "der Temp-Ordner bleibt leer");
        assertEquals(List.of(), jvm.spuren(), "nichts in Arbeits-, Temp- und Heimordner");
    }

    @Test
    void fallenInUmgebungEigenschaftenUndArbeitsordner_aendernNichtsBeimLadenUndBleibenUnveraendert()
            throws Exception {
        BildEchtHilfe.voraussetzung();
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        BildEchtHilfe.Fallen f = BildEchtHilfe.fallenAnlegen(wurzel);
        Path arbeitFallen = Files.createDirectory(wurzel.resolve("arbeit-vorlage"));
        BildEchtHilfe.fallenDateien(arbeitFallen);
        List<Path> imArbeitsordner = new ArrayList<>();
        try (var s = Files.list(arbeitFallen)) {
            for (Path p : s.toList()) {
                imArbeitsordner.add(Files.copy(p, jvm.arbeit().resolve(p.getFileName())));
            }
        }
        Path quellen = BildEchtHilfe.quellenAnlegen(wurzel);
        Files.write(quellen.resolve("bild-2.png"), BildEchtHilfe.png(UMLAUTZEILE));
        List<Path> ueberwacht = new ArrayList<>(f.ordner());
        ueberwacht.add(jvm.arbeit());
        List<String> vorher = beideStaende(ueberwacht);
        Map<String, String> umgebung = new LinkedHashMap<>();
        umgebung.put("TESSDATA_PREFIX", f.tessdata().toString());
        umgebung.put("TESSDATA", f.tessdata().toString());
        umgebung.put("PATH", f.pfad().toString());
        umgebung.put("JNA_LIBRARY_PATH", f.jna().toString());
        umgebung.put("OPENSSL_CONF", f.openssl().toString());
        umgebung.put("OPENSSL_MODULES", f.openssl().toString());
        umgebung.put("OPENSSL_ENGINES", f.openssl().toString());
        List<String> optionen = List.of("-Djna.library.path=" + f.jna(), "-Djava.library.path=" + f.javaLib(),
                "-Djna.boot.library.path=" + f.jnaBoot(), "-Djna.tmpdir=" + f.jnaTmp(),
                "-Djna.prefix=" + f.jnaPrefix());

        BildEchtHilfe.Lauf l = BildEchtHilfe.erkennen(jvm, wurzel, quellen, optionen, umgebung);

        List<Path> fallenOrdner = new ArrayList<>(f.ordner());
        fallenOrdner.add(jvm.arbeit());
        pruefeFallenAusserArbeit(l, jvm, fallenOrdner, imArbeitsordner);
        String umlaute = BildEchtHilfe.wert(l.bericht(), "bild2.text");
        assertTrue(umlaute.contains("Größe") && umlaute.contains("prüfen") && umlaute.contains("Übergabe"),
                "das deutsche Modell des festen Ortes wurde benutzt, nicht das englische der Falle");
        assertEquals(f.jnaBoot().toString(),BildEchtHilfe.wert(l.bericht(), "vorher.jna.boot.library.path"),
                "die Falle war von aussen gesetzt");
        assertEquals(BildEchtHilfe.FESTER_ORT.toString(),
                BildEchtHilfe.wert(l.bericht(), "nachher.jna.boot.library.path"), "das Produkt ueberschreibt sie");
        assertEquals(BildEchtHilfe.FESTER_ORT.resolve(BildEchtHilfe.JNIDISPATCH).toString(),
                BildEchtHilfe.wert(l.bericht(), "nachher.jnidispatch.path"));
        assertEquals(vorher, beideStaende(ueberwacht), "Fallenordner und Arbeitsordner bleiben byte-gleich");
        BildItHilfe.bericht("bild-t12b-ladeort.txt", List.of(
                "T-12b BildLadeortIT [T]: Fallen in Umgebung, Eigenschaften und Arbeitsordner, echtes Laden",
                "Erkennung mit dem Probetext und einem Text mit Umlauten: erfolgreich",
                "(Teilbeleg zum Modell, ohne Gegenprobe mit dem englischen Modell)",
                "Fallenordner mit echten DLL-Kopien: " + f.ordner().size()
                        + " und der Arbeitsordner, alle unveraendert",
                "Module aus einem Fallenordner: 0", "Module ausserhalb von festem Ort, Windows und JDK: "
                        + BildEchtHilfe.fremdeModule(l.bericht().get("module2")),
                "Klassen insgesamt: " + l.klassen().size()));
    }

    /** Wie {@link #pruefeErfolgOhneFallenmodule}, nur sind die Fallendateien im Arbeitsordner erlaubt. */
    private void pruefeFallenAusserArbeit(BildEchtHilfe.Lauf l, ZweiteJvm jvm, List<Path> fallenOrdner,
            List<Path> imArbeitsordner) throws IOException {
        assertEquals(List.of(), jvm.spurenAusser(imArbeitsordner), "nur die Fallen liegen im Arbeitsordner");
        List<String> spuren = jvm.spuren();
        assertEquals(imArbeitsordner.size(), spuren.size(), "im Arbeitsordner steht nichts Neues");
        ZweiteJvm.Ergebnis e = l.ergebnis();
        assertEquals(0, e.code(), e.fehlerausgabe());
        assertEquals("", e.standardausgabe(), "AK-55: die Standardausgabe bleibt leer");
        assertEquals("", e.fehlerausgabe(), "AK-55: der Fehlerstrom bleibt leer");
        Map<String, List<String>> w = l.bericht();
        assertEquals("GELADEN", BildEchtHilfe.wert(w, "bild1.ergebnis"));
        assertTrue(BildEchtHilfe.wert(w, "bild1.text").contains("Zertifikat"), "der Probetext wurde erkannt");
        List<String> module = w.get("module2");
        BildStandardwegIT.assertModuleNurAmFestenOrt(module);
        assertEquals(List.of(), BildEchtHilfe.moduleUnter(module, fallenOrdner), "kein Modul aus einer Falle");
        assertEquals("0", BildEchtHilfe.wert(w, "temp.nach2"), "der Temp-Ordner bleibt leer");
    }

    @Test
    void eineOpensslKonfigurationMitModulenAusDemFallenordner_laedtKeinModulUndErkenntTrotzdem() throws Exception {
        BildEchtHilfe.voraussetzung();
        ZweiteJvm jvm = new ZweiteJvm(Files.createDirectory(wurzel.resolve("jvm")));
        BildEchtHilfe.Fallen f = BildEchtHilfe.fallenAnlegen(wurzel);
        BildEchtHilfe.fallenDll(f.openssl(), "falle-provider.dll");
        BildEchtHilfe.fallenDll(f.openssl(), "falle-engine.dll");
        Path konfiguration = Files.writeString(wurzel.resolve(OPENSSL_CNF), String.join("\n",
                "openssl_conf = openssl_init", "[openssl_init]", "providers = provider_sect",
                "engines = engine_sect", "[provider_sect]", "falle = falle_provider", "[falle_provider]",
                "module = " + schraegstriche(f.openssl().resolve("falle-provider.dll")), "activate = 1",
                "[engine_sect]", "falle = falle_engine", "[falle_engine]",
                "dynamic_path = " + schraegstriche(f.openssl().resolve("falle-engine.dll")),
                "engine_id = falle", "init = 1", ""), StandardCharsets.UTF_8);
        Path quellen = BildEchtHilfe.quellenAnlegen(wurzel);
        List<String> vorher = beideStaende(f.ordner());
        Map<String, String> umgebung = new LinkedHashMap<>();
        umgebung.put("OPENSSL_CONF", konfiguration.toString());
        umgebung.put("OPENSSL_MODULES", f.openssl().toString());
        umgebung.put("OPENSSL_ENGINES", f.openssl().toString());

        BildEchtHilfe.Lauf l = BildEchtHilfe.erkennen(jvm, wurzel, quellen, List.of(), umgebung);

        pruefeErfolgOhneFallenmodule(l, jvm, f.ordner());
        assertEquals(vorher, beideStaende(f.ordner()), "die Fallenordner bleiben byte-gleich");
        BildItHilfe.bericht("bild-t12b-openssl.txt", List.of(
                "T-12b BildLadeortIT [T]: openssl.cnf mit Provider und Engine aus dem Fallenordner",
                "Erkennung mit dem Probetext: erfolgreich, keine Zeile auf den Stroemen",
                "Module aus dem Fallenordner: 0 (echte DLL-Kopien; ein sofort entladenes bliebe unsichtbar)",
                "Nicht geprueft: ob libcrypto die Konfiguration liest"));
    }

    @Test
    void dieAuswertungDerFallenmodule_schlaegtAn_wennEinModulAusEinemFallenordnerKommt() {
        Path falle = wurzel.resolve("falle");
        String modul = falle.resolve("libtesseract-5.dll").toString();
        String fest = BildEchtHilfe.FESTER_ORT.resolve(BildEchtHilfe.BIBLIOTHEK).toString();

        assertEquals(List.of(modul), BildEchtHilfe.moduleUnter(List.of(modul, fest), List.of(falle)));
        assertEquals(List.of(), BildEchtHilfe.moduleUnter(List.of(fest), List.of(falle)));
    }
}
