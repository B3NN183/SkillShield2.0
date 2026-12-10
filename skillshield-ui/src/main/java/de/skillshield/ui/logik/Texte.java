package de.skillshield.ui.logik;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilFehler;
import java.util.List;
import java.util.Locale;

/**
 * Feste deutsche Texte und Formatierer der Fachlogik (Architektur-Plan Kap. 4). Kein Text enthält Eingabe-, Fund-
 * oder Originalwerte; erlaubt sind nur feste Wörter, Zahlen und Klassennamen von Ausnahmen.
 */
public final class Texte {

    /** Statusmeldung nach dem Start. */
    public static final String BEREIT = "Bereit";
    /** Zuordnungsanzeige, solange keine Zuordnung besteht. */
    public static final String KEINE_ZUORDNUNG = "Keine Zuordnung";
    /** Meldung bei leerem Eingabetext (AK-6). */
    public static final String TEXT_FEHLT = "Bitte zuerst Text eingeben.";
    /** Meldung während des Hintergrund-Scans (AK-10). */
    public static final String SCAN_LAEUFT = "Scan läuft …";
    /** Meldung nach Änderung des Eingabetextes (AK-12). */
    public static final String NEUER_SCAN_NOETIG = "Der Text wurde geändert. Bitte erneut scannen.";
    /** Anzeige in der Spalte "Platzhalter" für einen abgewählten Fund (AK-14). */
    public static final String NICHT_ERSETZT = "nicht ersetzt";
    /** Fester Fehlertext (AK-50); der Klassenname der Ausnahme wird in {@link #fehlerMeldung} angehängt. */
    public static final String FEHLER = "Beim Verarbeiten ist ein Fehler aufgetreten. Es wurde nichts kopiert.";
    /** Sperrgrund für Funktionen, die einen gültigen Scan brauchen (AK-48). */
    public static final String ERST_SCANNEN = "Erst Text scannen.";
    /** Sperrgrund, wenn der Scan zwar gültig ist, aber keine Funde enthält. */
    public static final String KEINE_FUNDE = "Kein Fund vorhanden.";
    /** Sperrgrund, solange die KI-Antwort fehlt (AK-36). */
    public static final String ANTWORT_FEHLT = "Bitte die Antwort der KI einfügen.";
    /** Sperrgrund für das Kopieren des Ergebnisses vor der Rückübersetzung. */
    public static final String ERST_ZURUECKUEBERSETZEN = "Erst zurückübersetzen.";

    /** Meldung bei leerer oder nur aus Leerraum bestehender Markierung (AK-26). */
    public static final String MARKIERUNG_FEHLT = "Bitte zuerst im Text eine Stelle markieren.";

    /** Meldung nach dem Kopieren ohne ersetzte Stelle, nach bestätigter Rückfrage (AK-35). */
    public static final String UNVERAENDERT_KOPIERT = "Text unverändert kopiert";
    /** Meldung nach "Rückübersetzten Text kopieren" (AK-39). */
    public static final String ERGEBNIS_KOPIERT = "Rückübersetzter Text kopiert.";
    /** Meldung und Fehlertext, wenn die Zwischenablage nichts angenommen hat (gesperrt oder nicht verfügbar). */
    public static final String ZWISCHENABLAGE_NICHT_VERFUEGBAR =
            "Die Zwischenablage ist nicht verfügbar. Es wurde nichts kopiert.";
    /** Hinweis, wenn die Auswahl nach dem Kopieren geändert wurde (Abweichung A-2, Kap. 3.5). */
    public static final String AUSWAHL_NACH_KOPIEREN_GEAENDERT = "Die Auswahl wurde nach dem Kopieren geändert. "
            + "Die Rückübersetzung gilt für den zuletzt kopierten Text; für den neuen Stand bitte erneut kopieren.";
    /** Sperrgrund für "Zurückübersetzen", solange im aktuellen Scan noch nicht für die KI kopiert wurde (S-2). */
    public static final String ERST_KOPIEREN =
            "Erst den Text für die KI kopieren. Zurückübersetzt wird immer die Antwort zum zuletzt kopierten Text.";
    /** Zuordnungsanzeige nach einem Scan, solange noch nicht für die KI kopiert wurde (S-2). */
    public static final String ZUORDNUNG_ERST_NACH_KOPIEREN = "Zuordnung: erst nach dem Kopieren für die KI";
    /** Hinweis, wenn sich die Platzhalter gegenüber dem zuvor kopierten Text geändert haben (S-3). */
    public static final String PLATZHALTER_GEAENDERT = "Achtung: Die Platzhalter haben sich gegenüber dem zuvor "
            + "kopierten Text geändert. Antworten auf den früheren Text nicht mehr zurückübersetzen.";
    /** Meldung und Fehlertext, wenn die Rückübersetzung selbst scheitert. */
    public static final String RUECKUEBERSETZEN_FEHLGESCHLAGEN =
            "Beim Zurückübersetzen ist ein Fehler aufgetreten. Die Antwort wurde nicht zurückübersetzt.";
    /** Liste "Nicht zurückübersetzt": alle Platzhalter der Antwort wurden aufgelöst (AK-38). */
    public static final String ALLE_ZURUECK = "Alle Platzhalter wurden zurückübersetzt.";
    /** Liste "Nicht zurückübersetzt": die Antwort enthält keinen Platzhalter (AK-38). */
    public static final String KEINE_PLATZHALTER = "Die Antwort enthält keine Platzhalter.";
    /** Sperrgrund für "Rückübersetzten Text kopieren" bei leerem Ergebnis (AK-39). */
    public static final String ERGEBNIS_LEER = "Das Ergebnis ist leer.";
    /**
     * Meldung nach dem Zurücksetzen und Text der Rückfrage beim Beenden, wenn die Zwischenablage nicht geleert werden
     * konnte (V-2). Fester Text, nie der Inhalt der Zwischenablage.
     */
    public static final String ZWISCHENABLAGE_NICHT_GELEERT =
            "Die Zwischenablage konnte nicht geleert werden. Sie kann noch Text aus SkillShield enthalten.";
    /** Antwort der Rückfrage {@link Rueckfrage#ZWISCHENABLAGE_NICHT_GELEERT} (Standard). */
    public static final String ERNEUT_VERSUCHEN = "Erneut versuchen";
    /** Antwort der Rückfrage {@link Rueckfrage#ZWISCHENABLAGE_NICHT_GELEERT}: beenden, ohne zu leeren. */
    public static final String TROTZDEM_BEENDEN = "Trotzdem beenden";
    /** Grund in der Liste "Nicht zurückübersetzt": wohlgeformt, aber nicht in der Zuordnung. */
    public static final String GRUND_UNBEKANNT = "unbekannt";
    /** Grund in der Liste "Nicht zurückübersetzt": beschädigter Platzhalter. */
    public static final String GRUND_BESCHAEDIGT = "beschädigt";

