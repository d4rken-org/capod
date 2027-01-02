---
title: AirPods anahtarları
description: "Kimlik ve şifreleme anahtarlarının CAPod'da ne işe yaradığı ve bunları bir Mac, Linux PC veya Windows PC'den nasıl alacağınız."
permalink: /tr/airpod-keys
lang: tr
translation_key: airpod-keys
source_hash: 3ffbf3c2b56ea34a
---
# AirPods anahtarları
{: #airpods-keys }

AirPods, durumlarını saniyede birkaç kez Bluetooth Low Energy (BLE) üzerinden yayınlar. Her yayının bir kısmı herkese açık, bir kısmı şifrelidir. Anahtarlar olmadan CAPod herkese açık kısmı okur: %10'luk adımlarla pil, şarj durumu, kutu kapağı ve kulakta olma durumu. Kendi AirPods'unuzdan alınan iki anahtar daha fazlasını açar:

- **Kimlik anahtarı** (IRK, identity resolving key): AirPods, takip edilemesinler diye Bluetooth adreslerini düzenli olarak değiştirir. Kimlik anahtarı, CAPod'un AirPods'unuzu her yeni adresin ardında tanımasını sağlar, böylece onları asla aynı modelden başka birinin çiftiyle karıştırmaz.
- **Şifreleme anahtarı**: yayının %1'lik adımlarla tam pil seviyelerini içeren gizli kısmının şifresini çözer.

AirPods hangi telefon veya bilgisayarla eşleştirilmiş olursa olsun anahtarlar aynı kalır.

> Bu anahtarlar AirPods'unuza aittir. Bunları herkese açık sorun kayıtlarında, sohbetlerde veya ekran görüntülerinde paylaşmayın.

## Otomatik alma
{: #automatic }

[Doğrudan bağlantıyı](/tr/compatibility#airpods-settings) destekleyen telefonlarda CAPod, bağlandığında AirPods'tan her iki anahtarı ister ve bunları **Eşleştirilmiş cihaz**'ı bu AirPods olan profile kaydeder. Sizin bir şey yapmanız gerekmez: profili açın, **Gelişmiş** bölümünde **Anahtarlar ayarlandı** yazar.

Telefonunuz doğrudan bağlantıyı desteklemiyorsa veya **Gelişmiş** bölümünde hâlâ **Anahtarlar ayarlanmadı** yazıyorsa anahtarları elle çıkarın.

## Elle çıkarma
{: #manual }

Android anahtarları size göstermenin bir yolunu sunmaz, bu yüzden elle çıkarma için AirPods'un eşleştirildiği bir bilgisayar gerekir.

### Betik ile macOS
{: #macos-script }

Bu betik, eşleştirilmiş her AirPods veya Beats cihazının anahtarlarını macOS anahtar zincirinden okur. macOS erişime izin vermeden önce parolanızı sorar.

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

[@akshaynexus](https://github.com/akshaynexus) tarafından [#597](https://github.com/d4rken-org/capod/pull/597) ile katkıda bulunuldu.

### Daha kısa bir betik ile macOS
{: #macos-posix-script }

Bu daha kısa alternatif düz `sh` ile çalışır ve `python3` gerektirir. **Bağlı** ilk AirPods veya Beats cihazının anahtarlarını okur, bu yüzden önce onları Mac'e bağlayın. `sh airpod_key_retrieval_posix.sh` ile çalıştırın. Anahtar alanları boş çıkarsa macOS anahtar zinciri erişimini reddetmiştir ya da AirPods bu Mac ile eşleştirilmemiştir.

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

[@ikcv](https://github.com/ikcv) tarafından [#597](https://github.com/d4rken-org/capod/pull/597#issuecomment-5877265267) ile katkıda bulunuldu.

### Anahtar Zinciri Erişimi ile macOS
{: #macos-keychain }

Bu yöntem betik gerektirmez, ancak [her macOS sürümünde çalışmaz](https://github.com/d4rken-org/capod/issues/356).

1. AirPods'u Mac ile eşleştirin.
2. <kbd>Option</kbd> tuşunu basılı tutup menü çubuğundaki Bluetooth simgesine tıklayın. AirPods'unuzun adresini not edin, örneğin `9C:FC:…`.
3. **Anahtar Zinciri Erişimi**'ni açın ve `MobileBluetooth` araması yapın. Birden fazla kayıt olabilir. **Hesap** değeri 2. adımdaki adres olan kaydı açın.
4. **Parolayı göster**'i işaretleyin ve istendiğinde parolanızı girin. macOS birden fazla kez sorabilir.
5. Parola alanındaki metni kopyalayın. Bu kısa bir XML belgesidir. `MagicAccIRK` kimlik anahtarı, `MagicAccEncKey` ise şifreleme anahtarıdır:

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

Bu Python betiği eşleştirilmiş AirPods'a bağlanır ve onlardan anahtarlarını ister. AirPods'un Bluetooth adresini argüman olarak verin.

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

[@kavishdevar](https://github.com/kavishdevar) tarafından [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031) içinde katkıda bulunuldu.

### Windows
{: #windows }

AirPods ile çalıştığı henüz doğrulanmadı. [Home Assistant Private BLE Device kılavuzu](https://www.home-assistant.io/integrations/private_ble_device/#on-windows---for-any-devices-that-will-connect-to-a-computer), bir cihazın kimlik anahtarının Windows kayıt defterinden nasıl okunacağını gösterir.

- `IRK` değerini AirPods'un adresiyle adlandırılmış klasörden kopyalayın. Adresle adlandırılmış tek bir değer klasik eşleştirme anahtarıdır, kimlik anahtarı değildir.
- CAPod kimlik anahtarını ters bayt sırasıyla bekler. Girmeden önce 16 baytın sırasını ters çevirin (tek tek karakterleri değil, onaltılık rakam çiftlerini): `00112233445566778899AABBCCDDEEFF`, `FFEEDDCCBBAA99887766554433221100` olur.
- Windows'ta şifreleme anahtarı için bilinen bir kaynak yok. O alanı boş bırakın.

[#757](https://github.com/d4rken-org/capod/discussions/757) içinde bildirildi.

### Sanal makineyle herhangi bir bilgisayar
{: #virtual-machine }

[@2Elvin'in kılavuzu](https://github.com/2Elvin/Capod-Related-Information), anahtarları herhangi bir platformda çıkarmak için macOS'u sanal makinede çalıştırır.

## Anahtarları CAPod'a girin
{: #enter-keys }

1. **Ayarlar**, **Cihazlar**'ı açın ve profilinize dokunun.
2. Genişletmek için **Gelişmiş**'e dokunun.
3. **Kimlik anahtarı**'na dokunun ve kimlik anahtarını yapıştırın (`MagicAccIRK` veya Linux betiğindeki `IRK`).
4. **Şifreleme anahtarı**'na dokunun ve şifreleme anahtarını yapıştırın (`MagicAccEncKey` veya `ENC_KEY`).
5. Profili kaydedin.

CAPod anahtarları tirelerle, boşluklarla veya hiçbiri olmadan kabul eder, örneğin `71-44-65-1E-…`. İki anahtar da çalıştığında ana ekran AirPods'unuz için tam pil yüzdelerini gösterir.
