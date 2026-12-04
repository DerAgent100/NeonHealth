# Herkunft und Lizenz

NeonHealth steht unter der **GNU Affero General Public License v3.0** (siehe `LICENSE`),
weil es Code aus Gadgetbridge enthält.

## Übernommener Code: Gadgetbridge

- Projekt: Gadgetbridge – https://codeberg.org/Freeyourgadget/Gadgetbridge
- Lizenz: AGPL-3.0
- Stand: Commit `876de81`
- Ort in NeonHealth: `huawei/src/main/java/nodomain/freeyourgadget/gadgetbridge/`

Übernommen (unverändert, mit den ursprünglichen Copyright-Köpfen):

- `devices/huawei/packets/*` – Huawei-Protokollpakete
- `devices/huawei/HuaweiPacket`, `HuaweiTLV`, `HuaweiCrypto`, `HuaweiConstants`, `HuaweiUtil`,
  `HuaweiMusicUtils`, `HuaweiRunPaceConfig`, `HuaweiReportThreshold`, `HuaweiHeartRateZones`,
  `HuaweiHeartRateZonesSpec`
- `service/devices/huawei/datasync/HuaweiDataSyncCommon`
- `model/heartratezones/*` (ohne `HeartRateZonesResolver`), `model/Contact`, `impl/GBDeviceMusic`
- `util/StringUtils`, `util/CryptoUtils`, `util/CheckSums`, `util/gson/GsonSerialized`

## Eigene Ersatzklassen (Shims)

Diese Klassen ersetzen gleichnamige Gadgetbridge-Klassen mit dem Minimum, das der Protokoll-Kern braucht,
und sind im Kopf als „NeonHealth – Ersatzklasse“ markiert:

`GBApplication`, `R`, `util/GB`, `impl/GBDevice`, `model/ActivityUser`, `util/preferences/DevicePrefs`,
`service/btle/AbstractBTLEDeviceSupport`, `devices/huawei/HuaweiCoordinator`, `devices/huawei/HuaweiState`,
`service/devices/huawei/HuaweiOTAManager`, `service/devices/huawei/requests/Set*Request` (nur Aufzählungen).

Verbindung, Kopplung, Datenabruf und Einstellungen sind in NeonHealth neu geschrieben (Kotlin),
nach dem Vorbild der Abläufe in Gadgetbridge.
