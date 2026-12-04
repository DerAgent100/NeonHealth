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
- `service/devices/huawei/requests/*` – Anfrage-Schicht (Kopplung, Anmeldung, Daten, Einstellungen);
  nicht übernommen: Kopfhörer, Zifferblätter, Firmware, Dateiübertragung, Kamera, Kontakte, Wetter, Musik
- `service/devices/huawei/ResponseManager`, `HiChainPakeUtils`
- `devices/huawei/HuaweiState`, `HuaweiDeviceStateManager`, `HuaweiStressParser`
- `activities/devicesettings/DeviceSettingsPreferenceConst`
- `model/BatteryState`, `DistanceUnit`, `TemperatureUnit`, `FindDeviceTarget`, `NotificationType`

### Von NeonHealth geänderte Gadgetbridge-Dateien

- `requests/GetStepDataRequest` – Schrittdaten gehen an NeonHealth statt in die Gadgetbridge-Datenbank
- `requests/Request` – eigene Aufzählung `OperationStatus` statt der MiBand-Klasse
- `requests/SetNavigateOnRotateRequest` – eigener Einstellungsschlüssel statt MiBand-Konstante
- `devices/huawei/HuaweiState` – Kamera-Fernbedienung und App-Verwaltung entfernt

## Eigene Ersatzklassen (Shims)

Diese Klassen ersetzen gleichnamige Gadgetbridge-Klassen mit dem Minimum, das der Protokoll-Kern braucht,
und sind im Kopf als „NeonHealth – Ersatzklasse“ markiert:

`GBApplication`, `R`, `util/GB`, `impl/GBDevice`, `model/ActivityUser`, `util/preferences/DevicePrefs`,
`service/btle/AbstractBTLEDeviceSupport`, `devices/huawei/HuaweiCoordinator`, `devices/huawei/HuaweiState`,
`service/devices/huawei/HuaweiOTAManager`, `service/devices/huawei/requests/Set{ANCMode,AudioMode,BetterAudioQuality,VoiceBoost}Request`
(nur Aufzählungen), `service/btle/TransactionBuilder`, `service/btbr/*`, `service/devices/huawei/HuaweiDualChannelHelper`,
`service/devices/huawei/HuaweiNotificationsManager`, `service/devices/huawei/datasync/HuaweiDataSyncNotificationPictures`,
`deviceevents/*`, `entities/Alarm`, `model/{Alarm,CallSpec,NotificationSpec,DeviceType,GenericItem}`, `util/{AlarmUtils,GBPrefs}`.

## Eigener Code (kein Gadgetbridge-Code)

- `service/devices/huawei/HuaweiSupportProvider` – Steuerklasse mit Verbindungsablauf
  (Link-Parameter → Sicherheitsaushandlung → Anmeldung → Einrichtung), Schlüsselverwaltung, Weitergabe der Daten
- `service/devices/huawei/AsynchronousResponse` – Weitergabe unaufgeforderter Pakete
- `de/neonhealth/huawei/Transport` – Schnittstelle zum Bluetooth-Transport

Verbindung, Kopplung, Datenabruf und Einstellungen sind in NeonHealth neu geschrieben (Kotlin),
nach dem Vorbild der Abläufe in Gadgetbridge.
