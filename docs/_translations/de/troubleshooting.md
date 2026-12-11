---
title: Probleme lösen
lang: de
translation_key: troubleshooting
language_name: Deutsch
description: Hilfe bei Problemen mit Porters Start, Kopplung, App-Verbindungen und APK-Installation.
---
# Probleme lösen
{: #troubleshooting }

## Porter läuft nicht
{: #porter-is-not-running }

Wenn du Debugging-Zugriff nutzt, ist es normal, Porter nach einem Geräteneustart erneut starten zu müssen. Öffne Porter und nutze deine [Startmethode](/setup). Die Kopplung über drahtloses Debugging allein startet den Dienst noch nicht.

## Der automatische Start funktioniert nicht
{: #automatic-start-does-not-work }

Starte Porter nach der Installation einmal manuell, bevor du dich auf **Beim Systemstart starten** verlässt. Ein erfolgreicher Start über Debugging erteilt die Android-Einstellungsberechtigung, die für spätere automatische Starts nötig ist. Falls eine Benachrichtigung `WRITE_SECURE_SETTINGS` erwähnt, starte Porter erneut über einen Computer und versuche es danach noch einmal.

Der automatische Start hängt weiterhin davon ab, ob Android Debugging-Zugriff bereitstellt und Porter im Hintergrund laufen lässt. Prüfe die [Herstellereinstellungen](#manufacturer-settings) für dein Gerät. Falls er weiterhin scheitert, nutze eine manuelle Startmethode.

## Die drahtlose Kopplung wird nicht abgeschlossen
{: #wireless-pairing-does-not-finish }

- Lass das Gerät mit dem WLAN verbunden und prüfe, ob drahtloses Debugging aktiviert ist.
- Erlaube Porter Benachrichtigungen, damit du den Kopplungscode eingeben kannst. Erlaube auch den Zugriff auf Geräte in der Nähe oder das lokale Netzwerk, wenn Android danach fragt.
- Lass Androids Kopplungscode-Dialog geöffnet, während du den Code in Porters Benachrichtigung eingibst. Falls der Code abläuft, öffne einen neuen Kopplungsdialog.
- Wenn du den Kopplungscode in Porters Dialog eingibst, übernimm den Kopplungsport aus dem Kopplungscode-Dialog. Verwende nicht den Verbindungsport auf der Hauptseite für drahtloses Debugging.
- Falls ein VPN oder eine Einschränkung im lokalen Netzwerk die Erkennung verhindert, versuche es in einem Netzwerk, das die Kommunikation zwischen Geräten erlaubt.
- Auf Xiaomi-/POCO-Geräten mit MIUI nimmt die Kopplungsbenachrichtigung möglicherweise keine Eingabe an. Stelle in den Android-Einstellungen unter **Benachrichtigungen**, **Notification shade** den Benachrichtigungsstil auf **Android** oder wähle in Porter unter **Einstellungen**, **Startverhalten**, **Kopplungsmethode** die Option **Dialog in der App**.

Wenn ein Code abgelehnt wurde, wähle in der Benachrichtigung **Erneut versuchen**. Fehlt die Benachrichtigung oder zeigt sie noch einen alten Code, kehre in Porter zur **Kopplung** zurück und wähle **Kopplung neu starten**. Schließe Androids alten Kopplungscode-Dialog, öffne einen neuen und gib den neuen Code ein. Porters Cache oder App-Daten musst du nicht löschen.

Auf Android TV zeigt Porter an, ob die Kopplung erfolgreich war, fehlgeschlagen ist oder abgelaufen ist. Wähle nach einem Fehler **Erneut versuchen** und aktiviere den Bedienungshilfedienst für die Kopplung erneut, falls du dazu aufgefordert wirst. Öffnet sich Porter nicht automatisch, öffne die App, um das gespeicherte Ergebnis zu sehen. Nach erfolgreicher Kopplung folgt der separate Schritt **Starten**.

Neue Kopplungen erscheinen in Androids Liste gekoppelter Geräte als **Porter**. Ein vorhandener Eintrag kann weiterhin **shizuku** heißen, bis du ihn entfernst und erneut koppelst. Der gespeicherte Schlüssel muss für die neue Bezeichnung nicht ersetzt werden; bestehende Kopplungen können weiter funktionieren. Diese Bezeichnung ist unabhängig von den Shizuku-API-Kennzeichnungen in Porters App-Liste.

Wenn drahtloses Debugging auf deinem Gerät nicht verfügbar oder unzuverlässig ist, [starte Porter über einen Computer](/setup#with-a-computer).

## Der Computer findet das Gerät nicht
{: #the-computer-cannot-find-the-device }

Führe `adb devices` aus. Steht dort `unauthorized`, entsperre das Gerät und bestätige die Debugging-Anfrage. Wird nichts angezeigt, prüfe USB-Debugging, probiere ein USB-Datenkabel und einen anderen USB-Anschluss aus und prüfe, ob dein Computer den USB-Treiber des Herstellers benötigt.

Falls der Startbefehl eine fehlende Datei meldet, kopiere einen aktuellen Befehl über **Befehl anzeigen** aus der installierten Porter-App.

## Porter stoppt immer wieder
{: #porter-keeps-stopping }

Prüfe zuerst, ob das Gerät neu gestartet wurde oder Android Debugging deaktiviert hat. Wurde Porter über Debugging-Zugriff gestartet, stoppt es, wenn du USB-Debugging oder die Entwickleroptionen ausschaltest. Starte Porter bei Bedarf erneut.

Falls Porter stoppt, während das Gerät eingeschaltet bleibt, prüfe die Akku- und Hintergrund-App-Einstellungen des Herstellers für Porter. Erlaube die Ausführung im Hintergrund, falls diese Einstellungen sie einschränken. Netzwerkwechsel und Android-Anpassungen des Herstellers können den Debugging-Zugriff beeinflussen. Unter [Herstellereinstellungen](#manufacturer-settings) findest du bekannte gerätespezifische Ursachen.

Damit Porter den Dienst nach einem unerwarteten Stopp neu startet, aktiviere **Watchdog** unter **Einstellungen**, **Startverhalten**. Der Watchdog verwendet dieselbe Startmethode und dieselben Voraussetzungen wie ein [Automatisierungsstart](/setup#start-and-stop-from-other-apps), einschließlich der drahtlosen Kopplung, wenn er drahtloses Debugging nutzt. Für Neustarts ohne WLAN bis zum nächsten Geräteneustart siehe **ADB bis zum Neustart auf TCP lassen** in der [Einrichtung von drahtlosem Debugging](/setup#wireless-debugging). Ein Neustartversuch ohne Root kann Debugging wieder einschalten. Schalte den Watchdog daher aus, bevor du Debugging ausschaltest. Der Watchdog läuft in der Porter-App, daher können ihn auch Androids Akkubeschränkungen stoppen. Erlaube die Ausführung im Hintergrund, wenn Porter danach fragt.

Melde wiederholte Abbrüche mit Gerätemodell, Android-Version, Startmethode und einer Beschreibung dessen, was kurz vor dem Stopp passiert ist.

## Herstellereinstellungen
{: #manufacturer-settings }

Diese Einstellungen stammen aus Shizuku-Anleitungen der Community zur Problemlösung und wurden mit Porter noch nicht auf physischen Geräten überprüft. Ihre Namen und Positionen unterscheiden sich je nach Systemversion.

- Ein Wechsel des USB-Modus kann Porter stoppen, wenn es über Debugging-Zugriff gestartet wurde, auch wenn ein USB-Kabel das Gerät mit Android Auto verbindet. Der [Watchdog](#porter-keeps-stopping) kann es danach neu starten.
- Samsung: Wähle in der Telefon-App `*#0808#`, wähle **MTP + ADB** und bestätige mit **OK**, auch wenn die Option bereits ausgewählt war.
- Sony: Wähle in dem Dialog, der nach dem Anschließen eines USB-Kabels erscheint, keine Option aus. Sie ändert den USB-Modus.
- Andere Geräte: Setze in den Entwickleroptionen **Standard-USB-Konfiguration** auf **Charging only** oder **Keine Datenübertragung**.
- Huawei mit EMUI: Aktiviere in den Entwickleroptionen **Allow ADB debugging in "Charge only" mode**.
- Xiaomi/POCO mit MIUI: Schalte die Überprüfung in der App **Sicherheit** aus. Sie kann die Entwickleroptionen ausschalten.
- ZTE: Öffne **Einstellungen**, **Akku**, **Optimize by Scenes**, **Sleep Mode** und schalte die Option ein und wieder aus. Sie kann aktiv sein, obwohl sie als ausgeschaltet angezeigt wird, und verhindert dann nachts Starts.
- Viele Systeme, besonders von chinesischen Herstellern, haben pro App eine Einstellung **Autostart**. Aktiviere sie für Porter.
- Firewall-, Werbeblocker- und VPN-Apps können die Netzwerkverbindung blockieren, die ein Start über drahtloses Debugging benötigt. Nimm Porter davon aus.

Falls die eigenen Einstellungen des Geräts Porter nicht im Hintergrund laufen lassen, kannst du die Ausführung im Hintergrund über einen Computer erlauben:

```sh
adb shell cmd appops set eu.darken.porter RUN_IN_BACKGROUND allow
adb shell cmd appops set eu.darken.porter RUN_ANY_IN_BACKGROUND allow
```

Diese Befehle gelten für die Porter-App, in der der Watchdog und der automatische Start laufen.

## Eine App kann keine Verbindung herstellen
{: #an-app-cannot-connect }

1. Prüfe, ob Porter **Porter läuft** anzeigt.
2. Prüfe, [ob die App Porter Compatibility benötigt](/compatibility).
3. Falls die App eine Dienstauswahl hat, wähle Porter. Nutze für die App **Beenden erzwingen** in den Android-Einstellungen und öffne sie erneut.
4. Aktiviere die Unterstützung in der App und bestätige Porters Anfrage.
5. Prüfe den Eintrag der App unter **Anwendungen** in Porter und stelle sicher, dass **App-Zugriff erlauben** eingeschaltet ist.

Wenn du die Begleit-App nutzt, müssen beide Porter-APKs aus derselben Veröffentlichungsquelle stammen und mit passenden Zertifikaten signiert sein. Ohne die Begleit-App können ältere Apps Porter nicht mehr verwenden.

## Android installiert eine APK nicht
{: #android-wont-install-an-apk }

Falls du die separate **Porter Compatibility**-APK von Hand installierst, deinstalliere zuerst Shizuku. Die Begleit-App kann eine anders signierte Shizuku-Installation nicht aktualisieren, obwohl Android dieselbe App-Identität erkennt. Porters integrierter Austausch deinstalliert Shizuku für dich.

Bei Porter selbst kann ein älterer Entwicklungsbuild eine andere Signatur als eine öffentliche Veröffentlichung haben. Android installiert die eine Version nicht über die andere. Eine Deinstallation entfernt auch die App-Daten. Notiere daher vorher deine Einrichtung. Installiere Porter aus der gewünschten Quelle neu und erlaube deinen Apps erneut den Zugriff.

## Eine Installationswarnung auf dem Fernseher lässt sich nicht mit der Fernbedienung bedienen
{: #a-tv-installation-warning-cannot-be-selected-with-the-remote }

Die Play-Protect-Warnung und ihre Schaltflächen **Weitere Details** oder **Trotzdem installieren** gehören zum Android-Installationsprogramm. Porter kann deren Fokussteuerung per Fernbedienung nicht ändern. Die Warnung allein erklärt auch nicht, warum Google eine APK beanstandet.

Prüfe, ob die APK von der [Porter-Veröffentlichungsseite](https://github.com/d4rken-org/porter/releases) stammt. Wenn du die Warnung gelesen hast und fortfahren möchtest, lassen sich die Schaltflächen möglicherweise mit einer USB- oder Bluetooth-Maus auswählen. Besteht bereits eine autorisierte ADB-Verbindung zum Fernseher, kannst du die heruntergeladene APK auch von diesem Computer aus installieren:

```sh
adb -s TV_SERIAL install -r /pfad/zu/porter-compat.apk
```

Ersetze `TV_SERIAL` durch den Eintrag des Fernsehers aus `adb devices` und verwende den tatsächlichen Pfad zur heruntergeladenen APK. Android kann die Installation weiterhin blockieren oder eine Bestätigung verlangen. Das repariert die Play-Protect-Steuerung nicht und garantiert keine erfolgreiche Installation.

Falls die Installation blockiert bleibt, melde den genauen Warntext, das TV-Modell, die Android-Version und die Version von Porter Compatibility. Apps mit direkter Porter-Unterstützung benötigen die Kompatibilitäts-APK nicht.

## Zugriff ist erlaubt, aber ein Vorgang schlägt trotzdem fehl
{: #access-is-allowed-but-an-operation-still-fails }

Debugging-Zugriff ist eingeschränkter als Root. Android-Versionen und Hersteller setzen zusätzliche Grenzen. Porter kann nicht jede App-Funktion ermöglichen. Prüfe auch die Anforderungen der jeweiligen App.

Auf Xiaomi-/POCO-Geräten mit MIUI gibt es in den Entwickleroptionen möglicherweise einen separaten Schalter **USB-Debugging (Sicherheitseinstellungen)**. Nur gewöhnliches USB-Debugging einzuschalten kann Funktionen zur App-Verwaltung weiterhin einschränken. Aktiviere die zusätzliche Einstellung, wenn du diese Funktionen nutzen möchtest, und starte Porter danach neu. Name und Verfügbarkeit der Einstellung unterscheiden sich je nach Systemversion.

Manche OPPO-/OnePlus-Systeme haben in den Entwickleroptionen einen Schalter zur **Berechtigungsüberwachung (Permission monitoring)**, der den Debugging-Zugriff einschränkt. Ihn auszuschalten kann den Vorgang ermöglichen, verändert aber die Schutzeinstellung des Herstellers. Manche Meizu-Systeme mit Flyme haben in den Entwickleroptionen einen Schalter **Flyme payment protection** mit derselben Wirkung. Diese herstellerspezifischen Lösungsvorschläge stammen aus der [ursprünglichen Shizuku-Anleitung](https://shizuku.rikka.app/guide/setup/) und aus Shizuku-Anleitungen der Community. Sie wurden mit Porter noch nicht auf physischen Geräten überprüft.

## Die angezeigte Version des laufenden Dienstes weicht ab
{: #the-version-shown-while-running-is-different }

Der Eintrag **Version** in den **Einstellungen** zeigt die Version der Porter-App. Tippe auf die Dienstkarte, um **Dienst** zu öffnen. Dort siehst du die Versionsnamen, Versionscodes und Build-IDs der installierten App und des laufenden Dienstes sowie die kompatible Shizuku-API-Version. Um Diagnosedaten zu teilen, öffne **Einstellungen**, **Hilfe & Support** und [nimm ein Diagnoseprotokoll auf](#report-a-problem). Die API-Version beschreibt die Kompatibilität, nicht Porters Versionsnummer. Bei einem anderen Build erscheint **Dienstaktualisierung verfügbar**. Kompatible Funktionen bleiben nutzbar; das Öffnen von Porter startet den Dienst nicht neu. Tippe im primären Android-Nutzer auf **Dienst aktualisieren** und bestätige die Aktualisierung. Der laufende Dienst ersetzt sich mit seinen vorhandenen Rechten, ohne Computer oder neue Verbindung über drahtloses Debugging. Verbundene Apps werden kurzzeitig getrennt, Berechtigungen bleiben erhalten. Bei einem Fehler kannst du es erneut versuchen, solange der Dienst noch läuft. Andernfalls starte ihn mit deiner üblichen Startmethode.

Unter **Einstellungen** kannst du **Dienst automatisch aktualisieren** aktivieren. Die Option ist standardmäßig aus. Nach einem Porter-App-Update wird ein laufender Dienst mit einem anderen Build im Hintergrund ersetzt. Android kann die Ausführung verzögern; die manuelle Schaltfläche bleibt verfügbar. Ein gestoppter Dienst bleibt gestoppt. Fehlgeschlagene oder unterbrochene Aktualisierungen erscheinen auf der Startseite, auch bei aktiviertem Watchdog.

## Ein Problem melden
{: #report-a-problem }

Tippe in Porter auf das Einstellungssymbol und öffne **Hilfe & Support**. Dort kannst du den Support per E-Mail kontaktieren, die [Discord-Community](https://discord.gg/5hXXgwKNgm) besuchen oder [ein Problem auf GitHub melden](https://github.com/d4rken-org/porter/issues).

Für ein Diagnoseprotokoll wählst du **Diagnoseprotokoll aufnehmen**, reproduzierst das Problem und tippst auf **Aufnahme beenden**. Wähle die gespeicherte Aufnahme im Kontaktformular aus oder teile sie unter **Gespeicherte Protokolle**. Protokolle bleiben auf deinem Gerät, bis du sie teilst. Sie können App-Namen, Gerätedaten und Aktionen enthalten, die über Porter ausgeführt werden.

Ergänze folgende Angaben:

- Porter-Version und ob Porter Compatibility installiert ist.
- Gerätemodell und Android-Version.
- Wie du Porter gestartet hast: drahtloses Debugging, Computer oder Root.
- Die betroffene App und ihre Version.
- Was du getan hast, was du erwartet hast und was tatsächlich passiert ist.

Prüfe Screenshots und Protokolle vor dem Anhängen auf persönliche Informationen. Gib keine drahtlosen Kopplungscodes oder privaten Schlüssel weiter.
