@echo off
rem SkillShield starten: Doppelklick auf diese Datei. Es ist kein Java noetig: Die Java-Laufzeit liegt im Ordner
rem laufzeit neben dieser Datei und wird immer vor einem anderen Java verwendet (es wird keines gesucht).
rem Die Datei muss im selben Ordner wie skillshield.jar liegen. Sie legt selbst keine Dateien an und greift
rem nicht auf das Netz zu.
setlocal DisableDelayedExpansion
rem Programme nie im aktuellen Ordner suchen (nur im PATH und in festen Systempfaden).
set "NoDefaultCurrentDirectoryInExePath=1"
rem JVM-Umgebungsvariablen leeren: _JAVA_OPTIONS wird nach der Kommandozeile ausgewertet und hebt deren
rem Optionen auf, die anderen koennten Agenten oder Speicherabbilder hinzufuegen.
set "_JAVA_OPTIONS="
set "JAVA_TOOL_OPTIONS="
set "JDK_JAVA_OPTIONS="

rem Fehlt die JAR oder die Laufzeit (zum Beispiel beim Start direkt aus der ZIP-Datei), startet nichts.
if not exist "%~dp0skillshield.jar" goto unvollstaendig
if not exist "%~dp0laufzeit\bin\javaw.exe" goto unvollstaendig

start "" "%~dp0laufzeit\bin\javaw.exe" -XX:-UsePerfData -XX:+DisableAttachMechanism -XX:ErrorFile=NUL -XX:-CreateCoredumpOnCrash -jar "%~dp0skillshield.jar"
exit /b 0

:unvollstaendig
echo SkillShield kann nicht gestartet werden: Der Programmordner ist nicht vollstaendig.
echo Haben Sie die Datei direkt in der ZIP-Datei geoeffnet? Dann entpacken Sie die ZIP-Datei zuerst:
echo rechte Maustaste auf die ZIP-Datei, "Alle extrahieren".
echo Starten Sie danach SkillShield.cmd im entpackten Ordner.
echo Hilft das nicht, fragen Sie Ihren Ansprechpartner fuer SkillShield.
echo.
pause
exit /b 1
