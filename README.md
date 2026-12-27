# NeonHealth

Eigene Gesundheits-App für **Android** und **Windows** im Neon-Stil. Sie liest die Daten des Huawei Band 8 per Bluetooth oder aus Health Connect, zeigt tiefere Auswertungen, hat ein Tagebuch mit Zusatzfunktionen, gleicht Handy und PC ab und sendet den Live-Puls an **VRChat** (OSC, Pulsoid-kompatibel).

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
| **Abgleich** | USB, privates VPN oder Heimnetz mit AES-256-GCM. Daten bleiben auf Handy und PC. |
| **Hintergrund** | Handy: Live-Puls + OSC (Vordergrund-Dienst), Abgleich + Erinnerungen (alle 15 min). PC: Infobereich-Symbol, Autostart |
| **Darstellung** | Neon-Dunkel, Hell oder automatisch nach System |

## So fließen die Daten

```
Band 8 ← Bluetooth → NeonHealth auf Android
                         ↕ USB / privates VPN / Heimnetz
Band 8 ← Bluetooth → NeonHealth auf Windows → VRChat (lokales OSC)
```

---

## Installation

### Handy (Android 14 oder neuer)

1. `dist/NeonHealth-1.0.8.apk` aufs Handy kopieren und als Update öffnen.
2. Unter **⚙ → Band → Nach Geräten suchen** das eigene Band 8 auswählen und die Verbindung am Band bestätigen. Eine bestehende Kopplung bleibt beim Update erhalten.
3. **Health Connect** ist eine optionale Datenquelle. Nur die gewünschten Zugriffe freigeben. Die direkte Bandverbindung arbeitet ohne Huawei Health und ohne kostenpflichtigen Vermittlungsdienst.
4. Bei Geräten mit Herzfrequenz-Übertragung kann ein Training nötig sein, bevor das Band kontinuierliche Werte liefert. NeonHealth holt zusätzlich die automatischen Messungen mit Zeitstempel ab.

### PC (Windows)

1. `dist/NeonHealth-1.0.8.exe` oder `dist/NeonHealth-1.0.8.msi` ausführen. Für den Start ohne Installation den gesamten Ordner `dist/NeonHealth-1.0.8-portabel` behalten und darin `NeonHealth.exe` öffnen.
2. Beim ersten Start fragt Windows nach einer **Firewall-Freigabe**: für **private Netzwerke** erlauben. Ohne Freigabe findet das Handy die PC-App nicht.
3. Optional: **Einstellungen → Mit Windows starten**, oder per Rechtsklick auf das Herz im Infobereich.

### Core Neon auf dem Huawei Band 8

NeonHealth 1.0.8 enthält die Vorschau und die Banddatei für Core Neon 2.1.2 offline. Die Vorschau zeigt Beispielwerte. Die Version 2.1.2 nutzt Zifferngrafiken für die Messwerte und zeigt die Distanz in Metern. Sie bekommt eine eigene Kennung, damit die alte Version erhalten bleibt. Die sechs Datenfelder, die Uhrzeit und das Datum auf dem Band sind als dynamische Ebenen angelegt.

1. Das Band direkt mit NeonHealth auf dem Handy verbinden. Eine gleichzeitig aktive Huawei-Health-Verbindung kann die Anmeldung unterbrechen. Falls die Anmeldung fehlschlägt, auf der Startseite **Band erneut koppeln** wählen und die Anfrage an der Uhr bestätigen.
2. Auf der Startseite **Bandstatus prüfen** und dann **Core Neon installieren** wählen. Falls das Zifferblatt bereits vorhanden ist, **Core Neon aktivieren** wählen. Nur **Auf dem Band aktiv** bestätigt den Wechsel. Nach dem Senden wird die Liste mehrmals neu abgefragt.
3. Vom PC aus **Über Handy installieren oder aktivieren** wählen. Die Handy-App innerhalb von zwei Minuten öffnen. Sie fragt den Auftrag selbst ab. Beide Geräte brauchen 1.0.8, eine gemeinsame Verbindung und dasselbe Abgleichpasswort. Ein erneuter Abgleich meldet den Bandstatus zurück. Der Auftrag bleibt im Arbeitsspeicher. Die App überträgt die eingebettete Banddatei und akzeptiert keine beliebigen Dateien vom PC.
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
2. Am PC **Über Handy aktivieren** wählen und innerhalb von zwei Minuten die Handy-App öffnen. Beide Apps brauchen eine gemeinsame Verbindung und dasselbe Abgleichpasswort. Ein weiterer Abgleich übermittelt den aktualisierten Bandstatus. Der Auftrag bleibt nur im Arbeitsspeicher und geht nicht an GitHub.
3. **Huawei Health öffnen** gibt eine direkte Huawei-Verbindung vorübergehend frei. Erst nach beendeter Übertragung zu NeonHealth zurückkehren. Die App versucht dann, die zuvor eingeschaltete Verbindung wieder aufzubauen. Wenn Huawei Health die Kopplung geändert hat, kann eine erneute Anmeldung erforderlich sein.

---

## Abgleich einrichten

1. **Passwort:** Auf **beiden** Geräten unter *⚙ → Abgleich* dasselbe Passwort (mind. 8 Zeichen) eintragen.
   Für den lokalen Datenbestand wird das Abgleichpasswort nicht benötigt.
