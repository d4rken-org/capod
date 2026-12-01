---
title: Probleme melden
description: "Einen Fehler in CAPod melden, ein Debug-Protokoll aufzeichnen und den Entwickler kontaktieren, ohne private Informationen öffentlich zu posten."
permalink: /de/bugs
lang: de
translation_key: bugs
source_hash: 09e3078d51c6312e
---
# Probleme melden
{: #reporting-problems }

Prüfe zuerst, ob eine neuere Version das Problem behebt, und sieh in den [häufigen Fragen](/de/faq) und den [bestehenden Issues](https://github.com/d4rken-org/capod/issues) nach.

## Was du angeben solltest
{: #what-to-include }

- Was du erwartet hast und was stattdessen passiert ist.
- Die Schritte, die das Problem auslösen.
- CAPods Version und woher du sie hast: Google Play, GitHub oder F-Droid.
- Das Modell deines Smartphones und die Android-Version.
- Das Modell deiner Kopfhörer, wie es auf der Verpackung oder in Androids Bluetooth-Einstellungen steht.
- Ob die **Geräteeinstellungen** die AirPods-Einstellungen oder **Erweiterte Einstellungen nicht verfügbar** zeigen.

## Den Entwickler kontaktieren
{: #contact }

- **In der App**: öffne **Einstellungen**, **Unterstützung** und dann **Entwickler kontaktieren**. Das Formular sendet eine E-Mail an [support@darken.eu](mailto:support@darken.eu), fügt Angaben zu deinem Smartphone und der App hinzu und kann ein Debug-Protokoll anhängen.
- **GitHub**: [ein Issue eröffnen](https://github.com/d4rken-org/capod/issues/new). Issues sind öffentlich.
- **Discord**: [im CAPod-Kanal fragen](https://discord.gg/rrxxng35jq).

## Ein Debug-Protokoll aufzeichnen
{: #debug-log }

Ein Debug-Protokoll zeichnet auf, was CAPod tut, während du das Problem nachstellst.

1. Öffne **Einstellungen** und dann **Unterstützung**.
2. Tippe auf **Debug-Protokoll aufzeichnen** und bestätige.
3. Stelle das Problem nach, öffne zum Beispiel das Case oder nimm einen AirPod heraus.
4. Kehre zu **Unterstützung** zurück und tippe auf **Aufnahme beenden**. Bei Aufzeichnungen, die kürzer als ein paar Sekunden sind, wirst du gefragt, ob du weiter aufzeichnen möchtest.
5. Tippe auf dem Bildschirm **Debug-Protokoll** auf **Teilen**, um die ZIP-Datei zu senden, oder hänge sie unter **Entwickler kontaktieren** an.

> Debug-Protokolle enthalten Bluetooth-Details deiner Geräte und anderer Geräte in der Nähe und können die Schlüssel deiner AirPods enthalten. Hänge sie nicht an öffentliche GitHub-Issues an. Sende sie per E-Mail über **Entwickler kontaktieren** und nenne den Link zum Issue.
