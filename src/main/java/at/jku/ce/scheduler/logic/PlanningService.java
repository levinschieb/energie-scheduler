package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.data.CsvImporter;
import at.jku.ce.scheduler.data.Dataset;
import at.jku.ce.scheduler.data.OpenMeteoClient;
import at.jku.ce.scheduler.data.ProfileGenerator;
import at.jku.ce.scheduler.data.Weather;
import at.jku.ce.scheduler.data.WeatherSource;
import at.jku.ce.scheduler.model.DayData;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.HourlyProfile;
import at.jku.ce.scheduler.model.Tariff;
import at.jku.ce.scheduler.wot.ThingClient;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

/**
 * Einziger Einstiegspunkt der Oberfläche in die Logik (Trennung Präsentation / Logik).
 * Holt Daten und Wetter, plant mit beiden Algorithmen, vergleicht die Kosten und startet das
 * Gerät über die WoT-Schnittstelle.
 */
public class PlanningService {

    /** Woher die Werte eines Tages kommen. */
    public enum DayKind {
        /** Gemessener PV-Ertrag und Verbrauch aus der Excel. */
        MEASURED,
        /** Kein Messwert: PV aus echter Wettervorhersage berechnet. */
        WEATHER_ONLY,
        /** Keine Daten (vor den Messwerten oder außerhalb der Wettervorhersage). */
        NONE
    }

    /**
     * Ergebnis für die Anzeige.
     *
     * @param weather    echte Wetterdaten oder null, wenn die Wetter-API nicht erreichbar war
     * @param weatherError Grund, falls weather null ist
     * @param tariff     verwendeter Tarif
     * @param standardTariff true = Standardtarif, false = Zeile aus tarif.csv
     */
    public record Plan(Device device, LocalDate date, DayKind kind, HourlyProfile profile,
                       Weather weather, String weatherError, Tariff tariff, boolean standardTariff,
                       int start1, EnergySimulator.Result result1,
                       int start2, EnergySimulator.Result result2,
                       Integer fixedStart, EnergySimulator.Result fixedResult,
                       String thingStatus) {

        /** Einsparung von Algorithmus 2 gegenüber Algorithmus 1 in €. */
        public double savingEur() {
            return result1.costEur() - result2.costEur();
        }

        public int finishHour() {
            return start2 + (int) Math.ceil(device.durationH());
        }
    }

    private final Dataset data;
    private final List<Device> devices;
    private final ThingClient things;
    private final WeatherSource weather;
    private volatile Tariff standardTariff;
    private final EnergySimulator simulator = new EnergySimulator();
    private final Scheduler algo1 = new PriceOnlyScheduler();
    private final Scheduler algo2 = new PvBatteryScheduler(simulator);

    public PlanningService(List<Device> devices, ThingClient things) {
        this(CsvImporter.loadDefault(), devices, things, new OpenMeteoClient());
    }

    public PlanningService(Dataset data, List<Device> devices, ThingClient things, WeatherSource weather) {
        if (data.measured().isEmpty()) {
            throw new IllegalArgumentException("Keine Tagesdaten vorhanden");
        }
        this.data = data;
        this.devices = devices;
        this.things = things;
        this.weather = weather;
        // Bis der Nutzer etwas einträgt: letzter Tarif aus der CSV
        this.standardTariff = Tariff.fromCsv(data.tariffs().lastEntry().getValue());
    }

    /** Standardtarif: gilt für jeden Tag ohne eigene Zeile in tarif.csv. */
    public Tariff standardTariff() {
        return standardTariff;
    }

    public void setStandardTariff(Tariff t) {
        this.standardTariff = java.util.Objects.requireNonNull(t);
    }

    /** Zeile aus tarif.csv, falls vorhanden, sonst der Standardtarif. */
    public Tariff tariffFor(LocalDate date) {
        double[] row = data.tariffs().get(date);
        return row != null ? Tariff.fromCsv(row) : standardTariff;
    }

    public boolean usesStandardTariff(LocalDate date) {
        return !data.tariffs().containsKey(date);
    }

    public List<Device> devices() {
        return devices;
    }

    public LocalDate firstDate() {
        return data.measured().firstKey();
    }

    /** Letzter planbarer Tag: Ende der Wettervorhersage (Tarif kommt notfalls aus dem Standardtarif). */
    public LocalDate lastDate() {
        return OpenMeteoClient.forecastTo();
    }

    public LocalDate lastMeasuredDate() {
        return data.measured().lastKey();
    }

    /** Sinnvoller Starttag: heute, falls planbar, sonst der letzte Messtag. */
    public LocalDate defaultDate() {
        LocalDate today = LocalDate.now();
        return kind(today) != DayKind.NONE ? today : lastMeasuredDate();
    }

    public DayKind kind(LocalDate date) {
        if (date == null) {
            return DayKind.NONE;
        }
        if (data.measured().containsKey(date)) {
            return DayKind.MEASURED;
        }
        boolean afterMeasurements = date.isAfter(lastMeasuredDate());
        return afterMeasurements && !date.isAfter(OpenMeteoClient.forecastTo())
                ? DayKind.WEATHER_ONLY : DayKind.NONE;
    }

    /** Ohne untere Grenze (Start ab 0 Uhr erlaubt). */
    public Plan plan(Device device, LocalDate date, int finishByHour, Integer fixedStart) {
        return plan(device, date, 0, finishByHour, fixedStart);
    }

    /** Darf im Hintergrund laufen (Netzwerkzugriff auf Open-Meteo und WoT). */
    public Plan plan(Device device, LocalDate date, int earliestHour, int finishByHour, Integer fixedStart) {
        DayKind kind = kind(date);
        Weather w = null;
        String weatherError = null;
        try {
            w = weather.fetch(date);
        } catch (IOException e) {
            weatherError = e.getMessage();
        }

        HourlyProfile profile;
        switch (kind) {
            case MEASURED -> profile = ProfileGenerator.generate(data.measured().get(date), w);
            case WEATHER_ONLY -> {
                if (w == null) {
                    throw new IllegalStateException("Für " + date + " gibt es keine Messwerte, und die Wetterdaten "
                            + "sind nicht abrufbar (" + weatherError + "). Prüfe die Internetverbindung.");
                }
                double consumption = data.monthlyConsumptionWh()[date.getMonthValue()];
                profile = ProfileGenerator.forecast(w, consumption, tariffFor(date));
            }
            default -> throw new IllegalArgumentException("Für " + date + " gibt es keine Daten.");
        }

        int s1 = algo1.planStartHour(device, profile, earliestHour, finishByHour);
        int s2 = algo2.planStartHour(device, profile, earliestHour, finishByHour);
        EnergySimulator.Result fixed = null;
        if (fixedStart != null) {
            if (fixedStart < 0 || fixedStart > Scheduler.lastStart(device, 24)) {
                throw new IllegalArgumentException("Mit Start um " + fixedStart + ":00 wird "
                        + device.name() + " heute nicht mehr fertig.");
            }
            fixed = simulator.simulate(profile, device, fixedStart);
        }

        // Empfohlenen Plan (Algorithmus 2) über die WoT-Action "start" an das Gerät schicken
        String status = null;
        if (things != null) {
            things.start(device.id(), s2);
            status = things.status(device.id());
        }
        return new Plan(device, date, kind, profile, w, weatherError, tariffFor(date), usesStandardTariff(date),
                s1, simulator.simulate(profile, device, s1),
                s2, simulator.simulate(profile, device, s2),
                fixedStart, fixed, status);
    }
}
