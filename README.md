# NeonHealth

Eigene Gesundheits-App für **Android** und **Windows** im Neon-Stil. Sie liest die Daten des Huawei Band (über Health Connect), zeigt tiefere Auswertungen, hat ein Tagebuch mit Zusatzfunktionen, gleicht Handy und PC ab und sendet den Live-Puls an **VRChat** (OSC, Pulsoid-kompatibel).

Nur für den privaten Gebrauch. Installation per APK (Handy) und EXE oder MSI (PC), kein Play Store.

---

## Funktionen

| Bereich | Was drin ist |
|---|---|
| **Startseite** | Live-Puls oder letzter gespeicherter Puls des Tages mit Uhrzeit, Schritte, Schlaf, Vitalwerte, Training, Gewicht, Wasser, Stimmung, Ziele, VRChat |
| **Detailansicht** | Tag / Woche / Monat / Jahr, Kennzahlen, **Erkenntnisse** (z. B. „Nach Trainingstagen schläfst du 14 min länger“), **Vergleich** zweier Werte (30 Tage, mit Korrelation), **Einfluss aus dem Tagebuch** (Stichworte wie Kaffee, VR, Alkohol) |
| **Eingabe** | Schnellmenü (+), ausführlicher Tageseintrag, Zeitstrahl mit Ein-Tipp-Leiste und Rückgängig |
| **Eigene Daten** | Gewicht, Wasser, Mahlzeiten/Kalorien, Stimmung, Notizen, Stichworte, Ziele, Erinnerungen |
| **VRChat OSC** | Chatbox-Designer mit Platzhaltern, Pulsoid-Parameter `HR` (int) + `isHRBeat` (bool), optional `Steps`, `SleepScore`, `SpO2`, `Stress` |
| **Abgleich** | Im WLAN direkt Handy ↔ PC, unterwegs über ein **privates GitHub-Repo**; immer **AES-256-verschlüsselt** mit deinem Passwort |
| **Hintergrund** | Handy: Live-Puls + OSC (Vordergrund-Dienst), Abgleich + Erinnerungen (alle 15 min). PC: Infobereich-Symbol, Autostart |
| **Darstellung** | Neon-Dunkel, Hell oder automatisch nach System |

## So fließen die Daten

```
Huawei Band ──► Huawei Health ──► Health Sync ──► Health Connect ──► NeonHealth (Handy)
     │                                                                   │   ▲
     └── Live-Puls per Bluetooth (Herzfrequenz-Übertragung) ─────────────┘   │
                                                                             │
NeonHealth (Handy) ◄── WLAN (verschlüsselt) ──► NeonHealth (PC) ──► VRChat (OSC 127.0.0.1:9000)
        ▲                                               ▲
        └──────── GitHub-Repo (verschlüsselt) ──────────┘
```

---

## Installation

### Handy (Android 14 oder neuer)

1. `dist/NeonHealth-1.0.7.apk` aufs Handy kopieren und als Update öffnen.
2. App **Health Sync** aus dem Play Store installieren. Sie ist kostenpflichtig, ca. 3–5 € nach einer Testphase.
   - Als Quelle **Huawei Health** wählen, als Ziel **Health Connect**.
   - Schritte, Schlaf, Herzfrequenz, Ruhepuls, SpO₂, Training und Gewicht freigeben.
3. In NeonHealth: **⚙ → Health Connect → Zugriff erlauben**. Am besten **Alle erlauben**, dazu „Frühere Daten“ und „Im Hintergrund“.
4. Live-Puls einrichten:
   - Am Band unter *Einstellungen → Training* die **Herzfrequenz-Datenübertragung** einschalten.
   - Dann in NeonHealth: **⚙ → Band → Nach Geräten suchen → Verbinden**.
   - Je nach Firmware sendet das Band nur während eines laufenden Trainings, z. B. „Indoor-Training“.

### PC (Windows)

