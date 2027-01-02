---
title: Einrichtung und Berechtigungen
description: "CAPod installieren, die Bluetooth-Berechtigungen erteilen, ein Geräteprofil einrichten und festlegen, wie viel die App im Hintergrund läuft."
permalink: /de/setup
lang: de
translation_key: setup
source_hash: 05078be09210db30
---
# Einrichtung und Berechtigungen
{: #setup--permissions }

Kopple deine AirPods zuerst in Androids Bluetooth-Einstellungen mit deinem Smartphone. CAPod koppelt keine Geräte, sondern nutzt die Kopplung, die Android bereits hat.

Installiere CAPod über [Google Play, GitHub oder F-Droid](/de/#download), öffne die App und tippe auf **Fortfahren**. Das Dashboard zeigt dann für jede Berechtigung, die CAPod noch braucht, eine Karte.

## Berechtigungen
{: #permissions }

Tippe auf jeder Karte auf **Berechtigungen erteilen**. Welche Berechtigungen du siehst, hängt von deiner Android-Version und den Funktionen ab, die du aktivierst.

| Berechtigung | Android-Version | Wofür |
|---|---|---|
| **Bluetooth Suche** und **Bluetooth verbinden** (Android nennt sie *Geräte in der Nähe*) | 12 und neuer | Die Signale deiner AirPods empfangen und mit verbundenen AirPods kommunizieren. |
| **Zeige Benachrichtigungen** | 13 und neuer | Akku-Benachrichtigung und Erinnerungen. |
| **Bluetooth** und **Auf genauen Standort zugreifen** | 11 und älter | Android gibt Bluetooth-Scanergebnisse nur an Apps mit Standortzugriff weiter. CAPod nutzt deinen Standort nicht. |
| **Standort Zugriff im Hintergrund** | 10 und 11 | Nur wenn **Automatisch verbinden** aktiv ist, damit die Suche im Hintergrund weiterläuft. |
| **Batterie Optimierung deaktivieren** | alle | Nur wenn **Automatisch verbinden** aktiv ist, damit Android CAPod nicht beendet. |
| **Systemwarnungsfenster** (*Über anderen Apps einblenden*) | alle | Nur für Popups oder wenn ein Tastendruck den Sprachassistenten öffnen soll. |

Ab Android 12 teilt CAPod Android mit, dass es aus Bluetooth-Scans nie deinen Standort ableitet. Deshalb braucht es dort überhaupt keine Standortberechtigung.

## Geräteprofil einrichten
{: #profile }

Ein Profil sagt CAPod, welche Kopfhörer deine sind. Beim ersten Start legt CAPod ein leeres Profil namens **Meine Kopfhörer** an. Tippe auf dem Dashboard auf **Sind das deine AirPods?**, oder öffne **Einstellungen**, dann **Geräte**, oder tippe auf dem Dashboard auf **Geräte verwalten**, und bearbeite es:

1. **Gekoppeltes Gerät**: wähle deine AirPods aus der Liste der mit diesem Smartphone gekoppelten Geräte. AirPods und Beats stehen ganz oben. Fehlen deine, kopple sie zuerst in Androids Bluetooth-Einstellungen; die Liste enthält eine Verknüpfung dorthin. Ohne gekoppeltes Gerät kann CAPod den Akkustand nur anzeigen, während die App geöffnet ist. Siehe [Überwachung im Hintergrund](#background).
2. **Profilname**: ein beliebiger Name. Solange dort noch **Meine Kopfhörer** steht, übernimmt CAPod den Namen des gekoppelten Geräts.
3. **Gerätemodell**: mit **Automatisch erkennen** trägt CAPod es selbst ein, sobald es sich mit deinen AirPods verbindet. Klappt das auf deinem Smartphone nicht, wähle dein genaues Modell. Siehe [Kompatibilität](/de/compatibility#models).
4. **Minimale Signalqualität**: tippe darauf, um sie zu ändern. Geräte mit schwächerem Signal werden ignoriert. Erhöhe den Wert, wenn CAPod die AirPods anderer Leute erfasst. Verringere ihn, wenn deine nur erkannt werden, wenn sie direkt neben dem Smartphone liegen.
5. **Erweitert**: **Identitätsschlüssel** und **Verschlüsselungsschlüssel**, optional. Sie liefern genaue Akkuprozentwerte und stellen sicher, dass CAPod nie die AirPods von jemand anderem anzeigt. Auf vielen Smartphones trägt CAPod sie selbst ein. Siehe [AirPods-Schlüssel](/de/airpod-keys).
6. Tippe auf **Profil speichern**. Ab Android 13 fragt Android dann, ob CAPod sich mit deinen AirPods verknüpfen darf; dadurch kann es im Hintergrund starten. Deine Kopfhörer erscheinen auf dem Dashboard, sobald sie in der Nähe sind.

Du kannst für jedes Paar Kopfhörer ein Profil anlegen. Ziehe Profile in der Liste, um ihre Reihenfolge zu ändern; weiter oben stehende Profile haben Vorrang. Die kostenlose Version zeigt ein Profil auf dem Dashboard, für mehr brauchst du Pro.

## Überwachung im Hintergrund
{: #background }

CAPod hat keinen Schalter für die Überwachung. Wie viel die App läuft, ergibt sich aus deinem ersten Profil mit einem gekoppelten Gerät:

- **Kein gekoppeltes Gerät**: CAPod aktualisiert nur, während die App geöffnet ist. Das Dashboard bittet dich, deine AirPods auszuwählen, oder zeigt **Hintergrundüberwachung ist deaktiviert**, wenn keine in der Nähe sind. Popups, automatisches Abspielen und Pausieren sowie Benachrichtigungen funktionieren nicht.
- **Gekoppeltes Gerät festgelegt**: CAPod läuft im Hintergrund, solange diese AirPods verbunden sind, und beendet sich kurz nachdem sie getrennt wurden.
- **Automatisch verbinden aktiviert** in den Geräteeinstellungen dieses Profils: CAPod läuft ständig, damit es Android bitten kann, die AirPods zu verbinden, wenn sie in der Nähe sind.

Solange CAPod im Hintergrund läuft, verlangt Android eine Benachrichtigung. Sie heißt **Geräte Status** und zeigt deine Akkustände. Um die Überwachung beizubehalten, ohne sie zu sehen, öffne **Einstellungen**, dann den Eintrag **Einstellungen** für allgemeine Anpassungen, und aktiviere unter **Andere** die Option **Zusätzliche Benachrichtigung**. CAPod zeigt dann nur, solange ein Gerät verbunden ist, eine zweite Benachrichtigung, und du kannst den Kanal **Geräte Status** in Androids Benachrichtigungseinstellungen stummschalten.

Manche Hersteller beenden Hintergrund-Apps, selbst wenn sie eine Benachrichtigung anzeigen. Wenn CAPod nach einer Weile nicht mehr aktualisiert, erlaube der App, im Hintergrund zu laufen, und nimm sie von der Akkuoptimierung aus. [dontkillmyapp.com](https://dontkillmyapp.com) hat Anleitungen für die meisten Smartphones.

## Geräteeinstellungen
{: #device-settings }

Tippe auf der Dashboard-Karte eines Geräts auf die Einstellungsschaltfläche, um die **Geräteeinstellungen** zu öffnen. Was du dort siehst, hängt von der Verbindung ab:

- **Reaktionen** (automatisches Abspielen und Pausieren, Popups, automatisches Verbinden, Benachrichtigungen) brauchen ein gekoppeltes Gerät im Profil, das mit dem Smartphone verbunden ist.
- **Geräuschkontrolle**, **Ton** und **Steuerung** brauchen zusätzlich eine direkte Verbindung zu den AirPods. Wenn das Bluetooth des Smartphones das nicht unterstützt, zeigt CAPod **Erweiterte Einstellungen nicht verfügbar**. Siehe [AirPods-Einstellungen](/de/compatibility#airpods-settings).
- **Gerät nicht in der Nähe** bedeutet, dass CAPod gerade nichts von dem Gerät empfängt.