    // ---- Beschriftungen der Ansicht (T-6); feste Texte, nie Eingabe- oder Fundtext

    /** Überschrift Bereich 1 (D-1). */
    public static final String BEREICH_1 = "1 Text eingeben";
    /** Überschrift Bereich 2 (D-1). */
    public static final String BEREICH_2 = "2 Funde prüfen";
    /** Überschrift Bereich 3 (D-1). */
    public static final String BEREICH_3 = "3 Für KI kopieren";
    /** Überschrift Bereich 4 (D-1). */
    public static final String BEREICH_4 = "4 KI-Antwort zurückübersetzen";
    /** Leer-Text der Tabelle vor dem ersten Scan (AK-5). */
    public static final String LEER_VOR_SCAN = "Noch kein Scan. Text eingeben und Scannen wählen.";
    /** Leer-Text der Tabelle nach einem Scan ohne Fund (D-16, AK-5). */
    public static final String LEER_NACH_SCAN = "Keine Fundstelle erkannt. Das heißt nicht, dass der Text keine "
            + "personenbezogenen Daten enthält: Namen werden nur nach Anrede oder Stichwort erkannt, Adressen noch "
            + "nicht. Bitte prüfen Sie den Text und markieren Sie fehlende Stellen von Hand.";
    /** Dauerhinweis in Bereich 2 (AK-21; Wortlaut nach personennamen-erkennung D-16). */
    public static final String HINWEIS_ERKENNUNG = "Die Erkennung ist nicht vollständig. Namen werden nur nach "
            + "Anrede oder Stichwort erkannt, Adressen noch nicht. Bitte prüfen Sie den Text und markieren Sie "
            + "fehlende Stellen von Hand.";
    /** Dauerhinweis in Bereich 4 (AK-40, D-5). */
    public static final String HINWEIS_ZUORDNUNG = "Die Rückübersetzung ist nur möglich, solange dieses Programm "
            + "geöffnet ist und kein neuer Scan gestartet wurde. Die Zuordnung wird nicht gespeichert.";
    /**
     * Dauerhinweis in Bereich 3 (einsatzreife AK-44): immer sichtbar, auch solange der Bereich leer ist. Nennt die
     * Grenze der Erkennung, die die Anwenderin selbst prüfen muss.
     */
    public static final String HINWEIS_VOR_KOPIEREN = "Prüfen Sie den Text vor dem Kopieren. Namen werden nur nach "
            + "Anrede oder Stichwort erkannt (Herr, Melder:), Telefonnummern nur nach Stichwort (Tel.) oder mit "
            + "+49/0049.";
    /**
     * Zugänglicher Name des Dauerhinweises in Bereich 3 (einsatzreife AK-44). Nicht "Hinweis zum Text für die KI": Der
     * Name des Leer-Hinweises derselben Karte ist {@link #NAME_LEER_TEXT_FUER_KI}, und die Namen sind eindeutig.
     */
    public static final String NAME_HINWEIS_VOR_KOPIEREN = "Hinweis vor dem Kopieren";
    /** Leer-Text von Bereich 3 (AK-5). */
    public static final String LEER_BEREICH_3 = "Hier erscheint der Text für die KI, sobald gescannt wurde.";
    /** Leer-Text von Bereich 4 (AK-5). */
    public static final String LEER_BEREICH_4 = "Hier erscheint der rückübersetzte Text, sobald eine KI-Antwort "
            + "zurückübersetzt wurde.";
    /** Beschriftung der Schaltfläche in Bereich 1. */
    public static final String SCANNEN = "Scannen";
    /** Beschriftung der Schaltfläche in Bereich 2 (AK-16: es gibt kein "alle abwählen"). */
    public static final String ALLE_ANWAEHLEN = "Alle anwählen";
    /** Beschriftung der Schaltfläche in Bereich 2 (D-7). */
    public static final String MARKIERUNG_HINZUFUEGEN = "Markierung als Fund hinzufügen";
    /** Beschriftung der Schaltfläche in Bereich 3. */
    public static final String FUER_KI_KOPIEREN = "Für KI kopieren";
    /** Beschriftung der Schaltfläche in Bereich 4 (AK-36). */
    public static final String ZURUECKUEBERSETZEN = "Zurückübersetzen";
    /** Beschriftung der Schaltfläche in Bereich 4 (AK-39). */
    public static final String ERGEBNIS_KOPIEREN_SCHALTFLAECHE = "Rückübersetzten Text kopieren";
    /** Beschriftung der Schaltfläche in der Fußleiste (AK-42). */
    public static final String ZURUECKSETZEN = "Zurücksetzen";
    /** Beschriftung der Schaltfläche in der Fußleiste (AK-43). */
    public static final String BEENDEN = "Beenden";
    /** Beschriftung des Eingabefeldes in Bereich 4 (AK-36). */
    public static final String KI_ANTWORT = "KI-Antwort";
    /** Beschriftung des Ergebnisfeldes in Bereich 4 (AK-37). */
    public static final String RUECKUEBERSETZTER_TEXT = "Rückübersetzter Text";
    /** Beschriftung der Liste in Bereich 4 (AK-38). */
    public static final String NICHT_ZURUECKUEBERSETZT = "Nicht zurückübersetzt";