2. In der schwarzen Statusleiste den Modus auswählen. **Automatisch** prüft am Handy zuerst USB, dann das aktive VPN, dann das Heimnetz. Eine manuelle Auswahl beschränkt den Abgleich auf diesen Weg. Der PC kann in Automatik bleiben. Ein grüner Punkt steht für eine aktuelle Verbindung, „Band 8“ für einen gemeldeten Bandkontakt.
3. **USB** benötigt die Android SDK Platform-Tools unter `%LOCALAPPDATA%/Android/Sdk` oder im SDK aus `ANDROID_HOME` bzw. `ANDROID_SDK_ROOT`. Ein einzelnes Handy anschließen und USB-Debugging nur für den eigenen PC freigeben. NeonHealth verwendet `adb -d reverse --no-rebind tcp:47813 tcp:47813`. WLAN ist dafür nicht nötig.
4. **Privates VPN** setzt ein separat eingerichtetes VPN voraus. Auf dem Handy die private IPv4-Adresse des PCs unter *Verbindungen einrichten* eintragen. Private Netze und 100.64.0.0/10 sind zulässig. Die App prüft die VPN-Route und bindet Anfragen an das Android-VPN. Keine öffentliche Portfreigabe einrichten.
5. **Heimnetz** am Handy über *Suchen* oder die private IP des PCs einrichten. Für den Abgleich gelten das eingestellte Intervall und der Knopf ⟳. Während beide Apps laufen, werden Puls und Zifferblattstatus getrennt vom vollständigen Datenbestand abgefragt.
6. **Bluetooth direkt** am Handy hält die Bandverbindung lokal. Am PC zuerst mit dem Handy abgleichen, damit die Adresse des eigenen Band 8 bekannt ist. Handy auf Auto lassen, auf dem PC Bluetooth direkt wählen und ggf. am Band bestätigen. Der PC benutzt eine eigene normale Kopplung. Der Schlüssel des Handys wird nicht übertragen. Bei Ablehnung der zweiten Kopplung Auto wählen und das Band weiter über das Handy nutzen. Nach einer erfolgreichen Kopplung kann der PC in Auto ohne Handy auf Bluetooth zurückgreifen. Das Handy übernimmt bei ausbleibender Freigabeerneuerung nach 30 Sekunden wieder.
7. Vom Band gemeldete Echtzeitwerte erfordern einen verfügbaren Pulsdienst. Ältere Messungen bleiben als letzte Messung mit Uhrzeit sichtbar.

## VRChat einrichten## VRChat einrichten

1. In VRChat im Action-Menü **OSC aktivieren**.
2. Auf dem Handy unter **VRChat** den Schalter oben einschalten und eine Variante wählen:
   - **PC-App** (empfohlen): Die PC-App erhält aktuelle Pulswerte über den verschlüsselten Abgleich. Die PC-App sendet Parameter und Chatbox an VRChat (127.0.0.1:9000). **In der PC-App VRChat ebenfalls einschalten.**
   - **Handy direkt:** Das Handy sendet OSC unverschlüsselt an `PC-IP:9000`. Für private Übertragung die PC-App verwenden.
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
| 47813 | TCP | Nur Loopback auf Handy und PC, USB über ADB Reverse |

---

## Selbst bauen

Voraussetzungen: JDK 21, für die Windows-Verteilung das Windows SDK mit WinRT-Verträgen sowie .NET Framework 4.8 und für Android das Android SDK (Plattform 36), z. B. über Android Studio. Eine eigene Gradle-Installation brauchst du nicht, der Wrapper liegt im Projekt.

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
  src/bandShared/       Huawei-Sitzung, Messwerte, Zifferblätter
  src/desktopMain/      USB-Weiterleitung, Bluetooth, Heimnetz und VPN, Autostart
bandDesktop/            Windows-GATT-Helfer und JVM-Anbindung des Huawei-Protokolls
  src/desktopTest/      Tests
androidApp/             Android-Einstieg (Application, Activity, Manifest, Symbol)
desktopApp/             Windows-Einstieg (Fenster, Infobereich, MSI)
design-vorschau/        HTML-Design-Vorschauen aus der Planung
```

## Datenschutz

- Alle Daten liegen lokal: Handy unter `/data/data/de.neonhealth.app/files/neonhealth`, PC unter `%APPDATA%\NeonHealth`.
- Gesundheitsdaten, aktuelle Messungen und Zifferblattaufträge werden zwischen den Apps per AES-256-GCM mit einem Schlüssel aus deinem Passwort übertragen (PBKDF2, 120.000 Runden). Der alte GitHub-Abgleich und der unverschlüsselte UDP-Pulsversand an die PC-App entfallen. Bereits vorhandene externe Dateien bleiben unberührt.
- Das Abgleichpasswort und die Bluetooth-Kopplung bleiben lokal im Benutzerprofil. Die Windows-Kopplung liegt unter `%APPDATA%\NeonHealth\Bluetooth`. Den Gerätezugriff entsprechend schützen.

## Bekannte Grenzen (Version 1)

- **Stress** gibt es in Health Connect nicht. Die Stress-Felder bleiben deshalb leer, solange keine Quelle ihn liefert.
- **Live-Puls** nur, wenn das Band die Herzfrequenz-Übertragung unterstützt und eingeschaltet hat.
- **Erinnerungen** auf dem Handy kommen mit ca. ±15 Minuten Genauigkeit (Android-Hintergrundregeln).
- **Datenexport** (CSV/JSON) kommt in einer späteren Version.
- Das Release-APK ist mit dem Debug-Schlüssel signiert (reicht für die private Nutzung).
