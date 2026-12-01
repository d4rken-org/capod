---
layout: plain
permalink: /security
title: "Security"
---

# Security

## Verifying APK authenticity

You can verify a downloaded or installed APK against the fingerprints below using
[`apksigner`](https://developer.android.com/tools/apksigner) or
[AppVerifier](https://github.com/soupslurpr/AppVerifier):

```bash
apksigner verify --print-certs eu.darken.capod-*.apk
```

### FOSS build (GitHub Releases, F-Droid, IzzyOnDroid)

F-Droid builds CAPod reproducibly and ships the APK with the developer's signature, so all three
sources use the same key.

```
SHA-256: 67:29:F9:DE:72:B4:FC:A9:96:15:B2:2F:98:44:00:AD:1F:3D:AA:24:11:D8:B1:E0:9F:32:1B:03:8F:AC:85:ED
SHA-1:   C0:44:7D:1E:20:C6:22:18:72:B8:43:09:EF:42:6E:0A:CE:AE:FF:05
MD5:     44:31:3F:00:E7:16:CD:E3:4E:FC:00:B7:2D:97:87:89
```

### Google Play build

```
SHA-256: D4:9B:85:6E:CE:6B:40:02:F8:24:BD:3F:50:03:72:2A:8B:76:FA:AC:14:E3:73:69:6A:15:DE:30:97:DC:74:73
SHA-1:   29:C0:A7:06:61:FD:F8:35:10:B2:1E:E1:14:32:E1:77:E1:A6:35:28
```

The two builds are signed with different keys, so Android won't install one over the other. To
switch between Google Play and the FOSS build, uninstall CAPod first.
