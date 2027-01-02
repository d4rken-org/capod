---
title: AirPods 密钥
description: "CAPod 中身份密钥和加密密钥的作用，以及如何从 Mac、Linux 电脑或 Windows 电脑获取它们。"
permalink: /zh-hans/airpod-keys
lang: zh-Hans
translation_key: airpod-keys
source_hash: 3ffbf3c2b56ea34a
---
# AirPods 密钥
{: #airpods-keys }

AirPods 每秒会通过低功耗蓝牙（BLE）多次广播自身状态。每条广播一部分是公开的，一部分是加密的。没有密钥时，CAPod 读取公开部分：以 10% 为单位的电量、充电状态、充电仓盖状态和入耳状态。来自您自己 AirPods 的两个密钥可以解锁更多信息：

- **身份密钥**（IRK，identity resolving key，身份解析密钥）：AirPods 会定期更换蓝牙地址，以防被追踪。身份密钥让 CAPod 在每个新地址背后都能认出您的 AirPods，因此绝不会把它们与别人同型号的耳机混淆。
- **加密密钥**：解密广播的私有部分，其中包含以 1% 为单位的精确电量。

无论 AirPods 与哪台手机或电脑配对，这两个密钥都保持不变。

> 这些密钥属于您的 AirPods。请不要在公开的 issue、聊天或屏幕截图中发布它们。

## 自动获取
{: #automatic }

在支持 [直接连接](/zh-hans/compatibility#airpods-settings) 的手机上，CAPod 连接时会向 AirPods 请求这两个密钥，并保存到以这副 AirPods 作为 **已配对的设备** 的配置文件中。您无需做任何操作：打开配置文件，**高级** 会显示 **已设置密钥**。

如果您的手机不支持直接连接，或者 **高级** 一直显示 **未设置密钥**，请手动提取密钥。

## 手动提取
{: #manual }

Android 无法向您显示这些密钥，因此手动提取需要一台与 AirPods 配对过的电脑。

### macOS：使用脚本
{: #macos-script }

此脚本从 macOS 钥匙串中读取所有已配对 AirPods 或 Beats 设备的密钥。macOS 会在允许访问前要求输入您的密码。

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

由 [@akshaynexus](https://github.com/akshaynexus) 在 [#597](https://github.com/d4rken-org/capod/pull/597) 中贡献。

### macOS：使用更短的脚本
{: #macos-posix-script }

这个更短的替代方案用普通的 `sh` 即可运行，需要 `python3`。它读取第一个 **已连接** 的 AirPods 或 Beats 设备的密钥，因此请先将其连接到 Mac。使用 `sh airpod_key_retrieval_posix.sh` 运行。如果密钥栏为空，说明 macOS 拒绝了钥匙串访问，或者 AirPods 未与这台 Mac 配对。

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

由 [@ikcv](https://github.com/ikcv) 在 [#597](https://github.com/d4rken-org/capod/pull/597#issuecomment-5877265267) 中贡献。

### macOS：使用钥匙串访问
{: #macos-keychain }

这种方法不需要脚本，但[并非在所有 macOS 版本上都有效](https://github.com/d4rken-org/capod/issues/356)。

1. 将 AirPods 与 Mac 配对。
2. 按住 <kbd>Option</kbd> 并点击菜单栏中的蓝牙图标。记下您 AirPods 的地址，例如 `9C:FC:…`。
3. 打开 **钥匙串访问** 并搜索 `MobileBluetooth`。可能会有多个条目。打开 **账户** 为第 2 步中地址的那个条目。
4. 勾选 **显示密码**，并在系统要求时输入您的密码。macOS 可能会要求输入不止一次。
5. 复制密码栏中的文本。它是一段简短的 XML 文档。`MagicAccIRK` 是身份密钥，`MagicAccEncKey` 是加密密钥：

```xml
<key>MagicAccEncKey</key>
<string>3A-9C-81-57-E6-44-7F-F2-FB-8E-07-63-6C-99-E1-29</string>
<key>MagicAccIRK</key>
<string>71-44-65-1E-E2-CA-D1-26-F2-4E-20-EE-3E-CC-DE-77</string>
```

### Linux
{: #linux }

此 Python 脚本会连接已配对的 AirPods 并向它们请求密钥。请将 AirPods 的蓝牙地址作为参数传入。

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

由 [@kavishdevar](https://github.com/kavishdevar) 在 [#290](https://github.com/d4rken-org/capod/issues/290#issuecomment-3046151031) 中贡献。

### Windows
{: #windows }

尚未确认此方法适用于 AirPods。[Home Assistant 的 Private BLE Device 指南](https://www.home-assistant.io/integrations/private_ble_device/#on-windows---for-any-devices-that-will-connect-to-a-computer) 介绍了如何从 Windows 注册表中读取设备的身份密钥。

- 从以 AirPods 地址命名的文件夹中复制 `IRK` 值。以地址命名的单个值是经典配对密钥，而不是身份密钥。
- CAPod 要求身份密钥采用相反的字节顺序。输入前请将这 16 个字节（成对的十六进制数字，而不是单个字符）的顺序反转：`00112233445566778899AABBCCDDEEFF` 变为 `FFEEDDCCBBAA99887766554433221100`。
- Windows 上没有已知的加密密钥来源。请将该栏留空。

在 [#757](https://github.com/d4rken-org/capod/discussions/757) 中报告。

### 任意电脑：使用虚拟机
{: #virtual-machine }

[@2Elvin 的指南](https://github.com/2Elvin/Capod-Related-Information) 在虚拟机中运行 macOS，从而在任何平台上提取密钥。

## 在 CAPod 中输入密钥
{: #enter-keys }

1. 打开 **设置**、**设备**，然后点击您的配置文件。
2. 点击 **高级** 将其展开。
3. 点击 **身份密钥（Identity key）** 并粘贴身份密钥（`MagicAccIRK`，或 Linux 脚本输出的 `IRK`）。
4. 点击 **加密密钥（Encryption key）** 并粘贴加密密钥（`MagicAccEncKey`，或 `ENC_KEY`）。
5. 保存配置文件。

CAPod 接受带短横线、带空格或两者都不带的密钥，例如 `71-44-65-1E-…`。两个密钥都生效后，概览会显示您 AirPods 的精确电量百分比。
