---
title: Häufige Fragen und Fehlerbehebung
description: "Antworten zu CAPods Geräteerkennung, Akkuanzeige, Überwachung im Hintergrund, Popups, Geräteeinstellungen und Pro."
permalink: /de/faq
lang: de
translation_key: faq
source_hash: 8148c24196277402
---
# Häufige Fragen und Fehlerbehebung
{: #faq--troubleshooting }

## CAPod erkennt meine AirPods nicht
{: #not-detected }

1. Prüfe, ob das **Gerätemodell** in deinem Profil auf **Automatisch erkennen** steht oder genau deinem Modell entspricht. Bei einem bestimmten Modell ignoriert CAPod Signale anderer Modelle.
2. Suche auf dem Dashboard nach **Nicht zugeordnete Geräte** und tippe auf **Anzeigen**. Erscheinen deine AirPods dort, passt das Profil nicht zu ihnen. Siehst du die Karte nicht, deaktiviere **Nicht zugeordnete Geräte ausblenden** in den allgemeinen Einstellungen.
3. Öffne das Case mit den AirPods darin in der Nähe des Smartphones.
4. Starte die **Fehlerbehebung** über **Einstellungen**, **Unterstützung**. Sie probiert die Kompatibilitätsoptionen nacheinander aus, behält die Kombination, die funktioniert, und kann für ein gefundenes Gerät ein Profil anlegen.
5. Starte das Smartphone neu. Bluetooth braucht manchmal einen Neustart.

Wenn gar nichts erscheint, nicht einmal als nicht zugeordnetes Gerät, sind die Kopfhörer vielleicht ein Klon, der keine kompatiblen Daten sendet, oder das Bluetooth des Smartphones ist unzuverlässig. Custom ROMs sind eine häufige Ursache. [Kontaktiere den Entwickler](/de/bugs#contact) mit den Modellen deines Smartphones und deiner Kopfhörer.

## Meine AirPods werden eine Weile erkannt und verschwinden dann
{: #detection-stops }

Wenn es direkt nach einem Neustart funktioniert und dann aufhört, liegt es meist am Bluetooth des Smartphones. Starte die **Fehlerbehebung** oder probiere die **Kompatibilitätsoptionen** in den allgemeinen Einstellungen selbst aus.

Wenn es nur aufhört, während CAPod im Hintergrund ist, prüfe zuerst, ob dein Profil ein **Gekoppeltes Gerät** hat. Ohne eines aktualisiert CAPod nur, während die App geöffnet ist. Siehe [Überwachung im Hintergrund](/de/setup#background). Ist ein gekoppeltes Gerät festgelegt und CAPod hört trotzdem auf, beendet Android oder der Hersteller die App. Nimm CAPod von der Akkuoptimierung aus und sieh auf [dontkillmyapp.com](https://dontkillmyapp.com) nach deinem Smartphone.

## Warum ändert sich der Akkustand nur in 10-%-Schritten?
{: #ten-percent-steps }

Mehr enthält das öffentliche Signal nicht. CAPod zeigt genaue Prozentwerte, solange es eine [direkte Verbindung](/de/compatibility#airpods-settings) zu den AirPods hat oder wenn die [Schlüssel](/de/airpod-keys) deiner AirPods im Profil hinterlegt sind.

## Der Akkustand des Case aktualisiert sich nicht
{: #case-battery }

Das Case meldet seinen Akkustand über die AirPods, die darin liegen. Lege mindestens einen AirPod ins Case und öffne den Deckel in der Nähe des Smartphones, um einen neuen Wert zu bekommen. Bis dahin zeigt CAPod den zuletzt empfangenen Wert.

## CAPod zeigt die AirPods von jemand anderem
{: #wrong-device }

Ohne Schlüssel ordnet CAPod Geräte nach Modell und Signalstärke zu, daher kann ein anderes Paar desselben Modells in der Nähe für deins gehalten werden. Trage die [Schlüssel](/de/airpod-keys) ins Profil ein, damit CAPod deine AirPods eindeutig erkennt, oder erhöhe die **Minimale Signalqualität** im Profil.

## Warum braucht CAPod Standortzugriff?
{: #location }

Nur unter Android 11 und älter, wo Android Bluetooth-Scanergebnisse nur an Apps mit Standortzugriff weitergibt. CAPod nutzt und speichert deinen Standort nicht. Ab Android 12 verwendet es stattdessen die Berechtigung **Bluetooth Suche** und braucht keinen Standortzugriff. Siehe [Berechtigungen](/de/setup#permissions).

## Warum gibt es eine dauerhafte Benachrichtigung?
{: #notification }

Android verlangt eine, solange eine App im Hintergrund läuft. Wie lange CAPod läuft, hängt von deinem Profil ab, und mit **Zusätzliche Benachrichtigung** kannst du die Benachrichtigung ausblenden. Siehe [Überwachung im Hintergrund](/de/setup#background).

## Samsung meldet, dass CAPod viel Akku verbraucht
{: #samsung-battery }

Samsungs Gerätewartung markiert jede App mit einem Hintergrunddienst, egal wie viel sie tatsächlich verbraucht. Prüfe den echten Verbrauch in Android unter **Einstellungen**, **Akku**. Verbraucht CAPod viel, deaktiviere **Automatisch verbinden** in den Geräteeinstellungen des Profils. CAPod läuft dann nur, solange deine AirPods verbunden sind.

## Automatisches Pausieren ist langsam oder funktioniert nur bei einem AirPod
{: #autopause }

Ohne die [direkte Verbindung](/de/compatibility#airpods-settings) ist CAPod auf Signale angewiesen, und viele Smartphones sammeln Signale und liefern sie gebündelt aus. Wenn du **Hardware-Batching deaktivieren** in den Kompatibilitätsoptionen aktivierst, liefert Android sie sofort aus, bei etwas höherem Akkuverbrauch.

Manche AirPods melden den Im-Ohr-Status nur für den Pod, der als Mikrofon dient. Wenn das Pausieren nur bei einem bestimmten Pod funktioniert, ist das der Grund. Der **Ein-Pod-Modus** in den Geräteeinstellungen lässt automatisches Abspielen und Pausieren auf einen einzelnen Pod reagieren.

## Das Popup erscheint nicht
{: #popup }

- Aktiviere **Hüllen popup anzeigen** oder **Verbindungs-Popup anzeigen** in den **Geräteeinstellungen** des Geräts. Beide sind standardmäßig aus und benötigen Pro.
- Popups werden nicht angezeigt, während CAPod selbst geöffnet ist.
- CAPod braucht die Berechtigung **Systemwarnungsfenster** (*Über anderen Apps einblenden*).
- Das Profil braucht ein [gekoppeltes Gerät](/de/setup#background), damit CAPod im Hintergrund läuft.

Schließe das Popup mit **Schließen**, durch Tippen außerhalb oder durch Wischen nach unten.

## Die Geräteeinstellungen zeigen „Erweiterte Einstellungen nicht verfügbar“
{: #advanced-settings-unavailable }

Das Bluetooth deines Smartphones unterstützt die direkte Verbindung nicht, die diese Einstellungen brauchen. Ein Systemupdate deines Herstellers kann sie nachrüsten. Siehe [AirPods-Einstellungen](/de/compatibility#airpods-settings).

Wenn die Einstellungen fehlen, obwohl dein Smartphone sie unterstützt, prüfe, ob die AirPods in Androids Bluetooth-Einstellungen verbunden und im Profil als **Gekoppeltes Gerät** festgelegt sind, und warte nach dem Öffnen des Case ein paar Sekunden.

## Kann CAPod meine AirPods verbinden?
{: #connect }

Die Kopplung erfolgt in Androids Bluetooth-Einstellungen. Sobald die AirPods gekoppelt sind, bittet **Automatisch verbinden** in den Geräteeinstellungen Android, sie zu verbinden, wenn sie in der Nähe sind. Android 12 und neuer schränken das ein, daher funktioniert es eventuell nicht auf jedem Smartphone.

## Was enthält Pro?
{: #pro }

Kostenlos: Akkustand, Ladezustand und Im-Ohr-Status, automatisches Verbinden, Umschalten der Geräuschkontrollmodi, Gesprächserkennung, die Akku-Benachrichtigung und das Symbol in der Statusleiste sowie ein Gerät auf dem Dashboard.

Pro schaltet frei:

- Case-Popup und Verbindungs-Popup
- Automatisches Abspielen, automatisches Pausieren und Musikstart beim Einsetzen
- Benachrichtigung bei vollem Akku und Erinnerung an den Akku des Case
- Akku-Widget, Widget für die Geräuschkontrolle und Schnelleinstellungs-Kachel
- Tastensteuerung, Signallautstärke, Mikrofonauswahl, den Zyklus beim langen Drücken und **Aus-Modus erlauben**
- Schlaferkennung und Aktionen der Gesprächserkennung
- Designs und Farben
- Mehr als ein Gerät auf dem Dashboard

Auf Google Play ist Pro ein Kauf oder ein Abo. Die FOSS-Version von GitHub, F-Droid und IzzyOnDroid schaltet Pro stattdessen über **Fördere Entwicklung** frei, zum Beispiel wenn Zahlungen über Google Play in deinem Land nicht möglich sind.

Pro kann keine Funktion zum Laufen bringen, die deine Kopfhörer oder dein Smartphone nicht unterstützen. Prüfe zuerst, ob die Erkennung mit der kostenlosen Version funktioniert. Du kannst über Google Play eine Erstattung beantragen; ob du sie bekommst, hängt von der [Erstattungsrichtlinie von Google Play](https://support.google.com/googleplay/answer/2479637) ab.

## Kann CAPod erkennen, ob AirPods echt sind?
{: #genuine }

Nein. Ein Klon, der dieselben Daten wie echte AirPods sendet, sieht identisch aus. Siehe [Klone](/de/compatibility#clones).
