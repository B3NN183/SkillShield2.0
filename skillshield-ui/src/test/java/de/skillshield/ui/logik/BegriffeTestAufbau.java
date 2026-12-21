package de.skillshield.ui.logik;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.skillshield.core.model.Finding;
import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.EigeneBegriffeTestdaten;
import de.skillshield.core.profil.ProfilZustand;
import de.skillshield.ui.TresorTestAufbau;
import de.skillshield.ui.logik.Attrappen.TestZwischenablage;
import de.skillshield.vault.Tresor;
import de.skillshield.vault.TresorErgebnis;
import de.skillshield.vault.TresorHandlung;
import de.skillshield.vault.TresorTestdaten.SpeicherAblage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Aufbau fuer die Tests der eigenen Begriffe in der Oberflaechenlogik (eigene-begriffe T-4): Tresoren mit dem Eintrag
 * {@code begriffe} auf der In-Speicher-Ablage aus {@code TresorTestdaten} (nie eine Datei, nie der echte
 * Benutzerordner), Sitzungen ueber {@code mitProfilUndTresor} und eine Dialog-Attrappe. Alle Begriffe, Passwoerter und
 * Texte sind erfunden; Begriffe kommen aus {@link EigeneBegriffeTestdaten}.
 */
final class BegriffeTestAufbau {

    /** Name des Tresor-Eintrags. */
    static final String NAME = Begriffsbedienung.EINTRAG;

    /** Ein Satz mit zwei Begriffen aus Inhalt E1 (AK-23). */
    static final String SATZ =
            "Seit dem Update auf Version 4.2 von ArvisPro kann der Dienst auf SRV-APP07 nicht starten";

    private BegriffeTestAufbau() {
    }

    // ------------------------------------------------------------------------------------ Tresoren

    /**
     * Eine Ablage mit eingerichtetem Tresor (Passwort A), danach gesperrt; mit dem Eintrag {@code begriffe}, wenn
     * {@code inhalt} nicht {@code null} ist.
     */
    static SpeicherAblage ablageMit(byte[] inhalt) {
        SpeicherAblage ablage = TresorTestAufbau.ablageMitTresor();
        if (inhalt != null) {
            Tresor tresor = entsperrt(ablage);
            assertEquals(TresorErgebnis.OK, tresor.eintragSchreiben(NAME, inhalt));
            tresor.sperren();
        }
        return ablage;
    }

    /** Ein Tresor auf der Ablage, mit Passwort A entsperrt. */
    static Tresor entsperrt(SpeicherAblage ablage) {
        Tresor tresor = TresorTestAufbau.oeffnen(ablage);
        assertEquals(TresorErgebnis.OK, tresor.entsperren(TresorTestAufbau.passwortA()));
        return tresor;
    }

    /** Die Sitzung des Produktwegs (mit Tresor-Anbindung), ohne Admin-Profil. */
    static Sitzung sitzung(Tresor tresor, Dialoge dialoge) {
        return Sitzung.mitProfilUndTresor(ProfilZustand.keinProfil(), tresor, new TestZwischenablage(), dialoge);
    }

    /** Die Sitzung des Produktwegs mit Admin-Profil. */
    static Sitzung sitzung(ProfilZustand profil, Tresor tresor, Dialoge dialoge) {
        return Sitzung.mitProfilUndTresor(profil, tresor, new TestZwischenablage(), dialoge);
    }

    /** Zahl der Funde mit der Quelle der eigenen Begriffe in der Fundliste der Sitzung. */
    static long eigeneFunde(Sitzung sitzung) {
        return sitzung.zeilen().stream().filter(z -> EigeneBegriffe.QUELLE.equals(z.fund().source())).count();
    }

    /** Die Funde der Sitzung (unveraendert). */
    static List<Finding> funde(Sitzung sitzung) {
        return sitzung.zeilen().stream().map(FundZeile::fund).toList();
    }

    /**
     * Zahl der manuellen Funde (Typ {@code TEXT}) genau an der Stelle {@code [stelle[0], stelle[1])}. Gemeinsame
     * Hilfsmethode der Pruefung "genau ein manueller Fund" (einsatzreife T-2, AK-7), vorher in sechs Tests kopiert.
     */
    static long manuelleFundeAn(Sitzung sitzung, int[] stelle) {
        return funde(sitzung).stream().filter(f -> f.type().name().equals("TEXT")
                && f.start() == stelle[0] && f.end() == stelle[1]).count();
    }

