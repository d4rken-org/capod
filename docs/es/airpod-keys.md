---
title: Claves de los AirPods
description: "Qué hacen las claves de identidad y de cifrado en CAPod, y cómo obtenerlas desde un Mac, un PC con Linux o un PC con Windows."
permalink: /es/airpod-keys
lang: es
translation_key: airpod-keys
source_hash: 379c347cc8a6f3a7
---
# Claves de los AirPods
{: #airpods-keys }

Los AirPods emiten su estado por Bluetooth Low Energy (BLE) varias veces por segundo. Una parte de cada emisión es pública y otra está cifrada. Sin claves, CAPod lee la parte pública: la batería en pasos del 10 %, el estado de carga, la tapa del estuche y la detección en el oído. Dos claves de tus propios AirPods desbloquean más:

- **Clave de identidad** (IRK, identity resolving key): los AirPods cambian su dirección Bluetooth con regularidad para que no se les pueda rastrear. La clave de identidad permite a CAPod reconocer tus AirPods detrás de cada nueva dirección, así que nunca los confunde con otro par del mismo modelo de otra persona.
- **Clave de cifrado**: descifra la parte privada de la emisión, que contiene los niveles de batería exactos en pasos del 1 %.

Las claves son las mismas sin importar con qué teléfono u ordenador estén emparejados los AirPods.

> Estas claves pertenecen a tus AirPods. No las publiques en incidencias públicas, chats ni capturas de pantalla.

## Obtención automática
{: #automatic }

En los teléfonos que admiten la [conexión directa](/es/compatibility#airpods-settings), CAPod pide ambas claves a los AirPods al conectarse y las guarda en el perfil cuyo **Dispositivo emparejado** son esos AirPods. No tienes que hacer nada: abre el perfil y ambas claves indican **Configurado**.

Extrae las claves manualmente si tu teléfono no admite la conexión directa o si las claves siguen en **No establecido**.

## Extracción manual
{: #manual }

Android no tiene forma de mostrarte las claves, así que la extracción manual necesita un ordenador con el que estén emparejados los AirPods.

### macOS con un script
{: #macos-script }

Este script lee las claves de todos los AirPods o dispositivos Beats emparejados desde el llavero de macOS. macOS pide tu contraseña antes de permitir el acceso.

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

Aportado por [@akshaynexus](https://github.com/akshaynexus) en [#597](https://github.com/d4rken-org/capod/pull/597).

### macOS con Acceso a Llaveros
{: #macos-keychain }

Funciona sin script, pero [no en todas las versiones de macOS](https://github.com/d4rken-org/capod/issues/356).

1. Empareja los AirPods con el Mac.
2. Mantén pulsada <kbd>Option</kbd> y haz clic en el icono de Bluetooth de la barra de menús. Apunta la dirección de tus AirPods, por ejemplo `9C:FC:…`.
3. Abre **Acceso a Llaveros** y busca `MobileBluetooth`. Puede haber varias entradas. Abre aquella cuya **Cuenta** sea la dirección del paso 2.
4. Marca **Mostrar contraseña** e introduce tu contraseña cuando se te pida. Puede que macOS la pida más de una vez.
5. Copia el texto del campo de contraseña. Es un documento XML corto. `MagicAccIRK` es la clave de identidad y `MagicAccEncKey` es la clave de cifrado:

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

Este script de Python se conecta a unos AirPods emparejados y les pide sus claves. Pasa la dirección Bluetooth de los AirPods como argumento.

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

Aportado por [@kavishdevar](https://github.com/kavishdevar) en [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031).

### Windows
{: #windows }

La [integración Private BLE Device de Home Assistant](https://www.home-assistant.io/integrations/private_ble_device/) puede obtener la clave de identidad en Windows.

### Cualquier ordenador con una máquina virtual
{: #virtual-machine }

[La guía de @2Elvin](https://github.com/2Elvin/Capod-Related-Information) ejecuta macOS en una máquina virtual para extraer las claves en cualquier plataforma.

## Introducir las claves en CAPod
{: #enter-keys }

1. Abre **Ajustes**, **Dispositivos** y toca tu perfil.
2. Toca **Clave de Identidad** y pega la clave de identidad (`MagicAccIRK`, o `IRK` del script de Linux).
3. Toca **Clave de cifrado** y pega la clave de cifrado (`MagicAccEncKey`, o `ENC_KEY`).
4. Guarda el perfil.

CAPod acepta las claves con guiones, con espacios o sin ninguno de ellos, por ejemplo `71-44-65-1E-…`. Cuando ambas claves funcionan, el panel principal muestra porcentajes de batería exactos para tus AirPods.