1. `dist/NeonHealth-1.0.7.exe` oder `dist/NeonHealth-1.0.7.msi` ausführen. Für den Start ohne Installation den gesamten Ordner `dist/NeonHealth-1.0.7-portabel` behalten und darin `NeonHealth.exe` öffnen.
2. Beim ersten Start fragt Windows nach einer **Firewall-Freigabe**: für **private Netzwerke** erlauben. Ohne Freigabe findet das Handy die PC-App nicht.
3. Optional: **Einstellungen → Mit Windows starten**, oder per Rechtsklick auf das Herz im Infobereich.

### Core Neon auf dem Huawei Band 8

NeonHealth 1.0.7 enthält die Vorschau und die Banddatei für Core Neon 2.1.2 offline. Die Vorschau zeigt Beispielwerte. Die Version 2.1.2 nutzt Zifferngrafiken für die Messwerte und zeigt die Distanz in Metern. Sie bekommt eine eigene Kennung, damit die alte Version erhalten bleibt. Die sechs Datenfelder, die Uhrzeit und das Datum auf dem Band sind als dynamische Ebenen angelegt.

1. Das Band direkt mit NeonHealth auf dem Handy verbinden. Eine gleichzeitig aktive Huawei-Health-Verbindung kann die Anmeldung unterbrechen. Falls die Anmeldung fehlschlägt, auf der Startseite **Band erneut koppeln** wählen und die Anfrage an der Uhr bestätigen.
2. Auf der Startseite **Bandstatus prüfen** und dann **Core Neon installieren** wählen. Falls das Zifferblatt bereits vorhanden ist, **Core Neon aktivieren** wählen. Nur **Auf dem Band aktiv** bestätigt den Wechsel. Nach dem Senden wird die Liste mehrmals neu abgefragt.
3. Vom PC aus **Über Handy installieren oder aktivieren** wählen. Innerhalb von zwei Minuten am verbundenen Handy **⟳** antippen. Beide Geräte brauchen 1.0.7, denselben WLAN-Abgleich und dasselbe Abgleichpasswort. Ein erneuter Abgleich meldet den Bandstatus zurück. Der Auftrag bleibt im Arbeitsspeicher. Die App überträgt die eingebettete Banddatei und akzeptiert keine beliebigen Dateien vom PC.
4. Über **Core Hacker ansehen** zum bisherigen Zifferblatt wechseln.

