---
title: Configurazione e permessi
description: "Installa CAPod, concedi i permessi Bluetooth, configura un profilo dispositivo e scegli quanto deve funzionare in background."
permalink: /it/setup
lang: it
translation_key: setup
source_hash: 05078be09210db30
---
# Configurazione e permessi
{: #setup--permissions }

Prima associa i tuoi AirPods al telefono nelle impostazioni Bluetooth di Android. CAPod non associa dispositivi, usa l'associazione che Android ha già.

Installa CAPod da [Google Play, GitHub o F-Droid](/it/#download), aprilo e tocca **Continua**. La dashboard mostra poi una scheda per ogni permesso di cui CAPod ha ancora bisogno.

## Permessi
{: #permissions }

Tocca **Concedi permesso** su ogni scheda. I permessi che vedi dipendono dalla tua versione di Android e dalle funzioni che attivi.

| Permesso | Versione di Android | Perché |
|---|---|---|
| **Scansione Bluetooth** e **Connessione Bluetooth** (Android li chiama *Dispositivi nelle vicinanze*) | 12 e successive | Ricevere le trasmissioni dei tuoi AirPods e comunicare con gli AirPods connessi. |
| **Mostra notifiche** | 13 e successive | Notifica della batteria e promemoria. |
| **Bluetooth** e **Accesso alla posizione precisa** | 11 e precedenti | Android fornisce i risultati della scansione Bluetooth solo alle app con accesso alla posizione. CAPod non usa la tua posizione. |
| **Accesso alla posizione in background** | 10 e 11 | Solo con **Connessione automatica** attiva, così la scansione continua in background. |
| **Disabilita ottimizzazioni batteria** | tutte | Solo con **Connessione automatica** attiva, così Android non interrompe CAPod. |
| **Finestra di avviso di sistema** (*Mostra sopra altre app*) | tutte | Solo per i pop-up, o quando una pressione è impostata per aprire l'assistente vocale. |

Su Android 12 e successive, CAPod comunica ad Android che non ricava mai la tua posizione dalle scansioni Bluetooth, quindi non ha bisogno di alcun permesso di posizione.

## Configura il profilo del dispositivo
{: #profile }

Un profilo dice a CAPod quali sono le tue cuffie. Al primo avvio CAPod ne crea uno vuoto chiamato **Le mie cuffie**. Tocca **Sono questi i tuoi AirPods?** nella dashboard, oppure apri **Impostazioni**, poi **Dispositivi**, oppure tocca **Gestisci dispositivi** nella dashboard, e modificalo:

1. **Dispositivo associato**: scegli i tuoi AirPods dall'elenco dei dispositivi associati a questo telefono. AirPods e Beats sono elencati per primi. Se i tuoi mancano, associali prima nelle impostazioni Bluetooth di Android; l'elenco ha una scorciatoia. Senza un dispositivo associato, CAPod può mostrare la batteria solo mentre l'app è aperta. Vedi [Monitoraggio in background](#background).
2. **Nome profilo**: un nome a tua scelta. Finché resta **Le mie cuffie**, CAPod usa il nome del dispositivo associato.
3. **Modello dispositivo**: con **Rileva automaticamente** CAPod lo compila appena si connette ai tuoi AirPods. Se sul tuo telefono non succede, scegli il tuo modello esatto. Vedi [Compatibilità](/it/compatibility#models).
4. **Qualità minima del segnale**: toccala per modificarla. CAPod ignora i dispositivi con un segnale più debole di questo. Aumentala se CAPod rileva gli AirPods di altre persone. Abbassala se i tuoi vengono visti solo quando sono proprio accanto al telefono.
5. **Avanzate**: la **Chiave di identità** e la **Chiave di crittografia**, facoltative. Danno le percentuali esatte della batteria e garantiscono che CAPod non mostri mai gli AirPods di qualcun altro. Su molti telefoni CAPod le compila da solo. Vedi [Chiavi degli AirPods](/it/airpod-keys).
6. Tocca **Salva profilo**. Su Android 13 e successive, Android chiede poi se CAPod può collegarsi ai tuoi AirPods, cosa che gli permette di avviarsi in background. Le tue cuffie compaiono nella dashboard quando sono nelle vicinanze.

Puoi aggiungere un profilo per ogni paio di cuffie. Trascina i profili nell'elenco per cambiarne l'ordine; i profili più in alto hanno la precedenza. La versione gratuita mostra un profilo nella dashboard, per averne di più serve Pro.

## Monitoraggio in background
{: #background }

CAPod non ha un interruttore per il monitoraggio. Decide quanto funzionare in base al tuo primo profilo con un dispositivo associato:

- **Nessun dispositivo associato**: CAPod si aggiorna solo mentre l'app è aperta. La dashboard ti chiede di selezionare i tuoi AirPods, oppure indica **Il monitoraggio in background è disattivato** quando non ce ne sono nelle vicinanze. Pop-up, riproduzione e pausa automatiche e notifiche non funzionano.
- **Dispositivo associato impostato**: CAPod funziona in background mentre quegli AirPods sono connessi e si ferma poco dopo che si disconnettono.
- **Connessione automatica attiva** nelle impostazioni dispositivo di quel profilo: CAPod funziona sempre, così può chiedere ad Android di connettere gli AirPods quando sono nelle vicinanze.

Mentre CAPod funziona in background, Android richiede una notifica. Si chiama **Stato del dispositivo** e mostra i livelli della batteria. Per continuare il monitoraggio senza vederla, apri **Impostazioni**, poi la voce **Impostazioni** per le modifiche generali, e attiva **Notifica aggiuntiva** in **Altro**. CAPod mostra allora una seconda notifica solo mentre un dispositivo è connesso, e puoi silenziare il canale **Stato del dispositivo** nelle impostazioni delle notifiche di Android.

Alcuni produttori interrompono le app in background anche quando mostrano una notifica. Se CAPod smette di aggiornarsi dopo un po', consentigli di funzionare in background ed escludilo dall'ottimizzazione della batteria. [dontkillmyapp.com](https://dontkillmyapp.com) ha istruzioni per la maggior parte dei telefoni.

## Impostazioni dispositivo
{: #device-settings }

Tocca il pulsante delle impostazioni sulla scheda di un dispositivo nella dashboard per aprire **Impostazioni dispositivo**. Ciò che vedi dipende dalla connessione:

- **Reazioni** (riproduzione e pausa automatiche, pop-up, connessione automatica, notifiche) richiedono nel profilo un dispositivo associato connesso al telefono.
- **Controllo rumore**, **Audio** e **Controlli** richiedono anche una connessione diretta agli AirPods. Se il Bluetooth del telefono non la supporta, CAPod mostra **Impostazioni avanzate non disponibili**. Vedi [Compatibilità](/it/compatibility#airpods-settings).
- **Dispositivo non nelle vicinanze** significa che al momento CAPod non riceve nulla dal dispositivo.
