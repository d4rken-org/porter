---
title: Installieren und starten
lang: de
translation_key: setup
language_name: Deutsch
description: So installierst du Porter und startest den Dienst über drahtloses Debugging, einen Computer oder Root.
---
# Porter installieren und starten
{: #install-and-start-porter }

Lade Porter von [GitHub Releases](https://github.com/d4rken-org/porter/releases) herunter und folge den Schritten unten.

## Installieren
{: #install }

1. Lade die Porter-APK im Bereich **Assets** der Veröffentlichung herunter. Die ZIP- und TAR-Dateien mit dem Quellcode sind keine Android-Apps.
2. Öffne die APK auf deinem Gerät. Falls Android danach fragt, erlaube deinem Browser oder Dateimanager, Apps aus dieser Quelle zu installieren.
3. Öffne Porter.

Für Apps, die Porter direkt unterstützen, reicht Porter allein. Unterstützt eine App nur Shizuku, öffne in der FOSS-Version **Shizuku-Kompatibilität**, um die enthaltene Begleit-App zu installieren und den Wechsel samt Import vor der Deinstallation zu prüfen. **Porter Compatibility** ist auch als separate APK derselben Veröffentlichung verfügbar. Deinstalliere bei manueller Installation vorher Shizuku: Die Kompatibilitäts-App kann nicht gleichzeitig mit Shizuku installiert sein. Lass sie installiert, solange du solche Apps mit Porter verwendest. Weitere Hinweise stehen im [Kompatibilitätsleitfaden](/compatibility).

## Startmethode auswählen
{: #choose-how-to-start }

Die Startmethoden erscheinen direkt auf der Startseite, solange der Dienst gestoppt ist.

| Dein Gerät | Startmethode |
| --- | --- |
| Android 11 oder neuer mit drahtlosem Debugging | [Debugging über WLAN](#wireless-debugging) |
| Android 7.0 oder neuer und ein Computer | [USB-Debugging](#with-a-computer) |
| Bereits gerootet | [Root](#root) |

## Debugging über WLAN
{: #wireless-debugging }

Du brauchst eine WLAN-Verbindung und Android 11 oder neuer. Manche Hersteller schränken drahtloses Debugging ein. Falls es auf deinem Gerät nicht verfügbar ist, nutze einen Computer.

1. Aktiviere die **Entwickleroptionen** in den Android-Einstellungen. Meist öffnest du dafür **Über das Telefon** und tippst siebenmal auf **Build-Nummer**. Die Position variiert je nach Gerät.
2. Aktiviere in den Entwickleroptionen **USB-Debugging** und **Debugging über WLAN**. Bestätige gegebenenfalls die Abfrage für das WLAN.
3. Tippe in Porter unter **Per Debugging über WLAN starten** auf **Kopplung**. Erlaube Benachrichtigungen und, falls angefragt, den Zugriff auf Geräte in der Nähe oder das lokale Netzwerk.
4. Öffne in Android die Einstellungen für **Debugging über WLAN** und wähle **Gerät über einen Kopplungscode koppeln**. Lass den Dialog geöffnet.
5. Klappe Porters Kopplungsbenachrichtigung auf und gib den von Android angezeigten Code ein. Warte, bis die Kopplung erfolgreich abgeschlossen ist.
6. Kehre zu Porter zurück und tippe unter **Per Debugging über WLAN starten** auf **Starten**.
7. Prüfe, ob Porter **Porter läuft** anzeigt.

Wenn Porter stoppt, bleiben die Debugging-Einstellungen von Android aktiviert. Du kannst sie in den Entwickleroptionen ausschalten, wenn du keinen Debugging-Zugriff mehr brauchst. Damit Porter USB-Debugging jedes Mal ausschaltet, wenn du Porter stoppst, aktiviere unter **Einstellungen**, **Startverhalten** den Schalter **USB-Debugging beim Stoppen ausschalten**. Er wirkt bei **Porter stoppen**, bei der [STOP-Aktion](#start-and-stop-from-other-apps) und wenn Porter sich nach einem Start beim Hochfahren selbst beendet, und nur, wenn Porter über ADB gestartet wurde. Dadurch werden Computer und Apps getrennt, die ADB nutzen, und alles, was über ADB gestartet wurde, wird beendet. Porter lässt USB-Debugging eingeschaltet, solange der originale Shizuku-Dienst läuft und über ADB gestartet wurde. **Beim Systemstart starten**, der Watchdog und [Automatisierungsstarts](#start-and-stop-from-other-apps) können Debugging wieder einschalten, wenn sie versuchen, Porter ohne Root zu starten. Damit Debugging ausgeschaltet bleibt, schalte unter **Einstellungen**, **Startverhalten** die Optionen **Beim Systemstart starten** und **Watchdog** aus und deaktiviere Automatisierungen, die Porter starten. Damit Porter Debugging über WLAN jedes Mal ausschaltet, nachdem es darüber gestartet ist, aktiviere unter **Einstellungen**, **Startverhalten** den Schalter **Debugging über WLAN ausschalten**. Dadurch werden Computer und Apps getrennt, die Debugging über WLAN nutzen, und Android fragt beim nächsten Start, auch bei automatischen Neustarts, eventuell erneut, ob das Netzwerk zugelassen werden soll.
{: #keep-debugging-off }

**ADB bis zum Neustart auf TCP lassen** (Einstellungen, Startverhalten) ermöglicht es Porter, bis zum nächsten Neustart des Geräts ohne WLAN neu zu starten. Nach einem Start über Debugging über WLAN schaltet Porter ADB standardmäßig auf TCP-Port 5555 um. Dadurch wird ADB neu gestartet: Verbundene Computer und Apps werden getrennt, und alles, was sie über ADB gestartet haben, wird beendet. Porter nennt, was die Umschaltung beendet hat, in der Startausgabe oder, bei einem Start im Hintergrund, in einer Benachrichtigung. Porter überspringt die Umschaltung, solange der originale Shizuku-Dienst läuft und über ADB gestartet wurde; ein mit Root gestartetes Shizuku läuft weiter. Bis zum Neustart bleibt ADB auf diesen Port eingestellt und lauscht, solange USB-Debugging an ist, unverschlüsselt auf ihm in jedem Netzwerk, mit dem sich das Gerät verbindet; Verbindungen müssen weiterhin autorisiert werden. Mit **USB-Debugging beim Stoppen ausschalten** ist der Port geschlossen, solange Porter gestoppt ist, und öffnet sich wieder, wenn der nächste Start USB-Debugging wieder einschaltet. Wähle unter **Port** in den **Status und Details** der Einstellung **Zufällig**, damit jede Umschaltung einen neuen Port verwendet, den Netzwerkscanner seltener finden, oder **Eigener** für einen festen Port deiner Wahl (1024 bis 65535). Wenn du die Einstellung ausschaltest, bietet Porter an, den Port sofort zu schließen, wodurch Porter stoppt. Zum Schließen muss ADB erreichbar sein: Wenn USB-Debugging aus ist, schalte es ein und versuche es erneut, oder starte das Gerät neu. Falls Android „USB-Debugging zulassen?“ fragt, erlaube es. Falls Android erneut fragt, ob Debugging über WLAN in diesem Netzwerk zugelassen werden soll, läuft Porter mit beiden Antworten weiter. **Porter nach dem Start beim Hochfahren beenden** unter **Status und Details** setzt **Beim Systemstart starten** voraus: Porter stoppt direkt nach einem Start beim Hochfahren wieder, wenn dieser über ADB auf TCP lief, sodass Automatisierungs-Apps Porter später bis zum nächsten Neustart ohne WLAN starten können. Porter läuft weiter, wenn dieser Start stattdessen über Debugging über WLAN lief, zum Beispiel weil die Umschaltung übersprungen wurde, oder wenn eine Automatisierungs-App Porter bereits angefordert hat.
{: #keep-adb-on-tcp-until-reboot }

Wie du diese Einstellungen für ein Ziel kombinierst, etwa für Neustarts ohne WLAN oder damit Debugging ausgeschaltet bleibt, zeigen die [Einrichtungsbeispiele](/setup-examples).

Die Kopplung ist normalerweise nur einmal nötig. Den Dienst zu starten ist ein eigener Schritt, den du nach einem Neustart des Geräts wiederholen musst. Falls Android die Kopplung vergisst, führe die Schritte erneut aus. Standardmäßig widerruft Android Debugging-Autorisierungen, die 7 Tage lang nicht genutzt wurden. Falls du Porter manchmal länger nicht startest, aktiviere in den Entwickleroptionen **Disable adb authorization timeout**. Dadurch laufen alle gespeicherten Debugging-Autorisierungen nicht mehr automatisch ab, nicht nur die von Porter. Computer und Apps, die du früher autorisiert hast, bleiben also auch ungenutzt autorisiert.
{: #authorization-timeout }

Wenn du unter **Einstellungen**, **Startverhalten**, **Kopplungsmethode** die Option **Dialog in der App** ausgewählt hast, warte im Dialog auf die Erkennung des Kopplungsdienstes und gib den Code dort ein. Falls nach einem Port gefragt wird, verwende den Kopplungsport aus Androids Kopplungscode-Dialog. Er unterscheidet sich vom Verbindungsport auf der Hauptseite für drahtloses Debugging.

### Android TV
{: #android-tv }

Wähle auf einem Fernseher mit drahtlosem Debugging in Porter **Kopplung** und folge den Anweisungen zum Aktivieren des Bedienungshilfedienstes für die Kopplung. Öffne innerhalb einer Minute die **Entwickleroptionen**, **Debugging über WLAN** und anschließend **Gerät über einen Kopplungscode koppeln**. Lass diesen Dialog geöffnet, während Porter den Code liest und die Kopplung abschließt.

Porter zeigt das Ergebnis an und schaltet seinen Bedienungshilfedienst für die Kopplung aus. Wähle nach erfolgreicher Kopplung **Starten** oder nach einem Fehler beziehungsweise einer Zeitüberschreitung **Erneut versuchen**. Öffnet sich Porter nicht automatisch, öffne die App, um das Ergebnis zu sehen. Bei Installationsschaltflächen, die sich nicht mit der Fernbedienung auswählen lassen, helfen die Hinweise zu [Installationswarnungen auf dem Fernseher](/troubleshooting#a-tv-installation-warning-cannot-be-selected-with-the-remote).

## Mit einem Computer
{: #with-a-computer }

1. Installiere Googles [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) auf deinem Computer.
2. Aktiviere auf dem Android-Gerät die Entwickleroptionen und **USB-Debugging**.
3. Verbinde das Gerät mit einem USB-Datenkabel. Entsperre es und bestätige die Debugging-Verbindung. Erlaube den Zugriff nur Computern, denen du vertraust.
4. Öffne auf dem Computer ein Terminal im Platform-Tools-Ordner und führe `adb devices` aus. In Windows PowerShell verwende `./adb.exe devices`; unter macOS oder Linux `./adb devices`, falls ADB nicht im PATH liegt.
5. Tippe in Porter im Abschnitt zum Starten über einen Computer auf **Befehl anzeigen**. Führe genau diesen Befehl auf deinem Computer aus. Passe bei Bedarf den Aufruf von `adb` wie im vorigen Schritt an.
6. Prüfe, ob Porter **Porter läuft** anzeigt. Danach kannst du das USB-Kabel trennen.

Sind mehrere Geräte verbunden, füge direkt nach `adb` den Zusatz `-s DEVICE_SERIAL` ein. Verwende die Seriennummer, die `adb devices` für das Gerät mit Porter anzeigt.

Lass dir nach einem Update oder einer Neuinstallation von Porter einen neuen Befehl anzeigen. Der darin enthaltene Pfad kann sich ändern. Verwende keinen Startbefehl aus Shizuku oder einer anderen Installation.

## Root
{: #root }

Diese Methode ist für Geräte gedacht, auf denen Root-Zugriff bereits funktioniert. Durch die Installation von Porter wird dein Gerät nicht gerootet.

1. Öffne Porter und starte den Dienst im Abschnitt für gerootete Geräte.
2. Bestätige Porters Anfrage in deiner Root-Verwaltung.
3. Prüfe, ob Porter **Porter läuft** und als Startmodus Root anzeigt.

Stoppe den laufenden Porter-Dienst, bevor du zwischen Root und Debugging-Zugriff wechselst.

## Einer App Zugriff erlauben
{: #allow-an-app }

Öffne die gewünschte App, aktiviere dort die Unterstützung für Porter oder Shizuku und bestätige Porters Zugriffsanfrage. Erlaube den Zugriff nur Apps, denen du vertraust: Sie können Aufgaben mit Porters Debugging- oder Root-Rechten ausführen.

Um den Zugriff zu entziehen, öffne in Porter **Anwendungen** und schalte die Berechtigung für die betreffende App aus. Porter und Shizuku verwalten ihre Freigaben getrennt.

Um den Zugriff für alle Apps zu pausieren, schalte oben auf diesem Bildschirm **App-Zugriff erlauben** aus. Die einzelnen Freigaben bleiben gespeichert. Schalte die Option wieder ein, um den Zugriff fortzusetzen. Bereits gestartete Shell-Befehle können während der Pause weiterlaufen.

Falls die App eine Dienstauswahl hat, wähle dort Porter. Folge den Anweisungen der jeweiligen App. Wenn ein Wechsel einen Neustart der App erfordert, nutze **Beenden erzwingen** in den Android-App-Einstellungen und öffne die App erneut.

## Porter stoppen
{: #stop-porter }

Tippe auf der Startseite auf **Porter läuft** und dann auf **Porter stoppen**. Verbundene Apps verlieren den Zugriff, bis du Porter erneut startest.

## Von anderen Apps aus starten und stoppen
{: #start-and-stop-from-other-apps }

Automatisierungs-Apps können Porter mit einem Broadcast starten und stoppen. Öffne in Porter **Einstellungen**, **Porter mit Automatisierungs-Apps steuern**, um die benötigten Werte zu sehen:

- Aktion: `eu.darken.porter.START` oder `eu.darken.porter.STOP`
- Paket: `eu.darken.porter`
- Ziel: Broadcast Receiver
- Extra: ein String namens `auth`, der das in Porter angezeigte Token enthält

Zum Beispiel von einem Computer aus:

```sh
adb shell am broadcast -a eu.darken.porter.START -p eu.darken.porter --es auth YOUR_TOKEN
```

Porter ignoriert Broadcasts ohne das richtige Token. Ein falsches Token löst eine Benachrichtigung aus; ein Broadcast ohne das Extra `auth` oder mit einem leeren wird ohne Benachrichtigung ignoriert. Jede App, die das Token kennt, kann Porter starten oder stoppen. Halte es daher geheim. **Token neu generieren?** ersetzt es; passe danach deine Automatisierungen an.

Ein Start auf diesem Weg funktioniert wie **Beim Systemstart starten** unter **Einstellungen**, **Startverhalten**: mit Root, wenn du Porter zuletzt mit Root gestartet hast, sonst über Debugging-Zugriff. Akzeptiert das Gerät bereits ADB über einen TCP-Port, etwa nachdem [**ADB bis zum Neustart auf TCP lassen**](#wireless-debugging) ADB umgeschaltet hat, verwendet Porter diesen Port; dafür ist kein WLAN nötig, und es funktioniert auch vor Android 11, einschließlich älterer Android-TV-Geräte. Andernfalls brauchst du Android 11 oder neuer und WLAN, und Porter muss über drahtloses Debugging gekoppelt sein, auch wenn du Porter sonst über einen Computer startest. Starte Porter einmal selbst erfolgreich, bevor du dich auf Automatisierung verlässt. In einem sekundären Android-Nutzer bewirken Automatisierungsstarts nichts.

## Porter aktualisieren
{: #update-porter }

Installiere die neuere APK über die vorhandene App und starte Porter erneut. Falls du Porter Compatibility verwendest, aktualisiere auch diese App aus derselben Veröffentlichung. Android verlangt für Updates passende Signaturen. Wenn die Installation scheitert, findest du Hilfe unter [Installationsprobleme](/troubleshooting#android-wont-install-an-apk).
