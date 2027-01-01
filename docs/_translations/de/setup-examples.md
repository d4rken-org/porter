---
title: Einrichtungsbeispiele
lang: de
translation_key: setup-examples
language_name: Deutsch
description: Schritt-für-Schritt-Beispiele, die Porters Starteinstellungen für häufige Ziele kombinieren.
---
# Einrichtungsbeispiele
{: #setup-examples }

Jede Einrichtung unten setzt ein funktionierendes Porter voraus: installiert und einmal erfolgreich gestartet. Falls du das noch nicht getan hast, folge zuerst [Installieren und starten](/setup). Automatische Starts funktionieren nur im Hauptnutzer des Geräts. Sie verwenden Root, wenn du Porter zuletzt mit Root gestartet hast. Andernfalls muss Porter, sofern das Gerät nicht bereits so konfiguriert ist, dass ADB einen TCP-Port verwendet, [über drahtloses Debugging gekoppelt](/setup#wireless-debugging) sein, auch wenn du Porter sonst über einen Computer startest.

| Ich möchte, dass Porter … | Einrichtung |
| --- | --- |
| immer läuft, auch nach einem Neustart | [Immer aktiv](#always-running) |
| wieder startet, wenn ich nicht im WLAN bin | [Neustarts ohne WLAN](#restarts-without-wi-fi) |
| nur läuft, solange eine App oder Automatisierung es braucht | [Start bei Bedarf](#started-on-demand) |
| so wenig Debugging-Zugriff wie möglich offen lässt | [Debugging aus, wenn es nicht gebraucht wird](#debugging-off-when-not-needed) |
| nach einem Neustart ganz ohne WLAN startet | [Kein WLAN nach einem Neustart](#no-wi-fi-after-a-restart) |

## Immer aktiv
{: #always-running }

Porter startet, nachdem das Gerät neu gestartet wurde, und startet erneut, wenn es unerwartet stoppt.

Funktioniert mit: Root oder Debugging über WLAN unter Android 11 oder neuer (Android TV: 13 oder neuer) mit WLAN nach einem Neustart. Ältere Android-TV-Geräte können diese Einrichtung ebenfalls nutzen, wenn sie ADB über TCP bereits akzeptieren.

1. Schalte unter **Einstellungen**, **Startverhalten** die Optionen **Beim Systemstart starten** und **Watchdog** ein. Falls du **ADB bis zum Neustart auf TCP lassen** verwendest, öffne dort **Status und Details** und stelle sicher, dass **Porter nach dem Start beim Hochfahren beenden** ausgeschaltet ist.
2. Falls Porter **Hintergrundbetrieb** oder **Hintergrundwarnungen** unter **Einstellungen**, **Startverhalten** anzeigt, tippe darauf und folge den Schritten. Ohne sie kann Android Porter im Hintergrund stoppen, und Porter kann dir nicht mitteilen, wenn ein Start fehlschlägt.
3. Falls Porter ohne Root womöglich länger als 7 Tage nicht gestartet wird, aktiviere in den Entwickleroptionen **Disable adb authorization timeout**; sonst vergisst Android die Kopplung. Dadurch bleiben auch alle Computer und Apps, die du früher autorisiert hast, autorisiert, solange sie ungenutzt sind. [Mehr zum Ablauf von Autorisierungen](/setup#authorization-timeout).

Ohne Root brauchen automatische Starts WLAN, es sei denn, ADB ist bereits für einen TCP-Port konfiguriert. Für Debugging über WLAN wartet Porter auf ein Netzwerk, das Android nicht als kostenpflichtig einstuft. Unter Android 11 und 12 fragt Android nach jedem Neustart erneut, ob du das WLAN zulassen möchtest; tippe auf **Zulassen**, wenn die Abfrage erscheint. Damit Porter im Laufe des Tages auch ohne WLAN neu starten kann, ergänze [Neustarts ohne WLAN](#restarts-without-wi-fi).

## Neustarts ohne WLAN
{: #restarts-without-wi-fi }

Starte Porter nach jedem Neustart einmal über drahtloses Debugging mit WLAN. Porter versucht dann, ADB auf TCP umzuschalten. Sobald die Umschaltung gelingt, können der Watchdog und Automatisierungs-Apps Porter bis zum nächsten Neustart ohne jedes Netzwerk erneut starten.

Funktioniert mit: Android 11 oder neuer; auf Android TV Android 13 oder neuer.

1. Schalte unter **Einstellungen**, **Startverhalten** die Option **ADB bis zum Neustart auf TCP lassen** ein und bestätige.
2. Optional: Öffne vor dem Start von Porter **Status und Details** und wähle unter **Port** die Option **Zufällig**. Jede Umschaltung wählt dann einen neuen Port, den Netzwerkscanner seltener finden. Eine Änderung dieser Auswahl verlegt einen bereits offenen Port nicht.
3. Starte Porter nach dem Aktivieren der Einstellung über drahtloses Debugging. Wenn Porter bereits läuft und ADB noch nicht auf TCP ist, stoppe Porter und starte es erneut. Erledige das nach jedem Neustart des Geräts selbst oder überlasse es **Beim Systemstart starten**. Ein Start über einen Computer oder mit Root schaltet ADB nicht auf TCP um.
4. Öffne **Status und Details** und prüfe, ob ADB für einen TCP-Port konfiguriert ist. Porter überspringt die Umschaltung, solange der originale Shizuku-Dienst läuft und über ADB gestartet wurde.

Bis zum nächsten Neustart bleibt ADB für diesen Port konfiguriert. Solange USB-Debugging an ist, nimmt ADB darauf Verbindungen aus jedem Netzwerk an, mit dem sich das Gerät verbindet, unverschlüsselt und auch, während Porter gestoppt ist. Mit **USB-Debugging beim Stoppen ausschalten** versucht Porter, USB-Debugging auszuschalten, wenn du Porter stoppst. Der Port schließt sich, wenn USB-Debugging ausgeschaltet wird, und öffnet sich wieder, wenn USB-Debugging wieder eingeschaltet wird. Computer, die du zuvor nicht zugelassen hast, brauchen weiterhin deine Bestätigung auf dem Gerät. Jede Umschaltung startet ADB neu. Dadurch werden Computer getrennt, und alles andere, was über ADB gestartet wurde, wird beendet. Verwende das nur, wenn du den Netzwerken vertraust, mit denen du dich verbindest. Um die TCP-Konfiguration vor dem nächsten Neustart zu entfernen, schalte **ADB bis zum Neustart auf TCP lassen** aus und wähle **Jetzt schließen**. Dadurch wird ADB neu gestartet, was Porter und alles andere beendet, was über ADB gestartet wurde. Prüfe, ob Porter den Port als geschlossen meldet. Wenn Porter ADB nicht erreichen kann, weil USB-Debugging aus ist, schalte USB-Debugging ein und versuche es erneut, oder starte das Gerät neu. Wenn du USB-Debugging wieder einschaltest, öffnet sich der Port vorübergehend wieder. [Mehr dazu, ADB auf TCP zu lassen](/setup#keep-adb-on-tcp-until-reboot).

## Start bei Bedarf
{: #started-on-demand }

Eine Automatisierungs-App oder eine App, die das unterstützt, startet den Porter-Dienst, wenn sie ADB-Zugriff braucht, und stoppt ihn danach. Sobald ADB auf TCP ist, funktioniert das auch ohne WLAN.

Funktioniert mit: Android 11 oder neuer mit WLAN beim Start des Geräts; auf Android TV Android 13 oder neuer.

1. Richte [Neustarts ohne WLAN](#restarts-without-wi-fi) mit eingeschaltetem **Beim Systemstart starten** ein. **Watchdog** kannst du ausgeschaltet lassen.
2. Schalte in **ADB bis zum Neustart auf TCP lassen**, **Status und Details** die Option **Porter nach dem Start beim Hochfahren beenden** ein.
3. Öffne **Einstellungen**, **Porter mit Automatisierungs-Apps steuern** und gib das Token in deiner Automatisierungs-App oder in der App ein, die Porter startet. [Details zum Broadcast](/setup#start-and-stop-from-other-apps).
4. Optional: Schalte unter **Einstellungen**, **Startverhalten** die Option **USB-Debugging beim Stoppen ausschalten** ein. Wenn eine App Porter stoppt oder Porter sich nach einem Start beim Hochfahren selbst beendet, versucht Porter, USB-Debugging auszuschalten. Dadurch schließt sich der TCP-Port, bis USB-Debugging wieder eingeschaltet wird. Außerdem werden Computer und Apps getrennt, die ADB nutzen, und alles andere, was über ADB gestartet wurde, wird beendet.

Nach einem Neustart startet Porter automatisch und stoppt wieder, wenn dieser Start über ADB auf TCP lief. Porter läuft weiter, wenn es stattdessen über drahtloses Debugging gestartet ist oder wenn eine Automatisierungs-App es bereits zum Start aufgefordert hat. Ohne Schritt 4 schließt das Stoppen von Porter den TCP-Port nicht; er bleibt bis zum nächsten Neustart offen, sofern du ihn nicht vorher schließt. Mit Schritt 4 schaltet ein Start ohne Root USB-Debugging wieder ein, wenn Porter diese Einstellung noch ändern kann. Andernfalls schalte es in den Entwickleroptionen ein und starte Porter einmal selbst. Jede App, die das Token kennt, kann Porter starten und stoppen. Gib es daher nur in Apps ein, denen du vertraust.

## Debugging aus, wenn es nicht gebraucht wird
{: #debugging-off-when-not-needed }

Porter schaltet Debugging über WLAN aus, nachdem es darüber gestartet ist, und versucht, USB-Debugging auszuschalten, wenn du Porter stoppst. Das Einschalten dieser Einstellungen ändert nichts an einem laufenden Porter; sie gelten ab dem nächsten Start oder Stopp.

Funktioniert mit: Android 11 oder neuer; auf Android TV Android 13 oder neuer. Schritt 2 funktioniert auch auf älteren Smartphones.

1. Schalte unter **Einstellungen**, **Startverhalten** die Option **Debugging über WLAN ausschalten** ein.
2. Schalte **USB-Debugging beim Stoppen ausschalten** ein. Die Option wirkt, wenn du Porter stoppst, wenn eine Automatisierungs-App Porter stoppt und wenn Porter sich nach einem Start beim Hochfahren selbst beendet, aber nur, wenn Porter über ADB gestartet wurde. Nach einem Start mit Root lässt sie USB-Debugging unverändert. Sie lässt USB-Debugging außerdem eingeschaltet, solange der über ADB gestartete originale Shizuku-Dienst läuft, wenn Porter nicht prüfen kann, was über ADB läuft, oder wenn bereits ein weiterer Start wartet.
3. Optional: Richte zusätzlich [Neustarts ohne WLAN](#restarts-without-wi-fi) ein. Sobald Porter ADB auf TCP umgeschaltet hat, können spätere Starts diesen Port nutzen, ohne Debugging über WLAN wieder einzuschalten. Bis zum nächsten Neustart lauscht ADB auf diesem Port unverschlüsselt in jedem Netzwerk, mit dem sich das Gerät verbindet, solange USB-Debugging an ist. Wenn Schritt 2 USB-Debugging ausschaltet, schließt sich der Port, bis USB-Debugging wieder eingeschaltet wird. Falls Android erneut fragt, ob Debugging über WLAN in diesem Netzwerk zugelassen werden soll, nachdem Porter auf TCP läuft, tippe auf **Abbrechen**; Porter läuft weiter.

Wenn Debugging über WLAN ausgeschaltet wird, werden Computer und Apps getrennt, die es nutzen. Wenn USB-Debugging ausgeschaltet wird, werden Computer und Apps getrennt, die ADB nutzen, und alles, was über ADB gestartet wurde, wird beendet. Ohne Root können **Beim Systemstart starten**, der Watchdog und Automatisierungsstarts USB-Debugging wieder einschalten. Wenn ADB nicht bereits für einen TCP-Port konfiguriert ist, können sie auch Debugging über WLAN wieder einschalten. Android fragt dann eventuell erneut, ob du das Netzwerk zulassen möchtest. USB-Debugging bleibt an, solange Porter über Debugging-Zugriff läuft, weil Porter es braucht.

Damit Debugging vollständig ausgeschaltet bleibt, schalte **Beim Systemstart starten** und **Watchdog** aus, deaktiviere Automatisierungen, die Porter starten, und stoppe Porter. Ist Debugging danach noch an, zum Beispiel ohne Schritt 2 oder nach einem Start mit Root, schalte es in den Entwickleroptionen aus. [Mehr zu den Debugging-Einstellungen](/setup#keep-debugging-off).

## Kein WLAN nach einem Neustart
{: #no-wi-fi-after-a-restart }

Mit Root startet Porter nach einem Neustart, ohne auf WLAN zu warten: Starte Porter einmal mit Root und schalte dann **Beim Systemstart starten** ein.

Ohne Root braucht der automatische Start nach einem Neustart WLAN, es sei denn, das Gerät akzeptiert ADB bereits über einen TCP-Port. Android schließt den temporären Port, den **ADB bis zum Neustart auf TCP lassen** geöffnet hat, wenn das Gerät neu startet. Du kannst Porter trotzdem ohne WLAN manuell über einen Computer per USB starten; siehe [Mit einem Computer](/setup#with-a-computer).