Die Datei `shared/src/jvmShared/resources/watchfaces/core-neon.bin` entspricht dem Eintrag `com.huawei.watchface` des lokal gebauten Bandpakets für HWHD07. Die XML-Projektdatei ist zum Bearbeiten in Theme Studio bestimmt. Beim Erstellen des Bandpakets wurde [huawei-band-watchface](https://github.com/WZY032013/huawei-band-watchface/tree/f1a72bbf491030fcf9488fe9731eb925453cfa25) für die Bildkodierung und die Paketprüfung verwendet. Die Ebenen wurden gegen das mit Theme Studio gelieferte Schema geprüft.

#### Core Neon neu bauen (optional)

Die App-Builds verwenden die bereits enthaltenen Ressourcen. Zum Ändern des Zifferblatts unter Windows braucht man JDK 21, Theme Studio mit `template_watch2.proto`, Python, Pillow und die folgenden einmaligen Vorbereitungen im Projektordner.

```powershell
git clone https://github.com/WZY032013/huawei-band-watchface.git watchfaces/build/hbf-reference
git -C watchfaces/build/hbf-reference checkout f1a72bbf491030fcf9488fe9731eb925453cfa25
python -m pip install --target watchfaces/build/validation grpcio-tools
python -m pip install Pillow numpy
```

```powershell
java watchfaces/CoreNeon.java
python watchfaces/pack_neon.py
```

Die Java-Datei erzeugt das bearbeitbare Projekt in `watchfaces/build/Revision212`. Der zweite Schritt prüft das Bandformat und schreibt `dist/Core Neon Band8 2.1.2.hwt`, die Binärdatei und das Vorschaubild für beide Apps. Die ursprüngliche `watchfaces/build/Core Neon.hwt` bleibt unangetastet.

### Core Hacker auf dem Huawei Band 8

Das Original-Zifferblatt (Huawei-ID 2186466893) muss über Huawei Health auf dem Band installiert sein. Die Kachel zeichnet eine eigene Ansicht mit Uhrzeit, Datum, Schritten, letztem Puls, Kalorien, Entfernung und bei direkter Verbindung verfügbarem Bandakku. Unter **Ansicht vergrößern** lässt sich zwischen eigenen Daten und dem Store-Beispiel wechseln. Für Wetter ist keine Datenquelle eingerichtet. Die Nachbildung läuft in NeonHealth und ist keine installierbare HWT-Datei.

1. Auf dem Handy in NeonHealth **Bandstatus prüfen** wählen. Bei direkter Bandverbindung lässt sich das installierte Zifferblatt mit **Core Hacker aktivieren** auswählen. Der Aktivstatus stammt aus der Zifferblattliste des Bands.
2. Am PC **Über Handy aktivieren** wählen und innerhalb von zwei Minuten auf dem verbundenen Handy **⟳** antippen. Beide Apps brauchen denselben WLAN-Abgleich und dasselbe Abgleichpasswort. Ein weiterer Abgleich übermittelt den aktualisierten Bandstatus. Der Auftrag bleibt nur im Arbeitsspeicher und geht nicht an GitHub.
3. **Huawei Health öffnen** gibt eine direkte Huawei-Verbindung vorübergehend frei. Erst nach beendeter Übertragung zu NeonHealth zurückkehren. Die App versucht dann, die zuvor eingeschaltete Verbindung wieder aufzubauen. Wenn Huawei Health die Kopplung geändert hat, kann eine erneute Anmeldung erforderlich sein.

---

## Abgleich einrichten

1. **Passwort:** Auf **beiden** Geräten unter *⚙ → Abgleich* dasselbe Passwort (mind. 8 Zeichen) eintragen.
   **Ohne dieses Passwort sind die Daten nicht wiederherstellbar.**
2. **WLAN:** Am Handy *Suchen* tippen. Die PC-App wird per Broadcast gefunden. Klappt das nicht, die IP des PCs von Hand eintragen. Sie steht in der PC-App unter *Einstellungen → Abgleich*.
3. **GitHub (unterwegs):**
   - Auf github.com unter *Settings → Developer settings → Fine-grained tokens* einen Token erstellen.
     - Rechte: **Contents: Read and write** für das Daten-Repo.
     - Soll die App das Repo selbst anlegen, zusätzlich **Administration: Read and write**.
   - In beiden Apps Benutzername, Repo (Standard `neonhealth-daten`) und Token eintragen.
   - Dann *Repository prüfen / anlegen*. Die App legt es **privat** an.
   - Jedes Gerät schreibt nur seine eigene verschlüsselte Datei `devices/<geräte-id>.bin`. So entstehen keine Konflikte.

Abgeglichen wird automatisch alle 15 Minuten, am PC einstellbar ab 5 Minuten. Mit ⟳ auf der Startseite geht es sofort. Bei Änderungen am selben Eintrag gewinnt die neuere.

## VRChat einrichten

1. In VRChat im Action-Menü **OSC aktivieren**.
2. Auf dem Handy unter **VRChat** den Schalter oben einschalten und eine Variante wählen:
   - **PC-App** (empfohlen): Das Handy schickt nur den Puls an die PC-App. Die PC-App sendet Parameter und Chatbox an VRChat (127.0.0.1:9000). **In der PC-App VRChat ebenfalls einschalten.**
   - **Handy direkt:** Das Handy sendet selbst an `PC-IP:9000`.
3. Avatar-Parameter (Pulsoid-kompatibel, Pulsoid-Prefabs funktionieren ohne Umbau):

| Parameter | Typ | Bedeutung |
|---|---|---|
| `/avatar/parameters/HR` | int | Puls in bpm |
| `/avatar/parameters/isHRBeat` | bool | wechselt bei jedem Herzschlag (bleibt das Signal aus, blenden Prefabs die Anzeige aus) |
| `/avatar/parameters/Steps` | int | Schritte heute (optional) |
| `/avatar/parameters/SleepScore` | int | Schlaf-Score 0–100 (optional) |
| `/avatar/parameters/SpO2` | int | Blutsauerstoff % (optional, wenn verfügbar) |
| `/avatar/parameters/Stress` | int | Stress (optional, wenn verfügbar) |

Chatbox-Platzhalter: `{hr}` `{hr_max}` `{steps}` `{kcal}` `{stress}` `{spo2}` `{sleep_score}` `{mood}` `{water}`

### Netzwerk-Ports der PC-App

| Port | Protokoll | Zweck |
|---|---|---|
| 47810 | TCP/HTTP | verschlüsselter Datenabgleich mit dem Handy |
| 47811 | UDP | PC-App im WLAN finden |
| 47812 | UDP | Live-Puls vom Handy (nur der Pulswert) |

---

## Selbst bauen

Voraussetzungen: JDK 17 oder neuer (getestet mit 21) und das Android SDK (Plattform 36), z. B. über Android Studio. Eine eigene Gradle-Installation brauchst du nicht, der Wrapper liegt im Projekt.

```powershell
# Android-App (APK) bauen
.\gradlew.bat :androidApp:assembleRelease
# -> androidApp\build\outputs\apk\release\androidApp-release.apk

# Android-App direkt aufs angeschlossene Handy installieren (USB-Debugging an)
.\gradlew.bat :androidApp:installDebug

# PC-App starten (Entwicklung)
.\gradlew.bat :desktopApp:run

# Windows-Installer und startfähigen Ordner bauen
.\gradlew.bat :desktopApp:packageExe :desktopApp:packageMsi :desktopApp:createDistributable
# Ausgabe unter desktopApp\build\compose\binaries\main\ in exe, msi und app

# Tests (Verschlüsselung, Abgleich, OSC, Auswertungen, WLAN-Durchlauf)
.\gradlew.bat :shared:desktopTest

# Vorschaubilder mit Beispieldaten (ändert keine echten Daten)
.\gradlew.bat :desktopApp:screenshots
# -> desktopApp\build\screens\
```

Liegt das Android SDK nicht am Standardort, in `local.properties` den Pfad eintragen: `sdk.dir=C\:/Pfad/zum/Sdk`.

## Projektaufbau

```
shared/                 gemeinsamer Code (Kotlin Multiplatform + Compose Multiplatform)
  src/jvmShared/        Oberfläche, Datenmodell, Speicherung, Auswertungen, Abgleich, OSC
  src/androidMain/      Health Connect, Bluetooth-Puls, Hintergrunddienst, WorkManager
  src/desktopMain/      WLAN-Empfänger (HTTP/UDP), Autostart, Windows-Funktionen
  src/desktopTest/      Tests
androidApp/             Android-Einstieg (Application, Activity, Manifest, Symbol)
desktopApp/             Windows-Einstieg (Fenster, Infobereich, MSI)
design-vorschau/        HTML-Design-Vorschauen aus der Planung
```

## Datenschutz

- Alle Daten liegen lokal: Handy unter `/data/data/de.neonhealth.app/files/neonhealth`, PC unter `%APPDATA%\NeonHealth`.
- Zu GitHub und über das WLAN gehen sie nur verschlüsselt: AES-256-GCM mit einem Schlüssel aus deinem Passwort (PBKDF2, 120.000 Runden).
- Der Live-Puls geht unverschlüsselt im Heimnetz an die PC-App (nur der Zahlenwert).
- GitHub-Token und Abgleich-Passwort liegen in der Einstellungsdatei des jeweiligen Geräts. Sie werden nie abgeglichen und nicht ins Code-Repo übernommen.

## Bekannte Grenzen (Version 1)

- **Stress** gibt es in Health Connect nicht. Die Stress-Felder bleiben deshalb leer, solange keine Quelle ihn liefert.
- **Live-Puls** nur, wenn das Band die Herzfrequenz-Übertragung unterstützt und eingeschaltet hat.
- **Erinnerungen** auf dem Handy kommen mit ca. ±15 Minuten Genauigkeit (Android-Hintergrundregeln).
- **Datenexport** (CSV/JSON) kommt in einer späteren Version.
- Das Release-APK ist mit dem Debug-Schlüssel signiert (reicht für die private Nutzung).
