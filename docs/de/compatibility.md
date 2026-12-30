---
title: Kompatibilität
description: "Welche AirPods- und Beats-Modelle CAPod erkennt und was jede Funktion von deinen Kopfhörern und deinem Smartphone braucht."
permalink: /de/compatibility
lang: de
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# Kompatibilität
{: #compatibility }

Ob eine Funktion funktioniert, hängt von mehr als dem Modell ab. CAPod bekommt seine Informationen auf drei Wegen, und jeder braucht etwas mehr als der vorherige.

## Akku und Status
{: #battery-and-status }

AirPods und Beats senden ihren Status an jedes Smartphone in der Nähe. Je nach Modell gehören dazu Akkustände, Ladezustand, der Deckel des Case und ob die Pods im Ohr sind. CAPod liest diese Signale bei allen unten aufgeführten Modellen. Sie müssen nicht mit deinem Smartphone gekoppelt sein, aber CAPod aktualisiert nur, während die App geöffnet ist, es sei denn, dein Profil hat ein [gekoppeltes Gerät](/de/setup#background).

Das öffentliche Signal enthält den Akkustand in 10-%-Schritten. Mit den [Schlüsseln](/de/airpod-keys) deiner AirPods entschlüsselt CAPod den privaten Teil und zeigt genaue Prozentwerte. Eine [direkte Verbindung](#airpods-settings) liefert ebenfalls genaue Prozentwerte.

## Hintergrundfunktionen
{: #background-features }

Automatisches Abspielen und Pausieren, Popups, automatisches Verbinden, die Benachrichtigung bei vollem Akku und die Erinnerung an den Akku des Case brauchen Kopfhörer, die mit deinem Smartphone gekoppelt und in deinem Profil als **Gekoppeltes Gerät** festgelegt sind. Siehe [Einrichtung](/de/setup#profile).

Die Ohrerkennung hängt von den Kopfhörern ab. Manche AirPods melden den Im-Ohr-Status nur für den Pod, der als Mikrofon dient. Der **Ein-Pod-Modus** in den Geräteeinstellungen lässt automatisches Abspielen und Pausieren auf einen einzelnen Pod reagieren.

## AirPods-Einstellungen
{: #airpods-settings }

Um Geräuschkontrolle, Tastensteuerung und andere Einstellungen zu ändern, braucht es eine direkte Bluetooth-Verbindung zu den AirPods. Android unterstützt diese Verbindung erst seit einer Korrektur, die Google im März 2026 ausgeliefert hat:

- Android 17 und darauf basierende ROMs sollten funktionieren.
- Unter Android 16 hängt es vom Update des Herstellers ab. Pixel-Smartphones haben es mit dem Update vom April 2026 erhalten.
- Ältere Versionen haben es nicht.

Fehlt es deinem Smartphone, zeigen die **Geräteeinstellungen** **Erweiterte Einstellungen nicht verfügbar**. Akku, Popups, Widgets sowie automatisches Abspielen und Pausieren funktionieren trotzdem. Der [Kompatibilitäts-Tracker](https://github.com/d4rken-org/capod/issues/538) sammelt, welche Smartphones und ROMs funktionieren; du kannst deins dort ergänzen.

CAPod zeigt nur die Einstellungen, die dein Modell unterstützt. AirPods Pro 2 und 3 haben die meisten. Der Equalizer braucht eine aktuelle AirPods-Firmware. Firmware-Updates sind auf Android nicht verfügbar, installiere sie über ein iPhone, iPad oder einen Mac.

Mit einer direkten Verbindung liest CAPod auch die Schlüssel der AirPods aus und speichert sie im Profil, sodass du sie nicht selbst extrahieren musst.

## Unterstützte Modelle
{: #models }

Wähle das Modell unter **Gerätemodell** in deinem Profil.

**AirPods:** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro:** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max:** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats:** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

Fehlt dein Modell, oder zeigt CAPod es als unbekannt an? [Kontaktiere den Entwickler](/de/bugs#contact) mit dem Modellnamen. Neue Modelle lassen sich meist hinzufügen, sobald es ein paar Daten von ihnen gibt.

## Klone
{: #clones }

Manche Klone senden dieselben Daten wie echte AirPods. CAPod führt sie als Modelle, die auf ein Fragezeichen enden, zum Beispiel **AirPods Pro?**. Ob ein Klon funktioniert, lässt sich vorher nicht sagen; viele günstige senden nichts, was CAPod lesen kann.

CAPod kann nicht erkennen, ob AirPods echt sind. Ein Klon, der genau dieselben Daten sendet, sieht genauso aus.
