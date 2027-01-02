---
title: مفاتيح AirPods
description: "ما يفعله مفتاحا الهوية والتشفير في CAPod، وكيفية الحصول عليهما من جهاز Mac أو حاسوب يعمل بنظام Linux أو Windows."
permalink: /ar/airpod-keys
lang: ar
translation_key: airpod-keys
source_hash: 3ffbf3c2b56ea34a
---
# مفاتيح AirPods
{: #airpods-keys }

تبث سماعات AirPods حالتها عبر البلوتوث منخفض الطاقة (BLE) عدة مرات في الثانية. جزء من كل بث علني وجزء مشفّر. بدون المفاتيح، يقرأ CAPod الجزء العلني: البطارية بخطوات قدرها 10%، وحالة الشحن، وغطاء الحافظة، وحالة الوجود في الأذن. يتيح مفتاحان من سماعات AirPods الخاصة بك المزيد:

- **مفتاح الهوية** (IRK، أي identity resolving key، مفتاح تحليل الهوية): تغيّر سماعات AirPods عنوان البلوتوث الخاص بها بانتظام كي لا يمكن تتبّعها. يتيح مفتاح الهوية لتطبيق CAPod التعرّف على سماعات AirPods الخاصة بك خلف كل عنوان جديد، فلا يخلط بينها وبين زوج من الطراز نفسه يخص شخصًا آخر.
- **مفتاح التشفير**: يفك تشفير الجزء الخاص من البث، الذي يتضمن مستويات البطارية الدقيقة بخطوات قدرها 1%.

يبقى المفتاحان كما هما بغض النظر عن الهاتف أو الحاسوب الذي تقترن به سماعات AirPods.

> هذان المفتاحان يخصّان سماعات AirPods الخاصة بك. لا تنشرهما في المشكلات العلنية أو المحادثات أو لقطات الشاشة.

## الاسترداد التلقائي
{: #automatic }

على الهواتف التي تدعم [الاتصال المباشر](/ar/compatibility#airpods-settings)، يطلب CAPod المفتاحين من سماعات AirPods عند الاتصال بها، ويحفظهما في الملف التعريفي الذي يكون **الجهاز المُقرَن** فيه هو سماعات AirPods هذه. لا شيء عليك فعله: افتح الملف التعريفي وسيعرض قسم **متقدّم** عبارة **تم ضبط المفاتيح**.

استخرج المفتاحين يدويًا إذا كان هاتفك لا يدعم الاتصال المباشر، أو إذا ظل قسم **متقدّم** يعرض **لم تُضبط المفاتيح**.

## الاستخراج اليدوي
{: #manual }

لا يوفّر Android طريقة لعرض المفتاحين لك، لذلك يحتاج الاستخراج اليدوي إلى حاسوب مقترن بسماعات AirPods.

### macOS باستخدام سكربت
{: #macos-script }

يقرأ هذا السكربت مفاتيح كل أجهزة AirPods أو Beats المقترنة من سلسلة مفاتيح macOS. يطلب macOS كلمة السر قبل السماح بالوصول.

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

ساهم به [@akshaynexus](https://github.com/akshaynexus) في [#597](https://github.com/d4rken-org/capod/pull/597).

### macOS باستخدام سكربت أقصر
{: #macos-posix-script }

هذا البديل الأقصر يعمل باستخدام `sh` العادي ويحتاج إلى `python3`. يقرأ مفاتيح أول جهاز AirPods أو Beats **متصل**، لذا صِلها بجهاز Mac أولًا. شغّله باستخدام `sh airpod_key_retrieval_posix.sh`. إذا ظهرت حقول المفاتيح فارغة، فإما أن macOS رفض الوصول إلى سلسلة المفاتيح أو أن سماعات AirPods غير مقترنة بجهاز Mac هذا.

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

ساهم به [@ikcv](https://github.com/ikcv) في [#597](https://github.com/d4rken-org/capod/pull/597#issuecomment-5877265267).

### macOS باستخدام Keychain Access
{: #macos-keychain }

تعمل هذه الطريقة بدون سكربت، لكن [ليس على كل إصدارات macOS](https://github.com/d4rken-org/capod/issues/356).

1. اقرن سماعات AirPods بجهاز Mac.
2. اضغط مع الاستمرار على <kbd>Option</kbd> وانقر أيقونة البلوتوث في شريط القائمة. دوّن عنوان سماعات AirPods الخاصة بك، مثلًا `9C:FC:…`.
3. افتح **Keychain Access** وابحث عن `MobileBluetooth`. قد توجد عدة إدخالات. افتح الإدخال الذي يكون **Account** فيه هو العنوان من الخطوة 2.
4. حدّد **Show password** وأدخل كلمة السر عند الطلب. قد يطلبها macOS أكثر من مرة.
5. انسخ النص من حقل كلمة السر. إنه مستند XML قصير. `MagicAccIRK` هو مفتاح الهوية و`MagicAccEncKey` هو مفتاح التشفير:

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

يتصل سكربت Python هذا بسماعات AirPods المقترنة ويطلب منها مفاتيحها. مرّر عنوان البلوتوث لسماعات AirPods وسيطًا.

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

ساهم به [@kavishdevar](https://github.com/kavishdevar) في [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031).

### Windows
{: #windows }

لم يتم التأكد بعد من أن هذه الطريقة تعمل مع سماعات AirPods. يشرح [دليل Private BLE Device في Home Assistant](https://www.home-assistant.io/integrations/private_ble_device/#on-windows---for-any-devices-that-will-connect-to-a-computer) كيفية قراءة مفتاح الهوية لجهاز ما من سجل Windows.

- انسخ قيمة `IRK` من المجلد الذي يحمل اسم عنوان سماعات AirPods. القيمة المنفردة التي تحمل اسم العنوان هي مفتاح الاقتران الكلاسيكي، وليست مفتاح هوية.
- يتوقع CAPod مفتاح الهوية بترتيب البايتات المعاكس. اعكس ترتيب البايتات الستة عشر (أزواج الأرقام الست عشرية، لا الأحرف المفردة) قبل إدخاله: `00112233445566778899AABBCCDDEEFF` تصبح `FFEEDDCCBBAA99887766554433221100`.
- لا يوجد في Windows مصدر معروف لمفتاح التشفير. اترك ذلك الحقل فارغًا.

تم الإبلاغ عنه في [#757](https://github.com/d4rken-org/capod/discussions/757).

### أي حاسوب باستخدام آلة افتراضية
{: #virtual-machine }

يشغّل [دليل @2Elvin](https://github.com/2Elvin/Capod-Related-Information) نظام macOS في آلة افتراضية لاستخراج المفتاحين على أي منصة.

## إدخال المفتاحين في CAPod
{: #enter-keys }

1. افتح **الإعدادات**، **الأجهزة** واضغط ملفك التعريفي.
2. اضغط **متقدّم** لتوسيعه.
3. اضغط **مفتاح الهوية** والصق مفتاح الهوية (`MagicAccIRK`، أو `IRK` من سكربت Linux).
4. اضغط **مفتاح التشفير** والصق مفتاح التشفير (`MagicAccEncKey`، أو `ENC_KEY`).
5. احفظ الملف التعريفي.

يقبل CAPod المفتاحين مع الشرطات أو المسافات أو بدونهما، مثلًا `71-44-65-1E-…`. بمجرد أن يعمل المفتاحان، تعرض لوحة المعلومات نسب البطارية الدقيقة لسماعات AirPods الخاصة بك.
