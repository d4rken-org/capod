---
title: Chaves dos AirPods
description: "O que as chaves de identidade e de criptografia fazem no CAPod e como obtê-las em um Mac, um PC com Linux ou um PC com Windows."
permalink: /pt-br/airpod-keys
lang: pt-BR
translation_key: airpod-keys
source_hash: 3ffbf3c2b56ea34a
---
# Chaves dos AirPods
{: #airpods-keys }

Os AirPods transmitem o seu status por Bluetooth Low Energy (BLE) várias vezes por segundo. Parte de cada transmissão é pública e parte é criptografada. Sem as chaves, o CAPod lê a parte pública: bateria em passos de 10%, estado de carregamento, tampa do estojo e uso no ouvido. Duas chaves dos seus próprios AirPods liberam mais:

- **Chave de Identidade** (IRK, identity resolving key): os AirPods trocam o endereço Bluetooth regularmente para não poderem ser rastreados. A chave de identidade permite que o CAPod reconheça os seus AirPods em cada novo endereço, então ele nunca os confunde com o par de outra pessoa do mesmo modelo.
- **Chave de Criptografia**: descriptografa a parte privada da transmissão, que traz os níveis exatos de bateria em passos de 1%.

As chaves continuam as mesmas, não importa com qual telefone ou computador os AirPods estejam pareados.

> Essas chaves pertencem aos seus AirPods. Não as publique em relatos públicos, chats ou capturas de tela.

## Obtenção automática
{: #automatic }

Em telefones com suporte à [conexão direta](/pt-br/compatibility#airpods-settings), o CAPod pede as duas chaves aos AirPods ao se conectar e as salva no perfil cujo **Dispositivo pareado** são esses AirPods. Você não precisa fazer nada: abra o perfil e **Avançado** mostra **Chaves definidas**.

Extraia as chaves manualmente se o seu telefone não oferecer suporte à conexão direta ou se **Avançado** continuar mostrando **Chaves não definidas**.

## Extração manual
{: #manual }

O Android não tem como mostrar as chaves, então a extração manual exige um computador com o qual os AirPods estejam pareados.

### macOS com um script
{: #macos-script }

Este script lê as chaves de todos os AirPods ou dispositivos Beats pareados a partir do chaveiro do macOS. O macOS pede a sua senha antes de permitir o acesso.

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

Contribuição de [@akshaynexus](https://github.com/akshaynexus) em [#597](https://github.com/d4rken-org/capod/pull/597).

### macOS com um script mais curto
{: #macos-posix-script }

Esta alternativa mais curta roda com o `sh` simples e precisa do `python3`. Ela lê as chaves do primeiro dispositivo AirPods ou Beats **conectado**, então conecte-os ao Mac antes. Execute com `sh airpod_key_retrieval_posix.sh`. Se os campos das chaves vierem vazios, o macOS negou o acesso ao chaveiro ou os AirPods não estão pareados com este Mac.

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

Contribuição de [@ikcv](https://github.com/ikcv) em [#597](https://github.com/d4rken-org/capod/pull/597#issuecomment-5877265267).

### macOS com o Acesso às Chaves
{: #macos-keychain }

Isso funciona sem script, mas [não em todas as versões do macOS](https://github.com/d4rken-org/capod/issues/356).

1. Pareie os AirPods com o Mac.
2. Segure <kbd>Option</kbd> e clique no ícone de Bluetooth na barra de menus. Anote o endereço dos seus AirPods, por exemplo `9C:FC:…`.
3. Abra o **Acesso às Chaves** e pesquise por `MobileBluetooth`. Pode haver várias entradas. Abra aquela cuja **Conta** é o endereço do passo 2.
4. Marque **Mostrar senha** e digite a sua senha quando for solicitada. O macOS pode pedir mais de uma vez.
5. Copie o texto do campo de senha. É um pequeno documento XML. `MagicAccIRK` é a chave de identidade e `MagicAccEncKey` é a chave de criptografia:

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

Este script em Python se conecta aos AirPods pareados e pede as chaves a eles. Passe o endereço Bluetooth dos AirPods como argumento.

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

Contribuição de [@kavishdevar](https://github.com/kavishdevar) em [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031).

### Windows
{: #windows }

Ainda não foi confirmado que funciona com AirPods. O [guia do Private BLE Device do Home Assistant](https://www.home-assistant.io/integrations/private_ble_device/#on-windows---for-any-devices-that-will-connect-to-a-computer) mostra como ler a chave de identidade de um dispositivo no registro do Windows.

- Copie o valor `IRK` da pasta com o nome do endereço dos AirPods. Um valor avulso com o nome do endereço é a chave de pareamento clássica, não uma chave de identidade.
- O CAPod espera a chave de identidade na ordem de bytes inversa. Inverta a ordem dos 16 bytes (pares de dígitos hexadecimais, não caracteres individuais) antes de inseri-la: `00112233445566778899AABBCCDDEEFF` vira `FFEEDDCCBBAA99887766554433221100`.
- O Windows não tem nenhuma fonte conhecida para a chave de criptografia. Deixe esse campo vazio.

Relatado em [#757](https://github.com/d4rken-org/capod/discussions/757).

### Qualquer computador com uma máquina virtual
{: #virtual-machine }

O [guia de @2Elvin](https://github.com/2Elvin/Capod-Related-Information) roda o macOS em uma máquina virtual para extrair as chaves em qualquer plataforma.

## Insira as chaves no CAPod
{: #enter-keys }

1. Abra **Configurações**, **Dispositivos** e toque no seu perfil.
2. Toque em **Avançado** para expandir.
3. Toque em **Chave de identidade** e cole a chave de identidade (`MagicAccIRK`, ou `IRK` do script para Linux).
4. Toque em **Chave de criptografia** e cole a chave de criptografia (`MagicAccEncKey`, ou `ENC_KEY`).
5. Salve o perfil.

O CAPod aceita as chaves com hifens, com espaços ou sem nenhum dos dois, por exemplo `71-44-65-1E-…`. Quando as duas chaves funcionam, o painel mostra porcentagens exatas de bateria para os seus AirPods.