    // ---- Zugängliche Namen (T-7, AK-47); feste Texte, nie Eingabe-, Fund- oder KI-Text

    /** Zugänglicher Name des Eingabefeldes. */
    public static final String NAME_EINGABE = "Eingabetext";
    /** Zugänglicher Name der Fundtabelle. */
    public static final String NAME_FUNDE = "Fundtabelle";
    /** Zugänglicher Name der Spaltenköpfe der Fundtabelle. */
    public static final String NAME_SPALTENKOEPFE = "Spaltenköpfe der Fundtabelle";
    /** Zugänglicher Name des Feldes mit dem Text für die KI. */
    public static final String NAME_TEXT_FUER_KI = "Text für die KI";
    /** Zugänglicher Name der Statusleiste. */
    public static final String NAME_STATUSLEISTE = "Statusleiste";
    /** Zugänglicher Name der Statusmeldung (links in der Statusleiste). */
    public static final String NAME_STATUSMELDUNG = "Statusmeldung";
    /** Zugänglicher Name der Zuordnungsanzeige (rechts in der Statusleiste). */
    public static final String NAME_ZUORDNUNGSANZEIGE = "Zuordnungsanzeige";
    /** Zugänglicher Name der Fußleiste mit "Zurücksetzen" und "Beenden". */
    public static final String NAME_FUSSLEISTE = "Fußleiste";
    /** Zugänglicher Name des Hinweises zur Erkennung (Bereich 2). */
    public static final String NAME_HINWEIS_ERKENNUNG = "Hinweis zur Erkennung";
    /** Zugänglicher Name des Hinweises zur Rückübersetzung (Bereich 4). */
    public static final String NAME_HINWEIS_ZUORDNUNG = "Hinweis zur Rückübersetzung";
    /** Zugänglicher Name des Leer-Hinweises der Fundtabelle. */
    public static final String NAME_LEER_FUNDE = "Hinweis zur Fundtabelle";
    /** Zugänglicher Name des Leer-Hinweises von Bereich 3. */
    public static final String NAME_LEER_TEXT_FUER_KI = "Hinweis zum Text für die KI";
    /** Zugänglicher Name des Leer-Hinweises des Ergebnisses. */
    public static final String NAME_LEER_ERGEBNIS = "Hinweis zum rückübersetzten Text";
    /** Spaltenköpfe der Fundtabelle in dieser Reihenfolge (AK-13). */
    public static final List<String> SPALTENKOEPFE = List.of("Übernehmen", "Typ", "Fundtext", "Stufe", "Platzhalter");
    /** Antwort "Ja" der Rückfragen (AK-2). */
    public static final String JA = "Ja";
    /** Antwort "Abbrechen" der Rückfragen, Standard (AK-2). */
    public static final String ABBRECHEN = "Abbrechen";
    /** Schaltfläche des Fehlerdialogs (AK-2). */
    public static final String OK = "OK";
    /** Titel der Rückfragedialoge. */
    public static final String TITEL_RUECKFRAGE = "Rückfrage";
    /** Titel des Fehlerdialogs. */
    public static final String TITEL_FEHLER = "Fehler";
    /** Titel des Hauptfensters (AK-1): genau dieser Text, nie mit Inhalt. */
    public static final String FENSTERTITEL = "SkillShield";

    // ---- Profil (profil-grundlage T-6, D-12, AK-49, AK-50); feste Texte, Zahlen und der Profilname, nie Inhalt

    /** Statuszeile, wenn es keine Profildatei gibt (AK-1, AK-49). */
    public static final String PROFIL_KEIN = "Kein Profil geladen";
    /** Statuszeile nach "Ohne Profil fortfahren" (AK-8, AK-49). */
    public static final String PROFIL_OHNE_FORTGEFAHREN = "Ohne Profil fortgefahren";
    /** Sperrgrund und Meldung der gesperrten Schaltfläche "Scannen" bei fehlerhaftem Profil (AK-7). */
    public static final String PROFIL_GESPERRT = "Profil fehlerhaft: siehe „Profilfehler …“";
    /** Beschriftung der Schaltfläche, die die Fehlerliste zeigt (AK-9, AK-52); nur bei fehlerhaftem Profil. */
    public static final String PROFILFEHLER = "Profilfehler …";
    /** Antwort "Ohne Profil fortfahren" im Dialog der Fehlerliste (AK-8). */
    public static final String OHNE_PROFIL_FORTFAHREN = "Ohne Profil fortfahren";
    /** Titel des Dialogs mit der Fehlerliste. */
    public static final String TITEL_PROFILFEHLER = "Profilfehler";
    /** Zugänglicher Name der Profil-Statuszeile (AK-52). */
    public static final String NAME_PROFILSTATUS = "Profilstatus";
    /** Zugänglicher Name der Schaltfläche "Profilfehler …" (AK-52). */
    public static final String NAME_PROFILFEHLER = "Profilfehler anzeigen";

