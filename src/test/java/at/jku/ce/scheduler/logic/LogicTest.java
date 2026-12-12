package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.data.CsvImporter;
import at.jku.ce.scheduler.data.ProfileGenerator;
import at.jku.ce.scheduler.model.DayData;
import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.HourlyProfile;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class LogicTest {

    private static final Device TEST = new Device("x", "Test", 2, 2);

    /** Ein Tag mit flachem Preis, nur Stunden 13 und 14 billig, ohne PV. */
    private static HourlyProfile cheapAt13() {
        double[] price = new double[24];
        Arrays.fill(price, 30);
        price[13] = 10;
        price[14] = 10;
        return new HourlyProfile(price, new double[24], new double[24], 0);
    }

    @Test
    void algorithmus1NimmtGuenstigstesFenster() {
        assertEquals(13, new PriceOnlyScheduler().planStartHour(TEST, cheapAt13(), 24));
    }

    @Test
    void fertigBisWirdEingehalten() {
        int start = new PriceOnlyScheduler().planStartHour(TEST, cheapAt13(), 12);
        assertTrue(start + 2 <= 12);
    }

    @Test
    void zuSpaetesFertigBisWirft() {
        assertThrows(IllegalArgumentException.class,
                () -> new PriceOnlyScheduler().planStartHour(TEST, cheapAt13(), 1));
    }

    @Test
    void fruehestensAbWirdEingehalten() {
        // Billigstes Fenster ist 13 Uhr; mit "frühestens ab 15" muss der Start danach liegen
        assertEquals(15, new PriceOnlyScheduler().planStartHour(TEST, cheapAt13(), 15, 24));
        int start = new PvBatteryScheduler(new EnergySimulator(0)).planStartHour(TEST, cheapAt13(), 15, 24);
        assertTrue(start >= 15 && start + 2 <= 24);
    }

    @Test
    void fensterGenauAmRandKlappt() {
        assertEquals(10, new PriceOnlyScheduler().planStartHour(TEST, cheapAt13(), 10, 12));
    }

    @Test
    void zuKleinesFensterWirft() {
        // 2 h Dauer, Fenster 18:00 bis 19:00 passt nicht
        assertThrows(IllegalArgumentException.class,
                () -> new PriceOnlyScheduler().planStartHour(TEST, cheapAt13(), 18, 19));
        assertThrows(IllegalArgumentException.class,
                () -> new PvBatteryScheduler(new EnergySimulator(0)).planStartHour(TEST, cheapAt13(), 23, 24));
    }

    @Test
    void fruehestensAbMussEinStundenwertSein() {
        assertThrows(IllegalArgumentException.class,
                () -> new PriceOnlyScheduler().planStartHour(TEST, cheapAt13(), 24, 24));
    }

    @Test
    void algorithmus2LegtGeraetInPvUeberschuss() {
        double[] price = new double[24];
        Arrays.fill(price, 30);
        price[2] = 10;   // nachts billig
        price[3] = 10;
        double[] pv = new double[24];
        pv[11] = 3;      // mittags PV-Überschuss
        pv[12] = 3;
        HourlyProfile p = new HourlyProfile(price, pv, new double[24], 5);
        assertEquals(2, new PriceOnlyScheduler().planStartHour(TEST, p, 24));
        assertEquals(11, new PvBatteryScheduler(new EnergySimulator(0)).planStartHour(TEST, p, 24));
    }

    @Test
    void simulatorRechnetNetzbezugUndSpeicher() {
        // 4 kWh PV um 10 Uhr laden den Speicher, das Gerät um 20 Uhr braucht 2 × 2 kWh daraus
        double[] pv = new double[24];
        pv[10] = 4;
        double[] price = new double[24];
        Arrays.fill(price, 30);
        HourlyProfile p = new HourlyProfile(price, pv, new double[24], 0);
        var r = new EnergySimulator(10).simulate(p, TEST, 20);
        assertEquals(0, r.gridKwh(), 1e-9);
        assertEquals(0, r.costEur(), 1e-9);
        assertEquals(4, r.socKwh()[19], 1e-9);
        assertEquals(0, r.socKwh()[21], 1e-9);
    }

    @Test
    void csvImportUndProfil() {
        var data = CsvImporter.loadDefault();
        var days = data.measured();
        assertTrue(days.size() > 1000);
        assertTrue(data.tariffs().lastKey().isAfter(days.lastKey()));
        assertTrue(data.monthlyConsumptionWh()[12] > data.monthlyConsumptionWh()[7]);
        DayData day = days.get(LocalDate.of(2025, 6, 15));
        assertNotNull(day);
        HourlyProfile p = ProfileGenerator.generate(day);
        assertEquals(day.pvWh() / 1000, Arrays.stream(p.pvKwh()).sum(), 1e-6);
        assertEquals(day.consumptionWh() / 1000, Arrays.stream(p.baseLoadKwh()).sum(), 1e-6);
        double avgPrice = Arrays.stream(p.priceCt()).average().orElseThrow();
        assertEquals(day.energyPriceCt() + day.gridFeeCt(), avgPrice, 1e-6);
        assertEquals(0, p.pvKwh()[2], 1e-9);
    }
}