    /** Ob zwei Fundlisten in Typ, Bereich, Konfidenz und Quelle gleich sind (nie ein Fundwert in einer Meldung). */
    static boolean gleicheFunde(List<Finding> a, List<Finding> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            Finding x = a.get(i);
            Finding y = b.get(i);
            if (!x.type().equals(y.type()) || x.start() != y.start() || x.end() != y.end()
                    || x.confidence() != y.confidence() || !x.source().equals(y.source())) {
                return false;
            }
        }
        return true;
    }

    /** Index der festen Arten in der Liste: 0 Programm, 1 Server, 2 Konto, 3 Projekt, 4 Sonstiger Begriff. */
    static final int PROGRAMM = 0;
    /** Index der Art Server. */
    static final int SERVER = 1;
    /** Index der Art Konto. */
    static final int KONTO = 2;

    // ------------------------------------------------------------------------------------ Dialoge

    /** Dialoge, die jeden Aufruf zaehlen und die Antworten vorgeben. */
    static final class BegriffeDialoge implements Dialoge {
        /** Antwort auf Rueckfragen (Neuer Scan, Zuruecksetzen). */
        boolean antwort = true;
        final List<String> fehler = new ArrayList<>();
        int merkenAufrufe;
        /** Index der gewaehlten Art in der angebotenen Liste; negativ: Abbrechen. */
        int artIndex = PROGRAMM;
        List<Begriffsart> letzteArten = List.of();
        /** Wird im Dialog "Begriff merken" vor der Antwort ausgefuehrt (zum Beispiel ein zweites Programm). */
        Runnable beiMerken = () -> { };
        String letzterBegriff = "";
        boolean entfernenBestaetigt;
        int entfernenFragen;
        int verwaltenAufrufe;
        /** Wird im Dialog "Eigene Begriffe verwalten" mit der Liste ausgefuehrt. */
        Consumer<Begriffsliste> beiVerwalten = liste -> { };
        /** Die zuletzt geoeffnete Liste. */
        Begriffsliste liste;

        /** Die Handlungen, fuer die "tresorDialog" angefragt wurde (bedienung-aufraeumen T-2). */
        final List<TresorHandlung> tresorDialoge = new ArrayList<>();
        /** Wird in "tresorDialog" ausgefuehrt (zum Beispiel Einrichten); Vorgabe: nichts, also Abbrechen. */
        Consumer<Tresorbedienung> beiTresorDialog = b -> { };

        @Override
        public void tresorDialog(Tresorbedienung bedienung, TresorHandlung handlung) {
            tresorDialoge.add(handlung);
            beiTresorDialog.accept(bedienung);
        }

        @Override
        public boolean bestaetigt(Rueckfrage frage) {
            return antwort;
        }

        @Override
        public boolean erneutVersuchen(Rueckfrage frage) {
            return false;
        }

        @Override
        public Optional<Begriffsart> begriffMerken(String begriff, List<Begriffsart> arten) {
            merkenAufrufe++;
            letzterBegriff = begriff;
            letzteArten = arten;
            beiMerken.run();
            return artIndex < 0 ? Optional.empty() : Optional.of(arten.get(artIndex));
        }

        @Override
        public void begriffeVerwalten(Begriffsliste neueListe) {
            verwaltenAufrufe++;
            liste = neueListe;
            beiVerwalten.accept(neueListe);
        }

        @Override
        public boolean begriffEntfernenBestaetigt() {
            entfernenFragen++;
            return entfernenBestaetigt;
        }

        @Override
        public void fehler(String text) {
            fehler.add(text);
        }
    }

    /** Die Startposition und das Ende einer Zeichenfolge im Text (erstes Vorkommen), als {@code int[]{start, ende}}. */
    static int[] stelle(String text, String teil) {
        int start = text.indexOf(teil);
        if (start < 0) {
            throw new IllegalStateException("Teil nicht im Text");
        }
        return new int[] {start, start + teil.length()};
    }
}