    // ---- Tresor (tresor-grundlage T-6, Plan 1.8, AK-34 bis AK-36); feste Texte, nie Pfad, Name, Zahl oder Inhalt

    /** Statuszeile, Zustand "kein Tresor eingerichtet" (AK-34). */
    public static final String TRESOR_KEIN = "Kein Tresor eingerichtet";
    /** Statuszeile, Zustand "gesperrt" (AK-34). */
    public static final String TRESOR_GESPERRT = "Tresor gesperrt";
    /** Statuszeile, Zustand "entsperrt" (AK-34). */
    public static final String TRESOR_ENTSPERRT = "Tresor entsperrt";
    /** Statuszeile, Zustand "nicht lesbar" (AK-34). */
    public static final String TRESOR_NICHT_LESBAR_STATUS = "Tresordatei nicht lesbar";
    /** Statuszeile, Zustand "ohne Tresor fortgefahren" (AK-34). */
    public static final String TRESOR_OHNE_FORTGEFAHREN = "Ohne Tresor fortgefahren";
    /** Beschriftung des Knopfes in der Statuszeile (Alt+O). */
    public static final String TRESOR_KNOPF = "Tresor …";
    /** Zugänglicher Name des Knopfes "Tresor …". */
    public static final String NAME_TRESOR_KNOPF = "Tresor-Handlungen";
    /** Zugänglicher Name der Tresor-Statuszeile. */
    public static final String NAME_TRESORSTATUS = "Tresorstatus";
    /** Zugänglicher Name des linken Teils der Statusleiste (Profil, Tresor, Knopf). */
    public static final String NAME_STATUS_LINKS = "Profil und Tresor";
    /** Menüeintrag der Handlung "Einrichten". */
    public static final String MENUE_EINRICHTEN = "Tresor einrichten …";
    /** Menüeintrag der Handlung "Entsperren". */
    public static final String MENUE_ENTSPERREN = "Tresor entsperren …";
    /** Menüeintrag der Handlung "Passwort ändern". */
    public static final String MENUE_PASSWORT_AENDERN = "Passwort ändern …";
    /** Menüeintrag der Handlung "Zurücksetzen". */
    public static final String MENUE_ZURUECKSETZEN = "Tresor zurücksetzen …";
    /** Zugänglicher Name des Handlungsmenüs. */
    public static final String NAME_TRESOR_MENUE = "Tresor-Menü";

    /** Titel und Hauptknopf des Formulars "Einrichten". */
    public static final String TRESOR_EINRICHTEN = "Tresor einrichten";
    /** Titel des Formulars "Entsperren". */
    public static final String TRESOR_ENTSPERREN_TITEL = "Tresor entsperren";
    /** Hauptknopf des Formulars "Entsperren". */
    public static final String TRESOR_ENTSPERREN_KNOPF = "Entsperren";
    /** Titel und Hauptknopf des Formulars "Passwort ändern". */
    public static final String TRESOR_PASSWORT_AENDERN = "Passwort ändern";
    /** Titel, Hauptknopf des Formulars "Zurücksetzen" und Antwort der Bestätigung. */
    public static final String TRESOR_ZURUECKSETZEN = "Tresor zurücksetzen";
    /** Gegenknopf des Startdialogs; Esc und Schließen des Startdialogs gelten ebenso (D-8). */
    public static final String OHNE_TRESOR_FORTFAHREN = "Ohne Tresor fortfahren";
    /** Titel des Dialogs bei nicht lesbarer Tresordatei beim Start. */
    public static final String TRESOR_TITEL = "Tresor";
    /** Beschriftung des Feldes (Einrichten, Entsperren). */
    public static final String FELD_PASSWORT = "Passwort";
    /** Beschriftung der Wiederholung. */
    public static final String FELD_WIEDERHOLUNG = "Passwort wiederholen";
    /** Beschriftung des bisherigen Passworts (Passwort ändern). */
    public static final String FELD_BISHERIGES = "Bisheriges Passwort";
    /** Beschriftung des neuen Passworts (Passwort ändern, Zurücksetzen). */
    public static final String FELD_NEUES = "Neues Passwort";
    /** Beschriftung der Wiederholung des neuen Passworts. */
    public static final String FELD_NEUES_WIEDERHOLUNG = "Neues Passwort wiederholen";
    /** Wartehinweis während der Ableitung (AK-20). */
    public static final String BITTE_WARTEN = "Bitte warten …";
    /** Zugänglicher Name des Wartehinweises. */
    public static final String NAME_BITTE_WARTEN = "Wartehinweis";
    /** Zugänglicher Name des Regelhinweises im Formular. */
    public static final String NAME_REGELHINWEIS = "Hinweis zum Passwort";
    /** Zugänglicher Name der Meldung im Formular. */
    public static final String NAME_TRESORMELDUNG = "Meldung zum Tresor";

