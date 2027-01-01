---
title: Ключи AirPods
description: "Для чего в CAPod нужны ключ идентификации и ключ шифрования и как получить их с Mac, ПК с Linux или Windows."
permalink: /ru/airpod-keys
lang: ru
translation_key: airpod-keys
source_hash: 3ffbf3c2b56ea34a
---
# Ключи AirPods
{: #airpods-keys }

AirPods несколько раз в секунду транслируют своё состояние по Bluetooth Low Energy (BLE). Часть каждой трансляции открыта, а часть зашифрована. Без ключей CAPod читает открытую часть: заряд с шагом 10%, состояние зарядки, крышку футляра и нахождение в ухе. Два ключа от ваших собственных AirPods открывают больше:

- **Ключ идентификации** (IRK, identity resolving key): AirPods регулярно меняют свой Bluetooth-адрес, чтобы их нельзя было отследить. Ключ идентификации позволяет CAPod узнавать ваши AirPods за каждым новым адресом, поэтому приложение никогда не спутает их с чужой парой той же модели.
- **Ключ шифрования**: расшифровывает закрытую часть трансляции, в которой есть точный уровень заряда с шагом 1%.

Ключи не меняются, с каким бы телефоном или компьютером ни были сопряжены AirPods.

> Эти ключи принадлежат вашим AirPods. Не публикуйте их в открытых issues, чатах или на скриншотах.

## Автоматическое получение
{: #automatic }

На телефонах, которые поддерживают [прямое подключение](/ru/compatibility#airpods-settings), CAPod при подключении запрашивает у AirPods оба ключа и сохраняет их в профиле, где эти AirPods выбраны как **Сопряжённое устройство**. Вам ничего делать не нужно: откройте профиль, и в разделе **Дополнительно** будет статус **Ключи заданы**.

Извлеките ключи вручную, если ваш телефон не поддерживает прямое подключение или если в разделе **Дополнительно** остаётся статус **Ключи не заданы**.

## Извлечение вручную
{: #manual }

В Android нет способа показать вам ключи, поэтому для извлечения вручную нужен компьютер, с которым сопряжены AirPods.

### macOS со скриптом
{: #macos-script }

Этот скрипт считывает ключи всех сопряжённых устройств AirPods и Beats из связки ключей macOS. Перед тем как разрешить доступ, macOS запрашивает ваш пароль.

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

Автор: [@akshaynexus](https://github.com/akshaynexus), [#597](https://github.com/d4rken-org/capod/pull/597).

### macOS с более коротким скриптом
{: #macos-posix-script }

Эта более короткая альтернатива запускается обычным `sh` и требует `python3`. Она считывает ключи первого **подключённого** устройства AirPods или Beats, поэтому сначала подключите их к Mac. Запустите её командой `sh airpod_key_retrieval_posix.sh`. Если поля ключей пустые, значит macOS отказала в доступе к связке ключей или AirPods не сопряжены с этим Mac.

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

Автор: [@ikcv](https://github.com/ikcv), [#597](https://github.com/d4rken-org/capod/pull/597#issuecomment-5877265267).

### macOS через «Связку ключей»
{: #macos-keychain }

Этот способ работает без скрипта, но [не во всех версиях macOS](https://github.com/d4rken-org/capod/issues/356).

1. Выполните сопряжение AirPods с Mac.
2. Удерживая <kbd>Option</kbd>, нажмите значок Bluetooth в строке меню. Запишите адрес ваших AirPods, например `9C:FC:…`.
3. Откройте **Связка ключей** (Keychain Access) и найдите `MobileBluetooth`. Записей может быть несколько. Откройте ту, у которой в поле **Учётная запись** (Account) указан адрес из шага 2.
4. Поставьте флажок **Показать пароль** (Show password) и введите свой пароль, когда его запросят. macOS может спросить его несколько раз.
5. Скопируйте текст из поля пароля. Это короткий XML-документ. `MagicAccIRK` это ключ идентификации, а `MagicAccEncKey` это ключ шифрования:

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

Этот скрипт на Python подключается к сопряжённым AirPods и запрашивает у них ключи. Передайте Bluetooth-адрес AirPods в качестве аргумента.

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

Автор: [@kavishdevar](https://github.com/kavishdevar), [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031).

### Windows
{: #windows }

Пока не подтверждено, что это работает с AirPods. [Руководство Private BLE Device для Home Assistant](https://www.home-assistant.io/integrations/private_ble_device/#on-windows---for-any-devices-that-will-connect-to-a-computer) показывает, как прочитать ключ идентификации устройства из реестра Windows.

- Скопируйте значение `IRK` из папки, названной по адресу AirPods. Отдельное значение, названное по адресу, это классический ключ сопряжения, а не ключ идентификации.
- CAPod ожидает ключ идентификации в обратном порядке байтов. Перед вводом переставьте 16 байтов в обратном порядке (пары шестнадцатеричных цифр, а не отдельные символы): `00112233445566778899AABBCCDDEEFF` превращается в `FFEEDDCCBBAA99887766554433221100`.
- Для ключа шифрования в Windows нет известного источника. Оставьте это поле пустым.

Сообщено в [#757](https://github.com/d4rken-org/capod/discussions/757).

### Любой компьютер с виртуальной машиной
{: #virtual-machine }

[Руководство @2Elvin](https://github.com/2Elvin/Capod-Related-Information) запускает macOS в виртуальной машине, чтобы извлечь ключи на любой платформе.

## Ввод ключей в CAPod
{: #enter-keys }

1. Откройте **Настройки**, **Устройства** и нажмите на свой профиль.
2. Нажмите **Дополнительно**, чтобы развернуть раздел.
3. Нажмите **Ключ идентификации** и вставьте ключ идентификации (`MagicAccIRK` или `IRK` из скрипта для Linux).
4. Нажмите **Ключ шифрования** и вставьте ключ шифрования (`MagicAccEncKey` или `ENC_KEY`).
5. Сохраните профиль.

CAPod принимает ключи с дефисами, с пробелами или без разделителей, например `71-44-65-1E-…`. Когда оба ключа работают, главный экран показывает точный заряд ваших AirPods в процентах.
