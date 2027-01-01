---
title: Chiavi degli AirPods
description: "A cosa servono in CAPod la chiave di identità e quella di crittografia, e come ottenerle da un Mac, da un PC Linux o da un PC Windows."
permalink: /it/airpod-keys
lang: it
translation_key: airpod-keys
source_hash: 3ffbf3c2b56ea34a
---
# Chiavi degli AirPods
{: #airpods-keys }

Gli AirPods trasmettono il loro stato tramite Bluetooth Low Energy (BLE) più volte al secondo. Una parte di ogni trasmissione è pubblica e una parte è cifrata. Senza chiavi, CAPod legge la parte pubblica: batteria in passi del 10%, stato di ricarica, coperchio della custodia e rilevamento nell'orecchio. Due chiavi dei tuoi AirPods sbloccano di più:

- **Chiave di identità** (IRK, identity resolving key): gli AirPods cambiano regolarmente il loro indirizzo Bluetooth per non poter essere tracciati. La chiave di identità permette a CAPod di riconoscere i tuoi AirPods dietro ogni nuovo indirizzo, così non li confonde mai con il paio di qualcun altro dello stesso modello.
- **Chiave di crittografia**: decifra la parte privata della trasmissione, che contiene i livelli esatti della batteria in passi dell'1%.

Le chiavi restano le stesse indipendentemente dal telefono o dal computer a cui gli AirPods sono associati.

> Queste chiavi appartengono ai tuoi AirPods. Non pubblicarle in segnalazioni pubbliche, chat o screenshot.

## Recupero automatico
{: #automatic }

Sui telefoni che supportano la [connessione diretta](/it/compatibility#airpods-settings), CAPod chiede entrambe le chiavi agli AirPods quando si connette e le salva nel profilo che ha quegli AirPods come **Dispositivo associato**. Non devi fare nulla: apri il profilo e **Avanzate** mostra **Chiavi impostate**.

Estrai le chiavi manualmente se il tuo telefono non supporta la connessione diretta, o se **Avanzate** continua a mostrare **Chiavi non impostate**.

## Estrazione manuale
{: #manual }

Android non ha modo di mostrarti le chiavi, quindi l'estrazione manuale richiede un computer a cui gli AirPods sono associati.

### macOS con uno script
{: #macos-script }

Questo script legge le chiavi di tutti i dispositivi AirPods o Beats associati dal portachiavi di macOS. macOS chiede la tua password prima di consentire l'accesso.

<details markdown="1">
<summary>get_airpod_keys.sh</summary>

```bash
#!/usr/bin/env bash

set -u

SYSTEM_KEYCHAIN="/Library/Keychains/System.keychain"

usage() {
  cat <<'EOF'
Usage:
  ./get_airpod_keys.sh
  ./get_airpod_keys.sh --address AA:BB:CC:DD:EE:FF

Extracts AirPods / Beats MagicAcc keys from the macOS MobileBluetooth
Keychain item for CAPod:
  - MagicAccIRK     -> CAPod Identity key
  - MagicAccEncKey  -> CAPod Encryption key

macOS may show Keychain permission prompts. These keys are sensitive.
EOF
}

normalize_mac() {
  printf '%s\n' "$1" | tr '[:lower:]' '[:upper:]'
}

discover_bluetooth_addresses() {
  system_profiler SPBluetoothDataType -json 2>/dev/null \
    | awk -F '"' '/"device_address"[[:space:]]*:/ { print $4 }' \
    | sort -u
}

lookup_mobilebluetooth_item() {
  local address="$1"

  security find-generic-password \
    -a "$address" \
    -s MobileBluetooth \
    -g "$SYSTEM_KEYCHAIN" 2>&1
}

extract_plist_value() {
  local key="$1"

  # security(1) prints the password plist as an escaped one-line string, so
  # this intentionally parses the <key>...</key><string>...</string> pattern.
  sed -nE "s/.*<key>${key}<\\/key>[^<]*<string>([^<]+)<\\/string>.*/\\1/p"
}

print_keys_for_address() {
  local address="$1"
  local output
  local irk
  local enc_key
  local local_address

  output="$(lookup_mobilebluetooth_item "$address")"

  irk="$(printf '%s\n' "$output" | extract_plist_value "MagicAccIRK")"
  enc_key="$(printf '%s\n' "$output" | extract_plist_value "MagicAccEncKey")"
  local_address="$(printf '%s\n' "$output" | extract_plist_value "LocalAddress")"

  if [[ -z "$irk" || -z "$enc_key" ]]; then
    return 1
  fi

  printf 'Bluetooth address: %s\n' "$address"
  if [[ -n "$local_address" ]]; then
    printf 'Local Mac address: %s\n' "$local_address"
  fi
  printf 'CAPod Identity key / MagicAccIRK:\n%s\n\n' "$irk"
  printf 'CAPod Encryption key / MagicAccEncKey:\n%s\n' "$enc_key"
  printf '%s\n' '---'
  return 0
}

main() {
  local addresses=()
  local found=0

  while [[ $# -gt 0 ]]; do
    case "$1" in
      --address|-a)
        if [[ $# -lt 2 ]]; then
          usage >&2
          exit 2
        fi
        addresses+=("$(normalize_mac "$2")")
        shift 2
        ;;
      --help|-h)
        usage
        exit 0
        ;;
      *)
        printf 'Unknown argument: %s\n\n' "$1" >&2
        usage >&2
        exit 2
        ;;
    esac
  done

  if [[ ${#addresses[@]} -eq 0 ]]; then
    while IFS= read -r address; do
      [[ -n "$address" ]] && addresses+=("$(normalize_mac "$address")")
    done < <(discover_bluetooth_addresses)
  fi

  if [[ ${#addresses[@]} -eq 0 ]]; then
    printf 'No Bluetooth device addresses found. Try --address AA:BB:CC:DD:EE:FF\n' >&2
    exit 1
  fi

  for address in "${addresses[@]}"; do
    if print_keys_for_address "$address"; then
      found=1
    fi
  done

  if [[ "$found" -eq 0 ]]; then
    printf 'No MobileBluetooth entries with MagicAccIRK/MagicAccEncKey were found.\n' >&2
    printf 'Make sure the AirPods are paired with this Mac, then try again.\n' >&2
    exit 1
  fi
}

main "$@"
```

</details>

Contributo di [@akshaynexus](https://github.com/akshaynexus) in [#597](https://github.com/d4rken-org/capod/pull/597).

### macOS con uno script più breve
{: #macos-posix-script }

Questa alternativa più breve funziona con il semplice `sh` e richiede `python3`. Legge le chiavi del primo dispositivo AirPods o Beats **connesso**, quindi collegali prima al Mac. Esegui lo script con `sh airpod_key_retrieval_posix.sh`. Se i campi delle chiavi risultano vuoti, macOS ha negato l'accesso al portachiavi oppure gli AirPods non sono associati a questo Mac.

<details markdown="1">
<summary>airpod_key_retrieval_posix.sh</summary>

```sh
ADDR="$(
  system_profiler SPBluetoothDataType -json 2>/dev/null |
  python3 -c '
import json, sys, re

data = json.load(sys.stdin)

for controller in data.get("SPBluetoothDataType", []):
    for item in controller.get("device_connected", []):
        for name, info in item.items():
            if re.search(r"AirPods|Beats", name, re.I):
                print(info.get("device_address", ""))
                raise SystemExit
'
)"

if [ -z "$ADDR" ]; then
  echo "No connected AirPods or Beats device found."
  exit 1
fi

OUT="$(security find-generic-password \
  -a "$ADDR" \
  -s MobileBluetooth \
  -g /Library/Keychains/System.keychain 2>&1)"

IRK="$(printf '%s\n' "$OUT" |
  sed -nE 's/.*<key>MagicAccIRK<\/key>[^<]*<string>([^<]+)<\/string>.*/\1/p')"

ENC="$(printf '%s\n' "$OUT" |
  sed -nE 's/.*<key>MagicAccEncKey<\/key>[^<]*<string>([^<]+)<\/string>.*/\1/p')"

LOCAL="$(printf '%s\n' "$OUT" |
  sed -nE 's/.*<key>LocalAddress<\/key>[^<]*<string>([^<]+)<\/string>.*/\1/p')"

printf '\nAirPods Keys\n'
printf '%s\n' '--------------------------------------------'
printf 'AirPods Address : %s\n' "$ADDR"
printf 'Mac Address     : %s\n' "$LOCAL"
printf 'Identity Key    : %s\n' "$IRK"
printf 'Encryption Key  : %s\n' "$ENC"
printf '%s\n' '--------------------------------------------'
```

</details>

Contributo di [@ikcv](https://github.com/ikcv) in [#597](https://github.com/d4rken-org/capod/pull/597#issuecomment-5877265267).

### macOS con Accesso Portachiavi
{: #macos-keychain }

Funziona senza script, ma [non su tutte le versioni di macOS](https://github.com/d4rken-org/capod/issues/356).

1. Associa gli AirPods al Mac.
2. Tieni premuto <kbd>Option</kbd> e fai clic sull'icona Bluetooth nella barra dei menu. Annota l'indirizzo dei tuoi AirPods, per esempio `9C:FC:…`.
3. Apri **Accesso Portachiavi** e cerca `MobileBluetooth`. Potrebbero esserci più voci. Apri quella il cui **Account** è l'indirizzo del passaggio 2.
4. Seleziona **Mostra password** e inserisci la tua password quando richiesto. macOS potrebbe chiederla più di una volta.
5. Copia il testo dal campo della password. È un breve documento XML. `MagicAccIRK` è la chiave di identità e `MagicAccEncKey` è la chiave di crittografia:

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

Questo script Python si connette agli AirPods associati e chiede loro le chiavi. Passa l'indirizzo Bluetooth degli AirPods come argomento.

<details markdown="1">
<summary>airpod_key_retrieval.py</summary>

```python
import sys
import socket

PROXIMITY_KEY_TYPES = {
    0x01: "IRK",
    0x04: "ENC_KEY",
}

def parse_proximity_keys_response(data):
    if len(data) < 7 or data[4] != 0x31:
        return None
    key_count = data[6]
    keys = []
    offset = 7
    for _ in range(key_count):
        if offset + 3 >= len(data):
            break
        key_type = data[offset]
        key_length = data[offset + 2]
        offset += 4
        if offset + key_length > len(data):
            break
        key_bytes = data[offset:offset + key_length]
        keys.append((PROXIMITY_KEY_TYPES.get(key_type, f"TYPE_{key_type:02X}"), key_bytes))
        offset += key_length
    return keys

def hexdump(data):
    return " ".join(f"{b:02X}" for b in data)

def main():
    if len(sys.argv) != 2:
        print(f"Usage: {sys.argv[0]} <MAC>")
        sys.exit(1)

    bdaddr = sys.argv[1]
    PSM = 0x1001

    handshake = bytes.fromhex("00 00 04 00 01 00 02 00 00 00 00 00 00 00 00 00")
    key_req = bytes.fromhex("04 00 04 00 30 00 05 00")

    sock = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_SEQPACKET, socket.BTPROTO_L2CAP)
    sock.connect((bdaddr, PSM))
    sock.send(handshake)
    sock.send(key_req)

    try:
        while True:
            pkt = sock.recv(1024)
            keys = parse_proximity_keys_response(pkt)
            if keys is not None:
                print("Proximity Keys:")
                for name, key_bytes in keys:
                    print(f"  {name}: {hexdump(key_bytes)}")
                break
    finally:
        sock.close()

if __name__ == "__main__":
    main()
```

</details>

Contributo di [@kavishdevar](https://github.com/kavishdevar) in [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031).

### Windows
{: #windows }

Non è ancora confermato che funzioni con gli AirPods. La [guida Private BLE Device di Home Assistant](https://www.home-assistant.io/integrations/private_ble_device/#on-windows---for-any-devices-that-will-connect-to-a-computer) mostra come leggere la chiave di identità di un dispositivo dal registro di Windows.

- Copia il valore `IRK` dalla cartella che ha come nome l'indirizzo degli AirPods. Un singolo valore che ha come nome l'indirizzo è la chiave di associazione classica, non una chiave di identità.
- CAPod si aspetta la chiave di identità con l'ordine dei byte invertito. Inverti l'ordine dei 16 byte (coppie di cifre esadecimali, non singoli caratteri) prima di inserirla: `00112233445566778899AABBCCDDEEFF` diventa `FFEEDDCCBBAA99887766554433221100`.
- Su Windows non è nota alcuna fonte per la chiave di crittografia. Lascia vuoto quel campo.

Segnalato in [#757](https://github.com/d4rken-org/capod/discussions/757).

### Qualsiasi computer con una macchina virtuale
{: #virtual-machine }

[La guida di @2Elvin](https://github.com/2Elvin/Capod-Related-Information) esegue macOS in una macchina virtuale per estrarre le chiavi su qualsiasi piattaforma.

## Inserisci le chiavi in CAPod
{: #enter-keys }

1. Apri **Impostazioni**, **Dispositivi** e tocca il tuo profilo.
2. Tocca **Avanzate** per espanderla.
3. Tocca **Chiave di identità** e incolla la chiave di identità (`MagicAccIRK`, oppure `IRK` dallo script Linux).
4. Tocca **Chiave di crittografia** e incolla la chiave di crittografia (`MagicAccEncKey`, oppure `ENC_KEY`).
5. Salva il profilo.

CAPod accetta le chiavi con trattini, spazi o senza separatori, per esempio `71-44-65-1E-…`. Quando entrambe le chiavi funzionano, la dashboard mostra le percentuali esatte della batteria dei tuoi AirPods.
