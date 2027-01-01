---
title: AirPods-Schlüssel
description: "Was der Identitäts- und der Verschlüsselungsschlüssel in CAPod bewirken und wie du sie von einem Mac, Linux-PC oder Windows-PC bekommst."
permalink: /de/airpod-keys
lang: de
translation_key: airpod-keys
source_hash: 3ffbf3c2b56ea34a
---
# AirPods-Schlüssel
{: #airpods-keys }

AirPods senden ihren Status mehrmals pro Sekunde über Bluetooth Low Energy (BLE). Ein Teil jedes Signals ist öffentlich, ein Teil verschlüsselt. Ohne Schlüssel liest CAPod den öffentlichen Teil: Akkustand in 10-%-Schritten, Ladezustand, Deckel des Case und Im-Ohr-Status. Zwei Schlüssel deiner eigenen AirPods schalten mehr frei:

- **Identitätsschlüssel** (IRK, Identity Resolving Key): AirPods ändern regelmäßig ihre Bluetooth-Adresse, damit sie nicht verfolgt werden können. Mit dem Identitätsschlüssel erkennt CAPod deine AirPods hinter jeder neuen Adresse, sodass es sie nie mit einem anderen Paar desselben Modells verwechselt.
- **Verschlüsselungsschlüssel**: entschlüsselt den privaten Teil des Signals, der genaue Akkustände in 1-%-Schritten enthält.

Die Schlüssel bleiben gleich, egal mit welchem Smartphone oder Computer die AirPods gekoppelt sind.

> Diese Schlüssel gehören zu deinen AirPods. Poste sie nicht in öffentlichen Issues, Chats oder Screenshots.

## Automatischer Abruf
{: #automatic }

Auf Smartphones, die die [direkte Verbindung](/de/compatibility#airpods-settings) unterstützen, fragt CAPod beim Verbinden beide Schlüssel bei den AirPods ab und speichert sie in dem Profil, dessen **Gekoppeltes Gerät** diese AirPods sind. Du musst nichts tun: Öffne das Profil, und bei **Erweitert** steht **Schlüssel gesetzt**.

Extrahiere die Schlüssel manuell, wenn dein Smartphone die direkte Verbindung nicht unterstützt oder bei **Erweitert** weiterhin **Schlüssel nicht gesetzt** steht.

## Manuelle Extraktion
{: #manual }

Android bietet keine Möglichkeit, dir die Schlüssel anzuzeigen. Für die manuelle Extraktion brauchst du daher einen Computer, mit dem die AirPods gekoppelt sind.

### macOS mit einem Skript
{: #macos-script }

Dieses Skript liest die Schlüssel aller gekoppelten AirPods- oder Beats-Geräte aus dem macOS-Schlüsselbund. macOS fragt nach deinem Passwort, bevor es den Zugriff erlaubt.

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

Beigesteuert von [@akshaynexus](https://github.com/akshaynexus) in [#597](https://github.com/d4rken-org/capod/pull/597).

### macOS mit einem kürzeren Skript
{: #macos-posix-script }

Diese kürzere Alternative läuft mit einfachem `sh` und benötigt `python3`. Sie liest die Schlüssel des ersten **verbundenen** AirPods- oder Beats-Geräts, verbinde sie also zuerst mit dem Mac. Starte sie mit `sh airpod_key_retrieval_posix.sh`. Wenn die Schlüsselfelder leer bleiben, hat macOS den Zugriff auf den Schlüsselbund verweigert oder die AirPods sind nicht mit diesem Mac gekoppelt.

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

Beigesteuert von [@ikcv](https://github.com/ikcv) in [#597](https://github.com/d4rken-org/capod/pull/597#issuecomment-5877265267).

### macOS mit der Schlüsselbundverwaltung
{: #macos-keychain }

Das funktioniert ohne Skript, aber [nicht unter jeder macOS-Version](https://github.com/d4rken-org/capod/issues/356).

1. Kopple die AirPods mit dem Mac.
2. Halte die <kbd>Option</kbd>-Taste gedrückt und klicke in der Menüleiste auf das Bluetooth-Symbol. Notiere die Adresse deiner AirPods, zum Beispiel `9C:FC:…`.
3. Öffne die **Schlüsselbundverwaltung** und suche nach `MobileBluetooth`. Es kann mehrere Einträge geben. Öffne den, dessen **Account** die Adresse aus Schritt 2 ist.
4. Aktiviere **Passwort einblenden** und gib dein Passwort ein, wenn du danach gefragt wirst. macOS fragt eventuell mehr als einmal.
5. Kopiere den Text aus dem Passwortfeld. Es ist ein kurzes XML-Dokument. `MagicAccIRK` ist der Identitätsschlüssel und `MagicAccEncKey` der Verschlüsselungsschlüssel:

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

Dieses Python-Skript verbindet sich mit gekoppelten AirPods und fragt sie nach ihren Schlüsseln. Übergib die Bluetooth-Adresse der AirPods als Argument.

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

Beigesteuert von [@kavishdevar](https://github.com/kavishdevar) in [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031).

### Windows
{: #windows }

Ob das mit AirPods funktioniert, ist noch nicht bestätigt. Die [Home-Assistant-Anleitung zu Private BLE Device](https://www.home-assistant.io/integrations/private_ble_device/#on-windows---for-any-devices-that-will-connect-to-a-computer) zeigt, wie man den Identitätsschlüssel eines Geräts aus der Windows-Registry ausliest.

- Kopiere den Wert `IRK` aus dem Ordner, der nach der Adresse der AirPods benannt ist. Ein einzelner Wert, der nach der Adresse benannt ist, ist der klassische Kopplungsschlüssel, kein Identitätsschlüssel.
- CAPod erwartet den Identitätsschlüssel in umgekehrter Bytereihenfolge. Kehre die Reihenfolge der 16 Bytes um (Paare von Hex-Ziffern, nicht einzelne Zeichen), bevor du ihn eingibst: Aus `00112233445566778899AABBCCDDEEFF` wird `FFEEDDCCBBAA99887766554433221100`.
- Unter Windows ist keine Quelle für den Verschlüsselungsschlüssel bekannt. Lass dieses Feld leer.

Gemeldet in [#757](https://github.com/d4rken-org/capod/discussions/757).

### Beliebiger Computer mit einer virtuellen Maschine
{: #virtual-machine }

[Die Anleitung von @2Elvin](https://github.com/2Elvin/Capod-Related-Information) führt macOS in einer virtuellen Maschine aus, um die Schlüssel auf jeder Plattform zu extrahieren.

## Die Schlüssel in CAPod eingeben
{: #enter-keys }

1. Öffne **Einstellungen**, **Geräte** und tippe auf dein Profil.
2. Tippe auf **Erweitert**, um den Bereich aufzuklappen.
3. Tippe auf **Identitätsschlüssel** und füge den Identitätsschlüssel ein (`MagicAccIRK` oder `IRK` aus dem Linux-Skript).
4. Tippe auf **Verschlüsselungsschlüssel** und füge den Verschlüsselungsschlüssel ein (`MagicAccEncKey` oder `ENC_KEY`).
5. Speichere das Profil.

CAPod akzeptiert die Schlüssel mit Bindestrichen, Leerzeichen oder ohne beides, zum Beispiel `71-44-65-1E-…`. Sobald beide Schlüssel funktionieren, zeigt das Dashboard genaue Akkuprozentwerte für deine AirPods.
