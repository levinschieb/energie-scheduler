# Smarter Energie-Scheduler

KT Communications Engineering (JKU, WS 2026), Gruppe 7.

Java-Anwendung, die zeitlich verschiebbare Haushaltsgeräte (Wallbox zum E-Auto-Laden, Boiler, Trockner, Waschmaschine)
zu günstigen Strompreisen bzw. bei PV-Überschuss einplant. Die Geräte werden als simulierte
Web-of-Things-"Things" über HTTP angesprochen.

## Voraussetzungen

- JDK 17 oder neuer
- Maven 3.9+

## Befehle

```bash
mvn test                 # Tests (WoT-Server + Scheduler)
mvn compile exec:java    # Konsolen-Demo: Server starten, Geräte planen
mvn javafx:run           # JavaFX-Oberfläche
```

In IntelliJ: `ui/Launcher.java` mit Rechtsklick → Run starten (nicht `MainApp` direkt).

```
```

## Aufbau

```
at.jku.ce.scheduler
├── data/    CsvImporter, ProfileGenerator, OpenMeteoClient (echte Wetterdaten Linz)
├── model/   Device, DayData, HourlyProfile, DeviceState
├── logic/   Scheduler (Interface), PriceOnlyScheduler (Alg. 1), PvBatteryScheduler (Alg. 2),
│            EnergySimulator (Simulation + Kosten), PlanningService (Einstieg für die UI)
├── wot/     ThingServer, ThingClient, SimulatedThing
├── ui/      MainApp, DayRibbon (Tagesband), style.css, Launcher
└── Demo     Konsolen-Demo (optional Datum als Argument, z. B. 2025-06-15)
```

Zeitfenster: In der Oberfläche legst du mit „Frühestens ab“ und „Spätestens fertig um“ fest, in welchem
Fenster desselben Tages das Gerät laufen darf. Beide Algorithmen wählen nur Startzeiten darin; passt das Gerät
nicht ins Fenster, meldet die App das. Über Mitternacht reicht das Fenster nicht (Planung pro Kalendertag).

Daten: `src/main/resources/data/pv_daten.csv` und `tarif.csv`, exportiert aus
„Stromverbrauch mit PV-Anlagewerten.xlsx“ (Blätter „Daten Solarweb“ und „Stromtarif“).
Nutzbar sind Tage mit beiden Werten (27.09.2021 bis 31.10.2026).

## Strompreis

Pro Tag aus `src/main/resources/data/tarif.csv` (Energiepreis, Netztarif, Einspeisung).
Fehlt für einen Tag die Zeile, gilt der **Standardtarif**: In der App links unter „Standardtarif“
die Werte des eigenen Anbieters eintragen (ct/kWh inkl. MwSt.), Übernahme mit Enter. Er wird auf
dem Rechner gespeichert. Zeilen in tarif.csv haben Vorrang (z. B. für dynamische Tarife).
Der Tagespreis wird mit festen Stundenfaktoren auf 24 Stunden verteilt.

## Wetterdaten (Open-Meteo)

Echte Stundenwerte für Linz (Einstrahlung, Temperatur, Bewölkung), kostenlos und ohne API-Key.
Ältere Tage über die Archiv-API, die letzten 92 und die nächsten 16 Tage über die Forecast-API.

- **Tage mit Messwerten** (bis 31.10.2026): Der gemessene PV-Tagesertrag wird im Verhältnis der
  echten stündlichen Einstrahlung auf die Stunden verteilt.
- **Tage ohne Messwerte** (ab 1.11.2026 bis 16 Tage in die Zukunft): PV = Einstrahlung × 9 kWp × 0,8
  (Anlagengröße aus den Spitzentagen der Messdaten geschätzt), Verbrauch = Monatsdurchschnitt.
- **Ohne Internet**: Messtage funktionieren weiter (PV dann gleichmäßig 6–20 Uhr verteilt, wird in
  der Oberfläche angezeigt). Tage ohne Messwerte lassen sich dann nicht planen.

Weitere Vereinfachungen: feste Preisfaktoren je Stunde, gleichmäßige Grundlast, Speicher 10 kWh
startet leer, Kosten = Netzbezug × Preis − Einspeisung × Vergütung.

## WoT-Schnittstelle

Server läuft nur auf localhost (Port 8080, solange die App läuft), ohne Authentifizierung.
Im Browser z. B. `http://localhost:8080/things/wallbox` öffnen.

| Methode | Pfad | Bedeutung |
|---|---|---|
| GET | `/things` | Liste aller Things |
| GET | `/things/{id}` | Thing Description (JSON, Vorlage in `resources/things/thing-template.json`) |
| GET | `/things/{id}/properties/status` | `{"status":"IDLE"}` oder `RUNNING` |
| GET | `/things/{id}/properties/power` | Nennleistung in kW |
| POST | `/things/{id}/actions/start` | Body `{"startHour":15}` |
| POST | `/things/{id}/actions/stop` | Gerät stoppen |

IDs: `wallbox`, `boiler`, `trockner`, `waschmaschine`.

## KI-Hinweis

Das Grundgerüst wurde mit Unterstützung von Claude (Anthropic) erstellt. Der Code wird vom Team
geprüft, getestet und angepasst.
