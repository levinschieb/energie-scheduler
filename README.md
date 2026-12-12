# Smarter Energie-Scheduler

KT Communications Engineering (JKU, WS 2026), Gruppe 7.

Java-Anwendung, die zeitlich verschiebbare Haushaltsgeräte (E-Auto, Boiler, Trockner, Waschmaschine)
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
├── data/    CsvImporter, ProfileGenerator          (Tageswerte → 24 Stundenwerte)
├── model/   Device, DayData, HourlyProfile, DeviceState
├── logic/   Scheduler (Interface), PriceOnlyScheduler (Alg. 1), PvBatteryScheduler (Alg. 2),
│            EnergySimulator (Simulation + Kosten), PlanningService (Einstieg für die UI)
├── wot/     ThingServer, ThingClient, SimulatedThing
├── ui/      MainApp (JavaFX), Launcher
└── Demo     Konsolen-Demo (optional Datum als Argument, z. B. 2025-06-15)
```

Daten: `src/main/resources/data/pv_daten.csv` und `tarif.csv`, exportiert aus
„Stromverbrauch mit PV-Anlagewerten.xlsx“ (Blätter „Daten Solarweb“ und „Stromtarif“).
Nutzbar sind Tage mit beiden Werten (27.09.2021 bis 31.10.2026).

Vereinfachungen: Stundenprofile sind fiktiv (PV-Sinuskurve 6–20 Uhr, feste Preisfaktoren,
gleichmäßige Grundlast), Speicher 10 kWh startet leer, Kosten = Netzbezug × Preis − Einspeisung × Vergütung.

## WoT-Schnittstelle

Server läuft nur auf localhost (Port 8080 in der Demo), ohne Authentifizierung.

| Methode | Pfad | Bedeutung |
|---|---|---|
| GET | `/things` | Liste aller Things |
| GET | `/things/{id}` | Thing Description (JSON, Vorlage in `resources/things/thing-template.json`) |
| GET | `/things/{id}/properties/status` | `{"status":"IDLE"}` oder `RUNNING` |
| GET | `/things/{id}/properties/power` | Nennleistung in kW |
| POST | `/things/{id}/actions/start` | Body `{"startHour":15}` |
| POST | `/things/{id}/actions/stop` | Gerät stoppen |

IDs: `e-auto`, `boiler`, `trockner`, `waschmaschine`.

## KI-Hinweis

Das Grundgerüst wurde mit Unterstützung von Claude (Anthropic) erstellt. Der Code wird vom Team
geprüft, getestet und angepasst.