    /** Regelverstoß: Passwort zu kurz (D-5, AK-36). */
    public static final String PASSWORT_ZU_KURZ = "Das Passwort ist zu kurz (mindestens 12 Zeichen).";
    /** Regelverstoß: Passwort zu lang (D-5, AK-36). */
    public static final String PASSWORT_ZU_LANG = "Das Passwort ist zu lang (höchstens 128 Zeichen).";
    /** Regelverstoß: Passwort leer oder nur Leerraum (D-5, AK-36). */
    public static final String PASSWORT_LEER = "Bitte ein Passwort eingeben (nicht nur Leerzeichen).";
    /** Regelverstoß: Wiederholung weicht ab (D-5, AK-36). */
    public static final String WIEDERHOLUNG_ABWEICHEND = "Die Wiederholung stimmt nicht mit dem Passwort überein.";
    /** Falsches Passwort oder veränderte Datei (D-4, AK-6, AK-36). */
    public static final String PASSWORT_FALSCH = "Passwort falsch oder Tresordatei verändert.";
    /** Datei nicht lesbar (D-4, AK-36). */
    public static final String TRESOR_NICHT_LESBAR = "Tresordatei nicht lesbar.";
    /** Datei verändert, neu entsperren (D-10, AK-29, AK-36). */
    public static final String TRESOR_VERAENDERT = "Tresor wurde verändert, bitte neu entsperren.";
    /** Datei inzwischen fehlt, Zustand KEIN_TRESOR nach "veraendert" (AK-36, Ergaenzt T-6). */
    public static final String TRESOR_NICHT_MEHR_VORHANDEN =
            "Tresordatei nicht mehr vorhanden. Bitte den Dialog schließen und den Tresor neu einrichten.";
    /** Schreiben gescheitert; nennt nur den festen Dateinamen (AK-28, AK-36). */
    public static final String TRESOR_NICHT_GESPEICHERT = "Tresor nicht gespeichert (skillshield-tresor.bin).";
    /** Zusatz bei "Passwort ändern": das bisherige Passwort gilt weiter (Nachtrag zu T-1, Punkt 1). */
    public static final String PASSWORT_NICHT_GEAENDERT =
            " Das Passwort wurde nicht geändert, das bisherige gilt weiter.";
    /** Frage vor dem Zurücksetzen (D-12, AK-11, AK-36). */
    public static final String TRESOR_ZURUECKSETZEN_FRAGE = "Tresor zurücksetzen? Der gesamte bisherige Inhalt des "
            + "Tresors geht unwiederbringlich verloren. Es gibt keine Wiederherstellung.";

    // ---- Eigene Begriffe (eigene-begriffe T-4, Plan 1.6 bis 1.9); feste Texte, nie Begriff, Art oder Inhalt

    /** Statuszeile bei "angewendet", mit der Zahl der Begriffe (D-6). */
    public static String begriffeAngewendet(int anzahl) {
        return "Eigene Begriffe: " + anzahl;
    }

    /** Statuszeile bei "nicht angewendet" (D-6, AK-4): fester Anfang, dann der Grund. */
    public static final String BEGRIFFE_NICHT_ANGEWENDET = "Eigene Begriffe werden nicht angewendet: ";
    /** Grund: es gibt keine Tresordatei. */
    public static final String BEGRIFFE_GRUND_KEIN_TRESOR = "Tresor nicht eingerichtet";
    /** Grund: der Tresor ist gesperrt. */
    public static final String BEGRIFFE_GRUND_GESPERRT = "Tresor gesperrt";
    /** Grund: der Anwender hat ohne Tresor fortgefahren. */
    public static final String BEGRIFFE_GRUND_OHNE_TRESOR = "ohne Tresor fortgefahren";
    /** Grund: die Tresordatei ist nicht lesbar. */
    public static final String BEGRIFFE_GRUND_TRESORDATEI = "Tresordatei nicht lesbar";
    /** Grund: der Eintrag der Begriffe besteht die Prüfung nicht. */
    public static final String BEGRIFFE_GRUND_NICHT_LESBAR = "Begriffe nicht lesbar";
    /** Anhang an die Meldung nach einem Scan ohne eigene Begriffe (AK-4, S-4). */
    public static final String SCAN_OHNE_BEGRIFFE = "Scan ohne eigene Begriffe.";

    /** Sperrgrund: kein Tresor eingerichtet (AK-6). */
    public static final String BEGRIFFE_SPERRE_KEIN_TRESOR =
            "Eigene Begriffe brauchen einen Tresor: „Tresor …“ (Alt+O), Tresor einrichten.";
    /** Sperrgrund: Tresor gesperrt (AK-6). */
    public static final String BEGRIFFE_SPERRE_GESPERRT =
            "Eigene Begriffe brauchen einen Tresor: „Tresor …“ (Alt+O), Tresor entsperren.";
    /** Sperrgrund: ohne Tresor fortgefahren (AK-6). */
    public static final String BEGRIFFE_SPERRE_OHNE_TRESOR =
            "Eigene Begriffe brauchen einen Tresor: „Tresor …“ (Alt+O), Tresor einrichten oder entsperren.";
    /** Sperrgrund: Tresordatei nicht lesbar (AK-6). */
    public static final String BEGRIFFE_SPERRE_TRESORDATEI = "Tresordatei nicht lesbar: „Tresor …“ (Alt+O).";
    /** Sperrgrund: Eintrag der Begriffe nicht lesbar (AK-5, AK-6). */
    public static final String BEGRIFFE_SPERRE_NICHT_LESBAR =
            "Eigene Begriffe nicht lesbar; sie werden nicht verändert.";
    /** Sperrgrund: eine Tresor-Handlung läuft gerade. */
    public static final String BEGRIFFE_SPERRE_HANDLUNG = "Eine Tresor-Handlung läuft.";

