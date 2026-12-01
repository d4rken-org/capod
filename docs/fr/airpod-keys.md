---
title: Clés des AirPods
description: "À quoi servent les clés d’identité et de chiffrement dans CAPod, et comment les obtenir depuis un Mac, un PC Linux ou un PC Windows."
permalink: /fr/airpod-keys
lang: fr
translation_key: airpod-keys
source_hash: 379c347cc8a6f3a7
---
# Clés des AirPods
{: #airpods-keys }

Les AirPods diffusent leur état en Bluetooth Low Energy (BLE) plusieurs fois par seconde. Une partie de chaque diffusion est publique et une partie est chiffrée. Sans clés, CAPod lit la partie publique : batterie par paliers de 10 %, état de charge, couvercle de l’étui et détection dans l’oreille. Deux clés de vos propres AirPods en débloquent davantage :

- **Clé d’identité** (IRK, identity resolving key) : les AirPods changent régulièrement d’adresse Bluetooth pour qu’on ne puisse pas les suivre. La clé d’identité permet à CAPod de reconnaître vos AirPods derrière chaque nouvelle adresse, pour qu’il ne les confonde jamais avec une autre paire du même modèle.
- **Clé de chiffrement** : déchiffre la partie privée de la diffusion, qui contient les niveaux de batterie exacts par paliers de 1 %.

Les clés restent les mêmes quel que soit le téléphone ou l’ordinateur avec lequel les AirPods sont jumelés.

> Ces clés appartiennent à vos AirPods. Ne les publiez pas dans des tickets publics, des discussions ou des captures d’écran.

## Récupération automatique
{: #automatic }

Sur les téléphones qui prennent en charge la [connexion directe](/fr/compatibility#airpods-settings), CAPod demande les deux clés aux AirPods lors de la connexion et les enregistre dans le profil dont l’**Appareil jumelé** correspond à ces AirPods. Vous n’avez rien à faire : ouvrez le profil, les deux clés affichent **Configurée**.

Extrayez les clés manuellement si votre téléphone ne prend pas en charge la connexion directe, ou si les clés restent sur **Non définie**.

## Extraction manuelle
{: #manual }

Android ne permet pas d’afficher les clés, l’extraction manuelle nécessite donc un ordinateur avec lequel les AirPods sont jumelés.

### macOS avec un script
{: #macos-script }

Ce script lit les clés de tous les AirPods ou appareils Beats jumelés depuis le trousseau de macOS. macOS demande votre mot de passe avant d’autoriser l’accès.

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

Contribution de [@akshaynexus](https://github.com/akshaynexus) dans [#597](https://github.com/d4rken-org/capod/pull/597).

### macOS avec Trousseaux d’accès
{: #macos-keychain }

Cette méthode fonctionne sans script, mais [pas sur toutes les versions de macOS](https://github.com/d4rken-org/capod/issues/356).

1. Jumelez les AirPods avec le Mac.
2. Maintenez <kbd>Option</kbd> et cliquez sur l’icône Bluetooth dans la barre des menus. Notez l’adresse de vos AirPods, par exemple `9C:FC:…`.
3. Ouvrez **Trousseaux d’accès** et recherchez `MobileBluetooth`. Il peut y avoir plusieurs entrées. Ouvrez celle dont le **Compte** est l’adresse de l’étape 2.
4. Cochez **Afficher le mot de passe** et saisissez votre mot de passe quand il vous est demandé. macOS peut le demander plusieurs fois.
5. Copiez le texte du champ du mot de passe. C’est un court document XML. `MagicAccIRK` est la clé d’identité et `MagicAccEncKey` est la clé de chiffrement :

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

Ce script Python se connecte aux AirPods jumelés et leur demande leurs clés. Passez l’adresse Bluetooth des AirPods en argument.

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

Contribution de [@kavishdevar](https://github.com/kavishdevar) dans [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031).

### Windows
{: #windows }

L’[intégration Private BLE Device de Home Assistant](https://www.home-assistant.io/integrations/private_ble_device/) peut récupérer la clé d’identité sous Windows.

### N’importe quel ordinateur avec une machine virtuelle
{: #virtual-machine }

[Le guide de @2Elvin](https://github.com/2Elvin/Capod-Related-Information) exécute macOS dans une machine virtuelle pour extraire les clés sur n’importe quelle plateforme.

## Saisir les clés dans CAPod
{: #enter-keys }

1. Ouvrez **Paramètres**, **Appareils** et touchez votre profil.
2. Touchez **Clé d’identité** et collez la clé d’identité (`MagicAccIRK`, ou `IRK` avec le script Linux).
3. Touchez **Clé de chiffrement** et collez la clé de chiffrement (`MagicAccEncKey`, ou `ENC_KEY`).
4. Enregistrez le profil.

CAPod accepte les clés avec des tirets, des espaces ou sans séparateur, par exemple `71-44-65-1E-…`. Une fois que les deux clés fonctionnent, le tableau de bord affiche le pourcentage exact de batterie de vos AirPods.
