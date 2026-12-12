package at.jku.ce.scheduler.logic;

import at.jku.ce.scheduler.model.Device;
import at.jku.ce.scheduler.model.HourlyProfile;

/**
 * Spielt einen Tag Stunde für Stunde durch: PV deckt zuerst den Verbrauch, Überschuss lädt den
 * Speicher, der Rest wird eingespeist. Fehlt Energie, entlädt erst der Speicher, dann kommt Netzstrom.
 * Berechnet dabei auch die Kosten (übernimmt damit die Rolle des CostCalculator aus MS 1).
 */
public class EnergySimulator {

    /** Fiktiver Heimspeicher laut F5. */
    public static final double BATTERY_KWH = 10.0;

    /**
     * @param costEur     Netzbezug × Preis − Einspeisung × Vergütung
     * @param socKwh      Speicherstand am Ende jeder Stunde
     * @param deviceKwh   Verbrauch des Geräts je Stunde
     */
    public record Result(double costEur, double gridKwh, double feedInKwh,
                         double[] socKwh, double[] deviceKwh) {
    }

    private final double batteryKwh;

    public EnergySimulator() {
        this(BATTERY_KWH);
    }

    /** batteryKwh = 0 simuliert einen Haushalt ohne Speicher. */
    public EnergySimulator(double batteryKwh) {
        this.batteryKwh = batteryKwh;
    }

    public Result simulate(HourlyProfile p, Device device, int startHour) {
        double[] deviceKwh = deviceLoad(device, startHour);
        double[] soc = new double[24];
        double charge = 0;          // Speicher startet leer (Vereinfachung)
        double cost = 0, grid = 0, feed = 0;

        for (int h = 0; h < 24; h++) {
            double balance = p.pvKwh()[h] - p.baseLoadKwh()[h] - deviceKwh[h];
            if (balance >= 0) {
                double toBattery = Math.min(balance, batteryKwh - charge);
                charge += toBattery;
                double toGrid = balance - toBattery;
                feed += toGrid;
                cost -= toGrid * p.feedInCt() / 100;
            } else {
                double need = -balance;
                double fromBattery = Math.min(need, charge);
                charge -= fromBattery;
                double fromGrid = need - fromBattery;
                grid += fromGrid;
                cost += fromGrid * p.priceCt()[h] / 100;
            }
            soc[h] = charge;
        }
        return new Result(cost, grid, feed, soc, deviceKwh);
    }

    /** Energie des Geräts gleichmäßig auf die (aufgerundeten) Laufstunden verteilt. */
    static double[] deviceLoad(Device d, int startHour) {
        double[] load = new double[24];
        int hours = (int) Math.ceil(d.durationH());
        double perHour = d.powerKw() * d.durationH() / hours;
        for (int h = startHour; h < startHour + hours && h < 24; h++) {
            load[h] = perHour;
        }
        return load;
    }
}