    /** Anfang der Meldung bei einer abgelehnten Markierung (AK-18); dahinter der feste Grund. */
    public static final String BEGRIFF_ABGELEHNT = "Kein Begriff gemerkt: ";
    /** Zusatz hinter einer Meldung, wenn nichts gemerkt wurde. */
    public static final String NICHTS_GEMERKT = " Nichts gemerkt.";
    /** Zusatz hinter einer Meldung, wenn nichts entfernt wurde. */
    public static final String NICHTS_ENTFERNT = " Nichts entfernt.";
    /**
     * Meldung, wenn {@code mitBegriff} den Begriff nicht aufnimmt (Nachtrag zu T-3, Punkt 2; zu groß, ungültiger Typ
     * oder Anzeigename): neutral, ohne Ursache.
     */
    public static final String BEGRIFF_NICHT_AUFGENOMMEN =
            "Kein Begriff gemerkt: Der Begriff konnte nicht aufgenommen werden.";
    /** Anhang an die Meldung der Markierung nach dem Merken (D-9, P-12). */
    public static final String BEGRIFF_GEMERKT = "Begriff gemerkt; er gilt ab dem nächsten Scan.";
    /** Meldung nach dem Entfernen (D-10). */
    public static final String BEGRIFF_ENTFERNT = "Begriff entfernt; der Schutz endet ab dem nächsten Scan.";
    /** Meldung, wenn der Begriff inzwischen schon entfernt war (AK-41). */
    public static final String BEGRIFF_SCHON_ENTFERNT = "Der Begriff war bereits entfernt.";
    /** Text der Liste ohne Begriffe (AK-39). */
    public static final String KEINE_EIGENEN_BEGRIFFE = "Keine eigenen Begriffe gemerkt";

    // ---- Eigene Begriffe in der Swing-Oberfläche (eigene-begriffe T-5, Plan 1.9); feste Texte, nie Begriff oder Art

    /** Beschriftung des Knopfes in Bereich 2 (Alt+B). */
    public static final String BEGRIFF_MERKEN_KNOPF = "Begriff merken …";
    /** Zugänglicher Name des Knopfes "Begriff merken …". */
    public static final String NAME_BEGRIFF_MERKEN_KNOPF = "Markierten Begriff merken";
    /** Beschriftung des Knopfes in der Statuszeile (Alt+G). */
    public static final String BEGRIFFE_KNOPF = "Eigene Begriffe …";
    /** Zugänglicher Name des Knopfes "Eigene Begriffe …". */
    public static final String NAME_BEGRIFFE_KNOPF = "Eigene Begriffe verwalten";
    /** Zugänglicher Name des Etiketts der Statuszeile zu den eigenen Begriffen. */
    public static final String NAME_STATUS_BEGRIFFE = "Status eigene Begriffe";
    /** Titel des Dialogs "Begriff merken". */
    public static final String TITEL_BEGRIFF_MERKEN = "Begriff merken";
    /** Hinweis im Dialog "Begriff merken" (D-8). */
    public static final String HINWEIS_BEGRIFF_MERKEN =
            "Dieser Begriff wird ab dem nächsten Scan in jedem Text ersetzt. Bitte die Art wählen.";
    /** Hauptknopf des Dialogs "Begriff merken". */
    public static final String MERKEN = "Merken";
    /** Zugänglicher Name des Etiketts mit dem Begriff im Dialog (der Begriff selbst steht nur als Text darin). */
    public static final String NAME_BEGRIFF_IM_DIALOG = "Zu merkender Begriff";
    /** Zugänglicher Name der Liste der Arten. */
    public static final String NAME_ARTEN = "Art des Begriffs";
    /** Zugänglicher Name des Hinweises im Dialog "Begriff merken". */
    public static final String NAME_HINWEIS_BEGRIFF_MERKEN = "Hinweis zum Merken";
    /** Titel des Dialogs "Eigene Begriffe". */
    public static final String TITEL_BEGRIFFE = "Eigene Begriffe";
    /** Knopf zum Entfernen des gewählten Begriffs (mit Rückfrage). */
    public static final String ENTFERNEN_KNOPF = "Entfernen …";
    /** Knopf zum Schließen des Dialogs "Eigene Begriffe". */
    public static final String SCHLIESSEN = "Schließen";
    /** Zugänglicher Name der Liste der gemerkten Begriffe. */
    public static final String NAME_BEGRIFFE_LISTE = "Gemerkte Begriffe";
    /** Zugänglicher Name der Zahl der gemerkten Begriffe. */
    public static final String NAME_BEGRIFFE_ZAHL = "Zahl der gemerkten Begriffe";
    /** Zugänglicher Name des Leertextes der Liste. */
    public static final String NAME_BEGRIFFE_LEER = "Hinweis zur Liste der Begriffe";
    /** Titel der Rückfrage vor dem Entfernen. */
    public static final String TITEL_BEGRIFF_ENTFERNEN = "Begriff entfernen";
    /** Frage vor dem Entfernen; nennt den Begriff nicht. */
    public static final String FRAGE_BEGRIFF_ENTFERNEN =
            "Den gewählten Begriff entfernen? Er wird ab dem nächsten Scan nicht mehr ersetzt.";
    /** Antwort "Entfernen" der Rückfrage. */
    public static final String ENTFERNEN = "Entfernen";

