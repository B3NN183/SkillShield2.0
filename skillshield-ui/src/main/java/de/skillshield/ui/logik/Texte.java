package de.skillshield.ui.logik;

import de.skillshield.core.profil.EigeneBegriffe;
import de.skillshield.core.profil.ProfilFehler;
import de.skillshield.io.Ablehnung;
import de.skillshield.io.DateiAbgelehnt;
import de.skillshield.io.Dateibericht;
import de.skillshield.io.Dateiformat;
import de.skillshield.io.Dateien;
import de.skillshield.io.Teilart;
import de.skillshield.io.Zeichensatz;
import java.util.ArrayList;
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
    /**
     * Dauerhinweis in Bereich 2 (bedienung-aufraeumen AK-1, AK-3): ein Satz; die Beispiele stehen in der Anleitung.
     */
    public static final String HINWEIS_ERKENNUNG = "Die Erkennung ist nicht vollständig: Prüfen Sie den Text und "
            + "markieren Sie fehlende Stellen von Hand.";
    /** Dauerhinweis in Bereich 4 (bedienung-aufraeumen AK-1, AK-3): ein Satz. */
    public static final String HINWEIS_ZUORDNUNG = "Die Rückübersetzung gilt nur, solange das Programm geöffnet ist; "
            + "die Zuordnung wird nicht gespeichert.";
    /**
     * Dauerhinweis in Bereich 3 (bedienung-aufraeumen AK-1, AK-3): immer sichtbar, auch solange der Bereich leer ist;
     * ein Satz. Nennt, was die Anwenderin selbst prüfen muss.
     */
    public static final String HINWEIS_VOR_KOPIEREN = "Prüfen Sie vor dem Kopieren, ob alle Namen, Telefonnummern und "
            + "anderen persönlichen Angaben ersetzt sind.";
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
    public static final String PROFIL_KEIN = "Kein Profil geladen (optional)";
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
    public static final String TRESOR_KEIN = "Kein Tresor eingerichtet (optional)";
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
    /** Schreiben gescheitert (AK-17): was passiert ist, was man tun kann, Programm benutzbar; nie ein Pfad. */
    public static final String TRESOR_NICHT_GESPEICHERT = "Der Tresor wurde nicht gespeichert, es wurde nichts "
            + "verändert. Prüfen Sie Schreibrechte und freien Speicherplatz im Ordner für Anwendungsdaten Ihres "
            + "Benutzerkontos oder fragen Sie die IT-Betreuung. Das Programm bleibt benutzbar, auch ohne Tresor.";
    /** Ein Satz zum Zweck des Tresors, nur im Formular "Einrichten" (AK-14). */
    public static final String TRESOR_ZWECK =
            "Der Tresor bewahrt Ihre gemerkten eigenen Begriffe verschlüsselt auf diesem Rechner auf.";
    /** Zugänglicher Name des Zwecksatzes im Formular "Einrichten". */
    public static final String NAME_TRESOR_ZWECK = "Zweck des Tresors";
    /** Festes Kennzeichen vor jeder Fehlermeldung im Tresor-Formular (AK-19 a). */
    public static final String KENNZEICHEN_FEHLER = "Fehler: ";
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
    /** Statuszeile im Zustand "kein Tresor eingerichtet": normal, kein Fehler (AK-20). */
    public static final String BEGRIFFE_KEIN_TRESOR_STATUS = "Keine eigenen Begriffe angewendet (optional)";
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
    /** Meldung, wenn der Tresor aus "Begriff merken" oder "Eigene Begriffe" heraus nicht eingerichtet wurde. */
    public static final String TRESOR_NICHT_EINGERICHTET_MELDUNG = "Der Tresor wurde nicht eingerichtet.";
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

    // ------------------------------------------------------------------ Dateien (datei-import-stufe1 T-3)

    /** Beschriftung des Knopfes in Bereich 1 (D-28, Alt+D, Strg+O). */
    public static final String DATEI_OEFFNEN = "Datei öffnen …";
    /** Beschriftung des Knopfes in Bereich 3 (D-28, Alt+H, Strg+S). */
    public static final String DATEI_SPEICHERN = "Datei speichern …";
    /** Beschriftung des Knopfes in Bereich 4 (D-28, Alt+U, Strg+Umschalt+D). */
    public static final String DATEI_ZURUECKUEBERSETZEN = "Datei zurückübersetzen …";
    /** Zugänglicher Name von "Datei öffnen …". */
    public static final String NAME_DATEI_OEFFNEN = "Datei öffnen";
    /** Zugänglicher Name von "Datei speichern …". */
    public static final String NAME_DATEI_SPEICHERN = "Datei speichern";
    /** Zugänglicher Name von "Datei zurückübersetzen …". */
    public static final String NAME_DATEI_ZURUECKUEBERSETZEN = "Datei zurückübersetzen";
    /** Zugänglicher Name des Anzeigefeldes mit dem Dateinamen (nur im Dateimodus sichtbar). */
    public static final String NAME_DATEIANZEIGE = "Geladene Datei";
    /** Zugänglicher Name des Dateiberichts. */
    public static final String NAME_DATEIBERICHT = "Dateibericht";
    /** Zugänglicher Name des Hinweises zur geladenen Datei (nur im Dateimodus sichtbar). */
    public static final String NAME_HINWEIS_DATEIEN = "Hinweis zu Dateien";
    /**
     * Hinweis zu Text- und Office-Dateien (bedienung-aufraeumen AK-4, AK-5): nur Text, entfernte Eigenschaften,
     * Ablehnungen bei Word und Excel, nicht geprüfte Zahlen und Dateinamen. Nennt weder PDF noch Texterkennung.
     */
    public static final String HINWEIS_DATEI_TEXT = "Die Datei wird nur als Text geprüft; Eigenschaften wie der "
            + "Autor werden entfernt. In Word- und Excel-Dateien führen Bilder, Kommentare, Änderungen und Formeln "
            + "zur Ablehnung. Zahlen in Excel-Zellen und Dateinamen werden nicht geprüft.";
    /** Hinweis zu PDF-Dateien (bedienung-aufraeumen AK-4, AK-6): nur Text, Scans, Bilder und Dateinamen. */
    public static final String HINWEIS_DATEI_PDF = "Die PDF-Datei wird nur als Text gelesen und als Textdatei "
            + "gespeichert. Gescannte Seiten, Text in Bildern und Dateinamen werden nicht geprüft.";
    /** Hinweis zu Bildern (bedienung-aufraeumen AK-4, AK-7): Texterkennung, Vergleich mit dem Bild, Dateinamen. */
    public static final String HINWEIS_DATEI_BILD = "Das Bild wird per Texterkennung gelesen und als Textdatei "
            + "gespeichert; Grafiken und Metadaten werden nicht übernommen. Die Texterkennung kann Text auslassen "
            + "oder falsch lesen: Vergleichen Sie den Text vor der Weitergabe mit dem Bild. Dateinamen werden nicht "
            + "geprüft.";
    /** Statusmeldung, während eine Datei geladen und geprüft wird (AK-10). */
    public static final String DATEI_WIRD_GEPRUEFT = "Datei wird geprüft …";
    /** Statusmeldung, während eine PDF-Datei gelesen wird (datei-import-pdf AK-56); nur bei PDF. */
    public static final String DATEI_WIRD_GELESEN = "Datei wird gelesen …";
    /** Statusmeldung, während ein Bild gelesen wird (datei-import-screenshots D-28); nur bei Bildern. */
    public static final String TEXTERKENNUNG_LAEUFT = "Texterkennung läuft …";
    /** Statusmeldung, während eine Datei gespeichert wird (AK-10). */
    public static final String DATEI_WIRD_GESPEICHERT = "Datei wird gespeichert …";
    /** Sperrgrund, solange eine Dateiarbeit im Hintergrund läuft. */
    public static final String DATEI_ARBEIT_LAEUFT = "Eine Datei wird bearbeitet …";
    /** Sperrgrund des Eingabefeldes, solange eine Datei geladen ist (D-3). */
    public static final String EINGABE_SCHREIBGESCHUETZT =
            "Eine Datei ist geladen: Das Eingabefeld ist schreibgeschützt. „Zurücksetzen“ beendet den Dateimodus.";
    /** Sperrgrund von "Datei speichern", solange keine Datei geladen ist. */
    public static final String ERST_DATEI_OEFFNEN = "Erst eine Datei öffnen und scannen.";
    /** Sperrgrund von "Datei zurückübersetzen", solange die Zuordnung noch nicht eingefroren ist (D-25). */
    public static final String ERST_SPEICHERN_ODER_KOPIEREN = "Erst „Datei speichern“ oder „Für KI kopieren“ "
            + "wählen. Zurückübersetzt wird zur zuletzt ausgegebenen Fassung.";
    /** Sperrgrund von "Datei zurückübersetzen", wenn die Zuordnung keinen Platzhalter enthält (AK-60). */
    public static final String KEIN_PLATZHALTER_ZUORDNUNG = "Die Zuordnung enthält keinen Platzhalter.";
    /** Zusatz nach dem Speichern, wenn sich der Stand währenddessen geändert hat (Zuordnung nicht eingefroren). */
    public static final String NICHT_EINGEFROREN = "Der Stand hat sich währenddessen geändert: Die Zuordnung wurde "
            + "nicht eingefroren. Bitte erneut speichern.";
    /** Statusmeldung nach "Abbrechen" beim Speichern einer zurückübersetzten Datei. */
    public static final String RUECK_DATEI_NICHT_GESPEICHERT = "Die zurückübersetzte Datei wurde nicht gespeichert.";
    /** Allgemeiner Vorschlagsname beim Speichern (D-10, AK-51): nie vom Namen der Quelle abgeleitet. */
    public static final String VORSCHLAG_NAME = "pseudonymisiert";
    /** Vorschlagsname für die zurückübersetzte Datei: ebenfalls allgemein. */
    public static final String VORSCHLAG_NAME_RUECK = "rueckuebersetzt";
    /** Titel des Auswahldialogs zum Öffnen. */
    public static final String TITEL_DATEI_OEFFNEN = "Öffnen";
    /** Titel des Auswahldialogs zum Speichern. */
    public static final String TITEL_DATEI_SPEICHERN = "Speichern";
    /** Beschriftung des Auswahlfilters. */
    public static final String FILTER_UNTERSTUETZT = "Unterstützte Dateien";

    /** Der Name des Formats für Statuszeile und Bericht, etwa "Word-Dokument" (AK-76). */
    public static String formatName(Dateiformat format) {
        return switch (format) {
            case TXT -> "Textdatei";
            case MD -> "Markdown-Datei";
            case LOG -> "Logdatei";
            case CSV -> "CSV-Datei";
            case DOCX -> "Word-Dokument";
            case XLSX -> "Excel-Tabelle";
            case PDF -> "PDF-Dokument"; // Erweitert durch datei-import-pdf T-5 (Plan Kap. 6.3)
            case PNG -> "Bild (PNG)"; // Erweitert durch datei-import-screenshots T-10 (Plan Kap. 6.3)
            case JPEG -> "Bild (JPEG)";
        };
    }

    /** Statusmeldung nach dem Laden (AK-76): Format und Zahl der Einheiten, nie Name oder Pfad. */
    public static String dateiGeladen(Dateiformat format, int einheiten) {
        return "Datei geladen: " + formatName(format) + ", " + einheiten + (einheiten == 1 ? " Einheit" : " Einheiten");
    }

    /**
     * Statusmeldung nach dem Laden mit dem Bericht (AK-76, datei-import-pdf AK-55): bei PDF die Zahl der Seiten
     * ("Datei geladen: PDF-Dokument, 12 Seiten"), sonst wie {@link #dateiGeladen(Dateiformat, int)}.
     */
    public static String dateiGeladen(Dateibericht bericht, int einheiten) {
        if (bericht.bild().isPresent()) { // datei-import-screenshots T-10 (D-28): Maße und Wörter, nie Text
            Dateibericht.Bild b = bericht.bild().get();
            return "Datei geladen: " + formatName(bericht.format()) + ", " + b.breite() + MAL + b.hoehe()
                    + " Pixel, " + (b.woerter() == 1 ? "1 Wort" : b.woerter() + " Wörter");
        }
        if (bericht.pdf().isEmpty()) {
            return dateiGeladen(bericht.format(), einheiten);
        }
        int seiten = bericht.pdf().get().seiten();
        return "Datei geladen: " + formatName(bericht.format()) + ", " + seitenZahl(seiten);
    }

    /** Statusmeldung nach dem Speichern (AK-59): ohne Name und Pfad. */
    public static String dateiGespeichert(int stellen) {
        return "Datei gespeichert (" + stellen + (stellen == 1 ? " Stelle" : " Stellen") + " ersetzt). "
                + "Die Originaldatei ist unverändert.";
    }

    /** Statusmeldung nach dem Speichern einer zurückübersetzten Datei: ohne Name und Pfad. */
    public static String rueckDateiGespeichert(int stellen) {
        return "Datei gespeichert (" + stellen + (stellen == 1 ? " Stelle" : " Stellen") + " zurückübersetzt). "
                + "Die Quelldatei ist unverändert.";
    }

    /** Der Zeichensatz der Textdatei im Bericht (AK-7). */
    public static String zeichensatzName(Zeichensatz zeichensatz) {
        return switch (zeichensatz) {
            case UTF8 -> "UTF-8 ohne Kennung";
            case UTF8_MIT_KENNUNG -> "UTF-8 mit Kennung";
            case WINDOWS_1252 -> "Windows-1252";
        };
    }

    /** Der Hinweis zum Format der geladenen Datei (bedienung-aufraeumen AK-4 bis AK-7); nie Name, Pfad oder Inhalt. */
    public static String dateihinweis(Dateiformat format) {
        return switch (format) {
            case TXT, MD, LOG, CSV, DOCX, XLSX -> HINWEIS_DATEI_TEXT;
            case PDF -> HINWEIS_DATEI_PDF;
            case PNG, JPEG -> HINWEIS_DATEI_BILD;
        };
    }

    /**
     * Der Dateibericht (AK-7): feste Texte und Zahlen, nie Inhalt, Name oder Pfad. Erweitert durch
     * datei-import-stufe1 T-5: Bei Office-Dateien kommt die Zahl der Eigenschaften dazu, die beim Speichern entfernt
     * werden (Autor, Titel, Firma und weitere). Erweitert durch datei-import-stufe1 T-6: Bei einer Excel-Tabelle
     * stehen die Zahl der ausgeblendeten Blätter, Zeilen und Spalten und der Satz dabei, dass Zahlen- und
     * Datumszellen nicht geprüft werden (AK-7, AK-43, AK-45).
     */
    public static String dateibericht(Dateibericht bericht) {
        StringBuilder text = new StringBuilder("Format: ").append(formatName(bericht.format())).append('.');
        if (bericht.pdf().isPresent()) { // datei-import-pdf T-6 (AK-7): die Zahlen der PDF-Datei statt der Einheiten
            return pdfBericht(text, bericht.pdf().get());
        }
        if (bericht.bild().isPresent()) { // datei-import-screenshots T-10 (AK-7): die Zahlen des Bildes
            return bildBericht(text, bericht.bild().get());
        }
        bericht.zeichensatz().ifPresent(z -> text.append(" Zeichensatz: ").append(zeichensatzName(z)).append('.'));
        text.append(" Einheiten: ").append(bericht.einheiten()).append('.');
        if (bericht.format().istOffice()) {
            text.append(" Eigenschaften, die beim Speichern entfernt werden: ").append(bericht.eigenschaften())
                    .append('.');
        }
        if (bericht.format() == Dateiformat.XLSX) {
            text.append(" Ausgeblendet (wird mitgeprüft): ").append(bericht.ausgeblendeteBlaetter())
                    .append(bericht.ausgeblendeteBlaetter() == 1 ? " Blatt, " : " Blätter, ")
                    .append(bericht.ausgeblendeteZeilen()).append(bericht.ausgeblendeteZeilen() == 1 ? " Zeile, "
                            : " Zeilen, ").append(bericht.ausgeblendeteSpalten())
                    .append(bericht.ausgeblendeteSpalten() == 1 ? " Spalte." : " Spalten.")
                    .append(" Zahlen-, Datums-, Wahrheits- und Fehlerzellen werden nicht geprüft.");
        }
        return text.toString();
    }

    /** Der feste Satz am Ende des PDF-Berichts (datei-import-pdf AK-7). */
    public static final String PDF_BERICHT_SATZ = "Metadaten, Lesezeichen und Link-Ziele werden nicht übernommen; "
            + "Text in Bildern wird nicht geprüft.";

    /**
     * Der Bericht einer PDF-Datei (datei-import-pdf AK-7, D-20): nur feste Wörter und Zahlen, nie Inhalt, Name, Pfad
     * oder Metadaten.
     */
    private static String pdfBericht(StringBuilder text, Dateibericht.Pdf p) {
        return text.append(" Seiten: ").append(p.seiten())
                .append(". Zeichen: ").append(p.zeichen())
                .append(". Seiten ohne Inhalt: ").append(p.leereSeiten())
                .append(". Seiten mit seitenfüllendem Bild: ").append(p.seitenMitGrossemBild())
                .append(". Bilder: ").append(p.bilder())
                .append(". Links: ").append(p.links())
                .append(". Kommentare und Anmerkungen: ").append(p.kommentare())
                .append(". Formularfelder: ").append(p.formularfelder())
                .append(" (davon ausgefüllt: ").append(p.ausgefuellteFelder())
                .append("). Anhänge: ").append(p.anhaenge())
                .append(". Ebenen: ").append(p.ebenen())
                .append(". JavaScript vorhanden: ").append(p.javaScript() ? "ja" : "nein")
                .append(". Lesezeichen: ").append(p.lesezeichen())
                .append(". Aufgelöste Zeichen: ").append(p.aufgeloesteZeichen())
                .append(". Entfernte Zeichen: ").append(p.entfernteZeichen())
                .append(". Nicht lesbare Zeichen: ").append(p.unlesbareZeichen())
                .append(". Zeilen mit Bindestrich am Ende: ").append(p.zeilenMitTrennstrich())
                .append(". ").append(PDF_BERICHT_SATZ).toString();
    }

    /** Die festen Sätze am Ende des Bildberichts (datei-import-screenshots AK-7). */
    public static final String BILD_BERICHT_SATZ = "Der Text stammt aus einer Texterkennung. Sie kann Text auslassen "
            + "oder falsch lesen. Vergleichen Sie das Ergebnis mit dem Bild. Metadaten, Grafiken und Text, den die "
            + "Texterkennung nicht liest, werden nicht übernommen.";

    /** Das Mal-Zeichen zwischen Breite und Höhe, mit Leerzeichen. */
    public static final String MAL = " × ";

    /**
     * Der Bericht einer Bilddatei (datei-import-screenshots AK-7, D-25): nur feste Wörter und Zahlen, nie Inhalt, Name,
     * Pfad oder Metadaten. Der Anteil der unsicheren Wörter ist auf ganze Prozent gerundet (ohne Wörter 0 %).
     */
    private static String bildBericht(StringBuilder text, Dateibericht.Bild b) {
        long prozent = b.woerter() <= 0 ? 0 : ((long) b.unsichereWoerter() * PROZENT + b.woerter() / 2) / b.woerter();
        return text.append(" Breite mal Höhe: ").append(b.breite()).append(MAL).append(b.hoehe())
                .append(" Pixel. Zeilen: ").append(b.zeilen())
                .append(". Wörter: ").append(b.woerter())
                .append(". Unsichere Wörter: ").append(b.unsichereWoerter()).append(" (").append(prozent)
                .append(" %). Zeilen mit unsicheren Wörtern: ").append(b.zeilenMitUnsicheren())
                .append(". Zeilen mit Bindestrich am Ende: ").append(b.zeilenMitTrennstrich())
                .append(". Aufgelöste Zeichen: ").append(b.aufgeloesteZeichen())
                .append(". Entfernte Zeichen: ").append(b.entfernteZeichen())
                .append(". Sprachen: deu, eng. ").append(BILD_BERICHT_SATZ).toString();
    }

    /**
     * Der Fragetext der Rückfrage {@link Rueckfrage#PDF_NICHT_UEBERNOMMEN} (datei-import-pdf AK-28, D-11): nennt nur
     * die Zahlen, die größer als 0 sind, und endet mit "Fortfahren?".
     */
    public static String pdfNichtUebernommenFrage(Dateibericht.Pdf p) {
        List<String> teile = new ArrayList<>();
        if (p.kommentare() > 0) {
            teile.add(p.kommentare() + (p.kommentare() == 1 ? " Kommentar oder Anmerkung"
                    : " Kommentare oder Anmerkungen"));
        }
        if (p.ausgefuellteFelder() > 0) {
            teile.add(p.ausgefuellteFelder() + (p.ausgefuellteFelder() == 1 ? " ausgefülltes Formularfeld"
                    : " ausgefüllte Formularfelder"));
        }
        if (p.anhaenge() > 0) {
            teile.add(p.anhaenge() + (p.anhaenge() == 1 ? " Anhang" : " Anhänge"));
        }
        if (p.seitenMitGrossemBild() > 0) {
            teile.add(seitenZahl(p.seitenMitGrossemBild()) + " mit seitenfüllendem Bild");
        }
        return "Aus dieser PDF-Datei wird nur der Seitentext übernommen. Nicht übernommen: "
                + String.join(", ", teile) + ". Fortfahren?";
    }

    /** Zusatz in der Typspalte der Fundtabelle bei einem Fund, der nicht ersetzt werden kann (AK-38). */
    public static final String NICHT_ERSETZBAR_ZUSATZ = " (nicht ersetzbar)";

    /**
     * Sperrgrund von "Datei speichern", solange angewählte Funde nicht ersetzbar sind (AK-38, M-15 mit Zahl): der Text
     * der Meldung und der Weg.
     */
    public static String speichernGesperrtNichtErsetzbar(int zahl) {
        return ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_ERSETZBAR, zahl)) + " Zum Speichern bitte abwählen.";
    }

    /** Zusatz der Statusmeldung nach dem Speichern: Funde, die der Anwender abgewählt hat und die stehen blieben. */
    public static String stehenGeblieben(int zahl) {
        return zahl + (zahl == 1 ? " Fund blieb" : " Funde blieben")
                + " an einer Stelle stehen, die nicht ersetzt werden kann (abgewählt).";
    }

    /** Statusmeldung bei einer Markierung über mehrere Einheiten oder über eine Trennstelle (AK-36, M-15). */
    public static String markierungNichtErsetzbar() {
        return ablehnung(new DateiAbgelehnt(Ablehnung.NICHT_ERSETZBAR, 1));
    }

    /** Fragetext der Rückfrage {@link Rueckfrage#CSV_AUFBAU} mit der Zahl der betroffenen Stellen (AK-18). */
    public static String csvAufbauFrage(int stellen) {
        return stellen + (stellen == 1 ? " Wert enthält" : " Werte enthalten")
                + " ein Trennzeichen, ein Anführungszeichen oder einen Zeilenumbruch. Bitte danach den "
                + "Spaltenaufbau der CSV-Datei prüfen. Fortfahren?";
    }

    /** Ablehnung M-25: Wert 1 der Zahl heißt {@code deu}, 2 {@code eng}, 3 beide (Plan D-26). */
    private static final int SPRACHMODELL_DEUTSCH = 1;
    private static final int SPRACHMODELL_ENGLISCH = 2;
    private static final int SPRACHMODELL_BEIDE = 3;
    private static final int PROZENT = 100;

    /** Erlaubte Endungen für M-1, wie im Auswahldialog. */
    public static final String ERLAUBTE_ENDUNGEN = ".txt, .md, .log, .csv, .docx, .xlsx, .pdf, .png, .jpg, .jpeg";

    /**
     * Der feste Text zu einer Ablehnung (D-13, D-27, AK-68): nur aus dem Aufzählungswert, der Teilart und der Zahl,
     * nie aus Ausnahmetext, Name, Pfad oder Inhalt.
     */
    public static String ablehnung(DateiAbgelehnt abgelehnt) {
        return ablehnung(abgelehnt.grund(), abgelehnt.teilart().orElse(null), abgelehnt.zahl(), abgelehnt.gesamt());
    }

    /**
     * Wie {@link #ablehnung(DateiAbgelehnt)}, mit dem Format der Quelle (datei-import-pdf D-21): Für die Quelle PDF
     * gibt es eigene Fassungen von M-4, M-7, M-10 und M-16; für jede andere Quelle (auch {@code null}) und jeden
     * anderen Grund ist der Text der von {@link #ablehnung(DateiAbgelehnt)}, die Stufe-1-Texte bleiben wortgleich.
     */
    public static String ablehnung(DateiAbgelehnt abgelehnt, Dateiformat quelle) {
        if (quelle != null && quelle.istBild()) {
            return bildAblehnung(abgelehnt); // Erweitert durch datei-import-screenshots T-10 (D-26)
        }
        if (quelle != Dateiformat.PDF) {
            return ablehnung(abgelehnt);
        }
        return switch (abgelehnt.grund()) {
            case ZU_GROSS -> "Die PDF-Datei ist zu groß (höchstens 10 MiB). Längere Dokumente bitte vorher teilen.";
            case UNGUELTIG -> ablehnung(abgelehnt) + " Bitte die PDF-Datei neu erzeugen (als PDF speichern oder als "
                    + "PDF drucken).";
            case ARCHIVGRENZEN -> "Die PDF-Datei hat zu viele Seiten oder zu große Inhalte (höchstens 200 Seiten).";
            case ZIEL -> ablehnung(abgelehnt) + " Bei PDF-Dateien wird als Textdatei (.txt) gespeichert.";
            default -> ablehnung(abgelehnt);
        };
    }

    /**
     * Die Fassungen für die Quelle Bild (datei-import-screenshots D-26): M-3 (nichts erkannt), M-4 (Bilddatei zu
     * groß), M-7 (Weg: neu als PNG speichern) und M-16 (Bilder werden als Textdatei gespeichert); jeder andere Grund
     * hat den Text von {@link #ablehnung(DateiAbgelehnt)}.
     */
    private static String bildAblehnung(DateiAbgelehnt abgelehnt) {
        return switch (abgelehnt.grund()) {
            case KEIN_TEXT -> "Die Bilddatei ist leer oder im Bild wurde kein Text erkannt: kein Text zum Prüfen.";
            case ZU_GROSS -> "Die Bilddatei ist zu groß (höchstens 10 MiB). Bitte nur den nötigen Ausschnitt "
                    + "aufnehmen oder das Bild verkleinern.";
            case UNGUELTIG -> ablehnung(abgelehnt) + " Bitte das Bild neu als PNG speichern.";
            case ZIEL -> ablehnung(abgelehnt) + " Bei Bildern wird als Textdatei (.txt) gespeichert.";
            default -> ablehnung(abgelehnt);
        };
    }

    /** Wie {@link #ablehnung(DateiAbgelehnt)}, aus den Teilen. */
    private static String ablehnung(Ablehnung grund, Teilart teilart, int zahl, int gesamt) {
        return switch (grund) {
            case FORMAT -> "Dieses Format wird nicht unterstützt. Erlaubt sind " + ERLAUBTE_ENDUNGEN + ".";
            case NICHT_LESBAR -> "Die Datei wurde nicht gelesen: Sie ist keine normale Datei, nicht vorhanden "
                    + "oder nicht lesbar.";
            case KEIN_TEXT -> "Die Datei ist leer oder enthält nur Leerraum: kein Text zum Prüfen.";
            case ZU_GROSS -> "Die Datei ist zu groß (höchstens 4 MiB bei Textdateien, 10 MiB bei Word- und "
                    + "Excel-Dateien).";
            case ZU_LANG -> String.format(Locale.GERMANY,
                    "Der Text der Datei ist zu lang (höchstens %,d Zeichen).", Sitzung.MAX_ZEICHEN);
            case ZEICHENSATZ -> "Der Zeichensatz wird nicht unterstützt oder es ist keine Textdatei. Gelesen "
                    + "werden UTF-8 und Windows-1252.";
            case UNGUELTIG -> "Das ist kein gültiges Dokument: Der Aufbau oder die Endung passt nicht, oder die "
                    + "Datei ist defekt.";
            case GESCHUETZT -> "Die Datei ist durch ein Passwort geschützt, verschlüsselt oder in einem alten "
                    + "Format. Bitte den Schutz entfernen und neu speichern.";
            case MAKROS -> "Die Datei enthält Makros. Bitte eine Datei ohne Makros verwenden.";
            case ARCHIVGRENZEN -> "Die Datei überschreitet die Grenzen (zu groß oder zu viele Teile).";
            case ARCHIVAUFBAU -> "Der Aufbau der Datei ist unzulässig (Pfade, doppelte Namen oder ein "
                    + "unstimmiges Verzeichnis).";
            case XML -> "Die Datei enthält unzulässiges XML (DOCTYPE, Entität oder defekter Aufbau).";
            case NICHT_GEPRUEFT -> teilart == Teilart.FORMELN
                    ? "Die Datei enthält nicht geprüften Inhalt: " + formelnText(zahl)
                    + ". Bitte in Excel alle Formeln mit „Als Werte einfügen“ in Werte umwandeln und erneut laden."
                    : "Die Datei enthält nicht geprüften Inhalt: " + teilartText(teilart)
                    + ". Bitte entfernen und erneut laden.";
            case RESTFUND -> zahlText(zahl, "Stelle", "Stellen") + " nicht ersetzbar: Dort steht ein Fund, der "
                    + "nicht ersetzt werden kann. Es wurde nicht gespeichert.";
            case NICHT_ERSETZBAR -> zahlText(zahl, "Fund ist", "Funde sind") + " nicht ersetzbar (über mehrere "
                    + "Einheiten oder über einen Tabulator oder Zeilenumbruch).";
            case ZIEL -> "Dieses Ziel ist nicht zulässig (Name, Endung, gleich der Quelle, Ordner, Link oder "
                    + "schreibgeschützt).";
            case NICHT_GESPEICHERT -> "Die Datei wurde nicht gespeichert (Schreibfehler).";
            case NICHT_DARSTELLBAR -> "Ein Zeichen ist im Zielformat nicht darstellbar. Es wurde nichts "
                    + "gespeichert.";
            // Erweitert durch datei-import-pdf T-4 (Teil a): M-19 bis M-22
            case SEITEN_OHNE_TEXT -> (zahl <= 0 ? "Seiten" : seitenZahl(zahl)) + " ohne Text (gescannt oder nur "
                    + "Bild). Bitte die Seite als PNG-Bild speichern und diese Datei öffnen. Es wurde nichts geladen.";
            case TEXT_UNLESBAR -> (zahl <= 0 ? "Der Text" : "Bei " + seitenZahl(zahl) + " ist der Text")
                    + " nicht lesbar (Schrift ohne Zuordnung). Es wurde nichts geladen.";
            case ZU_AUFWENDIG -> "Die Bearbeitung der Datei ist zu aufwendig (Zeit oder Speicher überschritten). "
                    + "Es wurde nichts geladen.";
            case PDF_NICHT_ZURUECK -> "Eine PDF-Datei oder ein Bild kann nicht zurückübersetzt werden. Bitte die "
                    + "pseudonymisierte Textdatei (.txt) wählen.";
            // Erweitert durch datei-import-screenshots T-6 (D-26): M-23 bis M-27, nur feste Texte und Zahlen
            case BILDMASSE -> String.format(Locale.GERMANY, "Die Maße des Bildes sind nicht zulässig: Breite und "
                    + "Höhe müssen je zwischen %,d und %,d Pixeln liegen, das ganze Bild darf höchstens %,d Pixel "
                    + "haben. Bitte nur den nötigen Ausschnitt aufnehmen oder das Bild verkleinern. Es wurde "
                    + "nichts geladen.", Dateien.BILD_MIN_KANTE, Dateien.BILD_MAX_KANTE, Dateien.BILD_MAX_PIXEL);
            case TEXTERKENNUNG_FEHLT -> "Die Texterkennung ist nicht verfügbar: Sie ist nicht vollständig oder "
                    + "nicht geschützt eingerichtet. Bitte an die IT wenden. Es wurde nichts geladen.";
            case SPRACHMODELL_FEHLT -> sprachmodellText(zahl) + " der Texterkennung nicht vollständig oder nicht "
                    + "geschützt eingerichtet. Bitte an die IT wenden. Es wurde nichts geladen.";
            case NICHT_SICHER_LESBAR -> "Der Text im Bild ist nicht sicher lesbar: " + unsichereWoerter(zahl, gesamt)
                    + " Bitte das Bild größer darstellen, nur den Textbereich aufnehmen und als PNG speichern. "
                    + "Es wurde nichts geladen.";
            case TEXTERKENNUNG_FEHLER -> "Die Texterkennung ist fehlgeschlagen (Fehler in der Erkennung). Bitte "
                    + "noch einmal versuchen; tritt der Fehler wieder auf, bitte an die IT wenden. Es wurde nichts "
                    + "geladen.";
        };
    }

    /** Erweitert durch datei-import-screenshots T-6: M-25 nennt das Sprachmodell nur mit seinem festen Namen. */
    private static String sprachmodellText(int zahl) {
        return switch (zahl) {
            case SPRACHMODELL_DEUTSCH -> "Das Sprachmodell deu ist";
            case SPRACHMODELL_ENGLISCH -> "Das Sprachmodell eng ist";
            case SPRACHMODELL_BEIDE -> "Die Sprachmodelle deu und eng sind";
            default -> "Ein Sprachmodell (deu oder eng) ist";
        };
    }

    /** Erweitert durch datei-import-screenshots T-6: M-26 mit Zahl und Anteil; ohne Zahlen der feste Satz. */
    private static String unsichereWoerter(int unsicher, int gesamt) {
        if (gesamt <= 0 || unsicher < 0 || unsicher > gesamt) {
            return "mehr als die Hälfte der erkannten Wörter ist unsicher.";
        }
        long prozent = ((long) unsicher * PROZENT + gesamt / 2) / gesamt;
        return unsicher + " von " + gesamt + " erkannten Wörtern (" + prozent + " %) sind unsicher.";
    }

    /** Erweitert durch datei-import-pdf T-4: "1 Seite" oder "3 Seiten" (nur eine Zahl, nie ein Text der Datei). */
    private static String seitenZahl(int zahl) {
        return zahl == 1 ? "1 Seite" : zahl + " Seiten";
    }

    private static String zahlText(int zahl, String einzahl, String mehrzahl) {
        return zahl <= 0 ? "Stellen" : zahl + " " + (zahl == 1 ? einzahl : mehrzahl);
    }

    /** Erweitert durch datei-import-stufe1 T-6: "Formeln" mit der Zahl der Stellen (AK-44), ohne Zahl nur "Formeln". */
    private static String formelnText(int zahl) {
        return zahl <= 0 ? "Formeln" : "Formeln (" + zahl + (zahl == 1 ? " Stelle" : " Stellen") + ")";
    }

    private static String teilartText(Teilart teilart) {
        if (teilart == null) {
            return "sonstiges";
        }
        return switch (teilart) {
            case BILDER -> "Bilder";
            case KOMMENTARE -> "Kommentare";
            case AENDERUNGEN -> "Änderungen";
            case FORMELN -> "Formeln";
            case OBJEKTE -> "Diagramme oder Objekte";
            case EXTERNE_VERWEISE -> "externe Verweise";
            case SONSTIGES -> "sonstiges";
            case FORMULARE_XFA -> "Formulare (XFA)"; // Erweitert durch datei-import-pdf T-4 (N-14)
        };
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
