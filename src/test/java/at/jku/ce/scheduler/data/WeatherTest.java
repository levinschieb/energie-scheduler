package at.jku.ce.scheduler.data;

import at.jku.ce.scheduler.logic.PlanningService;
import at.jku.ce.scheduler.model.DayData;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.HourlyProfile;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** Prüft Wetter-Parsing und -Verwendung ohne Netzwerk (Antwort im Format von Open-Meteo). */
class WeatherTest {

    private static String sampleJson(LocalDate d) {
        StringBuilder time = new StringBuilder(), rad = new StringBuilder(),
                temp = new StringBuilder(), cloud = new StringBuilder();
        for (int h = 0; h < 24; h++) {
            String sep = h == 0 ? "" : ",";
            time.append(sep).append(String.format("\"%sT%02d:00\"", d, h));
            rad.append(sep).append(h >= 8 && h <= 15 ? 500 : 0);
            temp.append(sep).append(10 + h * 0.5);
            cloud.append(sep).append(h == 3 ? "null" : "20");
        }
        return "{\"latitude\":48.3,\"hourly_units\":{\"time\":\"iso8601\",\"shortwave_radiation\":\"W/m²\"},"
                + "\"hourly\":{\"time\":[" + time + "],\"shortwave_radiation\":[" + rad + "],"
                + "\"temperature_2m\":[" + temp + "],\"cloud_cover\":[" + cloud + "]}}";
    }

    @Test
    void parstOpenMeteoAntwort() throws IOException {
        LocalDate d = LocalDate.of(2025, 6, 15);
        Weather w = OpenMeteoClient.parse(sampleJson(d), d, false);
        assertEquals(4.0, w.radiationKwhM2(), 1e-9);   // 8 Stunden × 500 W/m²
        assertEquals(21.5, w.maxTemperature(), 1e-9);
        assertEquals(500, w.radiationWm2()[10], 1e-9);
        assertEquals(0, w.cloudCoverPct()[3], 1e-9);    // null → 0
    }

    @Test
    void fehlendeStundenWerfen() {
        assertThrows(IOException.class,
                () -> OpenMeteoClient.parse(sampleJson(LocalDate.of(2025, 6, 15)), LocalDate.of(2025, 6, 16), false));
    }

    @Test
    void messwertWirdNachEinstrahlungVerteilt() throws IOException {
        LocalDate d = LocalDate.of(2025, 6, 15);
        Weather w = OpenMeteoClient.parse(sampleJson(d), d, false);
        DayData day = new DayData(d, 40_000, 24_000, 15, 10, 0.08);
        HourlyProfile p = ProfileGenerator.generate(day, w);
        assertEquals(40, Arrays.stream(p.pvKwh()).sum(), 1e-9);
        assertEquals(5, p.pvKwh()[8], 1e-9);             // 40 kWh auf 8 sonnige Stunden
        assertEquals(0, p.pvKwh()[7], 1e-9);
    }

    @Test
    void ohneMesswertWirdPvAusStrahlungBerechnet() throws IOException {
        LocalDate d = LocalDate.of(2026, 12, 1);
        Weather w = OpenMeteoClient.parse(sampleJson(d), d, true);
        HourlyProfile p = ProfileGenerator.forecast(w, 50_000, new at.jku.ce.scheduler.model.Tariff(15, 10, 5));
        double expected = 0.5 * ProfileGenerator.PV_KWP * ProfileGenerator.PERFORMANCE_RATIO;
        assertEquals(expected, p.pvKwh()[9], 1e-9);
        assertEquals(50.0 / 24, p.baseLoadKwh()[0], 1e-9);
        assertEquals(5, p.feedInCt(), 1e-9);
    }

    @Test
    void standardtarifGiltNurOhneCsvZeile() {
        var data = CsvImporter.loadDefault();
        var s = new PlanningService(data, Device.defaults(), null, date -> { throw new IOException("offline"); });
        var mine = new at.jku.ce.scheduler.model.Tariff(20, 12, 4);
        s.setStandardTariff(mine);
        LocalDate inCsv = data.tariffs().lastKey();
        assertFalse(s.usesStandardTariff(inCsv));
        assertNotEquals(mine, s.tariffFor(inCsv));
        LocalDate after = inCsv.plusDays(1);
        assertTrue(s.usesStandardTariff(after));
        assertEquals(mine, s.tariffFor(after));
        assertThrows(IllegalArgumentException.class, () -> new at.jku.ce.scheduler.model.Tariff(-1, 0, 0));
    }

    @Test
    void serviceNutztWetterUndVerweigertTageOhneDaten() {
        var data = CsvImporter.loadDefault();
        LocalDate measured = LocalDate.of(2025, 6, 15);
        WeatherSource fake = date -> OpenMeteoClient.parse(sampleJson(date), date, false);
        WeatherSource offline = date -> {
            throw new IOException("offline");
        };
        Device d = Device.defaults().get(0);

        var online = new PlanningService(data, Device.defaults(), null, fake);
        var plan = online.plan(d, measured, 24, null);
        assertNotNull(plan.weather());
        assertEquals(PlanningService.DayKind.MEASURED, plan.kind());

        // Ohne Netz: Messtage funktionieren weiter, aber ohne Wetter
        var noNet = new PlanningService(data, Device.defaults(), null, offline);
        assertNull(noNet.plan(d, measured, 24, null).weather());

        // Vor den Messdaten gibt es nichts
        assertEquals(PlanningService.DayKind.NONE, online.kind(LocalDate.of(2020, 1, 1)));
        assertThrows(IllegalArgumentException.class, () -> online.plan(d, LocalDate.of(2020, 1, 1), 24, null));
    }
}
