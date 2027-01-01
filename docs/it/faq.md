---
title: Domande frequenti e risoluzione dei problemi
description: "Risposte su rilevamento, letture della batteria, monitoraggio in background, pop-up, impostazioni dispositivo e Pro di CAPod."
permalink: /it/faq
lang: it
translation_key: faq
source_hash: 8148c24196277402
---
# Domande frequenti e risoluzione dei problemi
{: #faq--troubleshooting }

## CAPod non rileva i miei AirPods
{: #not-detected }

1. Controlla che il **Modello dispositivo** nel tuo profilo sia **Rileva automaticamente** oppure esattamente il tuo modello. Con un modello specifico, CAPod ignora le trasmissioni di altri modelli.
2. Cerca **Dispositivi non corrispondenti** nella dashboard e tocca **Mostra**. Se i tuoi AirPods compaiono lì, il profilo non corrisponde a essi. Se non vedi la scheda, disattiva **Nascondi dispositivi non abbinati** nelle impostazioni generali.
3. Apri la custodia vicino al telefono con gli AirPods dentro.
4. Avvia **Risoluzione problemi** da **Impostazioni**, **Supporto**. Prova le opzioni di compatibilità una alla volta, mantiene la combinazione che funziona e può creare un profilo per un dispositivo che trova.
5. Riavvia il telefono. A volte il Bluetooth ha bisogno di ripartire da zero.

Se non compare nulla, nemmeno come dispositivo non corrispondente, le cuffie potrebbero essere un clone che non trasmette dati compatibili, oppure il Bluetooth del telefono potrebbe essere inaffidabile. Le ROM personalizzate sono una causa frequente. [Contatta lo sviluppatore](/it/bugs#contact) indicando i modelli del telefono e delle cuffie.

## I miei AirPods vengono rilevati per un po', poi spariscono
{: #detection-stops }

Se funziona subito dopo un riavvio e poi smette, di solito la colpa è del Bluetooth del telefono. Avvia **Risoluzione problemi**, oppure prova tu stesso le **Opzioni di compatibilità** nelle impostazioni generali.

Se smette solo mentre CAPod è in background, controlla prima che il tuo profilo abbia un **Dispositivo associato**. Senza, CAPod si aggiorna solo mentre l'app è aperta. Vedi [Monitoraggio in background](/it/setup#background). Se un dispositivo associato è impostato e CAPod si ferma comunque, è Android o il produttore a fermarlo. Escludi CAPod dall'ottimizzazione della batteria e consulta [dontkillmyapp.com](https://dontkillmyapp.com) per il tuo telefono.

## Perché la batteria cambia solo a passi del 10%?
{: #ten-percent-steps }

È tutto ciò che contiene la trasmissione pubblica. CAPod mostra le percentuali esatte mentre ha una [connessione diretta](/it/compatibility#airpods-settings) agli AirPods, oppure quando le [chiavi](/it/airpod-keys) dei tuoi AirPods sono nel profilo.

## La batteria della custodia non si aggiorna
{: #case-battery }

La custodia comunica la sua batteria tramite gli AirPods al suo interno. Metti almeno un AirPod nella custodia e apri il coperchio vicino al telefono per ottenere una lettura aggiornata. Fino ad allora, CAPod mostra l'ultimo valore ricevuto.

## CAPod mostra gli AirPods di qualcun altro
{: #wrong-device }

Senza chiavi, CAPod abbina i dispositivi in base al modello e all'intensità del segnale, quindi un altro paio dello stesso modello nelle vicinanze può essere scambiato per il tuo. Aggiungi le [chiavi](/it/airpod-keys) al profilo così che CAPod identifichi esattamente i tuoi AirPods, oppure aumenta **Qualità minima del segnale** nel profilo.

## Perché CAPod ha bisogno dell'accesso alla posizione?
{: #location }

Solo su Android 11 e precedenti, dove Android fornisce i risultati della scansione Bluetooth solo alle app con accesso alla posizione. CAPod non usa né salva la tua posizione. Su Android 12 e successive usa invece il permesso **Scansione Bluetooth** e non ha bisogno dell'accesso alla posizione. Vedi [Permessi](/it/setup#permissions).

## Perché c'è una notifica permanente?
{: #notification }

Android ne richiede una mentre un'app funziona in background. Per quanto tempo CAPod funziona dipende dal tuo profilo, e puoi nascondere la notifica con **Notifica aggiuntiva**. Vedi [Monitoraggio in background](/it/setup#background).

## Samsung dice che CAPod consuma molta batteria
{: #samsung-battery }

L'Assistenza dispositivo di Samsung segnala ogni app con un servizio in background, indipendentemente da quanto consuma davvero. Controlla il consumo reale in **Impostazioni**, **Batteria** di Android. Se CAPod consuma molto, disattiva **Connessione automatica** nelle impostazioni dispositivo del profilo. CAPod funziona allora solo mentre i tuoi AirPods sono connessi.

## La pausa automatica è lenta o funziona solo per un AirPod
{: #autopause }

Senza la [connessione diretta](/it/compatibility#airpods-settings), CAPod si basa sulle trasmissioni, e molti telefoni raccolgono le trasmissioni e le consegnano a gruppi. Attivare **Disabilita batching hardware** nelle opzioni di compatibilità fa sì che Android le consegni subito, con un piccolo costo in batteria.

Alcuni AirPods segnalano lo stato nell'orecchio solo per l'auricolare usato come microfono. Se la pausa funziona solo per un auricolare specifico, il motivo è questo. **Modalità un solo auricolare** nelle impostazioni dispositivo fa reagire la riproduzione e la pausa automatiche a un solo auricolare.

## Il pop-up non compare
{: #popup }

- Attiva **Mostra pop-up custodia** o **Mostra pop-up connessione** nelle **Impostazioni dispositivo** del dispositivo. Entrambi sono disattivati per impostazione predefinita e richiedono Pro.
- I pop-up non vengono mostrati mentre CAPod stesso è aperto.
- CAPod ha bisogno del permesso **Finestra di avviso di sistema** (*Mostra sopra altre app*).
- Il profilo ha bisogno di un [dispositivo associato](/it/setup#background) perché CAPod funzioni in background.

Chiudi il pop-up con **Chiudi**, toccando al di fuori o trascinandolo verso il basso.

## Le impostazioni dispositivo dicono "Impostazioni avanzate non disponibili"
{: #advanced-settings-unavailable }

Il Bluetooth del tuo telefono non supporta la connessione diretta di cui queste impostazioni hanno bisogno. Un aggiornamento di sistema del produttore potrebbe aggiungerla. Vedi [Impostazioni degli AirPods](/it/compatibility#airpods-settings).

Se le impostazioni mancano anche se il tuo telefono le supporta, controlla che gli AirPods siano connessi nelle impostazioni Bluetooth di Android e impostati come **Dispositivo associato** nel profilo, poi attendi qualche secondo dopo aver aperto la custodia.

## CAPod può connettere i miei AirPods?
{: #connect }

L'associazione avviene nelle impostazioni Bluetooth di Android. Una volta associati gli AirPods, **Connessione automatica** nelle impostazioni dispositivo chiede ad Android di connetterli quando sono nelle vicinanze. Android 12 e successive lo limitano, quindi potrebbe non funzionare su tutti i telefoni.

## Cosa include Pro?
{: #pro }

Gratis: batteria, stato di ricarica e rilevamento nell'orecchio, connessione automatica, cambio della modalità di controllo rumore, Conversation Awareness, la notifica della batteria e l'icona nella barra di stato, e un dispositivo nella dashboard.

Pro sblocca:

- Pop-up della custodia e pop-up di connessione
- Riproduzione automatica, pausa automatica e avvio della musica quando indossi gli auricolari
- Notifica di ricarica completata e promemoria batteria custodia
- Widget della batteria, widget del controllo rumore e riquadro delle Impostazioni rapide
- Controlli di pressione, volume del segnale acustico, selezione del microfono, ciclo pressione lunga e **Consenti modalità Off**
- Rilevamento del sonno e azioni di Conversation Awareness
- Temi e colori
- Più di un dispositivo nella dashboard

Su Google Play, Pro è un acquisto o un abbonamento. La build FOSS da GitHub, F-Droid e IzzyOnDroid sblocca invece Pro tramite **Finanzia lo sviluppo**, per esempio quando i pagamenti di Google Play non sono disponibili nel tuo paese.

Pro non può far funzionare una funzione che le tue cuffie o il tuo telefono non supportano. Verifica prima che il rilevamento funzioni con la versione gratuita. Puoi richiedere un rimborso tramite Google Play; se lo ottieni dipende dalle [norme sui rimborsi di Google Play](https://support.google.com/googleplay/answer/2479637).

## CAPod può stabilire se gli AirPods sono originali?
{: #genuine }

No. Un clone che invia gli stessi dati degli AirPods originali appare identico. Vedi [Cloni](/it/compatibility#clones).
