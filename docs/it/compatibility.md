---
title: Compatibilità
description: "Quali modelli di AirPods e Beats riconosce CAPod e cosa richiede ogni funzione dalle tue cuffie e dal tuo telefono."
permalink: /it/compatibility
lang: it
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# Compatibilità
{: #compatibility }

Che una funzione funzioni o meno non dipende solo dal modello. CAPod ottiene le sue informazioni in tre modi, e ognuno richiede un po' più del precedente.

## Batteria e stato
{: #battery-and-status }

AirPods e Beats trasmettono il loro stato a ogni telefono nelle vicinanze. A seconda del modello, questo include i livelli della batteria, lo stato di ricarica, il coperchio della custodia e il rilevamento nell'orecchio. CAPod legge queste trasmissioni per tutti i modelli elencati sotto. Non serve che siano associati al tuo telefono, ma CAPod si aggiorna solo mentre l'app è aperta, a meno che il tuo profilo non abbia un [dispositivo associato](/it/setup#background).

La trasmissione pubblica riporta la batteria in passi del 10%. Con le [chiavi](/it/airpod-keys) dei tuoi AirPods, CAPod decifra la parte privata e mostra le percentuali esatte. Anche una [connessione diretta](#airpods-settings) fornisce le percentuali esatte.

## Funzioni in background
{: #background-features }

Riproduzione e pausa automatiche, pop-up, connessione automatica, notifica di ricarica completata e promemoria batteria custodia richiedono cuffie associate al tuo telefono e impostate come **Dispositivo associato** nel tuo profilo. Vedi [Configurazione](/it/setup#profile).

Il rilevamento nell'orecchio dipende dalle cuffie. Alcuni AirPods segnalano lo stato nell'orecchio solo per l'auricolare usato come microfono. **Modalità un solo auricolare** nelle impostazioni dispositivo fa reagire la riproduzione e la pausa automatiche a un solo auricolare.

## Impostazioni degli AirPods
{: #airpods-settings }

Modificare il controllo rumore, i controlli di pressione e altre impostazioni richiede una connessione Bluetooth diretta agli AirPods. Android supporta questa connessione solo da una correzione rilasciata da Google a marzo 2026:

- Android 17 e le ROM basate su di esso dovrebbero funzionare.
- Su Android 16 dipende dall'aggiornamento del produttore. I telefoni Pixel l'hanno ricevuta con l'aggiornamento di aprile 2026.
- Le versioni precedenti non ce l'hanno.

Se il tuo telefono non ce l'ha, **Impostazioni dispositivo** mostra **Impostazioni avanzate non disponibili**. Batteria, pop-up, widget e riproduzione e pausa automatiche funzionano comunque. Il [tracker di compatibilità](https://github.com/d4rken-org/capod/issues/538) raccoglie quali telefoni e ROM funzionano; puoi aggiungere il tuo lì.

CAPod mostra solo le impostazioni supportate dal tuo modello. AirPods Pro 2 e 3 sono quelli con più impostazioni. L'equalizzatore richiede un firmware recente degli AirPods. Gli aggiornamenti firmware non sono disponibili su Android, quindi installali da un iPhone, iPad o Mac.

Con una connessione diretta, CAPod legge anche le chiavi degli AirPods e le salva nel profilo, così non devi estrarle tu.

## Modelli supportati
{: #models }

Scegli il modello in **Modello dispositivo** nel tuo profilo.

**AirPods:** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro:** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max:** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats:** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

Il tuo modello manca, o CAPod lo mostra come sconosciuto? [Contatta lo sviluppatore](/it/bugs#contact) indicando il nome del modello. Di solito i nuovi modelli si possono aggiungere non appena sono disponibili alcuni loro dati.

## Cloni
{: #clones }

Alcuni cloni trasmettono gli stessi dati degli AirPods originali. CAPod li elenca come modelli che terminano con un punto interrogativo, per esempio **AirPods Pro?**. Non si può sapere in anticipo se un clone funziona; molti cloni economici non trasmettono nulla che CAPod possa leggere.

CAPod non può stabilire se gli AirPods sono originali. Un clone che invia esattamente gli stessi dati appare identico.
