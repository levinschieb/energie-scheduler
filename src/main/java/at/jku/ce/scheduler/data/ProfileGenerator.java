package at.jku.ce.scheduler.data;

import at.jku.ce.scheduler.model.DayData;
import at.jku.ce.scheduler.model.HourlyProfile;
import at.jku.ce.scheduler.model.Tariff;

/**
 * Macht aus Tageswerten 24 Stundenwerte.
 *
 * PV: Mit echten Wetterdaten wird der gemessene Tagesertrag im Verhältnis der stündlichen
 * Einstrahlung verteilt. Gibt es keinen Messwert (Tage nach dem 31.10.2026), wird der Ertrag
 * aus der Einstrahlung berechnet. Ohne Wetterdaten bleibt nur die Sinus-Näherung (6–20 Uhr).
 * Preis: Energiepreis × Stundenfaktor (Mittelwert 1) + Netztarif.
 * Grundlast: Tagesverbrauch gleichmäßig verteilt (Vereinfachung).
 */
public class ProfileGenerator {

    /** Geschätzte Anlagengröße aus euren Daten: Spitzentage ca. 53 kWh / (7,5 kWh/m² × 0,8). */
    public static final double PV_KWP = 9.0;
    /** Performance Ratio (Verluste durch Wechselrichter, Temperatur, Ausrichtung). */
    public static final double PERFORMANCE_RATIO = 0.8;

    private static final double[] PRICE_FACTORS = {
            0.75, 0.70, 0.70, 0.70, 0.75, 0.85,   // 0-5
            1.00, 1.20, 1.25, 1.10, 0.95, 0.80,   // 6-11
            0.75, 0.75, 0.85, 1.00, 1.15, 1.35,   // 12-17
            1.45, 1.40, 1.30, 1.15, 0.95, 0.85};  // 18-23

    /** Tag mit Messwerten. weather darf null sein (dann Sinus-Näherung). */
    public static HourlyProfile generate(DayData day, Weather weather) {
        double pvKwh = day.pvWh() / 1000;
        double[] shape = weather != null && weather.radiationKwhM2() > 0.01
                ? weather.radiationWm2()
                : sineShape();
        double shapeSum = 0;
        for (double s : shape) {
            shapeSum += s;
        }
        double[] pv = new double[24];
        for (int h = 0; h < 24; h++) {
            pv[h] = shapeSum > 0 ? pvKwh * shape[h] / shapeSum : 0;
        }
        return build(pv, day.consumptionWh(), day.energyPriceCt(), day.gridFeeCt(), day.feedInEurPerKwh());
    }

    /** Tag ohne Messwerte: PV aus echter Einstrahlung, Verbrauch = Monatsdurchschnitt. */
    public static HourlyProfile forecast(Weather weather, double consumptionWh, Tariff tariff) {
        double[] pv = new double[24];
        for (int h = 0; h < 24; h++) {
            pv[h] = weather.radiationWm2()[h] / 1000 * PV_KWP * PERFORMANCE_RATIO;
        }
        return build(pv, consumptionWh, tariff.energyCt(), tariff.gridCt(), tariff.feedInCt() / 100);
    }

    /** Für Tests und als Notlösung ohne Wetterdaten. */
    public static HourlyProfile generate(DayData day) {
        return generate(day, null);
    }

    private static HourlyProfile build(double[] pv, double consumptionWh,
                                       double energyCt, double gridCt, double feedInEur) {
        double factorMean = 0;
        for (double f : PRICE_FACTORS) {
            factorMean += f / 24;
        }
        double[] price = new double[24];
        double[] base = new double[24];
        for (int h = 0; h < 24; h++) {
            price[h] = energyCt * PRICE_FACTORS[h] / factorMean + gridCt;
            base[h] = consumptionWh / 1000 / 24;
        }
        return new HourlyProfile(price, pv, base, feedInEur * 100);
    }

    private static double[] sineShape() {
        double[] s = new double[24];
        for (int h = 6; h < 20; h++) {
            s[h] = Math.sin(Math.PI * (h + 0.5 - 6) / 14);
        }
        return s;
    }
}
