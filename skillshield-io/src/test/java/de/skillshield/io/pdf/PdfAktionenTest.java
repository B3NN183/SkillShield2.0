package de.skillshield.io.pdf;

import static de.skillshield.io.pdf.PdfLeckStellen.marke;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.GeladeneDatei;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Aktionen und Verweise werden nie ausgefuehrt (datei-import-pdf T-5, AK-30, S-4; im Prozess der Tests): Eine Pruef-PDF
 * mit Aktionen beim Oeffnen, JavaScript, dem Starten eines Programms, dem Absenden eines Formulars, einem Verweis auf
 * eine andere Datei und auf eine Webadresse und ein Strom, der auf eine externe Datei zeigt, ergibt eine normale
 * Ausgabe oder eine Ablehnung; es startet kein Kindprozess, es wird kein Verbindungs- oder Proxy-Aufruf gemacht, die
 * externe Datei wird nicht gelesen, und die Quelle bleibt byte-gleich. (Der Nachweis in einer zweiten JVM mit Netz-
 * und Prozesshaken folgt in T-6 mit {@code SpurenfreiheitIT}.) Alle Daten sind erfunden.
 */
class PdfAktionenTest {

    @TempDir
    Path wurzel;

    /** Zaehlt jede Anfrage, wohin eine Verbindung ginge; liefert keinen Proxy. */
    private static final class Zaehler extends ProxySelector {
        final AtomicInteger anfragen = new AtomicInteger();

        @Override
        public List<Proxy> select(URI uri) {
            anfragen.incrementAndGet();
            return List.of(Proxy.NO_PROXY);
        }

        @Override
        public void connectFailed(URI uri, SocketAddress sa, IOException ioe) {
            anfragen.incrementAndGet();
        }
    }

    @Test
    void ak30_aktionenWerdenNieAusgefuehrt_keinProzessKeineVerbindungDieQuelleBleibtGleich() throws Exception {
        String m = marke(470);
        byte[] bytes = BoesePdfs.aktionen(m);
        assertTrue(BoesePdfs.text(bytes).contains("/S /Launch"), "die Datei traegt die Aktionen");
        Path datei = PdfFassadeHilfe.schreibe(wurzel, "aktionen.pdf", bytes);
        long kinder = ProcessHandle.current().children().count();
        ProxySelector alt = ProxySelector.getDefault();
        Zaehler zaehler = new Zaehler();
        ProxySelector.setDefault(zaehler);
        GeladeneDatei d;
        try {
            d = PdfFassadeHilfe.laden(datei);
        } finally {
            ProxySelector.setDefault(alt);
        }
        assertEquals(0, zaehler.anfragen.get(), "keine Verbindung");
        assertEquals(kinder, ProcessHandle.current().children().count(), "kein Kindprozess");
        assertArrayEquals(bytes, Files.readAllBytes(datei), "die Quelle ist byte-gleich");
        assertEquals("Marke " + m, d.text(), "nur der Seitentext; die Aktionen stehen nirgends im Text");
        var b = d.bericht().pdf().orElseThrow();
        assertTrue(b.javaScript(), "JavaScript ist vorhanden, wird gezaehlt und nie ausgefuehrt");
        assertEquals(4, b.links(), "vier Anmerkungen vom Untertyp Link (Starten, Absenden, andere Datei, Webadresse)");
        assertFalse(d.text().contains("programm.exe") || d.text().contains("beispiel.example.invalid"));
    }

    @Test
    void ak30_einStromAufEineExterneDateiLehntAbOhneSieZuLesen_dieBeilageBleibtUnveraendert() throws Exception {
        PdfLeckStellen.Stelle s = PdfLeckStellen.alle().stream().filter(x -> x.nr() == 55).findFirst().orElseThrow();
        Path datei = PdfFassadeHilfe.schreibe(wurzel, "extern.pdf", s.datei().get());
        Path beilage = PdfFassadeHilfe.schreibe(wurzel, s.beilageName(), s.beilage());
        long kinder = ProcessHandle.current().children().count();
        ProxySelector alt = ProxySelector.getDefault();
        Zaehler zaehler = new Zaehler();
        ProxySelector.setDefault(zaehler);
        DateiAbgelehnt e;
        try {
            e = PdfFassadeHilfe.ablehnung(datei, 30);
        } finally {
            ProxySelector.setDefault(alt);
        }
        assertNotNull(e);
        PdfLeseHilfe.sollwert("M-13", e, "externer Strom");
        assertEquals(0, zaehler.anfragen.get());
        assertEquals(kinder, ProcessHandle.current().children().count());
        assertArrayEquals(s.beilage(), Files.readAllBytes(beilage));
        assertArrayEquals(s.datei().get(), Files.readAllBytes(datei));
        assertFalse(e.toString().contains(marke(55)));
    }

    @Test
    void dieSocketAdresseDerAnfragenZaehlerKenntKeineAdresse() {
        // Gegenprobe des Zaehlers: er schlaegt an, wenn jemand ihn fragt
        Zaehler z = new Zaehler();
        z.select(URI.create("https://beispiel.example.invalid/"));
        z.connectFailed(URI.create("https://beispiel.example.invalid/"), InetSocketAddress.createUnresolved(
                "beispiel.example.invalid", 443), new IOException("nur Test"));
        assertEquals(2, z.anfragen.get());
    }
}
