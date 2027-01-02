---
title: Klucze AirPods
description: "Do czego w CAPod służą klucz identyfikacyjny i klucz szyfrowania oraz jak je uzyskać z Maca, komputera z Linuksem lub z Windows."
permalink: /pl/airpod-keys
lang: pl
translation_key: airpod-keys
source_hash: 3ffbf3c2b56ea34a
---
# Klucze AirPods
{: #airpods-keys }

AirPods kilka razy na sekundę transmitują swój stan przez Bluetooth Low Energy (BLE). Część każdej transmisji jest publiczna, a część zaszyfrowana. Bez kluczy CAPod odczytuje część publiczną: baterię w krokach co 10%, stan ładowania, pokrywę etui i informację, czy słuchawki są w uszach. Dwa klucze z twoich własnych AirPods dają więcej:

- **Klucz identyfikacyjny** (IRK, identity resolving key): AirPods regularnie zmieniają swój adres Bluetooth, aby nie dało się ich śledzić. Klucz identyfikacyjny pozwala CAPod rozpoznać twoje AirPods pod każdym nowym adresem, więc nigdy nie pomyli ich z cudzą parą tego samego modelu.
- **Klucz szyfrowania**: odszyfrowuje prywatną część transmisji, która zawiera dokładny poziom baterii w krokach co 1%.

Klucze pozostają takie same niezależnie od tego, z jakim telefonem lub komputerem sparowano AirPods.

> Te klucze należą do twoich AirPods. Nie publikuj ich w publicznych zgłoszeniach, czatach ani na zrzutach ekranu.

## Automatyczne pobieranie
{: #automatic }

Na telefonach, które obsługują [bezpośrednie połączenie](/pl/compatibility#airpods-settings), CAPod przy połączeniu prosi AirPods o oba klucze i zapisuje je w profilu, którego **Sparowane urządzenie** to te AirPods. Nie musisz nic robić: otwórz profil, a przy **Zaawansowane** będzie widniało **Klucze ustawione**.

Wyodrębnij klucze ręcznie, jeśli twój telefon nie obsługuje bezpośredniego połączenia albo jeśli przy **Zaawansowane** nadal widnieje **Nie ustawiono kluczy**.

## Ręczne wyodrębnianie
{: #manual }

Android nie daje możliwości wyświetlenia kluczy, więc ręczne wyodrębnianie wymaga komputera, z którym AirPods są sparowane.

### macOS za pomocą skryptu
{: #macos-script }

Ten skrypt odczytuje z pęku kluczy macOS klucze wszystkich sparowanych urządzeń AirPods lub Beats. Przed udzieleniem dostępu macOS poprosi o hasło.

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

Udostępnione przez [@akshaynexus](https://github.com/akshaynexus) w [#597](https://github.com/d4rken-org/capod/pull/597).

### macOS za pomocą krótszego skryptu
{: #macos-posix-script }

Ta krótsza alternatywa działa ze zwykłym `sh` i wymaga `python3`. Odczytuje klucze pierwszego **połączonego** urządzenia AirPods lub Beats, więc najpierw połącz je z Makiem. Uruchom ją poleceniem `sh airpod_key_retrieval_posix.sh`. Jeśli pola kluczy są puste, macOS odmówił dostępu do pęku kluczy albo AirPods nie są sparowane z tym Makiem.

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

Udostępnione przez [@ikcv](https://github.com/ikcv) w [#597](https://github.com/d4rken-org/capod/pull/597#issuecomment-5877265267).

### macOS za pomocą Dostępu do pęku kluczy
{: #macos-keychain }

Ten sposób działa bez skryptu, ale [nie na każdej wersji macOS](https://github.com/d4rken-org/capod/issues/356).

1. Sparuj AirPods z Makiem.
2. Przytrzymaj <kbd>Option</kbd> i kliknij ikonę Bluetooth na pasku menu. Zanotuj adres swoich AirPods, na przykład `9C:FC:…`.
3. Otwórz **Dostęp do pęku kluczy** i wyszukaj `MobileBluetooth`. Może być kilka wpisów. Otwórz ten, którego **Konto** to adres z kroku 2.
4. Zaznacz **Pokaż hasło** i wpisz hasło, gdy zostaniesz o nie poproszony. macOS może zapytać więcej niż raz.
5. Skopiuj tekst z pola hasła. To krótki dokument XML. `MagicAccIRK` to klucz identyfikacyjny, a `MagicAccEncKey` to klucz szyfrowania:

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

Ten skrypt w Pythonie łączy się ze sparowanymi AirPods i prosi je o klucze. Jako argument podaj adres Bluetooth AirPods.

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

Udostępnione przez [@kavishdevar](https://github.com/kavishdevar) w [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031).

### Windows
{: #windows }

Nie potwierdzono jeszcze, że to działa z AirPods. [Poradnik Private BLE Device w Home Assistant](https://www.home-assistant.io/integrations/private_ble_device/#on-windows---for-any-devices-that-will-connect-to-a-computer) pokazuje, jak odczytać klucz identyfikacyjny urządzenia z rejestru Windows.

- Skopiuj wartość `IRK` z folderu nazwanego adresem AirPods. Pojedyncza wartość nazwana adresem to klasyczny klucz parowania, a nie klucz identyfikacyjny.
- CAPod oczekuje klucza identyfikacyjnego w odwrotnej kolejności bajtów. Przed wpisaniem odwróć kolejność 16 bajtów (par cyfr szesnastkowych, nie pojedynczych znaków): `00112233445566778899AABBCCDDEEFF` zmienia się w `FFEEDDCCBBAA99887766554433221100`.
- W systemie Windows nie ma znanego źródła klucza szyfrowania. Zostaw to pole puste.

Zgłoszone w [#757](https://github.com/d4rken-org/capod/discussions/757).

### Dowolny komputer z maszyną wirtualną
{: #virtual-machine }

[Poradnik @2Elvin](https://github.com/2Elvin/Capod-Related-Information) uruchamia macOS w maszynie wirtualnej, aby wyodrębnić klucze na dowolnej platformie.

## Wpisz klucze w CAPod
{: #enter-keys }

1. Otwórz **Ustawienia**, **Urządzenia** i dotknij swojego profilu.
2. Dotknij **Zaawansowane**, aby rozwinąć tę sekcję.
3. Dotknij **Klucz identyfikacyjny** i wklej klucz identyfikacyjny (`MagicAccIRK` albo `IRK` ze skryptu dla Linuksa).
4. Dotknij **Klucz szyfrowania** i wklej klucz szyfrowania (`MagicAccEncKey` albo `ENC_KEY`).
5. Zapisz profil.

CAPod przyjmuje klucze z myślnikami, ze spacjami lub bez nich, na przykład `71-44-65-1E-…`. Gdy oba klucze działają, panel pokazuje dokładne wartości procentowe baterii twoich AirPods.