    /** Zahl über der Liste der gemerkten Begriffe; nur eine Zahl. */
    public static String begriffeZahl(int anzahl) {
        return "Gemerkte Begriffe: " + anzahl;
    }

    /** Der feste Grund einer Ablehnung beim Merken (AK-18, AK-19, AK-20); nennt nie den Begriff. */
    public static String begriffAblehnung(EigeneBegriffe.Ablehnung ablehnung) {
        String grund = switch (ablehnung) {
            case LEER -> MARKIERUNG_FEHLT;
            case MEHRERE_WOERTER -> "Es ist nur ein einzelnes Wort möglich.";
            case UNZULAESSIGES_ZEICHEN -> "Das Wort enthält ein Zeichen, das nicht zu einem Wort gehört.";
            case ZU_KURZ -> "Das Wort ist zu kurz (mindestens " + EigeneBegriffe.MIN_ZEICHEN + " Zeichen).";
            case ZU_LANG -> "Das Wort ist zu lang (höchstens " + EigeneBegriffe.MAX_ZEICHEN + " Zeichen).";
            case KEIN_BUCHSTABE -> "Das Wort braucht mindestens einen Buchstaben.";
            case BINDESTRICH_AM_RAND -> "Das Wort darf nicht mit einem Bindestrich beginnen oder enden.";
            case WORTTEIL -> "Es muss ein ganzes Wort markiert sein, kein Wortteil.";
            case BEREITS_GEMERKT -> "Das Wort ist schon gemerkt.";
            case GRENZE_ERREICHT -> "Es sind schon " + EigeneBegriffe.MAX_BEGRIFFE + " Begriffe gemerkt.";
        };
        return ablehnung == EigeneBegriffe.Ablehnung.LEER ? grund : BEGRIFF_ABGELEHNT + grund;
    }

    /** Höchstzahl der angezeigten Zeilen der Liste "Nicht zurückübersetzt"; der Rest wird nur gezählt. */
    public static final int MAX_LISTENZEILEN = 500;

    private Texte() {
    }

    /** Letzte Zeile der gekürzten Liste "Nicht zurückübersetzt": "… und 124.500 weitere". Nur eine Zahl. */
    public static String undWeitere(int anzahl) {
        return String.format(Locale.GERMANY, "… und %,d weitere", anzahl);
    }

    /** Meldung nach dem Kopieren für die KI (AK-35): "Text für KI kopiert (3 Stellen ersetzt)". */
    public static String kopiert(int stellen) {
        return "Text für KI kopiert (" + stellen + (stellen == 1 ? " Stelle" : " Stellen") + " ersetzt)";
    }

    /** Meldung nach der Rückübersetzung mit nicht auflösbaren Platzhaltern (AK-38); nur die Zahl, nie ein Text. */
    public static String nichtZurueckuebersetzt(int anzahl) {
        return anzahl == 1 ? "1 Platzhalter konnte nicht zurückübersetzt werden."
                : anzahl + " Platzhalter konnten nicht zurückübersetzt werden.";
    }

    /**
     * Zeile der Liste "Nicht zurückübersetzt" (AK-38): "[[KVNR_7]] an Position 121: unbekannt". Der Platzhalter ist der
     * Ausschnitt aus der KI-Antwort (nur Klammern, ASCII-Zeichen und Unterstrich), nie ein Originalwert.
     *
     * @param platzhalter Ausschnitt aus der Antwort
     * @param position    Position ab 1 gezählt
     * @param grund       {@link #GRUND_UNBEKANNT} oder {@link #GRUND_BESCHAEDIGT}
     */
    public static String listenzeile(String platzhalter, int position, String grund) {
        return platzhalter + " an Position " + position + ": " + grund;
    }

    /**
     * Meldung nach dem manuellen Hinzufügen (AK-23, AK-24, AK-25), etwa "3 Stellen als Fund hinzugefügt. 1 Stelle
     * war bereits geschützt. 2 bestehende Funde wurden dabei ersetzt." Die beiden letzten Sätze stehen nur, wenn die
     * Zahl größer als null ist.
     *
     * @param hinzugefuegt      Zahl der neu geschützten Stellen (die markierte Stelle eingeschlossen)
     * @param bereitsGeschuetzt Zahl der weiteren Vorkommen, die schon vollständig in angewählten Funden lagen
     * @param ersetzt           Zahl der bestehenden Funde, die in neuen Funden aufgegangen sind
     */
    public static String hinzugefuegt(int hinzugefuegt, int bereitsGeschuetzt, int ersetzt) {
        StringBuilder text = new StringBuilder();
        text.append(hinzugefuegt).append(hinzugefuegt == 1 ? " Stelle" : " Stellen").append(" als Fund hinzugefügt.");
        if (bereitsGeschuetzt > 0) {
            text.append(bereitsGeschuetzt == 1 ? " 1 Stelle war bereits geschützt."
                    : " " + bereitsGeschuetzt + " Stellen waren bereits geschützt.");
        }
        if (ersetzt > 0) {
            text.append(ersetzt == 1 ? " 1 bestehender Fund wurde dabei ersetzt."
                    : " " + ersetzt + " bestehende Funde wurden dabei ersetzt.");
        }
        return text.toString();
    }

    /** Meldung bei zu langem Text (AK-7), mit der Obergrenze in deutscher Schreibweise (1.000.000). */
    public static String zuLang(int hoechstens) {
        return String.format(Locale.GERMANY,
                "Der Text ist zu lang (höchstens %,d Zeichen). Es wurde nicht gescannt.", hoechstens);
    }

    /** Meldung bei zu langer KI-Antwort (S-4), mit der Obergrenze in deutscher Schreibweise. */
    public static String antwortZuLang(int hoechstens) {
        return String.format(Locale.GERMANY,
                "Die Antwort ist zu lang (höchstens %,d Zeichen). Es wurde nicht zurückübersetzt.", hoechstens);
    }

    /** Zuordnungsanzeige (AK-40); {@code n = 0} nach einem Scan ohne Platzhalter. */
    public static String zuordnung(int platzhalter) {
        return "Zuordnung: " + platzhalter + " Platzhalter (nur im Arbeitsspeicher)";
    }

    /**
     * Zählung nach dem Scan und nach jeder Auswahländerung (AK-20), etwa "5 Funde, 4 angewählt, 1 fraglich. 1 Fund
     * wird nicht ersetzt."
     */
    public static String zaehlung(int funde, int angewaehlt, int fraglich) {
        StringBuilder text = new StringBuilder();
        text.append(funde).append(funde == 1 ? " Fund, " : " Funde, ");
        text.append(angewaehlt).append(" angewählt, ").append(fraglich).append(" fraglich.");
        int nichtErsetzt = funde - angewaehlt;
        if (nichtErsetzt > 0) {
            text.append(' ').append(nichtErsetzt)
                    .append(nichtErsetzt == 1 ? " Fund wird" : " Funde werden").append(" nicht ersetzt.");
        }
        return text.toString();
    }

    /** Zahl der Prüfsummen-Zeichen in der Statuszeile; die vollständigen 64 Zeichen stehen in der Kurzinfo. */
    public static final int PRUEFSUMME_KURZ = 12;

    /**
     * Statuszeile im Zustand "geladen": {@code Profil „Name“: 3 Einträge, Prüfsumme 0123456789ab}. Der Name ist der
     * Profilname aus der Kopfzeile der Datei (Anzeige erlaubt, nie in Logs, D-14); weitere Profilinhalte gibt es nicht.
     *
     * @param name          der Profilname
     * @param eintraege     Zahl der Einträge mit einer Art
     * @param pruefsumme12  die ersten 12 Zeichen der Prüfsumme
     */
    public static String profilGeladen(String name, int eintraege, String pruefsumme12) {
        return "Profil „" + name + "“: " + eintraege + (eintraege == 1 ? " Eintrag" : " Einträge")
                + ", Prüfsumme " + pruefsumme12;
    }

    /** Kurzinfo im Zustand "geladen": die vollständige Prüfsumme (64 Zeichen). */
    public static String profilKurzinfo(String pruefsumme) {
        return "Prüfsumme (SHA-256) der Profildatei: " + pruefsumme;
    }

    /**
     * Statuszeile im Zustand "fehlerhaft": {@code Profil fehlerhaft, Scan gesperrt (2 Fehler)} bzw.
     * {@code (10 Fehler, weitere nicht aufgeführt)}.
     *
     * @param gemeldet Zahl der aufgeführten Fehler
     * @param weitere  ob es weitere, nicht aufgeführte Fehler gibt
     */
    public static String profilFehlerhaft(int gemeldet, boolean weitere) {
        return "Profil fehlerhaft, Scan gesperrt (" + gemeldet + " Fehler"
                + (weitere ? ", weitere nicht aufgeführt" : "") + ")";
    }

    /**
     * Text des Dialogs "Profilfehler" (AK-9): Kopfsatz, je Fehler eine Zeile {@code Zeile 12: unbekannter Schlüssel}
     * bzw. {@code Datei: Datei zu groß}, bei weiteren Fehlern der Hinweis, und der Hinweis zur Folge von
     * "Ohne Profil fortfahren". Die Zeilen bestehen nur aus Zeilennummer und dem festen Text der Fehlerart, nie aus
     * Inhalt der Datei.
     */
    public static String profilFehlerliste(List<ProfilFehler> fehler, boolean weitere) {
        StringBuilder text = new StringBuilder();
        text.append("Die Profildatei ist fehlerhaft. Solange der Fehler besteht, ist der Scan gesperrt.");
        text.append("\n\n");
        for (ProfilFehler f : fehler) {
            text.append(f.zeile() == 0 ? "Datei" : "Zeile " + f.zeile()).append(": ").append(f.art().text())
                    .append('\n');
        }
        if (weitere) {
            text.append("(weitere Fehler nicht aufgeführt)\n");
        }
        text.append("\nMit „").append(OHNE_PROFIL_FORTFAHREN).append("“ wird ohne die Profil-Regeln gescannt: ")
                .append("Namen aus dem Profil werden dann nicht geschützt. ")
                .append("Beim nächsten Start ist der Scan wieder gesperrt, solange der Fehler besteht.");
        return text.toString();
    }

    /** Fester Text mit dem Klassennamen der Ausnahme, nie mit deren Meldung oder Stacktrace (AK-50). */
    public static String fehlerMeldung(Throwable fehler) {
        return FEHLER + " (" + fehler.getClass().getName() + ")";
    }

    /** Wie {@link #fehlerMeldung(Throwable)}, aber mit dem festen Text der Rückübersetzung. */
    public static String rueckuebersetzenFehlerMeldung(Throwable fehler) {
        return RUECKUEBERSETZEN_FEHLGESCHLAGEN + " (" + fehler.getClass().getName() + ")";
    }
}
